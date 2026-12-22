package de.cologne.navigator.feature.home.picker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cologne.navigator.core.data.LineRepository
import de.cologne.navigator.core.data.LocationProvider
import de.cologne.navigator.core.data.StopMapRepository
import de.cologne.navigator.core.model.GeoBounds
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.LineStop
import de.cologne.navigator.core.model.MapStop
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.TransitLine
import de.cologne.navigator.core.model.TransportMode
import de.cologne.navigator.core.model.toPlace
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StopPickerUiState(
    val isLoading: Boolean = true,
    /** Halte im sichtbaren Ausschnitt (mit Rand), aus ganz Deutschland. */
    val stops: List<MapStop> = emptyList(),
    /** Stadtbahnnetz der gewählten Region zur Orientierung. */
    val railLines: List<TransitLine> = emptyList(),
    val here: GeoPoint? = null,
    /** Mitte der gewählten Region: Ausgangspunkt ohne Standort. */
    val regionCenter: GeoPoint? = null,
    /** Ist der Standort ermittelt (oder steht fest, dass es keinen gibt)? Dann wird die Karte eingepasst. */
    val locationKnown: Boolean = false,
    val selected: MapStop? = null,
    /** Transitous-Haltestelle zur Auswahl wird gesucht. */
    val confirming: Boolean = false,
)

@HiltViewModel
class StopPickerViewModel @Inject constructor(
    private val lines: LineRepository,
    private val stopMap: StopMapRepository,
    private val location: LocationProvider,
) : ViewModel() {

    private val _state = MutableStateFlow(StopPickerUiState())
    val state: StateFlow<StopPickerUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val all = runCatching { lines.lines() }.getOrDefault(emptyList())
            _state.update {
                it.copy(
                    isLoading = false,
                    railLines = all.filter { l -> l.line.mode == TransportMode.TRAM },
                    regionCenter = runCatching { lines.currentRegion()?.center }.getOrNull(),
                )
            }
        }
        viewModelScope.launch {
            val here = if (location.hasPermission()) location.currentLocation() else null
            _state.update { it.copy(here = here, locationKnown = true) }
        }
    }

    private var loading: Job? = null
    private var loadedArea: GeoBounds? = null
    private var loadedWithBus = false

    /** Karte bewegt: Halte des Ausschnitts laden; reine Bushalte erst ab [BUS_MIN_ZOOM]. */
    fun onViewportChange(bounds: GeoBounds, zoom: Double) {
        val withBus = zoom >= BUS_MIN_ZOOM
        if (withBus == loadedWithBus && loadedArea?.contains(bounds) == true) return
        val area = bounds.expanded(0.5)
        loadedArea = area
        loadedWithBus = withBus
        loading?.cancel()
        loading = viewModelScope.launch {
            val stops = stopMap.stops(area, withBus)
            _state.update { it.copy(stops = stops) }
        }
    }

    fun select(stop: MapStop?) = _state.update { it.copy(selected = stop) }

    /**
     * Gewählten Halt als Ziel: Transitous-Haltestelle zur Lage suchen (wie bei den Linienseiten);
     * klappt das nicht, wird zu den Koordinaten mit dem Namen gesucht.
     */
    suspend fun confirm(): Place? {
        val stop = _state.value.selected ?: return null
        _state.update { it.copy(confirming = true) }
        val resolved = runCatching { lines.resolveStop(LineStop(stop.name, stop.location.lat, stop.location.lon)) }.getOrNull()
        _state.update { it.copy(confirming = false) }
        return resolved?.toPlace()?.copy(name = stop.name)
            ?: Place(stop.name, stop.location.lat, stop.location.lon)
    }

    internal companion object {
        /** Etwa ein Stadtviertel bis Stadtteil im Bild; darunter wären es zu viele Punkte. */
        const val BUS_MIN_ZOOM = 12.0
    }
}
