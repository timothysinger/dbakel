package de.cologne.navigator.core.data.tracking

import de.cologne.navigator.core.data.LineRepository
import de.cologne.navigator.core.data.SettingsRepository
import de.cologne.navigator.core.model.Leg
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Benachrichtigung, die jetzt gezeigt werden soll. */
data class TripNotice(val journeyId: String, val reminder: Reminder)

/** Ergebnis eines Durchlaufs: was jetzt zu zeigen ist und wann der nächste Durchlauf nötig ist (`null` = keiner). */
data class TripRunResult(val notices: List<TripNotice>, val nextRun: Instant?)

/**
 * Herz von „Meine Fahrten“, ohne Android: Wird zu den Zeitpunkten aufgerufen, die es selbst als [TripRunResult.nextRun]
 * nennt (die App stellt dafür einen Wecker). Bei jedem Durchlauf
 * 1. vergangene Fahrten entfernen,
 * 2. laufende und bald beginnende Fahrten mit Live-Daten aktualisieren (höchstens etwa einmal pro Minute),
 * 3. fällige Erinnerungen und neue Warnungen ausgeben,
 * 4. den nächsten Zeitpunkt bestimmen: kurz vor jeder Erinnerung (zum Aktualisieren) und zu ihr selbst,
 *    während einer Fahrt außerdem regelmäßig, damit Warnungen rechtzeitig kommen.
 */
@Singleton
class TripReminderEngine @Inject constructor(
    private val tracked: TrackedJourneyRepository,
    private val lines: LineRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    private val mutex = Mutex()

    suspend fun run(): TripRunResult = mutex.withLock {
        val now = clock.now()
        val lead = settings.settings.first().reminderLeadMinutes
        tracked.removeArrivedBefore(now)

        val notices = mutableListOf<TripNotice>()
        val wakeTimes = mutableListOf<Instant>()
        for (entry in tracked.all()) {
            var current = entry
            val journey0 = entry.journey
            val active = now >= journey0.departure - lead.minutes - REFRESH_AHEAD && now <= journey0.arrival
            val stale = entry.lastRefresh?.let { now - it >= MIN_REFRESH_INTERVAL } ?: true
            if (active && stale && journey0.transitLegs.isNotEmpty()) {
                refreshed(entry, now)?.let { current = it }
            }
            val journey = current.journey

            val reminders = journeyReminders(journey, lead, now) + journeyWarnings(journey, now)
            val notified = current.notified.toMutableSet()
            for (r in reminders) {
                if (r.key in notified) continue
                when {
                    // Ereignis vorbei (z. B. Fahrt erst danach verfolgt): nicht mehr nachholen
                    r.until <= now -> notified += r.key
                    r.at <= now + DUE_TOLERANCE -> {
                        notices += TripNotice(journey.id, r)
                        notified += r.key
                    }
                    // Kurz vorher mit Live-Daten nachsehen, dann zur (ggf. verschobenen) Zeit selbst
                    r.at - now > REFRESH_AHEAD -> wakeTimes += r.at - REFRESH_BEFORE
                    else -> wakeTimes += r.at
                }
            }
            if (now <= journey.arrival && now >= journey.departure - lead.minutes - REFRESH_AHEAD) {
                wakeTimes += now + ACTIVE_INTERVAL
            }
            // Ankunft: danach aufräumen
            wakeTimes += journey.arrival
            current = current.copy(notified = notified)
            if (current != entry) tracked.update(current)
        }
        val next = wakeTimes.minOrNull()?.coerceAtLeast(now + MIN_DELAY)
        TripRunResult(notices, next)
    }

    /** Alle Fahrten der Verbindung neu laden; `null`, wenn keine Live-Daten kamen. */
    private suspend fun refreshed(entry: TrackedJourney, now: Instant): TrackedJourney? = coroutineScope {
        val tripIds = entry.journey.transitLegs.map { it.tripId }.distinct()
        val trips: Map<String, Leg.Transit> = tripIds
            .map { id -> async { runCatching { lines.trip(id) }.getOrNull()?.let { id to it } } }
            .awaitAll()
            .filterNotNull()
            .toMap()
        if (trips.isEmpty()) null else entry.copy(journey = entry.journey.withLiveTrips(trips), lastRefresh = now)
    }

    companion object {
        /** So lange vor einer Erinnerung wird nachgesehen, ob sich ihre Zeit verschoben hat. */
        val REFRESH_BEFORE = 2.minutes
        val REFRESH_AHEAD = 3.minutes
        val MIN_REFRESH_INTERVAL = 50.seconds
        /** Während einer Fahrt so oft nach Warnungen sehen. */
        val ACTIVE_INTERVAL = 5.minutes
        val DUE_TOLERANCE = 20.seconds
        val MIN_DELAY = 15.seconds
    }
}
