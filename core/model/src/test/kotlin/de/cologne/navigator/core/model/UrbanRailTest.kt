package de.cologne.navigator.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class UrbanRailTest {
    private val cologne = GeoPoint(50.9358, 6.9477)
    private val bonn = GeoPoint(50.7320, 7.0971)
    private val hanover = GeoPoint(52.3745, 9.7386)
    private val bielefeld = GeoPoint(52.0237, 8.5341)
    private val duesseldorf = GeoPoint(51.2200, 6.7930)
    private val dresden = GeoPoint(51.0508, 13.7335)

    @Test
    fun `U plus Nummer ist ueberall U-Bahn`() {
        listOf("U1", "U35", "U 2").forEach { name ->
            listOf(cologne, dresden, null).forEach { assertEquals(name, TransportMode.SUBWAY, urbanRailMode(name, it)) }
        }
    }

    @Test
    fun `Stadtbahnnetze ohne U im Namen nach der Lage`() {
        listOf(cologne, bonn, hanover, bielefeld).forEach { assertEquals(TransportMode.LIGHT_RAIL, urbanRailMode("1", it)) }
        listOf("61", "62", "65").forEach { assertEquals(it, TransportMode.TRAM, urbanRailMode(it, bonn)) }
    }

    @Test
    fun `sonst Strassenbahn`() {
        listOf("4", "11", "E", "M10", "RNV 5").forEach { assertEquals(it, TransportMode.TRAM, urbanRailMode(it, dresden)) }
        assertEquals(TransportMode.TRAM, urbanRailMode("701", duesseldorf))
        assertEquals(TransportMode.TRAM, urbanRailMode("1", null))
    }

    @Test
    fun `Schluessel haengt nicht von der Art der Stadtschiene ab`() {
        assertEquals("TRAM:18", Line("18", TransportMode.LIGHT_RAIL).key)
        assertEquals("TRAM:U2", Line("U2", TransportMode.SUBWAY).key)
        assertEquals("BUS:136", Line("136", TransportMode.BUS).key)
        assertEquals("BUS:1@Essen", TransitLine(Line("1", TransportMode.BUS), emptyList(), place = "Essen").id)
    }
}
