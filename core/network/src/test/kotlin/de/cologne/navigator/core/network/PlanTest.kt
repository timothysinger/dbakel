package de.cologne.navigator.core.network

import de.cologne.navigator.core.model.JourneyOptions
import de.cologne.navigator.core.model.JourneyQuery
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.TransportMode
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanTest {

    private val requests = mutableListOf<HttpRequestData>()

    private fun api(resource: String) = TransitousApi(
        createTransitousClient(
            MockEngine { request ->
                requests += request
                respond(
                    javaClass.classLoader!!.getResource(resource)!!.readText(),
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            },
        ),
    )

    private val neumarkt = Place("Köln Neumarkt", 50.93577, 6.947732, stopId = "de-DELFI_de:05315:11111:1:11")
    private val ehrenfeld = Place("Köln Ehrenfeld Bf", 50.9516, 6.9177, stopId = "de-DELFI_de:05315:14201")

    @Test
    fun `Verbindung mit Umstieg wird vollstaendig gemappt`() = runTest {
        val page = api("plan_neumarkt_ehrenfeld.json").plan(JourneyQuery(neumarkt, ehrenfeld))

        assertTrue(page.earlierCursor!!.startsWith("EARLIER|"))
        assertTrue(page.laterCursor!!.startsWith("LATER|"))
        assertEquals(2, page.journeys.size)

        val direct = page.journeys[0]
        assertEquals(0, direct.transfers)
        assertEquals("3", direct.transitLegs.single().line.name)

        val withTransfer = page.journeys[1]
        assertEquals(listOf("18", "RE8"), withTransfer.transitLegs.map { it.line.name })
        assertEquals(1, withTransfer.transfers)
        val tram = withTransfer.transitLegs[0]
        assertEquals("Köln Neumarkt", tram.from.name)
        assertEquals("1", tram.from.track)
        assertEquals(0xFF85D1F5L, tram.line.color)
        assertEquals(TransportMode.LIGHT_RAIL, tram.line.mode)
        assertEquals(97, tram.geometry.size)
        val walk = withTransfer.legs[1] as Leg.Walk
        assertEquals(216.0, walk.distanceMeters!!, 0.1)
        // Umstieg 20:50 an Dom/Hbf, RE8 ab 20:59
        assertEquals(9, withTransfer.shortestTransfer!!.inWholeMinutes)
        assertEquals(Instant.parse("2026-11-28T21:03:00Z"), withTransfer.arrival)
    }

    @Test
    fun `Parameter fuer Optionen, Ankunftszeit und Cursor`() = runTest {
        val query = JourneyQuery(
            from = Place.currentLocation(de.cologne.navigator.core.model.GeoPoint(50.929, 6.933)),
            to = ehrenfeld,
            time = Instant.parse("2026-11-30T07:00:00Z"),
            arriveBy = true,
            options = JourneyOptions(
                modes = setOf(TransportMode.TRAM, TransportMode.SUBURBAN),
                maxWalkMinutes = 10,
                wheelchairAccessible = true,
            ),
        )
        api("plan_neumarkt_ehrenfeld.json").plan(query, cursor = "LATER|123")

        val p = requests.single().url.parameters
        assertEquals("50.929,6.933", p["fromPlace"])
        assertEquals("de-DELFI_de:05315:14201", p["toPlace"])
        assertEquals("2026-11-30T07:00:00Z", p["time"])
        assertEquals("true", p["arriveBy"])
        assertEquals("TRAM,SUBWAY,SUBURBAN", p["transitModes"])
        assertEquals("600", p["maxPreTransitTime"])
        assertEquals("600", p["maxPostTransitTime"])
        assertEquals("WHEELCHAIR", p["pedestrianProfile"])
        assertEquals("LATER|123", p["pageCursor"])
    }

    @Test
    fun `Standardsuche ohne Fernverkehr und ohne optionale Parameter`() = runTest {
        api("plan_neumarkt_ehrenfeld.json").plan(JourneyQuery(neumarkt, ehrenfeld))
        val p = requests.single().url.parameters
        assertEquals(
            "TRAM,SUBWAY,BUS,COACH,SUBURBAN,REGIONAL_RAIL,REGIONAL_FAST_RAIL,RAIL",
            p["transitModes"],
        )
        assertNull(p["time"])
        assertNull(p["arriveBy"])
        assertNull(p["pedestrianProfile"])
        assertNull(p["pageCursor"])
    }

    @Test
    fun `Ortssuche mit Adressen, Haltestellen und Bereich`() = runTest {
        val places = api("geocode_aachener.json").searchPlaces("Aachener Str")

        val first = places.first()
        assertEquals(Place.Kind.ADDRESS, first.kind)
        assertEquals("Aachener Straße", first.name)
        assertEquals("Neustadt/Süd, Köln", first.area)
        assertNull(first.stopId)

        val stop = places.first { it.kind == Place.Kind.STOP }
        assertEquals("Köln Braunsfeld Aachener Str./Gürtel", stop.name)
        assertTrue(stop.stopId!!.startsWith("de-DELFI"))

        val poi = places.first { it.kind == Place.Kind.POI }
        assertEquals("Erkelenz", poi.area)
        // gleiche Straße in verschiedenen Stadtteilen bleibt unterscheidbar
        assertEquals(3, places.count { it.kind == Place.Kind.ADDRESS })
    }
}

class ForeignDuplicatesTest {
    @Test
    fun `auslaendische Doppelung am selben Ort faellt weg, eigenstaendige bleibt`() {
        val places = listOf(
            Place("Köln Ehrenfeld Bf Ehrenfeld", 50.9516, 6.9177, stopId = "de-DELFI_de:05315:14201"),
            Place("KOLN-EHRENFELD", 50.9517, 6.9179, stopId = "be-sncb_8015321"),
            Place("Bruxelles-Midi", 50.8357, 4.3357, stopId = "be-sncb_8814001"),
            Place("Ehrenfeldgürtel", 50.951, 6.918),
        )
        assertEquals(
            listOf("Köln Ehrenfeld Bf Ehrenfeld", "Bruxelles-Midi", "Ehrenfeldgürtel"),
            places.withoutForeignDuplicates().map { it.name },
        )
    }
}
