package de.cologne.navigator.feature.lines.overview

import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import de.cologne.navigator.core.data.SettingsRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cologne.navigator.core.data.AlertRepository
import de.cologne.navigator.core.data.LineRepository
import de.cologne.navigator.core.model.Region
import de.cologne.navigator.core.model.TransitLine
import de.cologne.navigator.core.model.preciseShapes
import de.cologne.navigator.core.model.TransportMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Ansichten im Tab „Linien“, in der Reihenfolge des Umschalters. */
enum class LinesView { MAP, LIST, ALERTS }

data class LineGroup(val mode: TransportMode, val lines: List<TransitLine>)

data class LinesUiState(
    val query: String = "",
    val groups: List<LineGroup> = emptyList(),
    val isLoading: Boolean = true,
    /** Linien mit aktueller Meldung (IDs wie `TRAM:18`). */
    val linesWithAlerts: Set<String> = emptySet(),
    /** Gewählte Ansicht; beim Öffnen des Tabs die Karte. */
    val view: LinesView = LinesView.MAP,
    /** Für die gewählte Region gibt es Meldungen (bisher nur die der KVB, also nur im VRS). */
    val alertsAvailable: Boolean = true,
    /** Alle Linien (ungefiltert) für Karte und Auswahl, sortiert wie die Liste. */
    val allGroups: List<LineGroup> = emptyList(),
    /** Auf der Karte eingeblendete Linien. */
    val visibleOnMap: Set<String> = emptySet(),
    /** Gewählte Region (Name), oben in der Übersicht. */
    val regionName: String = "",
    /** „Genaue Verläufe“ in dieser Region eingeschaltet. */
    val preciseShapes: Boolean = false,
    /** Nachladen genauer Verläufe läuft: erledigt / insgesamt; `null` = gerade nicht. */
    val shapeProgress: Pair<Int, Int>? = null,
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
    private val view = MutableStateFlow(LinesView.MAP)
    private val shapeProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    private val regionName = MutableStateFlow("")

    private val base = combine(all, query, alertIds, view, settings.settings) { lines, q, withAlerts, v, s ->
        val alertsAvailable = s.region == Region.DEFAULT_ID
        if (lines == null) return@combine LinesUiState(query = q, isLoading = true, view = v, alertsAvailable = alertsAvailable)
        val filtered = lines.filter { it.matches(q) }
        LinesUiState(
            query = q,
            isLoading = false,
            // Linie 1 der KVB ist nicht Linie 1 einer anderen Region
            linesWithAlerts = if (alertsAvailable) withAlerts else emptySet(),
            alertsAvailable = alertsAvailable,
            groups = lines.grouped(filtered),
            view = v,
            allGroups = lines.grouped(lines),
            visibleOnMap = s.mapLines ?: defaultMapLines(lines),
            preciseShapes = s.preciseShapes,
        )
    }

    val state: StateFlow<LinesUiState> = combine(base, regionName, shapeProgress) { s, name, progress ->
        s.copy(regionName = name, shapeProgress = progress)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LinesUiState())

    private fun List<TransitLine>.grouped(subset: List<TransitLine>) = MODE_ORDER.mapNotNull { mode ->
        subset.filter { it.line.mode == mode }.takeIf { it.isNotEmpty() }?.let { LineGroup(mode, it) }
    }

    init {
        viewModelScope.launch {
            runCatching { repository.currentLines.collect { all.value = it } }.onFailure { all.value = emptyList() }
        }
        viewModelScope.launch {
            settings.settings.map { it.region }.distinctUntilChanged().collect { id ->
                regionName.value = runCatching { repository.regions() }.getOrDefault(emptyList()).firstOrNull { it.id == id }?.name.orEmpty()
            }
        }
        // „Genaue Verläufe“: solange die Karte offen ist, fehlende oder alte Verläufe der eingeblendeten Linien holen
        viewModelScope.launch {
            combine(view, settings.settings, all) { v, s, lines -> Triple(v == LinesView.MAP && s.preciseShapes, s.mapLines, lines) }
                .map { (active, chosen, lines) ->
                    if (!active || lines == null) emptyList() else (chosen ?: defaultMapLines(lines)).let { ids -> lines.filter { it.id in ids } }
                }
                .map { lines -> lines.map { it.id }.toSet() to lines }
                .distinctUntilChanged { a, b -> a.first == b.first }
                .collectLatest { (_, lines) ->
                    if (lines.isEmpty()) return@collectLatest
                    try {
                        runCatching { repository.refreshShapes(lines) { done, total -> shapeProgress.value = (done to total).takeIf { total > 0 } } }
                    } finally {
                        shapeProgress.value = null
                    }
                }
        }
        viewModelScope.launch {
            alertIds.value = runCatching { alerts.alerts().alerts }.getOrDefault(emptyList())
                .flatMap { a -> a.lines.map { "${it.mode}:${it.name}" } }
                .toSet()
        }
    }

    fun onQueryChange(text: String) {
        query.value = text
    }

    fun setView(selected: LinesView) {
        view.value = selected
    }

    // --- Karte ---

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

    /** „Genaue Verläufe“ für die gewählte Region ein- oder ausschalten. */
    fun setPreciseShapes(enabled: Boolean) = viewModelScope.launch {
        settings.setPreciseShapes(settings.settings.first().region, enabled)
    }

    internal companion object {
        val MODE_ORDER = listOf(TransportMode.TRAM, TransportMode.SUBURBAN, TransportMode.REGIONAL, TransportMode.BUS)

        /** Ohne eigene Auswahl: alle Stadt-/U-Bahnen; gibt es keine, die S-Bahnen, sonst die Regionalzüge. */
        fun defaultMapLines(lines: List<TransitLine>): Set<String> {
            val mode = listOf(TransportMode.TRAM, TransportMode.SUBURBAN, TransportMode.REGIONAL)
                .firstOrNull { m -> lines.any { it.line.mode == m } } ?: return emptySet()
            return lines.filter { it.line.mode == mode }.map { it.id }.toSet()
        }
    }
}

/** Suche nach Liniennummer („18“, „s12“) oder Halt im Verlauf („Ehrenfeld“). */
internal fun TransitLine.matches(query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    if (line.name.equals(q, ignoreCase = true) || line.name.startsWith(q, ignoreCase = true)) return true
    return q.length >= 3 && directions.any { d -> d.stops.any { it.name.contains(q, ignoreCase = true) } }
}
