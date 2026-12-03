package de.cologne.navigator.core.data.tracking

import de.cologne.navigator.core.data.LineRepository
import de.cologne.navigator.core.data.SettingsRepository
import de.cologne.navigator.core.model.AppSettings
import de.cologne.navigator.core.model.Journey
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.model.LegStop
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.LineDirection
import de.cologne.navigator.core.model.LineStop
import de.cologne.navigator.core.model.ThemeMode
import de.cologne.navigator.core.model.TransitLine
import de.cologne.navigator.core.model.TransportMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** 08:00 Berlin (Winterzeit) = 07:00 UTC. */
private val T8 = Instant.parse("2026-12-01T07:00:00Z")
private fun at(minutes: Int) = T8 + minutes.minutes

private fun stop(name: String, minutes: Int, actual: Int = minutes, track: String? = null) =
    LegStop(name, "id-$name", 50.9, 6.9 + name.length / 1000.0, at(minutes), at(actual), track)

private val L9 = Line("9", TransportMode.TRAM)
private val L3 = Line("3", TransportMode.TRAM)

/**
 * 07:56 Fußweg zum Neumarkt, 08:00 Linie 9 (Zwischenhalte 08:03, 08:07) bis Hbf 08:10, 2 min Fußweg,
 * 08:15 Linie 3 (Zwischenhalt 08:20) bis Ehrenfeld 08:25, 5 min Fußweg bis 08:30.
 */
private fun testJourney(): Journey {
    val walk1 = Leg.Walk(stop("Zuhause", -4), stop("Neumarkt", 0), at(-4), at(0), emptyList(), 300.0)
    val t9 = Leg.Transit(
        stop("Neumarkt", 0, track = "2"), stop("Hbf", 10), at(0), at(10), emptyList(), at(0), at(10), L9, "Sülz", "trip9",
        listOf(stop("Rudolfplatz", 3), stop("Dom", 7)), isRealtime = true, isCancelled = false,
    )
    val walk2 = Leg.Walk(stop("Hbf", 10), stop("Hbf Gleis 4", 12), at(10), at(12), emptyList(), 150.0)
    val t3 = Leg.Transit(
        stop("Hbf Gleis 4", 15, track = "4"), stop("Ehrenfeld", 25), at(15), at(25), emptyList(), at(15), at(25), L3, "Bocklemünd", "trip3",
        listOf(stop("Friesenplatz", 20)), isRealtime = true, isCancelled = false,
    )
    val walk3 = Leg.Walk(stop("Ehrenfeld", 25), stop("Ziel", 30), at(25), at(30), emptyList(), 400.0)
    return Journey("j1", listOf(walk1, t9, walk2, t3, walk3))
}

/** Ganzer Verlauf der Linie 9 mit [delay] Minuten Verspätung ab Neumarkt. */
private fun liveTrip9(delay: Int, cancelled: Boolean = false) = Leg.Transit(
    stop("Weiden", -10), stop("Sülz", 20, 20 + delay), at(-10), at(20 + delay), emptyList(), at(-10), at(20), L9, "Sülz", "trip9",
    listOf(stop("Neumarkt", 0, delay), stop("Rudolfplatz", 3, 3 + delay), stop("Dom", 7, 7 + delay), stop("Hbf", 10, 10 + delay)),
    isRealtime = true, isCancelled = cancelled,
)

class TripRemindersTest {

    @Test
    fun `Erinnerung vor dem ersten Schritt, auch wenn das ein Fussweg ist`() {
        val start = journeyReminders(testJourney(), leadMinutes = 5, now = at(-9)).first { it.key == KEY_START }
        assertEquals(at(-9), start.at)
        assertEquals("In 5 min losgehen", start.title)
        assertEquals("4 min zu Fuß bis Neumarkt, dann Linie 9 Richtung Sülz um 08:00, Gleis 2", start.text)
    }

    @Test
    fun `Hinweis bei Abfahrt am Halt vor dem Umstieg und vor dem Ziel`() {
        val reminders = journeyReminders(testJourney(), leadMinutes = 5, now = at(0)).associateBy { it.key }
        val transfer = reminders.getValue("alight:1")
        assertEquals(at(7), transfer.at)
        assertEquals("Nächster Halt: Hbf – umsteigen", transfer.title)
        assertEquals("Weiter mit Linie 3 Richtung Bocklemünd um 08:15, Gleis 4 ab Hbf Gleis 4 (2 min Fußweg)", transfer.text)
        val last = reminders.getValue("alight:3")
        assertEquals(at(20), last.at)
        assertEquals("Nächster Halt: Ehrenfeld – aussteigen", last.title)
        assertEquals("Danach 5 min zu Fuß, Ankunft 08:30", last.text)
    }

    @Test
    fun `Live-Daten verschieben Fahrt und Fusswege`() {
        val live = testJourney().withLiveTrips(mapOf("trip9" to liveTrip9(delay = 2)))
        val t9 = live.legs[1] as Leg.Transit
        assertEquals(at(2), t9.start)
        assertEquals(at(12), t9.end)
        assertEquals(at(0), t9.scheduledStart)
        assertEquals(listOf("Rudolfplatz", "Dom"), t9.intermediateStops.map { it.name })
        // Fußweg am Anfang rückt mit der ersten Fahrt, der zum Umstieg mit ihrer Ankunft
        assertEquals(at(-2), live.departure)
        assertEquals(at(12), live.legs[2].start)
        // Hinweis vor dem Umstieg nach der Live-Zeit am Dom
        assertEquals(at(9), journeyReminders(live, 5, at(0)).first { it.key == "alight:1" }.at)
        assertTrue("2 min Puffer reichen", journeyWarnings(live, at(0)).isEmpty())
    }

    @Test
    fun `Warnung, wenn der Umstieg nicht mehr klappt oder eine Fahrt ausfaellt`() {
        val late = testJourney().withLiveTrips(mapOf("trip9" to liveTrip9(delay = 5)))
        val warning = journeyWarnings(late, at(0)).single()
        assertEquals("warn:transfer:1", warning.key)
        assertEquals("Umstieg in Hbf klappt nicht", warning.title)
        assertEquals("Linie 9 kommt um 08:15 an (+5), Linie 3 fährt um 08:15 (2 min Fußweg).", warning.text)

        val cancelled = testJourney().withLiveTrips(mapOf("trip9" to liveTrip9(delay = 0, cancelled = true)))
        assertEquals(listOf("warn:cancel:1"), journeyWarnings(cancelled, at(0)).map { it.key })
    }

    @Test
    fun `Verbindung laesst sich speichern und wieder lesen`() {
        val json = Json { ignoreUnknownKeys = true }
        val journey = testJourney()
        assertEquals(journey, json.decodeFromString(Journey.serializer(), json.encodeToString(Journey.serializer(), journey)))
    }
}

class TripReminderEngineTest {
    private var now = at(-30)
    private val clock = object : Clock { override fun now() = now }
    private val settingsState = MutableStateFlow(AppSettings(reminderLeadMinutes = 5))
    private val settings = object : SettingsRepository {
        override val settings = settingsState
        override suspend fun setThemeMode(mode: ThemeMode) = Unit
        override suspend fun setMapLines(lineIds: Set<String>) = Unit
        override suspend fun setReminderLeadMinutes(minutes: Int) { settingsState.value = settingsState.value.copy(reminderLeadMinutes = minutes) }
        override suspend fun setHome(point: de.cologne.navigator.core.model.GeoPoint?) { settingsState.value = settingsState.value.copy(home = point) }
    }
    private val tripRequests = mutableListOf<String>()
    private var trip9: Leg.Transit? = liveTrip9(delay = 0)
    private val lines = object : LineRepository {
        override suspend fun lines(): List<TransitLine> = emptyList()
        override suspend fun line(id: String): TransitLine? = null
        override suspend fun linesAt(stopName: String): List<TransitLine> = emptyList()
        override suspend fun liveTrip(line: TransitLine, direction: LineDirection): Leg.Transit? = null
        override suspend fun resolveStop(stop: LineStop) = null
        override suspend fun trip(tripId: String): Leg.Transit? {
            tripRequests += tripId
            return if (tripId == "trip9") trip9 else null
        }
    }
    private val tracked = InMemoryTracked()
    private val engine = TripReminderEngine(tracked, lines, settings, clock)

    private suspend fun runAt(minutes: Duration): TripRunResult {
        now = T8 + minutes
        return engine.run()
    }

    @Test
    fun `Ablauf einer Fahrt mit Live-Daten`() = runTest {
        tracked.track(testJourney())

        // Lange vorher: nichts laden, Wecker 2 min vor der Erinnerung (07:56 - 5 min - 2 min)
        var r = runAt((-30).minutes)
        assertTrue(r.notices.isEmpty())
        assertTrue(tripRequests.isEmpty())
        assertEquals(at(-11), r.nextRun)

        // Kurz vorher: Live-Daten laden; die 9 hat 2 min Verspätung, also auch das Losgehen
        trip9 = liveTrip9(delay = 2)
        r = runAt((-11).minutes)
        assertEquals(listOf("trip9", "trip3"), tripRequests.distinct())
        assertTrue(r.notices.isEmpty())
        // Erinnerung jetzt 07:51 (07:58 - 5 min): noch einmal 2 min vorher nachsehen, dann zur Zeit selbst
        assertEquals(at(-9), r.nextRun)
        assertEquals(at(-7), runAt((-9).minutes).nextRun)

        // Erinnerung zum Losgehen, nur einmal
        r = runAt((-7).minutes)
        assertEquals("In 5 min losgehen", r.notices.single().reminder.title)
        assertTrue(runAt((-6.5).minutes).notices.isEmpty())

        // Hinweis vor dem Umstieg zur Live-Abfahrt am Dom (08:09)
        r = runAt(8.minutes)
        assertTrue(r.notices.isEmpty())
        assertEquals(at(9), r.nextRun)
        r = runAt(9.minutes)
        assertEquals("Nächster Halt: Hbf – umsteigen", r.notices.single().reminder.title)

        // Nach der Ankunft ist die Fahrt aus „Meine Fahrten“ verschwunden
        r = runAt(31.minutes)
        assertTrue(tracked.all().isEmpty())
        assertNull(r.nextRun)
    }

    @Test
    fun `Warnung kommt einmal, sobald die Live-Daten sie zeigen`() = runTest {
        tracked.track(testJourney())
        trip9 = liveTrip9(delay = 6)
        val r = runAt(1.minutes)
        assertEquals(listOf("warn:transfer:1"), r.notices.filter { it.reminder.warning }.map { it.reminder.key })
        assertTrue(runAt(2.minutes).notices.none { it.reminder.warning })
    }

    @Test
    fun `spaet verfolgte Fahrt holt vergangene Hinweise nicht nach`() = runTest {
        tracked.track(testJourney())
        val r = runAt(12.minutes)
        // Losgehen und Umstieg sind vorbei; der Hinweis vor dem Ziel kommt später
        assertTrue(r.notices.isEmpty())
        assertEquals(setOf(KEY_START, "alight:1"), tracked.all().single().notified)
    }
}

private class InMemoryTracked : TrackedJourneyRepository {
    val entries = MutableStateFlow<List<TrackedJourney>>(emptyList())
    override fun observe() = entries.map { list -> list.map { it.journey } }
    override suspend fun all() = entries.value
    override suspend fun track(journey: Journey) { entries.value = entries.value + TrackedJourney(journey) }
    override suspend fun untrack(journeyId: String) { entries.value = entries.value.filterNot { it.journey.id == journeyId } }
    override suspend fun update(tracked: TrackedJourney) {
        entries.value = entries.value.map { if (it.journey.id == tracked.journey.id) tracked else it }
    }
    override suspend fun removeArrivedBefore(time: Instant) { entries.value = entries.value.filterNot { it.journey.arrival < time } }
}
