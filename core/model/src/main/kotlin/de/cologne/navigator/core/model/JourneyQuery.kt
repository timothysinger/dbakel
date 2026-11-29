package de.cologne.navigator.core.model

import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable

/** Optionen einer Verbindungssuche, die sich auch speichern lassen. */
@Serializable
data class JourneyOptions(
    val modes: Set<TransportMode> = DEFAULT_MODES,
    /** Längster Fußweg zur ersten bzw. von der letzten Haltestelle, `null` = Standard von Transitous. */
    val maxWalkMinutes: Int? = null,
    val wheelchairAccessible: Boolean = false,
) {
    companion object {
        /** Ohne Fernverkehr: gilt mit Deutschlandticket bzw. VRS-Tickets nicht. */
        val DEFAULT_MODES = setOf(TransportMode.TRAM, TransportMode.BUS, TransportMode.SUBURBAN, TransportMode.REGIONAL)

        /** Verkehrsmittel, die in den Optionen wählbar sind. */
        val SELECTABLE_MODES = DEFAULT_MODES + TransportMode.LONG_DISTANCE
    }
}

@Serializable
data class JourneyQuery(
    val from: Place,
    val to: Place,
    /** Abfahrts- bzw. Ankunftszeit; `null` = jetzt. */
    val time: Instant? = null,
    val arriveBy: Boolean = false,
    val options: JourneyOptions = JourneyOptions(),
)
