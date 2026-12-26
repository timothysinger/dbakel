package de.cologne.navigator.feature.lines.overview

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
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
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Region
import de.cologne.navigator.core.model.TransitLine
import de.cologne.navigator.core.model.preciseShapes
import de.cologne.navigator.core.model.TransportMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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
    /** Meldungen der KVB zeigen: in ihrer Region (VRS) immer, sonst nur auf Wunsch. */
    val showKvbAlerts: Boolean = true,
    /** Alle Linien (ungefiltert) für Karte und Auswahl, sortiert wie die Liste. */
    val allGroups: List<LineGroup> = emptyList(),
    /** Auf der Karte eingeblendete Linien. */
    val visibleOnMap: Set<String> = emptySet(),
    /** Gewählte Region (Name), oben in der Übersicht. */
    val regionName: String = "",
    /** Region, aus der die Linien stammen: Ändert sie sich, wird die Karte neu eingepasst. */
    val regionId: String = "",
    /** Mitte der Region, falls auf der Karte keine Linie eingeblendet ist (z. B. reine Busregion). */
    val regionCenter: GeoPoint? = null,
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

/** Linien einer Region; [lines] ist `null`, solange sie geladen werden. */
private data class LoadedRegion(val id: String, val region: Region?, val lines: List<TransitLine>?)

/** Gewählte Ansicht; [kvbAlerts]: KVB-Meldungen auch außerhalb des VRS zeigen. */
private data class ViewChoice(val view: LinesView = LinesView.MAP, val kvbAlerts: Boolean = false)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LinesViewModel @Inject constructor(
    repository: LineRepository,
    alerts: AlertRepository,
    private val settings: SettingsRepository,
) : ViewModel() {

    private val loaded = MutableStateFlow<LoadedRegion?>(null)
    private val query = MutableStateFlow("")
    private val alertIds = MutableStateFlow<Set<String>>(emptySet())
    private val choice = MutableStateFlow(ViewChoice())
    private val shapeProgress = MutableStateFlow<Pair<Int, Int>?>(null)

    private val base = combine(loaded, query, alertIds, choice, settings.settings) { data, q, withAlerts, c, s ->
        val inVrs = s.region == Region.DEFAULT_ID
        // Nach einem Regionswechsel zählen die Linien der alten Region nicht mehr
        val current = data?.takeIf { it.id == s.region }
        val head = LinesUiState(
            query = q,
            view = c.view,
            showKvbAlerts = inVrs || c.kvbAlerts,
            regionName = current?.region?.name.orEmpty(),
            regionId = s.region,
            regionCenter = current?.region?.center,
        )
        val lines = current?.lines ?: return@combine head
        val filtered = lines.filter { it.matches(q) }
        head.copy(
            isLoading = false,
            // Linie 1 der KVB ist nicht Linie 1 einer anderen Region
            linesWithAlerts = if (inVrs) withAlerts else emptySet(),
            groups = lines.grouped(filtered),
            allGroups = lines.grouped(lines),
            visibleOnMap = s.mapLines ?: defaultMapLines(lines),
            preciseShapes = s.preciseShapes,
        )
    }

    val state: StateFlow<LinesUiState> = combine(base, shapeProgress) { s, progress -> s.copy(shapeProgress = progress) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LinesUiState())

    private fun List<TransitLine>.grouped(subset: List<TransitLine>) = MODE_ORDER.mapNotNull { mode ->
        subset.filter { it.line.mode == mode }.takeIf { it.isNotEmpty() }?.let { LineGroup(mode, it) }
    }

    init {
        viewModelScope.launch {
            settings.settings.map { it.region }.distinctUntilChanged().flatMapLatest { id ->
                flow {
                    val region = runCatching { repository.regions() }.getOrDefault(emptyList()).firstOrNull { it.id == id }
                    emit(LoadedRegion(id, region, lines = null))
                    emitAll(repository.currentLines.catch { emit(emptyList()) }.map { LoadedRegion(id, region, it) })
                }
            }.collect { loaded.value = it }
        }
        // „Genaue Verläufe“: solange die Karte offen ist, fehlende oder alte Verläufe der eingeblendeten Linien holen
        viewModelScope.launch {
            combine(choice, settings.settings, loaded) { c, s, data ->
                Triple(c.view == LinesView.MAP && s.preciseShapes, s.mapLines, data?.takeIf { it.id == s.region }?.lines)
            }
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
                .flatMap { a -> a.lines.map { it.key } }
                .toSet()
        }
    }

    fun onQueryChange(text: String) {
        query.value = text
    }

    fun setView(selected: LinesView) {
        choice.value = ViewChoice(selected)
    }

    /** Meldungen der KVB zeigen, egal welche Region gewählt ist (z. B. für den Hinweis auf dem Startscreen). */
    fun showKvbAlerts() {
        choice.value = ViewChoice(LinesView.ALERTS, kvbAlerts = true)
    }

    // --- Karte ---

    /** Eine Linie auf der Karte ein- oder ausblenden. */
    fun toggleLine(id: String) = updateVisible { if (id in it) it - id else it + id }

    /** Schnelleinstellung: alle Linien eines Verkehrsmittels einblenden bzw. (wenn schon alle da sind) ausblenden. */
    fun toggleMode(mode: TransportMode) = updateVisible { visible ->
        val ids = linesOf(mode)
        if (visible.containsAll(ids)) visible - ids else visible + ids
    }

    fun showAllLines() = updateVisible { loaded.value?.lines.orEmpty().map { it.id }.toSet() }

    fun hideAllLines() = updateVisible { emptySet() }

    private fun linesOf(mode: TransportMode) = loaded.value?.lines.orEmpty().filter { it.line.mode == mode }.map { it.id }.toSet()

    private fun updateVisible(change: (Set<String>) -> Set<String>) = viewModelScope.launch {
        val lines = loaded.value?.lines ?: return@launch
        val current = settings.settings.first().mapLines ?: defaultMapLines(lines)
        settings.setMapLines(change(current))
    }

    /** „Genaue Verläufe“ für die gewählte Region ein- oder ausschalten. */
    fun setPreciseShapes(enabled: Boolean) = viewModelScope.launch {
        settings.setPreciseShapes(settings.settings.first().region, enabled)
    }

    internal companion object {
        val MODE_ORDER = listOf(
            TransportMode.SUBWAY,
            TransportMode.LIGHT_RAIL,
            TransportMode.TRAM,
            TransportMode.SUBURBAN,
            TransportMode.REGIONAL,
            TransportMode.BUS,
        )

        /** Ohne eigene Auswahl: alle U-, Stadt- und Straßenbahnen; gibt es keine, die S-Bahnen, sonst die Regionalzüge. */
        fun defaultMapLines(lines: List<TransitLine>): Set<String> {
            val candidates = listOf<(TransportMode) -> Boolean>(
                { it.isUrbanRail },
                { it == TransportMode.SUBURBAN },
                { it == TransportMode.REGIONAL },
            )
            return candidates.firstNotNullOfOrNull { matches -> lines.filter { matches(it.line.mode) }.ifEmpty { null } }
                .orEmpty().map { it.id }.toSet()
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
