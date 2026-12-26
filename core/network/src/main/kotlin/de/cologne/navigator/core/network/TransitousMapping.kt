package de.cologne.navigator.core.network

import de.cologne.navigator.core.model.Departure
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.TransportMode
import de.cologne.navigator.core.model.isStadtbahnArea
import de.cologne.navigator.core.model.urbanRailMode
import de.cologne.navigator.core.network.dto.MatchDto
import de.cologne.navigator.core.network.dto.StopTimeDto
import kotlinx.datetime.Instant

/** Verkehrsmittel einer Linie; [location] ist ein Halt, an dem sie fährt (siehe [urbanRailMode]). */
internal fun transportMode(mode: String, name: String, location: GeoPoint?): TransportMode = when (mode) {
    "TRAM", "SUBWAY" -> urbanRailMode(name, location)
    else -> roughMode(mode)
}

/** Verkehrsmittel ohne Blick auf die Linie; „TRAM“ und „SUBWAY“ sind so nur grob richtig. */
private fun roughMode(mode: String): TransportMode = when (mode) {
    "SUBWAY" -> TransportMode.SUBWAY
    "TRAM", "CABLE_CAR", "FUNICULAR" -> TransportMode.TRAM
    "BUS", "COACH" -> TransportMode.BUS
    "SUBURBAN" -> TransportMode.SUBURBAN
    "REGIONAL_RAIL", "REGIONAL_FAST_RAIL", "RAIL" -> TransportMode.REGIONAL
    "HIGHSPEED_RAIL", "LONG_DISTANCE", "NIGHT_RAIL" -> TransportMode.LONG_DISTANCE
    "WALK" -> TransportMode.WALK
    else -> TransportMode.OTHER
}

/** Wandelt eine Hex-Farbe wie `e1081c` in ARGB um. */
internal fun parseColor(hex: String?): Long? {
    val clean = hex?.removePrefix("#")?.takeIf { it.length == 6 } ?: return null
    return clean.toLongOrNull(16)?.let { 0xFF000000 or it }
}

internal fun MatchDto.toStop() = Stop(
    id = id,
    name = name,
    lat = lat,
    lon = lon,
    // Welche Linien hier halten, ist nicht bekannt: Außer in Stadtbahnnetzen zählt die Art aus den Daten
    modes = modes.map(::roughMode)
        .map { if (it.isUrbanRail && isStadtbahnArea(GeoPoint(lat, lon))) TransportMode.LIGHT_RAIL else it }
        .toSet(),
)

internal fun StopTimeDto.toDepartureOrNull(): Departure? {
    val scheduled = place.scheduledDeparture?.let(Instant::parse) ?: return null
    val estimated = place.departure?.let(Instant::parse) ?: scheduled
    val name = displayName ?: routeShortName ?: "?"
    return Departure(
        tripId = tripId,
        line = Line(
            name = name,
            mode = transportMode(mode, name, place.location),
            color = parseColor(routeColor),
            textColor = parseColor(routeTextColor),
        ),
        headsign = headsign,
        scheduledTime = scheduled,
        estimatedTime = estimated,
        isRealtime = realTime,
        isCancelled = cancelled || tripCancelled || place.cancelled,
        track = place.track ?: place.scheduledTrack,
    )
}
