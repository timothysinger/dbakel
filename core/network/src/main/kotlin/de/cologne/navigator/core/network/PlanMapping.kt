package de.cologne.navigator.core.network

import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Journey
import de.cologne.navigator.core.model.JourneyOptions
import de.cologne.navigator.core.model.JourneyPage
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.model.LegStop
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.TransportMode
import de.cologne.navigator.core.model.decodePolyline
import de.cologne.navigator.core.network.dto.ItineraryDto
import de.cologne.navigator.core.network.dto.LegDto
import de.cologne.navigator.core.network.dto.LegPlaceDto
import de.cologne.navigator.core.network.dto.MatchDto
import de.cologne.navigator.core.network.dto.PlanResponseDto
import kotlinx.datetime.Instant

internal fun MatchDto.toPlace(): Place? {
    val kind = when (type) {
        "STOP" -> Place.Kind.STOP
        "ADDRESS" -> Place.Kind.ADDRESS
        "PLACE" -> Place.Kind.POI
        else -> return null
    }
    return Place(
        name = listOfNotNull(name, houseNumber).joinToString(" "),
        lat = lat,
        lon = lon,
        stopId = if (kind == Place.Kind.STOP) id else null,
        kind = kind,
        area = areaLabel(),
    )
}

/** Feinster Bereich plus Ort, z. B. „Neustadt/Süd, Köln“. */
internal fun MatchDto.areaLabel(): String? {
    val deepest = areas.maxByOrNull { it.adminLevel }?.name
    val town = areas.firstOrNull { it.default }?.name
    return listOfNotNull(deepest, town?.takeIf { it != deepest }).joinToString(", ").ifEmpty { null }
}

internal fun PlanResponseDto.toJourneyPage(): JourneyPage {
    // „direct“ enthält reine Fußwege; sinnvoll, wenn Start und Ziel nah beieinander liegen
    val all = (direct + itineraries).mapNotNull { it.toJourneyOrNull() }
    return JourneyPage(
        journeys = all.sortedBy { it.departure },
        earlierCursor = previousPageCursor,
        laterCursor = nextPageCursor,
    )
}

internal fun ItineraryDto.toJourneyOrNull(): Journey? {
    val mapped = legs.map { it.toLeg() }
    if (mapped.isEmpty()) return null
    return Journey(id = id ?: "$startTime-$endTime-${legs.joinToString("-") { it.tripId ?: it.mode }}", legs = mapped)
}

private fun String.instant() = Instant.parse(this)

internal fun LegDto.toLeg(): Leg {
    val start = startTime.instant()
    val end = endTime.instant()
    val geometry = legGeometry?.let { decodePolyline(it.points, it.precision) }.orEmpty()
    return if (mode == "WALK" || mode == "BIKE" || mode == "CAR") {
        Leg.Walk(
            from = from.toLegStop(departure = true),
            to = to.toLegStop(departure = false),
            start = start,
            end = end,
            geometry = geometry,
            distanceMeters = distance,
        )
    } else {
        val name = displayName ?: routeShortName ?: "?"
        Leg.Transit(
            from = from.toLegStop(departure = true),
            to = to.toLegStop(departure = false),
            start = start,
            end = end,
            geometry = geometry,
            scheduledStart = scheduledStartTime?.instant() ?: start,
            scheduledEnd = scheduledEndTime?.instant() ?: end,
            line = Line(
                name = name,
                mode = transportMode(mode, name, GeoPoint(from.lat, from.lon)),
                color = parseColor(routeColor),
                textColor = parseColor(routeTextColor),
            ),
            headsign = headsign.orEmpty(),
            tripId = tripId.orEmpty(),
            intermediateStops = intermediateStops.map { it.toLegStop(departure = true) },
            isRealtime = realTime,
            isCancelled = cancelled,
        )
    }
}

private fun LegPlaceDto.toLegStop(departure: Boolean) = LegStop(
    name = name,
    stopId = stopId,
    lat = lat,
    lon = lon,
    scheduledTime = (if (departure) scheduledDeparture ?: scheduledArrival else scheduledArrival ?: scheduledDeparture)?.instant(),
    time = (if (departure) this.departure ?: arrival else arrival ?: this.departure)?.instant(),
    track = track ?: scheduledTrack,
    isCancelled = cancelled,
)

/** Transitous-Werte für `transitModes`; U-, Stadt- und Straßenbahn immer zusammen (siehe [JourneyOptions.modes]). */
internal fun TransportMode.apiModes(): List<String> = when (this) {
    TransportMode.TRAM, TransportMode.SUBWAY, TransportMode.LIGHT_RAIL -> listOf("TRAM", "SUBWAY")
    TransportMode.BUS -> listOf("BUS", "COACH")
    TransportMode.SUBURBAN -> listOf("SUBURBAN")
    TransportMode.REGIONAL -> listOf("REGIONAL_RAIL", "REGIONAL_FAST_RAIL", "RAIL")
    TransportMode.LONG_DISTANCE -> listOf("HIGHSPEED_RAIL", "LONG_DISTANCE", "NIGHT_RAIL")
    TransportMode.WALK, TransportMode.OTHER -> emptyList()
}
