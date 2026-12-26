package de.cologne.navigator.core.data

import de.cologne.navigator.core.model.AppSettings
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.model.LegStop
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.TransportMode
import de.cologne.navigator.core.network.TransitousApi
import de.cologne.navigator.core.network.createTransitousClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.days

class LinesTest {

    private fun resource(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()

    private val offline = TransitousApi(createTransitousClient(MockEngine { error("kein Netz") }))

    @Test
    fun `Region VRS enthaelt die Koelner Stadtbahnen und S-Bahnen mit Farbe und Verlauf`() {
        val lines = parseLines(realRegion("vrs"))
        val trams = lines.filter { it.line.mode == TransportMode.LIGHT_RAIL }.map { it.line.name }
        assertTrue(trams.containsAll(listOf("1", "3", "4", "5", "7", "9", "12", "13", "15", "16", "17", "18")))
        val sBahn = lines.filter { it.line.mode == TransportMode.SUBURBAN }.map { it.line.name }
        assertTrue(sBahn.containsAll(listOf("S6", "S11", "S12", "S19")))
        val cologne = lines.filter { it.line.mode == TransportMode.LIGHT_RAIL && it.line.name.length <= 2 && it.line.name.toInt() < 20 }
        cologne.forEach {
            assertNotNull("Farbe fehlt bei ${it.line.name}", it.line.color)
            assertEquals("zwei Richtungen bei ${it.line.name}", 2, it.directions.size)
            assertTrue("Verlauf fehlt bei ${it.line.name}", it.directions.all { d -> d.geometry.size >= 2 })
        }
        assertTrue("Regionalzüge vorhanden", lines.any { it.line.mode == TransportMode.REGIONAL && it.line.name == "RE1" })
        assertTrue("Buslinien vorhanden", lines.count { it.line.mode == TransportMode.BUS } > 300)
    }

    /** Namen aller städtischen Schienenlinien einer echten Regionsdatei je Verkehrsmittel. */
    private fun urbanRail(region: String): Map<TransportMode, Set<String>> = parseLines(realRegion(region))
        .filter { it.line.mode.isUrbanRail }
        .groupBy({ it.line.mode }, { it.line.name })
        .mapValues { it.value.toSet() }

    @Test
    fun `Dresden und Leipzig haben nur Strassenbahnen`() {
        listOf("vvo", "mdv").forEach { assertEquals(it, setOf(TransportMode.TRAM), urbanRail(it).keys) }
    }

    @Test
    fun `Nuernberg hat drei U-Bahnen, auch wenn U2 und U3 in den Daten Strassenbahnen sind`() {
        val lines = urbanRail("vgn")
        assertEquals(setOf("U1", "U2", "U3"), lines[TransportMode.SUBWAY])
        assertTrue(lines.getValue(TransportMode.TRAM).containsAll(listOf("4", "5", "6", "7", "8")))
        assertNull(lines[TransportMode.LIGHT_RAIL])
    }

    @Test
    fun `Koeln, Hannover und Bielefeld haben Stadtbahnen, Bonn dazu drei Strassenbahnen`() {
        val vrs = urbanRail("vrs")
        assertEquals(setOf("61", "62", "65"), vrs[TransportMode.TRAM])
        assertNull(vrs[TransportMode.SUBWAY])
        listOf("gvh", "wt-owl").forEach { assertEquals(it, setOf(TransportMode.LIGHT_RAIL), urbanRail(it).keys) }
    }

    @Test
    fun `Ruhrgebiet - U-Linien sind U-Bahnen, die 302 in Bochum trotz der Daten nicht`() {
        val vrr = urbanRail("vrr")
        assertTrue(vrr.getValue(TransportMode.SUBWAY).all { it.startsWith("U") })
        assertTrue(vrr.getValue(TransportMode.SUBWAY).containsAll(listOf("U11", "U35", "U43", "U79")))
        assertTrue(vrr.getValue(TransportMode.TRAM).containsAll(listOf("302", "306", "701")))
    }

    @Test
    fun `IDs bleiben unabhaengig von der Einordnung`() {
        assertTrue(parseLines(realRegion("vrs")).any { it.id == "TRAM:18" })
        assertTrue(parseLines(realRegion("vgn")).any { it.id == "TRAM:U2" })
    }

    @Test
    fun `Linie 1 faehrt Bensberg - Weiden West mit Neumarkt`() {
        val one = parseLines(realRegion("vrs")).first { it.id == "TRAM:1" }
        assertEquals(0xFFE1081CL, one.line.color)
        val names = one.directions.first().stops.map { it.name }
        assertTrue("Köln Neumarkt" in names)
        assertEquals(setOf("Bergisch Gladbach Bensberg", "Köln Weiden West"), setOf(names.first(), names.last()))
    }

    @Test
    fun `Index enthaelt alle Regionen, jede Datei ist lesbar`() {
        val regions = parseRegionIndex(realIndex())
        assertTrue(regions.size > 100)
        val vrs = regions.single { it.id == "vrs" }
        assertEquals("Rhein-Sieg (VRS)", vrs.name)
        assertNotNull(vrs.center)
        assertTrue(regions.any { it.withoutAssociation })
        for (id in listOf("vrr", "mvv", "vbb", regions.first { it.withoutAssociation }.id)) {
            assertTrue("$id leer", parseLines(realRegion(id)).isNotEmpty())
        }
    }

    @Test
    fun `gleichnamige Linien einer Region bekommen den Ort in die ID, eindeutige nicht`() {
        val json = """{"stops":[["A",50.0,7.0],["B",50.1,7.1],["C",51.0,6.0],["D",51.1,6.1]],"lines":[
            {"name":"1","mode":"BUS","place":"Essen","directions":[{"headsign":"B","stops":[0,1]}]},
            {"name":"1","mode":"BUS","place":"Wuppertal","directions":[{"headsign":"D","stops":[2,3]}]},
            {"name":"U18","mode":"SUBWAY","place":"Essen","directions":[{"headsign":"D","stops":[2,3]}]},
            {"name":"F1","mode":"FERRY","place":"Essen","directions":[]}]}"""
        val lines = parseLines(json)
        assertEquals(listOf("BUS:1@Essen", "BUS:1@Wuppertal", "TRAM:U18"), lines.map { it.id })
        assertEquals("Wuppertal", lines[1].place)
        assertNull(lines[2].place)
        assertEquals(listOf("C", "D"), lines[1].directions.single().stops.map { it.name })
    }

    @Test
    fun `Streckenverlauf aus der Datei wird gelesen, fehlender bleibt leer`() {
        val json = """{"stops":[],"lines":[{"name":"1","mode":"TRAM","directions":[
            {"headsign":"A","stops":[],"shape":"qk{uHi~ki@qa@aaA"},
            {"headsign":"B","stops":[]}]}]}"""
        val (withShape, without) = parseLines(json).single().directions
        assertEquals(2, withShape.geometry.size)
        assertEquals(50.93577, withShape.geometry[0].lat, 1e-5)
        assertEquals(6.95830, withShape.geometry[1].lon, 1e-5)
        assertTrue(without.geometry.isEmpty())
    }

    @Test
    fun `Umsteigelinien am Neumarkt`() = runTest {
        val repo = lineRepository(realRegion("vrs"), offline)
        val atNeumarkt = repo.linesAt("Köln Neumarkt").map { it.line.name }.toSet()
        assertTrue(atNeumarkt.containsAll(setOf("1", "3", "4", "7", "9", "16", "18", "136", "146")))
    }

    @Test
    fun `Regionswechsel liefert die Linien der neuen Region`() = runTest {
        val a = """{"stops":[["A",50.0,7.0],["B",50.1,7.1]],"lines":[{"name":"1","mode":"TRAM","directions":[{"headsign":"B","stops":[0,1]}]}]}"""
        val b = """{"stops":[["C",51.0,6.0],["D",51.1,6.1]],"lines":[{"name":"7","mode":"BUS","directions":[{"headsign":"D","stops":[0,1]}]}]}"""
        val settings = FakeSettings()
        val repo = DefaultLineRepository(FakeLinesSource(mapOf("vrs" to a, "vrr" to b)), offline, settings, InMemoryLineShapeStore(), Clock.System)
        assertEquals(listOf("TRAM:1"), repo.lines().map { it.id })
        settings.setRegion("vrr")
        assertEquals(listOf("BUS:7"), repo.currentLines.first().map { it.id })
        assertEquals(listOf("vrs", "vrr"), repo.regions().map { it.id })
        // Unbekannte Region (z. B. nach einem Update entfernt): Standardregion
        settings.setRegion("gibt-es-nicht")
        assertEquals(listOf("TRAM:1"), repo.lines().map { it.id })
    }

    private val small = """
        {"stops":[["Köln Neumarkt",50.93577,6.947732],["Köln Appellhofplatz",50.9393,6.9513],["Köln Buchheim Herler Str.",50.9584,7.0253]],
         "lines":[{"name":"18","mode":"TRAM","color":"#85D1F5","textColor":"#000000","directions":[
           {"headsign":"Köln Buchheim Herler Str.","stops":[0,1,2]}]}]}
    """.trimIndent()

    private fun recordingApi(requested: MutableList<String>) = TransitousApi(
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

    @Test
    fun `aktuelle Fahrt einer Linie wird gefunden und ihr Verlauf gespeichert`() = runTest {
        val requested = mutableListOf<String>()
        val shapes = InMemoryLineShapeStore()
        val repo = lineRepository(small, recordingApi(requested), shapes)
        val line = repo.lines().single()
        assertTrue(line.directions.single().geometry.isEmpty())

        val trip = repo.liveTrip(line, line.directions.single())

        assertNotNull(trip)
        assertEquals("Köln Buchheim Herler Str.", trip!!.to.name)
        assertEquals(listOf("/api/v1/reverse-geocode", "/api/v5/stoptimes", "/api/v5/trip"), requested)
        // Verlauf gespeichert und in den Linien sichtbar
        assertTrue(repo.currentLines.first().single().directions.single().geometry.size > 50)
        assertFalse(repo.needsShape(line, line.directions.single()))

        // Zweiter Aufruf kommt aus dem Zwischenspeicher
        repo.liveTrip(line, line.directions.single())
        assertEquals(3, requested.size)
    }

    @Test
    fun `genaue Verlaeufe laden nur fehlende oder alte`() = runTest {
        val requested = mutableListOf<String>()
        var now = Instant.parse("2026-12-19T10:00:00Z")
        val clock = object : Clock { override fun now() = now }
        val repo = lineRepository(small, recordingApi(requested), clock = clock)
        val lines = repo.lines()

        assertEquals(1, repo.refreshShapes(lines))
        assertEquals(3, requested.size)

        // Frisch: keine Anfrage
        now += 6.days
        assertEquals(0, repo.refreshShapes(repo.lines()))
        assertEquals(3, requested.size)

        // Nach einer Woche wieder (neue Fahrt gesucht)
        now += 2.days
        val progress = mutableListOf<Pair<Int, Int>>()
        assertEquals(1, repo.refreshShapes(repo.lines()) { done, total -> progress += done to total })
        assertEquals(6, requested.size)
        assertEquals(listOf(0 to 1, 1 to 1), progress)
    }

    @Test
    fun `Verbindungsabschnitt speichert den Verlauf seiner Linie, einmal`() = runTest {
        val requested = mutableListOf<String>()
        val repo = lineRepository(small, recordingApi(requested))
        fun stop(name: String) = LegStop(name, null, 50.9, 6.9, null, null, null)
        val leg = Leg.Transit(
            from = stop("Köln Neumarkt"), to = stop("Köln Appellhofplatz"),
            start = Instant.parse("2026-12-19T10:00:00Z"), end = Instant.parse("2026-12-19T10:02:00Z"),
            geometry = listOf(GeoPoint(50.93, 6.94), GeoPoint(50.94, 6.95)),
            scheduledStart = Instant.parse("2026-12-19T10:00:00Z"), scheduledEnd = Instant.parse("2026-12-19T10:02:00Z"),
            line = Line("18", TransportMode.TRAM), headsign = "Köln Buchheim Herler Str.", tripId = "trip-18",
            intermediateStops = emptyList(), isRealtime = true, isCancelled = false,
        )
        // Andere Linie: nicht in der Region, keine Anfrage
        repo.rememberLegs(listOf(leg.copy(line = Line("999", TransportMode.BUS), tripId = "x")))
        assertTrue(requested.isEmpty())

        repo.rememberLegs(listOf(leg))
        assertEquals(listOf("/api/v5/trip"), requested)
        assertTrue(repo.lines().single().directions.single().geometry.size > 50)

        repo.rememberLegs(listOf(leg))
        assertEquals("schon frisch gespeichert", 1, requested.size)
    }

    @Test
    fun `Halte in Reihenfolge zaehlen`() {
        assertEquals(3, inOrderMatches(listOf("A", "B", "C"), listOf("X", "A", "B", "Y", "C")))
        assertEquals(1, inOrderMatches(listOf("C", "B", "A"), listOf("A", "B", "C")))
        assertEquals(0, inOrderMatches(listOf("Q"), listOf("A")))
    }

    @Test
    fun `Einstellungen ohne Region nutzen VRS`() {
        assertEquals("vrs", AppSettings().region)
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
