package de.cologne.navigator.core.network

import de.cologne.navigator.core.model.TransportMode
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransitousApiTest {

    private val requests = mutableListOf<HttpRequestData>()

    private fun api(resource: String) = TransitousApi(
        createTransitousClient(
            MockEngine { request ->
                requests += request
                respondResource(resource)
            },
        ),
    )

    private fun MockRequestHandleScope.respondResource(name: String): HttpResponseData = respond(
        content = javaClass.classLoader!!.getResource(name)!!.readText(),
        headers = headersOf(HttpHeaders.ContentType, "application/json"),
    )

    @Test
    fun `Abfahrten werden gemappt und nach Prognose sortiert`() = runTest {
        val departures = api("stoptimes_neumarkt.json").departures("de-DELFI_de:05315:11111:1:11")

        val url = requests.single().url
        assertEquals("/api/v5/stoptimes", url.encodedPath)
        assertEquals("de-DELFI_de:05315:11111:1:11", url.parameters["stopId"])

        assertTrue(departures.isNotEmpty())
        assertEquals(departures.sortedBy { it.estimatedTime }, departures)

        val tram = departures.first { it.line.mode == TransportMode.TRAM && it.isRealtime }
        assertTrue("KVB-Linien haben eine Farbe", tram.line.color != null)
        assertTrue("Stadtbahn hat ein Gleis", tram.track != null)

        val delayed = departures.first { it.line.name == "1" && (it.delayMinutes ?: 0) > 0 }
        assertEquals("Köln Weiden West", delayed.headsign)
        assertEquals(14, delayed.delayMinutes)
    }

    @Test
    fun `Suche liefert nur Haltestellen, ohne Doppelte, DELFI bevorzugt`() = runTest {
        val stops = api("geocode_ehrenfeld.json").searchStops("Ehrenfeld")

        val params = requests.single().url.parameters
        assertEquals("Ehrenfeld", params["text"])
        assertEquals("STOP", params["type"])

        assertEquals(listOf("Köln Ehrenfeld Bf Ehrenfeld", "Köln Ehrenfeld Piusstr."), stops.map { it.name })
        val bf = stops.first()
        assertEquals("de-DELFI_de:05315:14201", bf.id)
        assertEquals(setOf(TransportMode.REGIONAL, TransportMode.SUBURBAN, TransportMode.BUS), bf.modes)
        assertFalse(stops.any { it.id.startsWith("addr") })
    }

    @Test
    fun `Farben werden als ARGB gelesen`() {
        assertEquals(0xFFE1081CL, parseColor("e1081c"))
        assertEquals(0xFF000000L, parseColor("#000000"))
        assertEquals(null, parseColor(null))
        assertEquals(null, parseColor("zz"))
    }
}
