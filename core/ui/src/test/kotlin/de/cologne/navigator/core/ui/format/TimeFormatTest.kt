package de.cologne.navigator.core.ui.format

import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class TimeFormatTest {
    private val now = Instant.parse("2026-11-28T20:30:00Z") // 21:30 in Köln

    @Test
    fun `Uhrzeit in Koelner Zeit, Sommer und Winter`() {
        assertEquals("21:30", now.toClock())
        assertEquals("08:15", Instant.parse("2026-07-01T06:15:00Z").toClock())
    }

    @Test
    fun `relative Abfahrt`() {
        assertEquals("jetzt", relativeDeparture(now - 30.seconds, now))
        assertEquals("jetzt", relativeDeparture(now + 20.seconds, now))
        assertEquals("in 4 min", relativeDeparture(now + 4.minutes, now))
        assertEquals("in 59 min", relativeDeparture(now + 59.minutes, now))
        assertEquals("22:30", relativeDeparture(now + 60.minutes, now))
    }

    @Test
    fun `Verspaetung`() {
        assertNull(delayLabel(null))
        assertNull(delayLabel(0))
        assertEquals("+14", delayLabel(14))
        assertEquals("-1", delayLabel(-1))
    }

    @Test
    fun `Entfernung`() {
        assertEquals("120 m", formatDistance(118.0))
        assertEquals("1,4 km", formatDistance(1420.0))
    }
}

class DurationAndDayFormatTest {
    private val now = Instant.parse("2026-11-28T20:30:00Z") // Samstag, 21:30 in Köln

    @Test
    fun `Dauer`() {
        assertEquals("12 min", formatDuration(12.minutes))
        assertEquals("1 h 05 min", formatDuration(65.minutes))
        assertEquals("0 min", formatDuration(30.seconds))
    }

    @Test
    fun `Tag und Uhrzeit`() {
        assertEquals("Heute 22:00", formatDayAndTime(Instant.parse("2026-11-28T21:00:00Z"), now))
        // 23:30 UTC ist schon Sonntag in Köln
        assertEquals("Morgen 00:30", formatDayAndTime(Instant.parse("2026-11-28T23:30:00Z"), now))
        assertEquals("Mo 30.11. 08:00", formatDayAndTime(Instant.parse("2026-11-30T07:00:00Z"), now))
    }
}
