package de.cologne.navigator.core.data.tracking

import de.cologne.navigator.core.database.TrackedJourneyDao
import de.cologne.navigator.core.database.TrackedJourneyEntity
import de.cologne.navigator.core.model.Journey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Instant
import kotlinx.serialization.json.Json
import javax.inject.Inject

/** Verfolgte Verbindung mit dem Stand der Benachrichtigungen. */
data class TrackedJourney(
    val journey: Journey,
    /** Schon gezeigte Benachrichtigungen (Schlüssel aus [Reminder.key]). */
    val notified: Set<String> = emptySet(),
    val lastRefresh: Instant? = null,
)

/** „Meine Fahrten“: Verbindungen, zu denen die App Erinnerungen schickt. */
interface TrackedJourneyRepository {
    /** Alle verfolgten Verbindungen (mit dem letzten Stand der Live-Daten), nach Abfahrt sortiert. */
    fun observe(): Flow<List<Journey>>
    suspend fun all(): List<TrackedJourney>
    suspend fun track(journey: Journey)
    suspend fun untrack(journeyId: String)

    /** Stand speichern; nicht mehr verfolgte Verbindungen bleiben entfernt. */
    suspend fun update(tracked: TrackedJourney)

    /** Vergangene Fahrten entfernen. */
    suspend fun removeArrivedBefore(time: Instant)
}

internal class RoomTrackedJourneyRepository @Inject constructor(
    private val dao: TrackedJourneyDao,
) : TrackedJourneyRepository {

    private val json = Json { ignoreUnknownKeys = true }

    /** Kaputte Einträge (z. B. nach Formatänderung) werden übersprungen statt die App abstürzen zu lassen. */
    private fun TrackedJourneyEntity.decode(): TrackedJourney? = runCatching {
        TrackedJourney(
            journey = json.decodeFromString(Journey.serializer(), journeyJson),
            notified = notifiedKeys.split('\n').filter { it.isNotEmpty() }.toSet(),
            lastRefresh = lastRefreshEpochMillis?.let(Instant::fromEpochMilliseconds),
        )
    }.getOrNull()

    private fun TrackedJourney.encode() = TrackedJourneyEntity(
        id = journey.id,
        journeyJson = json.encodeToString(Journey.serializer(), journey),
        departureEpochMillis = journey.departure.toEpochMilliseconds(),
        arrivalEpochMillis = journey.arrival.toEpochMilliseconds(),
        notifiedKeys = notified.joinToString("\n"),
        lastRefreshEpochMillis = lastRefresh?.toEpochMilliseconds(),
    )

    override fun observe(): Flow<List<Journey>> =
        dao.observeAll().map { list -> list.mapNotNull { it.decode()?.journey } }

    override suspend fun all(): List<TrackedJourney> = dao.getAll().mapNotNull { it.decode() }

    override suspend fun track(journey: Journey) = dao.insert(TrackedJourney(journey).encode())

    override suspend fun untrack(journeyId: String) = dao.delete(journeyId)

    override suspend fun update(tracked: TrackedJourney) = dao.update(tracked.encode())

    override suspend fun removeArrivedBefore(time: Instant) = dao.deleteArrivedBefore(time.toEpochMilliseconds())
}
