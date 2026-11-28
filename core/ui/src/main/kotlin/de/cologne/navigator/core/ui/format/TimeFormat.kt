package de.cologne.navigator.core.ui.format

import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt

val CologneTimeZone = TimeZone.of("Europe/Berlin")

/** Uhrzeit in Kölner Zeit, z. B. „21:39“. */
fun Instant.toClock(zone: TimeZone = CologneTimeZone): String {
    val t = toLocalDateTime(zone)
    return "%02d:%02d".format(t.hour, t.minute)
}

/**
 * Abfahrtszeit relativ zu [now]: „jetzt“, „in 4 min“ bis unter 60 Minuten, danach die Uhrzeit.
 * Bereits abgefahrene Fahrten der letzten Minute zählen als „jetzt“.
 */
fun relativeDeparture(time: Instant, now: Instant, zone: TimeZone = CologneTimeZone): String {
    val minutes = ((time - now).inWholeSeconds / 60.0).roundToInt()
    return when {
        minutes <= 0 -> "jetzt"
        minutes < 60 -> "in $minutes min"
        else -> time.toClock(zone)
    }
}

/** Verspätung als „+3“, „-1“ oder `null` bei pünktlich bzw. ohne Echtzeit. */
fun delayLabel(delayMinutes: Int?): String? = when {
    delayMinutes == null || delayMinutes == 0 -> null
    delayMinutes > 0 -> "+$delayMinutes"
    else -> "$delayMinutes"
}

/** Entfernung kurz, z. B. „120 m“ oder „1,4 km“. */
fun formatDistance(meters: Double): String = when {
    meters < 1000 -> "${(meters / 10).roundToInt() * 10} m"
    else -> "%.1f km".format(java.util.Locale.GERMANY, meters / 1000)
}
