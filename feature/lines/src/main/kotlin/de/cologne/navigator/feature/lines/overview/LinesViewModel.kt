package de.cologne.navigator.feature.lines.overview

import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import de.cologne.navigator.core.data.SettingsRepository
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
    /** Karte statt Liste. */
    val showMap: Boolean = false,
    /** Alle Linien (ungefiltert) für Karte und Auswahl, sortiert wie die Liste. */
    val allGroups: List<LineGroup> = emptyList(),
    /** Auf der Karte eingeblendete Linien. */
    val visibleOnMap: Set<String> = emptySet(),
) {
    fun allVisible(mode: TransportMode): Boolean {
        val ids = allGroups.firstOrNull { it.mode == mode }?.lines?.map { it.id } ?: return false
        return ids.isNotEmpty() && visibleOnMap.containsAll(ids)
    }
}

@HiltViewModel
class LinesViewModel @Inject constructor(
    repository: LineRepository,
    alerts: AlertRepository,
    private val settings: SettingsRepository,
) : ViewModel() {

    private val all = MutableStateFlow<List<TransitLine>?>(null)
    private val query = MutableStateFlow("")
    private val alertIds = MutableStateFlow<Set<String>>(emptySet())
    private val showMap = MutableStateFlow(false)
    private val mapLines = settings.settings.map { it.mapLines }

    val state: StateFlow<LinesUiState> = combine(all, query, alertIds, showMap, mapLines) { lines, q, withAlerts, map, chosen ->
        if (lines == null) return@combine LinesUiState(query = q, isLoading = true, showMap = map)
        val filtered = lines.filter { it.matches(q) }
        LinesUiState(
            query = q,
            isLoading = false,
            linesWithAlerts = withAlerts,
            groups = lines.grouped(filtered),
            showMap = map,
            allGroups = lines.grouped(lines),
            visibleOnMap = chosen ?: defaultMapLines(lines),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LinesUiState())

    private fun List<TransitLine>.grouped(subset: List<TransitLine>) = MODE_ORDER.mapNotNull { mode ->
        subset.filter { it.line.mode == mode }.takeIf { it.isNotEmpty() }?.let { LineGroup(mode, it) }
    }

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

    // --- Karte ---

    fun setShowMap(map: Boolean) {
        showMap.value = map
    }

    /** Eine Linie auf der Karte ein- oder ausblenden. */
    fun toggleLine(id: String) = updateVisible { if (id in it) it - id else it + id }

    /** Schnelleinstellung: alle Linien eines Verkehrsmittels einblenden bzw. (wenn schon alle da sind) ausblenden. */
    fun toggleMode(mode: TransportMode) = updateVisible { visible ->
        val ids = linesOf(mode)
        if (visible.containsAll(ids)) visible - ids else visible + ids
    }

    fun showAllLines() = updateVisible { all.value.orEmpty().map { it.id }.toSet() }

    fun hideAllLines() = updateVisible { emptySet() }

    private fun linesOf(mode: TransportMode) = all.value.orEmpty().filter { it.line.mode == mode }.map { it.id }.toSet()

    private fun updateVisible(change: (Set<String>) -> Set<String>) = viewModelScope.launch {
        val lines = all.value ?: return@launch
        val current = settings.settings.first().mapLines ?: defaultMapLines(lines)
        settings.setMapLines(change(current))
    }

    private companion object {
        val MODE_ORDER = listOf(TransportMode.TRAM, TransportMode.SUBURBAN, TransportMode.BUS)

        /** Ohne eigene Auswahl: alle Stadtbahnen. */
        fun defaultMapLines(lines: List<TransitLine>) = lines.filter { it.line.mode == TransportMode.TRAM }.map { it.id }.toSet()
    }
}

/** Suche nach Liniennummer („18“, „s12“) oder Halt im Verlauf („Ehrenfeld“). */
internal fun TransitLine.matches(query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    if (line.name.equals(q, ignoreCase = true) || line.name.startsWith(q, ignoreCase = true)) return true
    return q.length >= 3 && directions.any { d -> d.stops.any { it.name.contains(q, ignoreCase = true) } }
}
