package de.cologne.navigator.core.map

import de.cologne.navigator.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Test

class MapLabelsTest {
    @Test
    fun `gleicher Name am Umstieg wird nur einmal beschriftet, der normale Halt gewinnt`() {
        val markers = listOf(
            MapMarker(GeoPoint(50.9400, 6.9500), 0, subtle = true, name = "Neumarkt"),
            MapMarker(GeoPoint(50.9401, 6.9501), 0, name = "Neumarkt"),
            MapMarker(GeoPoint(50.9402, 6.9502), 0, name = "Neumarkt"),
            MapMarker(GeoPoint(50.9800, 6.9500), 0, name = "Neumarkt"), // weit weg: eigener Name
            MapMarker(GeoPoint(50.9500, 6.9500), 0, name = "Rudolfplatz"),
        )
        assertEquals(listOf(null, "Neumarkt", null, "Neumarkt", "Rudolfplatz"), markers.withoutDuplicateNames().map { it.name })
    }

    @Test
    fun `Ziel behaelt seinen Namen, die gleichnamige Ausstiegshaltestelle nicht`() {
        val markers = listOf(
            MapMarker(GeoPoint(50.9500, 6.9500), 0, name = "Ehrenfeld"),
            MapMarker(GeoPoint(50.9500, 6.9500), 0, name = "Ehrenfeld", kind = MapMarker.Kind.DESTINATION),
        )
        assertEquals(listOf(null, "Ehrenfeld"), markers.withoutDuplicateNames().map { it.name })
    }
}
