package de.cologne.navigator.core.data.tracking

import de.cologne.navigator.core.model.Journey
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.model.TransportMode
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * Benachrichtigung zu einer verfolgten Fahrt.
 *
 * @property key eindeutig je Fahrt, damit jede nur einmal kommt
 * @property at frühester Zeitpunkt zum Anzeigen
 * @property until danach ist sie überholt (das Ereignis ist vorbei) und wird nicht mehr gezeigt
 */
data class Reminder(
    val key: String,
    val at: Instant,
    val until: Instant,
    val title: String,
    val text: String,
    /** Warnung (Umstieg klappt nicht, Ausfall) statt normaler Erinnerung. */
    val warning: Boolean = false,
)

internal const val KEY_START = "start"

/**
 * Erinnerungen zu einer Fahrt:
 * - [leadMinutes] vor dem ersten Schritt (auch einem Fußweg): „In 5 min losgehen“
 * - bei Abfahrt am Halt vor dem Umstieg bzw. Ziel (Live-Zeit): „Nächster Halt: … – umsteigen/aussteigen“
 *
 * Texte mit relativer Zeit werden für den Zeitpunkt [now] formuliert (dann, wenn sie gezeigt werden).
 */
fun journeyReminders(journey: Journey, leadMinutes: Int, now: Instant): List<Reminder> = buildList {
    val legs = journey.legs
    if (legs.isEmpty()) return@buildList
    add(startReminder(journey, leadMinutes, now))
    legs.forEachIndexed { index, leg ->
        if (leg !is Leg.Transit || leg.isCancelled) return@forEachIndexed
        // Abfahrt am vorletzten Halt; ohne Zwischenhalt schon beim Einsteigen
        val at = leg.intermediateStops.lastOrNull()?.time ?: leg.start
        val next = legs.drop(index + 1)
        val nextTransit = next.firstOrNull { it is Leg.Transit } as Leg.Transit?
        if (nextTransit != null) {
            val walk = next.takeWhile { it !is Leg.Transit }.fold(Duration.ZERO) { sum, l -> sum + l.duration }
            add(
                Reminder(
                    key = "alight:$index",
                    at = at,
                    until = leg.end,
                    title = "Nächster Halt: ${leg.to.name} – umsteigen",
                    text = buildString {
                        append("Weiter mit ${nextTransit.label} Richtung ${nextTransit.headsign} um ${nextTransit.start.clock()}")
                        nextTransit.from.track?.let { append(", Gleis $it") }
                        if (nextTransit.from.name != leg.to.name) append(" ab ${nextTransit.from.name}")
                        if (walk >= 1.minutes) append(" (${walk.inWholeMinutes} min Fußweg)")
                    },
                ),
            )
        } else {
            val walk = next.fold(Duration.ZERO) { sum, l -> sum + l.duration }
            add(
                Reminder(
                    key = "alight:$index",
                    at = at,
                    until = leg.end,
                    title = "Nächster Halt: ${leg.to.name} – aussteigen",
                    text = if (walk >= 1.minutes) {
                        "Danach ${walk.inWholeMinutes} min zu Fuß, Ankunft ${journey.arrival.clock()}"
                    } else {
                        "Ankunft ${journey.arrival.clock()}"
                    },
                ),
            )
        }
    }
}

private fun startReminder(journey: Journey, leadMinutes: Int, now: Instant): Reminder {
    val departure = journey.departure
    val minutes = ((departure - now).inWholeSeconds + 30).coerceAtLeast(0) / 60
    val first = journey.legs.first()
    val firstTransit = journey.transitLegs.firstOrNull()
    val title: String
    val text: String
    if (first is Leg.Walk) {
        title = if (minutes <= 0) "Jetzt losgehen" else "In $minutes min losgehen"
        text = if (firstTransit == null) {
            "${first.duration.inWholeMinutes} min zu Fuß bis ${first.to.name}"
        } else {
            "${first.duration.inWholeMinutes.coerceAtLeast(1)} min zu Fuß bis ${firstTransit.from.name}, " +
                "dann ${firstTransit.label} Richtung ${firstTransit.headsign} um ${firstTransit.start.clock()}" +
                (firstTransit.from.track?.let { ", Gleis $it" } ?: "")
        }
    } else {
        val leg = firstTransit ?: return Reminder(KEY_START, departure, departure, "", "")
        title = if (minutes <= 0) "Jetzt: ${leg.label} Richtung ${leg.headsign}" else "In $minutes min: ${leg.label} Richtung ${leg.headsign}"
        text = buildString {
            append("Abfahrt ${leg.start.clock()}")
            leg.departureDelayMinutes?.takeIf { it > 0 }?.let { append(" (+$it)") }
            append(" ab ${leg.from.name}")
            leg.from.track?.let { append(", Gleis $it") }
        }
    }
    return Reminder(KEY_START, at = departure - leadMinutes.minutes, until = departure, title = title, text = text)
}

/**
 * Warnungen nach dem aktuellen Stand der Live-Daten: Umstieg nicht mehr zu schaffen, Fahrt fällt aus.
 * Nur für Teile der Fahrt, die noch bevorstehen.
 */
fun journeyWarnings(journey: Journey, now: Instant): List<Reminder> = buildList {
    val legs = journey.legs
    legs.forEachIndexed { index, leg ->
        if (leg !is Leg.Transit) return@forEachIndexed
        if ((leg.isCancelled || leg.from.isCancelled || leg.to.isCancelled) && leg.end > now) {
            add(
                Reminder(
                    key = "warn:cancel:$index",
                    at = now,
                    until = leg.end,
                    title = "${leg.label} fällt aus",
                    text = "${leg.label} Richtung ${leg.headsign} um ${leg.scheduledStart.clock()} ab ${leg.from.name} fällt aus " +
                        "oder hält nicht überall. Bitte eine neue Verbindung suchen.",
                    warning = true,
                ),
            )
        }
        val rest = legs.drop(index + 1)
        val next = rest.firstOrNull { it is Leg.Transit } as Leg.Transit? ?: return@forEachIndexed
        val walk = rest.takeWhile { it !is Leg.Transit }.fold(Duration.ZERO) { sum, l -> sum + l.duration }
        if (next.start - leg.end < walk && next.start > now) {
            add(
                Reminder(
                    key = "warn:transfer:$index",
                    at = now,
                    until = next.start,
                    title = "Umstieg in ${leg.to.name} klappt nicht",
                    text = "${leg.label} kommt um ${leg.end.clock()} an" +
                        (leg.arrivalDelayMinutes?.takeIf { it > 0 }?.let { " (+$it)" } ?: "") +
                        ", ${next.label} fährt um ${next.start.clock()}" +
                        (if (walk >= 1.minutes) " (${walk.inWholeMinutes} min Fußweg)" else "") + ".",
                    warning = true,
                ),
            )
        }
    }
}

/** Linie, wie sie in Benachrichtigungen steht: „Linie 9“, „Bus 136“, „U2“, „S12“, „RE8“. */
internal val Leg.Transit.label: String
    get() = when (line.mode) {
        TransportMode.TRAM, TransportMode.LIGHT_RAIL -> "Linie ${line.name}"
        TransportMode.BUS -> "Bus ${line.name}"
        else -> line.name
    }

private val Berlin = TimeZone.of("Europe/Berlin")

internal fun Instant.clock(): String {
    val t = toLocalDateTime(Berlin)
    return "%02d:%02d".format(t.hour, t.minute)
}
