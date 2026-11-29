package de.cologne.navigator.feature.lines.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cologne.navigator.core.data.AlertRepository
import de.cologne.navigator.core.data.LineRepository
import de.cologne.navigator.core.model.TransitLine
import de.cologne.navigator.core.model.TransportMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LineGroup(val mode: TransportMode, val lines: List<TransitLine>)

data class LinesUiState(
    val query: String = "",
    val groups: List<LineGroup> = emptyList(),
    val isLoading: Boolean = true,
    /** Linien mit aktueller Meldung (IDs wie `TRAM:18`). */
    val linesWithAlerts: Set<String> = emptySet(),
)

@HiltViewModel
class LinesViewModel @Inject constructor(
    repository: LineRepository,
    alerts: AlertRepository,
) : ViewModel() {

    private val all = MutableStateFlow<List<TransitLine>?>(null)
    private val query = MutableStateFlow("")
    private val alertIds = MutableStateFlow<Set<String>>(emptySet())

    val state: StateFlow<LinesUiState> = combine(all, query, alertIds) { lines, q, withAlerts ->
        if (lines == null) return@combine LinesUiState(query = q, isLoading = true)
        val filtered = lines.filter { it.matches(q) }
        LinesUiState(
            query = q,
            isLoading = false,
            linesWithAlerts = withAlerts,
            groups = MODE_ORDER.mapNotNull { mode ->
                filtered.filter { it.line.mode == mode }.takeIf { it.isNotEmpty() }?.let { LineGroup(mode, it) }
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LinesUiState())

    init {
        viewModelScope.launch { all.value = runCatching { repository.lines() }.getOrDefault(emptyList()) }
        viewModelScope.launch {
            alertIds.value = runCatching { alerts.alerts().alerts }.getOrDefault(emptyList())
                .flatMap { a -> a.lines.map { "${it.mode}:${it.name}" } }
                .toSet()
        }
    }

    fun onQueryChange(text: String) {
        query.value = text
    }

    private companion object {
        val MODE_ORDER = listOf(TransportMode.TRAM, TransportMode.SUBURBAN, TransportMode.BUS)
    }
}

/** Suche nach Liniennummer („18“, „s12“) oder Halt im Verlauf („Ehrenfeld“). */
internal fun TransitLine.matches(query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    if (line.name.equals(q, ignoreCase = true) || line.name.startsWith(q, ignoreCase = true)) return true
    return q.length >= 3 && directions.any { d -> d.stops.any { it.name.contains(q, ignoreCase = true) } }
}
