package de.cologne.navigator.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class PolylineTest {
    @Test
    fun `Google-Beispiel mit Genauigkeit 5`() {
        // Beispiel aus der Google-Dokumentation
        val points = decodePolyline("_p~iF~ps|U_ulLnnqC_mqNvxq`@", precision = 5)
        assertEquals(3, points.size)
        assertEquals(38.5, points[0].lat, 1e-6)
        assertEquals(-120.2, points[0].lon, 1e-6)
        assertEquals(40.7, points[1].lat, 1e-6)
        assertEquals(-126.453, points[2].lon, 1e-6)
    }

    @Test
    fun `Transitous-Geometrie mit Genauigkeit 6 liegt in Koeln`() {
        // Linie 18 Neumarkt -> Dom/Hbf (aus einer echten Antwort)
        val points = decodePolyline("{jyc`Bg|cgLID_^~OsAb@eAXeARwARkBLiCFwAFqA@kCKcBSmAWsAo@iAu@kDmDaC}C}BmDeF}IoEgHsEaGoCcDeB}AaCqBgG}CsCeAgCq@mCi@yBWwFm@yLoAeO}AiDo@wGqAeMsD{GuBsFaBcHoBsE_A}Ck@eBWmDAcBCaABeGd@a\\zBiMr@qG^yHJqBEsA?iBGmAEkBM{AQ_E{@mBe@gBy@qBgA{B}A{BwBwB{CkAmBcBoDsB{E_AyC_AqDa@aC_@yCk@}ESoDc@yI]}IYyIc@sKWsEY_Ee@wFm@yFyAiReAuL}@kL_A_L{@iMm@wIuAeY[qEm@gL[mHa@cNUwJg@gQ_@oLsA{c@yAij@q@gW")
        // Geometrie beginnt am Steig, wenige Meter neben der Haltestellenkoordinate
        assertEquals(50.93497, points.first().lat, 1e-4)
        assertEquals(6.949313, points.first().lon, 1e-4)
        assertEquals(97, points.size)
        // endet am Dom/Hbf
        assertEquals(50.94181, points.last().lat, 1e-3)
        assertEquals(6.957605, points.last().lon, 1e-3)
        points.forEach { assert(it.lat in 50.8..51.1 && it.lon in 6.8..7.2) { "außerhalb Kölns: $it" } }
    }
}
