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
}
