package de.cologne.navigator.feature.journey.results

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cologne.navigator.core.data.JourneyRepository
import de.cologne.navigator.core.data.SavedSearchRepository
import de.cologne.navigator.core.model.Journey
import de.cologne.navigator.core.model.JourneyQuery
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.Route
import de.cologne.navigator.feature.journey.SHOWN_JOURNEY
import de.cologne.navigator.feature.journey.journeyQuery
import de.cologne.navigator.feature.journey.shortName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class JourneyResultsUiState(
    val query: JourneyQuery,
    val journeys: List<Journey> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val hasError: Boolean = false,
    val loadingEarlier: Boolean = false,
    val loadingLater: Boolean = false,
    val pagingError: Boolean = false,
    val earlierCursor: String? = null,
    val laterCursor: String? = null,
    /** ID der gespeicherten Suche mit gleichem Start, Ziel und Optionen, sonst `null`. */
    val savedSearchId: Long? = null,
) {
    val route: Route get() = Route(query.from, query.to, query.options)

    /** Vorschlag für den Namen beim Speichern. */
    val suggestedName: String get() = "${query.from.labelForName()} → ${query.to.labelForName()}"

    private fun Place.labelForName() = if (kind == Place.Kind.CURRENT_LOCATION) "Hier" else shortName
}

@HiltViewModel
class JourneyResultsViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val journeys: JourneyRepository,
    private val savedSearches: SavedSearchRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(JourneyResultsUiState(savedStateHandle.journeyQuery()))
    val state: StateFlow<JourneyResultsUiState> = _state.asStateFlow()

    /** Zuletzt in den Details gezeigte Verbindung (nach Wischen dort); die Liste scrollt dorthin. */
    val shownJourneyId: StateFlow<String?> = savedStateHandle.getStateFlow(SHOWN_JOURNEY, null)

    fun consumeShownJourney() {
        savedStateHandle[SHOWN_JOURNEY] = null
    }

    init {
        load()
        viewModelScope.launch {
            savedSearches.addRecent(_state.value.route)
        }
        viewModelScope.launch {
            savedSearches.observeSaved().collect { saved ->
                val route = _state.value.route
                _state.update { it.copy(savedSearchId = saved.firstOrNull { s -> s.route.sameAs(route) }?.id) }
            }
        }
    }

    /** Erste Seite laden bzw. per Pull to refresh neu laden. */
    fun load(userInitiated: Boolean = false) {
        _state.update { it.copy(isRefreshing = userInitiated, hasError = false, pagingError = false) }
        viewModelScope.launch {
            val result = runCatching { journeys.search(_state.value.query) }
            _state.update { s ->
                result.fold(
                    onSuccess = { page ->
                        s.copy(
                            journeys = page.journeys,
                            earlierCursor = page.earlierCursor,
                            laterCursor = page.laterCursor,
                            isLoading = false,
                            isRefreshing = false,
                        )
                    },
                    onFailure = { s.copy(isLoading = false, isRefreshing = false, hasError = true) },
                )
            }
        }
    }

    fun loadEarlier() {
        val s = _state.value
        val cursor = s.earlierCursor ?: return
        if (s.loadingEarlier) return
        _state.update { it.copy(loadingEarlier = true, pagingError = false) }
        viewModelScope.launch {
            val result = runCatching { journeys.search(s.query, cursor) }
            _state.update { cur ->
                result.fold(
                    onSuccess = { page ->
                        cur.copy(
                            journeys = merge(page.journeys, cur.journeys),
                            earlierCursor = page.earlierCursor,
                            loadingEarlier = false,
                        )
                    },
                    onFailure = { cur.copy(loadingEarlier = false, pagingError = true) },
                )
            }
        }
    }

    fun loadLater() {
        val s = _state.value
        val cursor = s.laterCursor ?: return
        if (s.loadingLater) return
        _state.update { it.copy(loadingLater = true, pagingError = false) }
        viewModelScope.launch {
            val result = runCatching { journeys.search(s.query, cursor) }
            _state.update { cur ->
                result.fold(
                    onSuccess = { page ->
                        cur.copy(
                            journeys = merge(cur.journeys, page.journeys),
                            laterCursor = page.laterCursor,
                            loadingLater = false,
                        )
                    },
                    onFailure = { cur.copy(loadingLater = false, pagingError = true) },
                )
            }
        }
    }

    fun save(name: String) = viewModelScope.launch { savedSearches.save(name, _state.value.route) }

    fun unsave() = viewModelScope.launch { _state.value.savedSearchId?.let { savedSearches.delete(it) } }

    /** Zwei Seiten zusammenführen, ohne Doppelte, nach Abfahrt sortiert. */
    private fun merge(a: List<Journey>, b: List<Journey>) =
        (a + b).distinctBy { it.id }.sortedBy { it.departure }
}

/** Gleiche Verbindung, unabhängig von der genauen Position beim „Aktuellen Standort“. */
private fun Route.sameAs(other: Route): Boolean {
    fun Place.key() = if (kind == Place.Kind.CURRENT_LOCATION) "here" else apiValue
    return from.key() == other.from.key() && to.key() == other.to.key() && options == other.options
}
