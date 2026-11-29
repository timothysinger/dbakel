package de.cologne.navigator.core.network

import de.cologne.navigator.core.model.Departure
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.TransportMode
import de.cologne.navigator.core.network.dto.MatchDto
import de.cologne.navigator.core.network.dto.StopTimeDto
import kotlinx.datetime.Instant

internal fun transportMode(mode: String): TransportMode = when (mode) {
    "TRAM", "SUBWAY", "CABLE_CAR", "FUNICULAR" -> TransportMode.TRAM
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
    modes = modes.map(::transportMode).toSet(),
)

internal fun StopTimeDto.toDepartureOrNull(): Departure? {
    val scheduled = place.scheduledDeparture?.let(Instant::parse) ?: return null
    val estimated = place.departure?.let(Instant::parse) ?: scheduled
    return Departure(
        tripId = tripId,
        line = Line(
            name = displayName ?: routeShortName ?: "?",
            mode = transportMode(mode),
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
