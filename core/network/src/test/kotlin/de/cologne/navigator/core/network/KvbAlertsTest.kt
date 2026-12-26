package de.cologne.navigator.core.network

import de.cologne.navigator.core.model.AlertSource
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.TransportMode
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KvbAlertsTest {

    private val pageBytes = javaClass.classLoader!!.getResource("kvb_betriebslage.html")!!.readBytes()

    @Test
    fun `echte Seite in windows-1252 wird gelesen und zusammengefasst`() = runTest {
        var url = ""
        val client = KvbAlertsClient(
            createTransitousClient(
                MockEngine { request ->
                    url = request.url.toString()
                    respond(pageBytes, headers = headersOf(HttpHeaders.ContentType, "text/html; charset=windows-1252"))
                },
            ),
        )
        val alerts = client.alerts()

        assertEquals(KVB_ALERTS_URL, url)
        assertTrue(alerts.isNotEmpty())
        assertTrue(alerts.all { it.source == AlertSource.KVB })

        val first = alerts.first { it.lines.contains(Line("126", TransportMode.BUS)) }
        assertEquals("Linie 126. Baumaßnahme im Bereich der (H) Grevenbroicher Straße", first.title)
        assertTrue(first.description.startsWith("Die (H) Grevenbroicher Straße wird in beiden Richtungen nicht angefahren"))

        // „Linie 131 und 134“ steht zweimal auf der Seite und wird eine Meldung mit zwei Linien
        val ritter = alerts.single { "Ritterstr" in it.title }
        assertEquals(listOf("131", "134"), ritter.lines.map { it.name })
        assertTrue("25 Einträge auf der Seite, zusammengefasst weniger", alerts.size < 25)
    }

    @Test
    fun `Bahn-Eintraege und kaputte Eintraege`() {
        val html = """
            <ul class="list-group">
              <li class="list-group-item linie18 bahn">
                <h3 class="liniennummer">18</h3><b>Linie 18. Störung im Bereich Neumarkt.</b>
                <div class="weitereinfos"><div>Zwischen Neumarkt und Appellhofplatz fahren Busse.</div></div>
              </li>
              <li class="list-group-item linie5"><h3 class="liniennummer">5</h3><b>Ohne Kennzeichnung</b></li>
              <li class="list-group-item"><b>Kein Linienfeld</b></li>
            </ul>
        """.trimIndent()
        val alerts = parseKvbAlerts(html)
        assertEquals(2, alerts.size)
        assertEquals(Line("18", TransportMode.LIGHT_RAIL), alerts[0].lines.single())
        assertEquals("Zwischen Neumarkt und Appellhofplatz fahren Busse.", alerts[0].description)
        assertEquals(TransportMode.LIGHT_RAIL, alerts[1].lines.single().mode)
        assertEquals("", alerts[1].description)
    }

    @Test
    fun `unbekannte Seite ergibt keine Meldungen statt eines Absturzes`() {
        assertTrue(parseKvbAlerts("<html><body><p>Wartungsarbeiten</p></body></html>").isEmpty())
    }
}
