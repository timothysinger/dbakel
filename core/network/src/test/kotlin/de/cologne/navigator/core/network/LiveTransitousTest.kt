package de.cologne.navigator.core.network

import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.JourneyOptions
import de.cologne.navigator.core.model.JourneyQuery
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.TransportMode
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/**
 * Prüft das echte Transitous-API mit Kölner Daten. Läuft nur mit gesetzter Umgebungsvariable:
 * `TRANSITOUS_LIVE=1 ./gradlew :core:network:testDebugUnitTest --tests '*LiveTransitousTest*'`
 */
class LiveTransitousTest {

    private val api = TransitousApi(createTransitousClient(OkHttp.create()))

    @Before
    fun onlyWhenEnabled() = assumeTrue("TRANSITOUS_LIVE nicht gesetzt", System.getenv("TRANSITOUS_LIVE") == "1")

    @Test
    fun `Haltestellensuche, Abfahrten und Routing in Koeln`() = runBlocking {
        val neumarkt = api.searchStops("Neumarkt").first()
        println("Haltestelle: ${neumarkt.name} ${neumarkt.id} ${neumarkt.modes}")
        assertTrue(neumarkt.name, neumarkt.name == "Köln Neumarkt")

        val departures = api.departures(neumarkt.id)
        val realtime = departures.count { it.isRealtime }
        println("Abfahrten: ${departures.size}, mit Echtzeit: $realtime")
        departures.take(5).forEach { println("  ${it.line.name} -> ${it.headsign} ${it.estimatedTime} +${it.delayMinutes} Gl. ${it.track}") }
        assertTrue(departures.isNotEmpty())

        val places = api.searchPlaces("Ehrenfeld Bf")
        println("Orte: " + places.take(4).joinToString { "${it.kind}:${it.name} (${it.area})" })
        val ehrenfeld = places.first { it.kind == Place.Kind.STOP }

        val page = api.plan(JourneyQuery(neumarkt.let { Place(it.name, it.lat, it.lon, it.id) }, ehrenfeld))
        println("Verbindungen: ${page.journeys.size}, früher=${page.earlierCursor != null}, später=${page.laterCursor != null}")
        page.journeys.forEach { j -> println("  ${j.departure} -> ${j.arrival} ${j.transitLegs.joinToString(" ") { it.line.name }} Umstiege=${j.transfers}") }
        assertTrue(page.journeys.isNotEmpty())
        assertTrue(page.journeys.all { j -> j.legs.all { it.geometry.size >= 2 } })

        val later = api.plan(JourneyQuery(neumarkt.let { Place(it.name, it.lat, it.lon, it.id) }, ehrenfeld), page.laterCursor)
        println("Später: ${later.journeys.firstOrNull()?.departure}")
        assertTrue(later.journeys.first().departure >= page.journeys.first().departure)

        // Nur Stadtbahn ab einer Koordinate, mit Rollstuhl-Profil
        val tramOnly = api.plan(
            JourneyQuery(
                from = Place.currentLocation(GeoPoint(50.9290, 6.9330)),
                to = ehrenfeld,
                options = JourneyOptions(modes = setOf(TransportMode.TRAM), wheelchairAccessible = true),
            ),
        )
        println("Nur Stadtbahn, barrierefrei: " + tramOnly.journeys.joinToString { j -> j.transitLegs.joinToString("+") { "${it.line.name}/${it.line.mode}" } })
        assertTrue(tramOnly.journeys.all { j -> j.transitLegs.all { it.line.mode == TransportMode.TRAM } })
    }
}
