package de.cologne.navigator.core.data

import de.cologne.navigator.core.network.KvbAlertsClient
import de.cologne.navigator.core.network.TransitousApi
import de.cologne.navigator.core.network.createTransitousClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

class AlertRepositoryTest {

    private var now = Instant.parse("2026-11-29T08:00:00Z")
    private val clock = object : Clock { override fun now() = now }
    private var requests = 0

    private val page = """
        <ul><li class="list-group-item linie18 bahn"><h3 class="liniennummer">18</h3><b>Linie 18. Störung.</b>
        <div class="weitereinfos">Ersatzverkehr mit Bussen.</div></li>
        <li class="list-group-item linie136 bus"><h3 class="liniennummer">136</h3><b>Umleitung.</b></li></ul>
    """.trimIndent()

    private val lines = """{"lines":[{"name":"18","mode":"TRAM","color":"#85D1F5","textColor":"#000000","directions":[]}]}"""

    private fun repo(): DefaultAlertRepository {
        val http = createTransitousClient(
            MockEngine {
                requests++
                respond(page.toByteArray(Charsets.ISO_8859_1), headers = headersOf(HttpHeaders.ContentType, "text/html"))
            },
        )
        return DefaultAlertRepository(KvbAlertsClient(http), DefaultLineRepository({ lines }, TransitousApi(http)), clock)
    }

    @Test
    fun `Farben aus der Linienuebersicht und Zwischenspeicher fuer 5 Minuten`() = runTest {
        val repo = repo()
        val first = repo.alerts()
        assertEquals(2, first.alerts.size)
        assertEquals(0xFF85D1F5L, first.alerts[0].lines.single().color)
        assertEquals(1, requests)

        now += 4.minutes
        repo.alerts()
        assertEquals("aus dem Zwischenspeicher", 1, requests)

        now += 2.minutes
        repo.alerts()
        assertEquals(2, requests)

        repo.alerts(forceRefresh = true)
        assertEquals(3, requests)
    }

    @Test
    fun `Meldungen zu einer Linie`() = runTest {
        val repo = repo()
        assertEquals(listOf("Linie 18. Störung"), repo.alertsFor("TRAM:18").map { it.title })
        assertTrue(repo.alertsFor("TRAM:1").isEmpty())
        assertEquals(1, repo.alertsFor("BUS:136").size)
    }
}
