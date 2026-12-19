package de.cologne.navigator.core.data

import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.Region
import de.cologne.navigator.core.model.Route
import de.cologne.navigator.core.model.SavedSearch
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.network.TransitousApi
import de.cologne.navigator.core.network.createTransitousClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

class SearchWeightingTest {

    private class TestClock(var now: Instant = Instant.parse("2026-12-19T10:00:00Z")) : Clock {
        override fun now() = now
        fun advance(d: Duration) { now += d }
    }

    private class FakeLocation(var permission: Boolean, var point: GeoPoint?) : LocationProvider {
        var calls = 0
        var gate: CompletableDeferred<Unit>? = null
        override fun hasPermission() = permission
        override suspend fun currentLocation(): GeoPoint? {
            calls++
            gate?.await()
            return point
        }
    }

    private class RegionLines(private val region: Region?) : LineRepository by lineRepository("""{"stops":[],"lines":[]}""", TransitousApi(createTransitousClient(MockEngine { error("kein Netz") }))) {
        override suspend fun currentRegion() = region
    }

    private class FakeFavorites(private val stops: List<Stop>) : FavoriteStopsRepository {
        override fun observeFavorites() = flowOf(stops)
        override fun observeIsFavorite(stopId: String) = flowOf(stops.any { it.id == stopId })
        override suspend fun add(stop: Stop) = Unit
        override suspend fun remove(stopId: String) = Unit
        override suspend fun rename(stopId: String, name: String) = Unit
        override suspend fun reorder(stopIds: List<String>) = Unit
    }

    private class FakeSearches(saved: List<SavedSearch> = emptyList(), recent: List<Route> = emptyList()) : SavedSearchRepository {
        private val saved = MutableStateFlow(saved)
        private val recent = MutableStateFlow(recent)
        override fun observeSaved(): Flow<List<SavedSearch>> = saved
        override suspend fun save(name: String, route: Route) = 0L
        override suspend fun rename(id: Long, name: String) = Unit
        override suspend fun delete(id: Long) = Unit
        override suspend fun reorder(ids: List<Long>) = Unit
        override fun observeRecent(limit: Int): Flow<List<Route>> = recent
        override suspend fun addRecent(route: Route) = Unit
        override suspend fun clearRecent() = Unit
    }

    private val dom = GeoPoint(50.9413, 6.9583)
    private val bonn = GeoPoint(50.7320, 7.0966)
    private val bonnRegion = Region("vrs", "VRS", "NW", center = GeoPoint(50.8, 7.1))

    @Test
    fun `Standort ist Mittelpunkt und wird kurz wiederverwendet`() = runBlocking {
        val clock = TestClock()
        val location = FakeLocation(permission = true, point = bonn)
        val origin = SearchOrigin(location, RegionLines(bonnRegion), clock)
        assertEquals(bonn, origin.point())
        assertEquals(bonn, origin.point())
        assertEquals(1, location.calls)
        clock.advance(11.minutes)
        location.point = dom
        assertEquals(dom, origin.point())
        assertEquals(2, location.calls)
    }

    @Test
    fun `ohne Freigabe die Regionsmitte, ohne Region Koeln`() = runBlocking {
        val location = FakeLocation(permission = false, point = bonn)
        assertEquals(bonnRegion.center, SearchOrigin(location, RegionLines(bonnRegion), TestClock()).point())
        assertEquals(GeoPoint.COLOGNE_CENTER, SearchOrigin(location, RegionLines(null), TestClock()).point())
        assertEquals(0, location.calls)
    }

    @Test
    fun `wartet nicht lange auf den Standort und nimmt dann den alten`() = runBlocking {
        val clock = TestClock()
        val location = FakeLocation(permission = true, point = bonn)
        val origin = SearchOrigin(location, RegionLines(bonnRegion), clock)
        assertEquals(bonn, origin.point())
        clock.advance(20.minutes)
        location.gate = CompletableDeferred()
        assertEquals(bonn, origin.point())
        location.gate?.complete(Unit)
        Unit
    }

    @Test
    fun `ohne Standort und ohne alten Standort die Regionsmitte`() = runBlocking {
        val origin = SearchOrigin(FakeLocation(permission = true, point = null), RegionLines(bonnRegion), TestClock())
        assertEquals(bonnRegion.center, origin.point())
    }

    @Test
    fun `bekannte Treffer nach oben, Rest in Transitous-Reihenfolge`() {
        val results = listOf(stop("a", "Neumarkt", 51.0, 7.5), stop("b", "Köln Neumarkt", 50.936, 6.947), stop("c", "Neuss Markt", 51.2, 6.7), stop("d", "Bonn Markt", 50.735, 7.1))
        val known = listOf(
            KnownPlace("Bonn Markt", "anders", GeoPoint(50.7351, 7.1002), 1.0),
            KnownPlace("Irgendwo", "b", GeoPoint(0.0, 0.0), 5.0),
            KnownPlace("Neuss Markt", null, GeoPoint(48.0, 11.0), 9.0), // gleicher Name, aber weit weg
        )
        val ranked = rankByHistory(results, known, { it.id }, { it.name }, { GeoPoint(it.lat, it.lon) })
        assertEquals(listOf("b", "d", "a", "c"), ranked.map { it.id })
    }

    @Test
    fun `Gewichte aus Verlauf, Favoriten und Suchen`() = runBlocking {
        val clock = TestClock()
        val store = InMemorySearchHistoryStore()
        val neumarkt = Place("Köln Neumarkt", 50.936, 6.947, stopId = "neumarkt")
        val history = SearchHistory(
            store,
            FakeFavorites(listOf(stop("fav", "Köln Hbf", 50.943, 6.959))),
            FakeSearches(
                saved = listOf(SavedSearch(1, "Arbeit", Route(Place.currentLocation(dom), Place("Bonn Hbf", 50.732, 7.097, stopId = "bonn")))),
                recent = listOf(Route(Place.home(dom), Place("Ehrenfeld", 50.95, 6.91))),
            ),
            clock,
        )
        history.record(neumarkt)
        history.record(neumarkt)
        history.record(Place.currentLocation(bonn)) // Standort wird nicht gemerkt
        val known = history.known()
        assertEquals(listOf("Köln Neumarkt", "Köln Hbf", "Bonn Hbf", "Ehrenfeld"), known.map { it.name })
        assertEquals(2.0, known[0].weight, 0.001)

        clock.advance(60.days)
        assertEquals(1.0, history.known()[0].weight, 0.001)
    }

    @Test
    fun `Haltestellensuche nutzt Standort und Verlauf`() = runBlocking {
        val places = mutableListOf<String>()
        val api = TransitousApi(
            createTransitousClient(
                MockEngine { request ->
                    places += request.url.parameters["place"].orEmpty()
                    val body = """[
                        {"type":"STOP","id":"x","name":"Bonn Bertha-von-Suttner-Platz","lat":50.737,"lon":7.102},
                        {"type":"STOP","id":"y","name":"Bonn Hbf","lat":50.732,"lon":7.097}
                    ]"""
                    respond(body, headers = headersOf(HttpHeaders.ContentType, "application/json"))
                },
            ),
        )
        val history = SearchHistory(InMemorySearchHistoryStore(), FakeFavorites(emptyList()), FakeSearches(), TestClock())
        val repo = TransitousStopRepository(api, SearchOrigin(FakeLocation(true, bonn), RegionLines(null), TestClock()), history)
        assertEquals(listOf("x", "y"), repo.search("Bonn").map { it.id })
        repo.remember(stop("y", "Bonn Hbf", 50.732, 7.097))
        assertEquals(listOf("y", "x"), repo.search("Bonn").map { it.id })
        assertEquals("50.732,7.0966", places.first())
    }

    private fun stop(id: String, name: String, lat: Double, lon: Double) = Stop(id, name, lat, lon)
}
