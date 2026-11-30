package de.cologne.navigator.feature.departures.board

import de.cologne.navigator.core.model.toPlace
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.JourneyQuery
import de.cologne.navigator.core.data.LocationProvider
import kotlin.time.Duration.Companion.minutes
import de.cologne.navigator.feature.departures.boardHighlightTrip
import de.cologne.navigator.feature.departures.boardTime
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cologne.navigator.core.data.AlertRepository
import de.cologne.navigator.core.data.DepartureRepository
import de.cologne.navigator.core.data.FavoriteStopsRepository
import de.cologne.navigator.core.model.Departure
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.TransportMode
import de.cologne.navigator.feature.departures.boardStop
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import javax.inject.Inject

data class DepartureBoardUiState(
    val stop: Stop,
    val departures: List<Departure> = emptyList(),
    /** Erstes Laden, noch keine Daten. */
    val isLoading: Boolean = true,
    /** Vom Nutzer angestoßenes Aktualisieren (Pull to refresh). */
    val isRefreshing: Boolean = false,
    /** Letzter Abruf ist fehlgeschlagen; bisherige Daten bleiben sichtbar. */
    val hasError: Boolean = false,
    val lastUpdated: Instant? = null,
    val selectedModes: Set<TransportMode> = emptySet(),
    val isFavorite: Boolean = false,
    /** Linien mit aktueller Meldung (IDs wie `TRAM:18`). */
    val linesWithAlerts: Set<String> = emptySet(),
    /** Abfahrten ab dieser Zeit statt ab jetzt, z. B. wenn die Fahrt aus dem Fahrtverlauf hier ankommt. */
    val atTime: Instant? = null,
    /** Fahrt, von der aus die Tafel geöffnet wurde; wird hervorgehoben. */
    val highlightTripId: String? = null,
    /** Standort wird für „Verbindung hierher“ ermittelt. */
    val locating: Boolean = false,
    val locationError: Boolean = false,
) {
    /** Verkehrsmittel, die an dieser Haltestelle vorkommen, für die Filter-Chips. */
    val availableModes: List<TransportMode>
        get() = departures.map { it.line.mode }.distinct().sortedBy { it.ordinal }

    val visibleDepartures: List<Departure>
        get() = if (selectedModes.isEmpty()) departures else departures.filter { it.line.mode in selectedModes }
}

@HiltViewModel
class DepartureBoardViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val departures: DepartureRepository,
    private val favorites: FavoriteStopsRepository,
    private val clock: Clock,
    private val alerts: AlertRepository,
    private val location: LocationProvider,
) : ViewModel() {

    private val stop = savedStateHandle.boardStop()

    private val _state = MutableStateFlow(
        DepartureBoardUiState(stop, atTime = savedStateHandle.boardTime(), highlightTripId = savedStateHandle.boardHighlightTrip()),
    )
    val state: StateFlow<DepartureBoardUiState> = _state.asStateFlow()

    private var refreshInFlight = false

    init {
        viewModelScope.launch {
            favorites.observeIsFavorite(stop.id).collect { fav -> _state.update { it.copy(isFavorite = fav) } }
        }
        viewModelScope.launch {
            val ids = runCatching { alerts.alerts().alerts }.getOrDefault(emptyList())
                .flatMap { a -> a.lines.map { "${it.mode}:${it.name}" } }.toSet()
            _state.update { it.copy(linesWithAlerts = ids) }
        }
    }

    /** Lädt die Abfahrten neu. [userInitiated] zeigt den Pull-to-refresh-Indikator. */
    fun refresh(userInitiated: Boolean = false) {
        if (refreshInFlight) return
        refreshInFlight = true
        if (userInitiated) _state.update { it.copy(isRefreshing = true) }
        viewModelScope.launch {
            // Etwas früher anfragen, damit die Fahrt, von der man kommt, oben mit dabei ist
            val at = _state.value.atTime
            val result = runCatching {
                departures.departures(stop.id, at?.minus(EARLIER)).let { list ->
                    // Früher angefragt nur, damit die eigene Fahrt sicher dabei ist; frühere Abfahrten nicht zeigen
                    if (at == null) list
                    else list.filter { it.tripId == _state.value.highlightTripId || it.estimatedTime >= at }
                }
            }
            _state.update { current ->
                result.fold(
                    onSuccess = { list ->
                        current.copy(
                            departures = list,
                            isLoading = false,
                            isRefreshing = false,
                            hasError = false,
                            lastUpdated = clock.now(),
                            // Filter verwerfen, die es an dieser Haltestelle nicht mehr gibt
                            selectedModes = current.selectedModes.intersect(list.map { it.line.mode }.toSet()),
                        )
                    },
                    onFailure = { current.copy(isLoading = false, isRefreshing = false, hasError = true) },
                )
            }
            refreshInFlight = false
        }
    }

    fun hasLocationPermission() = location.hasPermission()

    /** „Verbindung hierher“: vom aktuellen Standort zu dieser Haltestelle, ab jetzt. `null` ohne Standort. */
    suspend fun routeHere(): JourneyQuery? {
        _state.update { it.copy(locating = true, locationError = false) }
        val point = if (location.hasPermission()) location.currentLocation() else null
        _state.update { it.copy(locating = false, locationError = point == null) }
        return point?.let { JourneyQuery(from = Place.currentLocation(it), to = stop.toPlace()) }
    }

    /** Zurück zu den Abfahrten ab jetzt. */
    fun showNow() {
        _state.update { it.copy(atTime = null, highlightTripId = null, isLoading = true, departures = emptyList()) }
        refresh()
    }

    fun toggleMode(mode: TransportMode) {
        _state.update {
            val modes = if (mode in it.selectedModes) it.selectedModes - mode else it.selectedModes + mode
            it.copy(selectedModes = modes)
        }
    }

    fun toggleFavorite() {
        viewModelScope.launch {
            if (_state.value.isFavorite) favorites.remove(stop.id) else favorites.add(stop)
        }
    }
}

/** So viel früher als die gewünschte Zeit werden Abfahrten angefragt. */
private val EARLIER = 2.minutes
