package de.cologne.navigator.feature.lines.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cologne.navigator.core.data.AlertRepository
import de.cologne.navigator.core.data.LineRepository
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.model.ServiceAlert
import de.cologne.navigator.core.model.LineDirection
import de.cologne.navigator.core.model.LineStop
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.TransitLine
import de.cologne.navigator.feature.lines.lineId
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Streckenverlauf auf der Karte: zuerst gerade Linien zwischen den Halten, dann der echte Verlauf. */
sealed interface Geometry {
    data object Loading : Geometry
    data class Live(val trip: Leg.Transit) : Geometry
    /** Keine aktuelle Fahrt gefunden; Karte zeigt gerade Verbindungen. */
    data object Straight : Geometry
}

data class LineDetailUiState(
    val line: TransitLine? = null,
    val notFound: Boolean = false,
    val directionIndex: Int = 0,
    val geometry: Geometry = Geometry.Loading,
    /** Andere Linien je Halt (gleicher Name), für Umsteigehinweise. */
    val transfers: Map<String, List<TransitLine>> = emptyMap(),
    /** Halt, dessen Abfahrten gerade gesucht werden. */
    val resolvingStop: String? = null,
    /** Aktuelle Meldungen zu dieser Linie. */
    val alerts: List<ServiceAlert> = emptyList(),
) {
    val direction: LineDirection? get() = line?.directions?.getOrNull(directionIndex)
}

sealed interface LineDetailEvent {
    data class OpenStop(val stop: Stop) : LineDetailEvent
    data class StopNotFound(val name: String) : LineDetailEvent
}

@HiltViewModel
class LineDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: LineRepository,
    private val alertRepository: AlertRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(LineDetailUiState())
    val state: StateFlow<LineDetailUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<LineDetailEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<LineDetailEvent> = _events.asSharedFlow()

    private var geometryJob: Job? = null

    init {
        viewModelScope.launch {
            val line = repository.line(savedStateHandle.lineId())
            if (line == null) {
                _state.update { it.copy(notFound = true) }
                return@launch
            }
            val stopNames = line.directions.flatMap { it.stops }.map { it.name }.distinct()
            val transfers = stopNames.associateWith { name -> repository.linesAt(name).filter { it.id != line.id } }
            _state.update { it.copy(line = line, transfers = transfers) }
            loadGeometry()
            val alerts = runCatching { alertRepository.alertsFor(line.id) }.getOrDefault(emptyList())
            _state.update { it.copy(alerts = alerts) }
        }
    }

    fun selectDirection(index: Int) {
        val line = _state.value.line ?: return
        if (index !in line.directions.indices || index == _state.value.directionIndex) return
        _state.update { it.copy(directionIndex = index) }
        loadGeometry()
    }

    private fun loadGeometry() {
        val s = _state.value
        val line = s.line ?: return
        val direction = s.direction ?: return
        geometryJob?.cancel()
        _state.update { it.copy(geometry = Geometry.Loading) }
        geometryJob = viewModelScope.launch {
            val trip = runCatching { repository.liveTrip(line, direction) }.getOrNull()
            _state.update { it.copy(geometry = trip?.let(Geometry::Live) ?: Geometry.Straight) }
        }
    }

    /** Transitous-Haltestelle zum Halt suchen und dann dessen Abfahrten öffnen. */
    fun openStop(stop: LineStop) {
        if (_state.value.resolvingStop != null) return
        _state.update { it.copy(resolvingStop = stop.name) }
        viewModelScope.launch {
            val resolved = runCatching { repository.resolveStop(stop) }.getOrNull()
            _state.update { it.copy(resolvingStop = null) }
            _events.emit(resolved?.let(LineDetailEvent::OpenStop) ?: LineDetailEvent.StopNotFound(stop.name))
        }
    }
}
