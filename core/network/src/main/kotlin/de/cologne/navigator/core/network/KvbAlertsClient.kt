package de.cologne.navigator.core.network

import de.cologne.navigator.core.model.AlertSource
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.ServiceAlert
import de.cologne.navigator.core.model.TransportMode
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import org.jsoup.Jsoup
import java.nio.charset.Charset
import javax.inject.Inject
import javax.inject.Singleton

/** Seite „Betriebslage“ der KVB mit allen aktuellen Störungen und Baumaßnahmen bei Bus und Bahn. */
const val KVB_ALERTS_URL = "https://www.kvb.koeln/fahrtinfo/betriebslage/"

/**
 * Liest die Störungsmeldungen der KVB von ihrer Webseite. Es gibt kein offizielles API;
 * ändert die KVB ihre Seite, liefert der Parser leere Ergebnisse statt abzustürzen.
 */
@Singleton
class KvbAlertsClient @Inject constructor(private val client: HttpClient) {

    suspend fun alerts(): List<ServiceAlert> {
        val bytes = client.get(KVB_ALERTS_URL).bodyAsBytes()
        // Die KVB liefert windows-1252, nicht UTF-8
        return parseKvbAlerts(String(bytes, Charset.forName("windows-1252")))
    }
}

/**
 * Jeder Eintrag ist ein `<li class="list-group-item linie126 bus">` mit Liniennummer, Titel (`<b>`)
 * und Beschreibung (`div.weitereinfos`). Betrifft eine Meldung mehrere Linien, steht sie je Linie
 * einmal da; diese Einträge werden zu einer Meldung mit mehreren Linien zusammengefasst.
 */
internal fun parseKvbAlerts(html: String): List<ServiceAlert> {
    val doc = Jsoup.parse(html)
    data class Entry(val line: Line, val title: String, val description: String)

    val entries = doc.select("li.list-group-item").mapNotNull { li ->
        val number = li.selectFirst(".liniennummer")?.text()?.trim().orEmpty()
        val title = li.selectFirst("b")?.text()?.trim().orEmpty()
        if (number.isEmpty() || title.isEmpty()) return@mapNotNull null
        val mode = when {
            li.hasClass("bahn") -> TransportMode.LIGHT_RAIL
            li.hasClass("bus") -> TransportMode.BUS
            // ohne Kennzeichnung: einstellige bis zweistellige Nummern sind Bahnen
            number.length <= 2 -> TransportMode.LIGHT_RAIL
            else -> TransportMode.BUS
        }
        val description = li.selectFirst(".weitereinfos")?.text()?.trim().orEmpty()
        Entry(Line(number, mode), title, description)
    }

    return entries
        .groupBy { it.title to it.description }
        .map { (key, group) ->
            val (title, description) = key
            ServiceAlert(
                id = "kvb:" + (title + description).hashCode().toUInt().toString(16),
                source = AlertSource.KVB,
                lines = group.map { it.line }.distinct(),
                title = title.removeSuffix(".").trim(),
                description = description,
            )
        }
}
