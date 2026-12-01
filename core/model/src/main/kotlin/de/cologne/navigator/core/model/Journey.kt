package de.cologne.navigator.core.model

import kotlinx.datetime.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Duration

/** Halt am Anfang, Ende oder unterwegs auf einem Abschnitt. */
@Serializable
data class LegStop(
    val name: String,
    val stopId: String?,
    val lat: Double,
    val lon: Double,
    val scheduledTime: Instant?,
    val time: Instant?,
    val track: String?,
    val isCancelled: Boolean = false,
)

/** Abschnitt einer Verbindung; serialisierbar, damit „Meine Fahrten“ Verbindungen speichern kann. */
@Serializable
sealed interface Leg {
    val from: LegStop
    val to: LegStop
    val start: Instant
    val end: Instant
    val geometry: List<GeoPoint>
    val duration: Duration get() = end - start

    @Serializable
    @SerialName("walk")
    data class Walk(
        override val from: LegStop,
        override val to: LegStop,
        override val start: Instant,
        override val end: Instant,
        override val geometry: List<GeoPoint>,
        val distanceMeters: Double?,
    ) : Leg

    @Serializable
    @SerialName("transit")
    data class Transit(
        override val from: LegStop,
        override val to: LegStop,
        override val start: Instant,
        override val end: Instant,
        override val geometry: List<GeoPoint>,
        val scheduledStart: Instant,
        val scheduledEnd: Instant,
        val line: Line,
        val headsign: String,
        val tripId: String,
        val intermediateStops: List<LegStop>,
        val isRealtime: Boolean,
        val isCancelled: Boolean,
    ) : Leg {
        val departureDelayMinutes: Int?
            get() = if (isRealtime) ((start - scheduledStart).inWholeSeconds / 60).toInt() else null
        val arrivalDelayMinutes: Int?
            get() = if (isRealtime) ((end - scheduledEnd).inWholeSeconds / 60).toInt() else null
    }
}

@Serializable
data class Journey(
    val id: String,
    val legs: List<Leg>,
) {
    /** Beginn der Verbindung, mit einem Fußweg zur ersten Haltestelle also der Beginn des Fußwegs. */
    val departure: Instant get() = legs.first().start
    /** Ende der Verbindung, mit einem Fußweg am Schluss also dessen Ende. */
    val arrival: Instant get() = legs.last().end

    /** [departure] laut Fahrplan: um die Verspätung der ersten Fahrt verschoben, Fußwege eingerechnet. */
    val scheduledDeparture: Instant
        get() = departure - (transitLegs.firstOrNull()?.let { it.start - it.scheduledStart } ?: Duration.ZERO)

    /** [arrival] laut Fahrplan: um die Verspätung der letzten Fahrt verschoben, Fußwege eingerechnet. */
    val scheduledArrival: Instant
        get() = arrival - (transitLegs.lastOrNull()?.let { it.end - it.scheduledEnd } ?: Duration.ZERO)
    val duration: Duration get() = arrival - departure
    val transitLegs: List<Leg.Transit> get() = legs.filterIsInstance<Leg.Transit>()
    val transfers: Int get() = (transitLegs.size - 1).coerceAtLeast(0)
    val isCancelled: Boolean get() = transitLegs.any { it.isCancelled }
    val hasRealtime: Boolean get() = transitLegs.any { it.isRealtime }

    /** Verspätung der ersten Fahrt in Minuten (für die Anzeige der Abfahrt). */
    val firstDepartureDelay: Int? get() = transitLegs.firstOrNull()?.departureDelayMinutes
    val lastArrivalDelay: Int? get() = transitLegs.lastOrNull()?.arrivalDelayMinutes

    /**
     * Kürzeste Umstiegszeit zwischen zwei Fahrten (Ankunft bis Abfahrt der nächsten), `null` ohne Umstieg.
     */
    val shortestTransfer: Duration?
        get() = transitLegs.zipWithNext { a, b -> b.start - a.end }.minOrNull()
}

/** Eine Seite Suchergebnisse mit Cursorn zum Blättern. */
data class JourneyPage(
    val journeys: List<Journey>,
    val earlierCursor: String?,
    val laterCursor: String?,
)
