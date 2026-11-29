package de.cologne.navigator.core.data

import de.cologne.navigator.core.model.TransportMode
import de.cologne.navigator.core.network.TransitousApi
import de.cologne.navigator.core.network.createTransitousClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LinesTest {

    /** Die echte Liniendatei der App (Arbeitsverzeichnis der Tests ist das Modul). */
    private val realLines by lazy { File("../../app/src/main/assets/lines.json").readText() }

    private fun resource(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()

    @Test
    fun `Liniendatei der App enthaelt alle Stadtbahnen und S-Bahnen mit Farbe`() {
        val lines = parseLines(realLines)
        val trams = lines.filter { it.line.mode == TransportMode.TRAM }.map { it.line.name }
        assertEquals(listOf("1", "3", "4", "5", "7", "9", "12", "13", "15", "16", "17", "18"), trams)
        val sBahn = lines.filter { it.line.mode == TransportMode.SUBURBAN }.map { it.line.name }
        assertEquals(listOf("S6", "S11", "S12", "S19"), sBahn)
        lines.filter { it.line.mode != TransportMode.BUS }.forEach {
            assertNotNull("Farbe fehlt bei ${it.line.name}", it.line.color)
            assertEquals("zwei Richtungen bei ${it.line.name}", 2, it.directions.size)
        }
        assertTrue("Buslinien vorhanden", lines.count { it.line.mode == TransportMode.BUS } > 50)
    }

    @Test
    fun `Streckenverlauf aus der Liniendatei wird gelesen, fehlender bleibt leer`() {
        val json = """{"lines":[{"name":"1","mode":"TRAM","directions":[
            {"headsign":"A","stops":[],"shape":"qk{uHi~ki@qa@aaA"},
            {"headsign":"B","stops":[]}]}]}"""
        val (withShape, without) = parseLines(json).single().directions
        assertEquals(2, withShape.geometry.size)
        assertEquals(50.93577, withShape.geometry[0].lat, 1e-5)
        assertEquals(6.95830, withShape.geometry[1].lon, 1e-5)
        assertTrue(without.geometry.isEmpty())
    }

    @Test
    fun `Stadtbahnen der App haben einen Streckenverlauf`() {
        val trams = parseLines(realLines).filter { it.line.mode == TransportMode.TRAM }
        val missing = trams.flatMap { l -> l.directions.filter { it.geometry.size < 2 }.map { "${l.line.name} → ${it.headsign}" } }
        assertTrue("ohne Verlauf: $missing", missing.isEmpty())
    }

    @Test
    fun `Linie 1 faehrt Bensberg - Weiden West mit Neumarkt`() {
        val one = parseLines(realLines).first { it.id == "TRAM:1" }
        assertEquals(0xFFE1081CL, one.line.color)
        val names = one.directions.first().stops.map { it.name }
        assertTrue("Köln Neumarkt" in names)
        assertEquals(setOf("Bergisch Gladbach Bensberg", "Köln Weiden West"), setOf(names.first(), names.last()))
        assertEquals(names.reversed(), one.directions[1].stops.map { it.name })
    }

    @Test
    fun `Umsteigelinien am Neumarkt`() = runTest {
        val repo = DefaultLineRepository({ realLines }, TransitousApi(createTransitousClient(MockEngine { error("kein Netz") })))
        val atNeumarkt = repo.linesAt("Köln Neumarkt").map { it.line.name }.toSet()
        assertTrue(atNeumarkt.containsAll(setOf("1", "3", "4", "7", "9", "16", "18", "136", "146")))
    }

    @Test
    fun `aktuelle Fahrt einer Linie wird ueber Abfahrten und Trip gefunden`() = runTest {
        val small = """
            {"lines":[{"name":"18","mode":"TRAM","color":"#85D1F5","textColor":"#000000","directions":[
              {"headsign":"Köln Buchheim Herler Str.","stops":[
                {"name":"Köln Neumarkt","lat":50.93577,"lon":6.947732},
                {"name":"Köln Appellhofplatz","lat":50.9393,"lon":6.9513},
                {"name":"Köln Buchheim Herler Str.","lat":50.9584,"lon":7.0253}]}]}]}
        """.trimIndent()
        val requested = mutableListOf<String>()
        val api = TransitousApi(
            createTransitousClient(
                MockEngine { request ->
                    requested += request.url.encodedPath
                    val body = when (request.url.encodedPath) {
                        "/api/v1/reverse-geocode" -> resource("reverse_neumarkt.json")
                        "/api/v5/stoptimes" -> resource("stoptimes_neumarkt_18.json")
                        "/api/v5/trip" -> resource("trip_18.json")
                        else -> error("unerwartet: ${request.url}")
                    }
                    respond(body, headers = headersOf(HttpHeaders.ContentType, "application/json"))
                },
            ),
        )
        val repo = DefaultLineRepository({ small }, api)
        val line = repo.lines().single()

        val trip = repo.liveTrip(line, line.directions.single())

        assertNotNull(trip)
        assertEquals("18", trip!!.line.name)
        assertEquals("Köln Buchheim Herler Str.", trip.to.name)
        assertTrue("Streckenverlauf vorhanden", trip.geometry.size > 50)
        assertEquals(listOf("/api/v1/reverse-geocode", "/api/v5/stoptimes", "/api/v5/trip"), requested)

        // Zweiter Aufruf kommt aus dem Zwischenspeicher
        repo.liveTrip(line, line.directions.single())
        assertEquals(3, requested.size)
    }
}

class TripFixtureTest {
    @Test
    fun `Fahrt der 18 enthaelt Neumarkt und danach Appellhofplatz`() {
        val text = javaClass.classLoader!!.getResource("trip_18.json")!!.readText()
        val names = Regex("\"name\": \"([^\"]+)\"").findAll(text).map { it.groupValues[1] }.toList()
        val n = names.indexOf("Köln Neumarkt")
        assertTrue(n >= 0)
        assertTrue(names.indexOf("Köln Appellhofplatz") > n)
    }
}
