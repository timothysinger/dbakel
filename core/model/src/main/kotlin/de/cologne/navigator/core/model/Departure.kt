package de.cologne.navigator.core.model

import kotlinx.datetime.Instant

/** Eine Abfahrt an einer Haltestelle. */
data class Departure(
    val tripId: String,
    val line: Line,
    val headsign: String,
    val scheduledTime: Instant,
    /** Prognose aus Echtzeitdaten; ohne Echtzeit gleich [scheduledTime]. */
    val estimatedTime: Instant,
    val isRealtime: Boolean,
    val isCancelled: Boolean,
    val track: String?,
) {
    /** Verspätung in ganzen Minuten, `null` ohne Echtzeitdaten. */
    val delayMinutes: Int?
        get() = if (isRealtime) ((estimatedTime - scheduledTime).inWholeSeconds / 60).toInt() else null
}
