package de.cologne.navigator.feature.home.picker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cologne.navigator.core.data.LineRepository
import de.cologne.navigator.core.data.LocationProvider
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.LineStop
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.TransitLine
import de.cologne.navigator.core.model.TransportMode
import de.cologne.navigator.core.model.toPlace
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Haltestelle auf der Karte der Zielauswahl (aus den Liniendaten der App, ohne Netz). */
data class PickerStop(
    val name: String,
    val location: GeoPoint,
    /** Stadtbahn oder S-Bahn hält hier: auch weit herausgezoomt sichtbar. */
    val rail: Boolean,
    /** Linien an diesem Halt, sortiert wie in der Linienübersicht. */
    val lines: List<Line>,
)

data class StopPickerUiState(
    val isLoading: Boolean = true,
    val stops: List<PickerStop> = emptyList(),
    /** Stadtbahnnetz zur Orientierung. */
    val railLines: List<TransitLine> = emptyList(),
    val here: GeoPoint? = null,
    /** Mitte der gewählten Region: Ausgangspunkt ohne Standort. */
    val regionCenter: GeoPoint? = null,
    /** Ist der Standort ermittelt (oder steht fest, dass es keinen gibt)? Dann wird die Karte eingepasst. */
    val locationKnown: Boolean = false,
    val selected: PickerStop? = null,
    /** Transitous-Haltestelle zur Auswahl wird gesucht. */
    val confirming: Boolean = false,
)

@HiltViewModel
class StopPickerViewModel @Inject constructor(
    private val lines: LineRepository,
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
                    stops = all.toPickerStops(),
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

    fun select(stop: PickerStop?) = _state.update { it.copy(selected = stop) }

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
}

/** Jeder Halt einmal (nach Name), mit allen Linien dort; Stadtbahn/S-Bahn-Halte gelten als „rail“. */
internal fun List<TransitLine>.toPickerStops(): List<PickerStop> {
    val byName = linkedMapOf<String, Pair<LineStop, MutableList<Line>>>()
    forEach { line ->
        line.directions.flatMap { it.stops }.forEach { stop ->
            val entry = byName.getOrPut(stop.name) { stop to mutableListOf() }
            if (entry.second.none { it == line.line }) entry.second += line.line
        }
    }
    return byName.values.map { (stop, stopLines) ->
        PickerStop(
            name = stop.name,
            location = stop.location,
            rail = stopLines.any { it.mode == TransportMode.TRAM || it.mode == TransportMode.SUBURBAN },
            lines = stopLines,
        )
    }
}
