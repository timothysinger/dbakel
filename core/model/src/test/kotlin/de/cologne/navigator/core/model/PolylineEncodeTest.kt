package de.cologne.navigator.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class PolylineEncodeTest {
    @Test
    fun `Kodieren und Dekodieren ergibt dieselben Punkte`() {
        val points = listOf(GeoPoint(50.93577, 6.94773), GeoPoint(50.9393, 6.9513), GeoPoint(50.9584, 7.0253), GeoPoint(-1.5, -0.25))
        for (precision in listOf(5, 6)) {
            val back = decodePolyline(encodePolyline(points, precision), precision)
            assertEquals(points.size, back.size)
            points.zip(back).forEach { (a, b) ->
                assertEquals(a.lat, b.lat, 1e-5)
                assertEquals(a.lon, b.lon, 1e-5)
            }
        }
    }

    @Test
    fun `bekanntes Beispiel von Google`() {
        val points = listOf(GeoPoint(38.5, -120.2), GeoPoint(40.7, -120.95), GeoPoint(43.252, -126.453))
        assertEquals("_p~iF~ps|U_ulLnnqC_mqNvxq`@", encodePolyline(points, precision = 5))
    }
}
