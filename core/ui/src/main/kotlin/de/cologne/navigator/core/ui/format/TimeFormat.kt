package de.cologne.navigator.core.ui.format

import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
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

/** Dauer kurz, z. B. „12 min“ oder „1 h 05 min“. */
fun formatDuration(duration: kotlin.time.Duration): String {
    val totalMinutes = duration.inWholeMinutes.coerceAtLeast(0)
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return if (h == 0L) "$m min" else "$h h %02d min".format(m)
}

private val WEEKDAYS = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

/** Tag und Uhrzeit relativ zu heute: „Heute 08:00“, „Morgen 08:00“, sonst „Mo 30.11. 08:00“. */
fun formatDayAndTime(time: Instant, now: Instant, zone: TimeZone = CologneTimeZone): String {
    val date = time.toLocalDateTime(zone).date
    val today = now.toLocalDateTime(zone).date
    val day = when (date) {
        today -> "Heute"
        today.plus(1, kotlinx.datetime.DateTimeUnit.DAY) -> "Morgen"
        else -> "${WEEKDAYS[date.dayOfWeek.ordinal]} %02d.%02d.".format(date.dayOfMonth, date.monthNumber)
    }
    return "$day ${time.toClock(zone)}"
}
