package de.cologne.navigator.feature.journey

import de.cologne.navigator.core.model.Journey
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.model.LegStop
import de.cologne.navigator.core.map.MapMarker
import de.cologne.navigator.feature.journey.detail.mapMarkers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyMapTest {
    @Test
    fun `Halte mit Namen, Zwischenhalte dezent, Startpunkt und Ziel-Pin`() {
        val base = journey("a", 0).legs.single() as Leg.Transit
        val stop = { n: String, lat: Double -> LegStop(n, null, lat, 6.9, base.start, base.start, null) }
        val leg = base.copy(
            from = stop("Neumarkt", 50.90), to = stop("Ehrenfeld", 50.95),
            intermediateStops = listOf(stop("Rudolfplatz", 50.91), stop("Friesenplatz", 50.92)),
        )
        val markers = Journey("j", listOf(leg)).mapMarkers()
        val stops = markers.filter { it.kind == MapMarker.Kind.STOP }

        assertEquals(listOf("Rudolfplatz", "Friesenplatz"), stops.filter { it.subtle }.map { it.name })
        assertEquals(listOf("Neumarkt", "Ehrenfeld"), stops.filter { !it.subtle }.map { it.name })
        assertTrue(stops.all { it.name != null })

        val origin = markers.single { it.kind == MapMarker.Kind.ORIGIN }
        val destination = markers.single { it.kind == MapMarker.Kind.DESTINATION }
        assertEquals(50.90, origin.point.lat, 1e-9)
        assertEquals(50.95, destination.point.lat, 1e-9)
        assertEquals("Ehrenfeld", destination.name)
    }
}
