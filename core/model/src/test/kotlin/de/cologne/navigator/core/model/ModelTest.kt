package de.cologne.navigator.core.model

import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

class ModelTest {

    private fun departure(delay: Int, realtime: Boolean = true): Departure {
        val planned = Instant.parse("2026-11-28T20:25:00Z")
        return Departure(
            tripId = "t", line = Line("1", TransportMode.TRAM), headsign = "Weiden West",
            scheduledTime = planned, estimatedTime = planned + delay.minutes,
            isRealtime = realtime, isCancelled = false, track = "4",
        )
    }

    @Test
    fun `Verspaetung in Minuten`() {
        assertEquals(14, departure(14).delayMinutes)
        assertEquals(0, departure(0).delayMinutes)
        assertEquals(-1, departure(-1).delayMinutes)
    }

    @Test
    fun `ohne Echtzeit keine Verspaetung`() {
        assertNull(departure(0, realtime = false).delayMinutes)
    }

    @Test
    fun `Entfernung Neumarkt zum Dom ist etwa 1 km`() {
        val neumarkt = GeoPoint(50.93577, 6.947732)
        val d = neumarkt.distanceTo(GeoPoint.COLOGNE_CENTER)
        assert(d in 900.0..1100.0) { "war $d" }
    }

    @Test
    fun `Verbindung beginnt mit dem Fussweg, Verspaetung der ersten Fahrt verschiebt ihn`() {
        val t = Instant.parse("2026-11-29T08:00:00Z")
        fun stop(name: String) = LegStop(name, null, 50.9, 6.9, null, null, null)
        val walk = Leg.Walk(stop("Zuhause"), stop("Neumarkt"), t, t + 6.minutes, emptyList(), 450.0)
        // Bahn planmäßig 08:07, 2 Minuten später; Fußweg danach planmäßig 08:17 bis 08:21, tatsächlich 08:19 bis 08:23
        val tram = Leg.Transit(
            stop("Neumarkt"), stop("Ehrenfeld"), t + 9.minutes, t + 19.minutes, emptyList(), t + 7.minutes, t + 17.minutes,
            Line("3", TransportMode.TRAM), "Bocklemünd", "trip", emptyList(), isRealtime = true, isCancelled = false,
        )
        val walkEnd = Leg.Walk(stop("Ehrenfeld"), stop("Arbeit"), t + 19.minutes, t + 23.minutes, emptyList(), 300.0)
        val journey = Journey("j", listOf(walk, tram, walkEnd))
        assertEquals(t, journey.departure)
        assertEquals(t - 2.minutes, journey.scheduledDeparture)
        assertEquals(t + 23.minutes, journey.arrival)
        assertEquals(t + 21.minutes, journey.scheduledArrival)
    }
}
