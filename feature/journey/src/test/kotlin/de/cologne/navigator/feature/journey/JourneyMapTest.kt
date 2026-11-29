package de.cologne.navigator.feature.journey

import de.cologne.navigator.core.model.Journey
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.model.LegStop
import de.cologne.navigator.feature.journey.detail.mapMarkers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyMapTest {
    @Test
    fun `alle Halte auf der Karte, Zwischenhalte dezent, ohne Start- und Zielmarkierung`() {
        val base = journey("a", 0).legs.single() as Leg.Transit
        val stop = { n: String -> LegStop(n, null, 50.9, 6.9, base.start, base.start, null) }
        val leg = base.copy(from = stop("Neumarkt"), to = stop("Ehrenfeld"), intermediateStops = listOf(stop("Rudolfplatz"), stop("Friesenplatz")))
        val markers = Journey("j", listOf(leg)).mapMarkers()

        val subtle = markers.filter { it.subtle }.map { it.name }
        assertEquals(listOf("Rudolfplatz", "Friesenplatz"), subtle)
        assertEquals(listOf("Neumarkt", "Ehrenfeld"), markers.filter { !it.subtle }.map { it.name })
        assertTrue("keine eigene Start-/Zielmarkierung", markers.none { it.emphasized })
        assertTrue(markers.all { it.name != null })
    }
}
