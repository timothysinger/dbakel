package de.cologne.navigator.feature.journey.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.viewModelScope
import de.cologne.navigator.core.data.JourneyRepository
import de.cologne.navigator.core.data.LineRepository
import de.cologne.navigator.core.data.tracking.TrackedJourneyRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import de.cologne.navigator.core.map.MapMarker
import de.cologne.navigator.core.map.MapSegment
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Journey
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.ui.component.fallbackColor
import de.cologne.navigator.feature.journey.journeyIds
import de.cologne.navigator.feature.journey.journeyIndex
import javax.inject.Inject

internal const val WALK_COLOR = 0xFF757575

@HiltViewModel
class JourneyDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    journeys: JourneyRepository,
    private val tracked: TrackedJourneyRepository,
    private val lines: LineRepository,
) : ViewModel() {
    private val ids = savedStateHandle.journeyIds()
    private val startIndex = savedStateHandle.journeyIndex()

    /** Letzter bekannter Stand je Verbindung: aus der Suche, bei verfolgten Fahrten mit Live-Daten. */
    private val known = ids.mapNotNull { id -> journeys.cached(id)?.let { id to it } }.toMap().toMutableMap()

    private val trackedList: StateFlow<List<Journey>?> =
        tracked.observe().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Die Verbindungen der Ergebnisliste in deren Reihenfolge, zum Durchwischen. Verfolgte Fahrten kommen aus
     * „Meine Fahrten“ (auch nach Neustart der App und mit Live-Daten). Fehlt eine, wird sie ausgelassen;
     * `null`, solange gespeicherte Fahrten noch geladen werden.
     */
    val journeys: StateFlow<List<Journey>?> = trackedList
        .map(::resolve)
        .stateIn(viewModelScope, SharingStarted.Eagerly, resolve(trackedList.value))

    /** IDs der Verbindungen in „Meine Fahrten“. */
    val trackedIds: StateFlow<Set<String>> = trackedList
        .map { list -> list.orEmpty().map { it.id }.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private fun resolve(trackedNow: List<Journey>?): List<Journey>? {
        if (trackedNow == null && known.size < ids.size) return null
        trackedNow?.forEach { if (it.id in ids) known[it.id] = it }
        return ids.mapNotNull { known[it] }
    }

    /** Seite der angetippten Verbindung in [list] (0, wenn sie fehlt). */
    fun initialPage(list: List<Journey>): Int = ids.getOrNull(startIndex)
        ?.let { id -> list.indexOfFirst { it.id == id } }
        ?.takeIf { it >= 0 } ?: 0

    private val remembered = mutableSetOf<String>()

    /**
     * Verbindung wird gezeigt: Verläufe ihrer Linien für die Linienkarte speichern (nur Linien der gewählten Region,
     * deren Verlauf fehlt oder alt ist; das Repository entscheidet, ob dafür Anfragen nötig sind).
     */
    fun onShown(journey: Journey) {
        if (!remembered.add(journey.id)) return
        viewModelScope.launch { runCatching { lines.rememberLegs(journey.legs.filterIsInstance<Leg.Transit>()) } }
    }

    /** Verbindung zu „Meine Fahrten“ hinzufügen bzw. dort entfernen. */
    fun toggleTracked(journey: Journey) = viewModelScope.launch {
        if (journey.id in trackedIds.value) tracked.untrack(journey.id) else tracked.track(journey)
    }
}

internal fun Journey.mapSegments(): List<MapSegment> = legs.map { leg ->
    val points = leg.geometry.ifEmpty { listOf(GeoPoint(leg.from.lat, leg.from.lon), GeoPoint(leg.to.lat, leg.to.lon)) }
    when (leg) {
        is Leg.Walk -> MapSegment(points, WALK_COLOR, dashed = true)
        is Leg.Transit -> MapSegment(
            points,
            leg.line.color ?: (leg.line.mode.fallbackColor().toArgb().toLong() and 0xFFFFFFFFL),
            label = leg.line.name,
            labelTextColor = leg.line.textColor,
        )
    }
}

/**
 * Ein- und Ausstiege als normale Punkte in Linienfarbe mit Namen, Zwischenhalte dezent (erst beim Hineinzoomen).
 * Dazu der Startpunkt (z. B. aktueller Standort) und das Ziel als Pin.
 */
internal fun Journey.mapMarkers(): List<MapMarker> = buildList {
    val start = legs.first().from
    val end = legs.last().to
    add(MapMarker(GeoPoint(start.lat, start.lon), WALK_COLOR, kind = MapMarker.Kind.ORIGIN))
    // Ziel mit Namen (Haltestelle oder Adresse); Platzhalter des Routers für Koordinaten nicht anzeigen
    val destinationName = end.name.takeIf { it.isNotBlank() && it.uppercase() !in ROUTER_PLACEHOLDER_NAMES }
    add(MapMarker(GeoPoint(end.lat, end.lon), WALK_COLOR, name = destinationName, kind = MapMarker.Kind.DESTINATION))
    transitLegs.forEach { leg ->
        val color = leg.line.color ?: (leg.line.mode.fallbackColor().toArgb().toLong() and 0xFFFFFFFFL)
        leg.intermediateStops.forEach { stop ->
            add(MapMarker(GeoPoint(stop.lat, stop.lon), color, subtle = true, name = stop.name))
        }
        add(MapMarker(GeoPoint(leg.from.lat, leg.from.lon), color, name = leg.from.name))
        add(MapMarker(GeoPoint(leg.to.lat, leg.to.lon), color, name = leg.to.name))
    }
}

/** Namen, die Transitous für reine Koordinaten als Start bzw. Ziel einsetzt. */
private val ROUTER_PLACEHOLDER_NAMES = setOf("START", "END", "ZIEL")
