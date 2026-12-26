package de.cologne.navigator.core.ui.component

import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.TransportMode
import org.junit.Assert.assertEquals
import org.junit.Test

class LineBadgeTest {
    @Test
    fun `S-Bahn ohne doppeltes S, U-Bahn ohne doppeltes U, sonst unveraendert`() {
        assertEquals("12", Line("S12", TransportMode.SUBURBAN).displayNumber)
        assertEquals("6", Line("S6", TransportMode.SUBURBAN).displayNumber)
        assertEquals("S6X", Line("S6X", TransportMode.SUBURBAN).displayNumber)
        assertEquals("18", Line("18", TransportMode.TRAM).displayNumber)
        assertEquals("18", Line("18", TransportMode.LIGHT_RAIL).displayNumber)
        assertEquals("2", Line("U2", TransportMode.SUBWAY).displayNumber)
        assertEquals("SB25", Line("SB25", TransportMode.BUS).displayNumber)
        assertEquals("RE8", Line("RE8", TransportMode.REGIONAL).displayNumber)
    }
}
