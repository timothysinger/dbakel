package de.cologne.navigator.feature.departures.search

import kotlinx.coroutines.flow.combine
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cologne.navigator.core.data.FavoriteStopsRepository
import de.cologne.navigator.core.data.LocationProvider
import de.cologne.navigator.core.data.StopRepository
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.location
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Ergebnis der Textsuche. */
sealed interface SearchState {
    /** Kein oder zu kurzer Suchtext: Favoriten und „In der Nähe“ anzeigen. */
    data object Idle : SearchState
    data object Loading : SearchState
    data class Results(val stops: List<Stop>) : SearchState
    data object Error : SearchState
}

data class NearbyStop(val stop: Stop, val distanceMeters: Double)

sealed interface NearbyState {
    data object NoPermission : NearbyState
    data object Loading : NearbyState
    data class Loaded(val stops: List<NearbyStop>) : NearbyState
    /** Standort oder Daten nicht verfügbar. */
    data object Unavailable : NearbyState
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class StopSearchViewModel @Inject constructor(
    private val stops: StopRepository,
    private val location: LocationProvider,
    favorites: FavoriteStopsRepository,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** Zählt hoch bei „Erneut versuchen“, damit dieselbe Suche noch einmal läuft. */
    private val retry = MutableStateFlow(0)

    val search: StateFlow<SearchState> = _query
        .map { it.trim() }
        .debounce(SEARCH_DEBOUNCE_MS)
        .combine(retry) { text, _ -> text }
        .flatMapLatest<String, SearchState> { text ->
            if (text.length < MIN_QUERY_LENGTH) {
                flowOf(SearchState.Idle)
            } else {
                flow<SearchState> {
                    emit(SearchState.Loading)
                    emit(
                        runCatching { stops.search(text) }
                            .fold({ SearchState.Results(it) }, { SearchState.Error }),
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchState.Idle)

    val favoriteStops: StateFlow<List<Stop>> = favorites.observeFavorites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _nearby = MutableStateFlow<NearbyState>(
        if (location.hasPermission()) NearbyState.Loading else NearbyState.NoPermission,
    )
    val nearby: StateFlow<NearbyState> = _nearby.asStateFlow()

    init {
        if (location.hasPermission()) loadNearby()
    }

    fun onQueryChange(text: String) {
        _query.value = text
    }

    /** Gewählte Haltestelle merken (für die Gewichtung späterer Suchen). */
    fun remember(stop: Stop) {
        viewModelScope.launch { stops.remember(stop) }
    }

    fun retrySearch() {
        retry.value++
    }

    /** Nach erteilter Standortberechtigung oder zum Aktualisieren aufrufen. */
    fun loadNearby() {
        if (!location.hasPermission()) {
            _nearby.value = NearbyState.NoPermission
            return
        }
        _nearby.value = NearbyState.Loading
        viewModelScope.launch {
            val here = location.currentLocation()
            _nearby.value = if (here == null) {
                NearbyState.Unavailable
            } else {
                runCatching { stops.nearby(here) }
                    .map { list ->
                        list.map { NearbyStop(it, here.distanceTo(it.location)) }
                            .sortedBy { it.distanceMeters }
                            .take(MAX_NEARBY)
                    }
                    .fold({ NearbyState.Loaded(it) }, { NearbyState.Unavailable })
            }
        }
    }

    internal companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
        const val MIN_QUERY_LENGTH = 2
        const val MAX_NEARBY = 5
    }
}
