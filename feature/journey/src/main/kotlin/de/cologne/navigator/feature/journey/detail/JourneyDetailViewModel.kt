package de.cologne.navigator.feature.journey.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import androidx.compose.ui.graphics.toArgb
import de.cologne.navigator.core.data.JourneyRepository
import de.cologne.navigator.core.map.MapMarker
import de.cologne.navigator.core.map.MapSegment
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Journey
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.ui.component.fallbackColor
import de.cologne.navigator.feature.journey.journeyId
import javax.inject.Inject

internal const val WALK_COLOR = 0xFF757575

@HiltViewModel
class JourneyDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    journeys: JourneyRepository,
) : ViewModel() {
    /** `null`, wenn die Verbindung nicht mehr im Speicher ist (z. B. nach Neustart der App). */
    val journey: Journey? = journeys.cached(savedStateHandle.journeyId())
}

internal fun Journey.mapSegments(): List<MapSegment> = legs.map { leg ->
    val points = leg.geometry.ifEmpty { listOf(GeoPoint(leg.from.lat, leg.from.lon), GeoPoint(leg.to.lat, leg.to.lon)) }
    when (leg) {
        is Leg.Walk -> MapSegment(points, WALK_COLOR, dashed = true)
        is Leg.Transit -> MapSegment(points, leg.line.color ?: (leg.line.mode.fallbackColor().toArgb().toLong() and 0xFFFFFFFFL))
    }
}

/**
 * Marker in drei Stufen: Start und Ziel groß, Ein- und Ausstiege normal, alle Zwischenhalte dezent.
 * Jeder Marker trägt den Namen der Station (erscheint beim Antippen).
 */
internal fun Journey.mapMarkers(): List<MapMarker> = buildList {
    transitLegs.forEach { leg ->
        val color = leg.line.color ?: (leg.line.mode.fallbackColor().toArgb().toLong() and 0xFFFFFFFFL)
        leg.intermediateStops.forEach { stop ->
            add(MapMarker(GeoPoint(stop.lat, stop.lon), color, subtle = true, name = stop.name))
        }
        add(MapMarker(GeoPoint(leg.from.lat, leg.from.lon), color, name = leg.from.name))
        add(MapMarker(GeoPoint(leg.to.lat, leg.to.lon), color, name = leg.to.name))
    }
    add(MapMarker(GeoPoint(legs.first().from.lat, legs.first().from.lon), 0xFF2E7D32, emphasized = true, name = legs.first().from.name))
    add(MapMarker(GeoPoint(legs.last().to.lat, legs.last().to.lon), 0xFFC62828, emphasized = true, name = legs.last().to.name))
}

