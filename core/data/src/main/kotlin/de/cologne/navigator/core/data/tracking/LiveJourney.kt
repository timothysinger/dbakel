package de.cologne.navigator.core.data.tracking

import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Journey
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.model.LegStop
import kotlin.time.Duration

/**
 * Übernimmt die Live-Daten der Fahrten ([trips] nach `tripId`, jeweils der ganze Fahrtverlauf) in die Verbindung.
 * Fußwege rücken mit der Fahrt davor (bzw. am Anfang mit der ersten Fahrt) mit.
 */
fun Journey.withLiveTrips(trips: Map<String, Leg.Transit>): Journey {
    if (trips.isEmpty()) return this
    val updated = legs.map { leg -> if (leg is Leg.Transit) trips[leg.tripId]?.let(leg::withLive) ?: leg else leg }
    // Verschiebung jeder Fahrt am Anfang und am Ende
    val startShift = legs.indices.associateWith { i -> updated[i].start - legs[i].start }
    val endShift = legs.indices.associateWith { i -> updated[i].end - legs[i].end }
    val shifted = updated.mapIndexed { i, leg ->
        if (leg !is Leg.Walk) return@mapIndexed leg
        val before = (i - 1 downTo 0).firstOrNull { legs[it] is Leg.Transit }
        val after = (i + 1..legs.lastIndex).firstOrNull { legs[it] is Leg.Transit }
        val shift = when {
            before != null -> endShift.getValue(before)
            after != null -> startShift.getValue(after)
            else -> Duration.ZERO
        }
        if (shift == Duration.ZERO) leg else leg.copy(
            start = leg.start + shift,
            end = leg.end + shift,
            from = leg.from.copy(time = leg.from.time?.plus(shift)),
            to = leg.to.copy(time = leg.to.time?.plus(shift)),
        )
    }
    return copy(legs = shifted)
}

/** Diesen Abschnitt mit den Live-Daten aus dem ganzen Fahrtverlauf [trip]; unverändert, wenn die Halte nicht passen. */
internal fun Leg.Transit.withLive(trip: Leg.Transit): Leg.Transit {
    val all = listOf(trip.from) + trip.intermediateStops + trip.to
    val i = all.indexOfFirst { it.sameStopAs(from) }
    if (i < 0) return this
    val j = (i + 1..all.lastIndex).firstOrNull { all[it].sameStopAs(to) } ?: return this
    val board = all[i]
    val alight = all[j]
    return copy(
        from = from.copy(
            scheduledTime = board.scheduledTime ?: from.scheduledTime,
            time = board.time ?: from.time,
            track = board.track ?: from.track,
            isCancelled = board.isCancelled,
        ),
        to = to.copy(
            scheduledTime = alight.scheduledTime ?: to.scheduledTime,
            time = alight.time ?: to.time,
            track = alight.track ?: to.track,
            isCancelled = alight.isCancelled,
        ),
        start = board.time ?: start,
        end = alight.time ?: end,
        scheduledStart = board.scheduledTime ?: scheduledStart,
        scheduledEnd = alight.scheduledTime ?: scheduledEnd,
        intermediateStops = all.subList(i + 1, j),
        isRealtime = trip.isRealtime,
        isCancelled = trip.isCancelled,
    )
}

/** Gleiche Haltestelle: gleiche ID oder gleicher Name in unmittelbarer Nähe (IDs unterscheiden sich je nach Steig). */
private fun LegStop.sameStopAs(other: LegStop): Boolean =
    (stopId != null && stopId == other.stopId) ||
        (name == other.name && GeoPoint(lat, lon).distanceTo(GeoPoint(other.lat, other.lon)) < 500.0)
