package de.cologne.navigator.feature.home

import de.cologne.navigator.core.data.AlertRepository
import de.cologne.navigator.core.data.AlertsSnapshot
import de.cologne.navigator.core.data.StopMapRepository
import de.cologne.navigator.core.data.FavoriteStopsRepository
import de.cologne.navigator.core.data.JourneyRepository
import de.cologne.navigator.core.data.LocationProvider
import de.cologne.navigator.core.data.PlaceRepository
import de.cologne.navigator.core.data.SavedSearchRepository
import de.cologne.navigator.core.data.StopRepository
import de.cologne.navigator.core.model.AlertSource
import de.cologne.navigator.core.model.GeoBounds
import de.cologne.navigator.core.model.MapStop
import de.cologne.navigator.core.model.location
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Journey
import de.cologne.navigator.core.data.tracking.TrackedJourney
import de.cologne.navigator.core.data.tracking.TrackedJourneyRepository
import de.cologne.navigator.core.model.JourneyPage
import de.cologne.navigator.core.model.JourneyQuery
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.model.LegStop
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.Route
import de.cologne.navigator.core.model.SavedSearch
import de.cologne.navigator.core.model.ServiceAlert
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.TransportMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(val dispatcher: TestDispatcher = UnconfinedTestDispatcher()) : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)
    override fun finished(description: Description) = Dispatchers.resetMain()
}

private val NOW = Instant.parse("2026-11-29T07:30:00Z")
private val NEUMARKT = Stop("de-DELFI_de:05315:11111:1:11", "Köln Neumarkt", 50.93577, 6.947732)
private val HBF = Stop("hbf", "Köln Hbf", 50.943, 6.9587)
private val EHRENFELD = Place("Köln Ehrenfeld Bf", 50.9516, 6.9177, stopId = "ehrenfeld")
private val L18 = Line("18", TransportMode.TRAM)
private val L3 = Line("3", TransportMode.TRAM)

private fun journey(id: String, inMinutes: Int, line: Line, cancelled: Boolean = false): Journey {
    val start = NOW + inMinutes.minutes
    val stop = { name: String -> LegStop(name, null, 50.9, 6.9, start, start, null) }
    return Journey(
        id,
        listOf(
            Leg.Transit(
                stop("A"), stop("B"), start, start + 10.minutes, emptyList(), start, start + 10.minutes,
                line, "Ziel", "trip-$id", emptyList(), isRealtime = true, isCancelled = cancelled,
            ),
        ),
    )
}

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val saved = MutableStateFlow<List<SavedSearch>>(emptyList())
    private val favoriteStops = MutableStateFlow<List<Stop>>(emptyList())
    private var permission = false
    private var here: GeoPoint? = null
    private var journeysFail = false
    private val queries = mutableListOf<JourneyQuery>()
    private val alertList = mutableListOf<ServiceAlert>()

    private val savedRepo = object : SavedSearchRepository {
        override fun observeSaved() = saved
        override suspend fun save(name: String, route: Route) = 0L
        override suspend fun rename(id: Long, name: String) = Unit
        override suspend fun delete(id: Long) = Unit
        override suspend fun reorder(ids: List<Long>) = Unit
        override fun observeRecent(limit: Int) = MutableStateFlow(emptyList<Route>())
        override suspend fun addRecent(route: Route) = Unit
        override suspend fun clearRecent() = Unit
    }
    private val favoritesRepo = object : FavoriteStopsRepository {
        override fun observeFavorites() = favoriteStops
        override fun observeIsFavorite(stopId: String) = favoriteStops.map { l -> l.any { it.id == stopId } }
        override suspend fun add(stop: Stop) = Unit
        override suspend fun remove(stopId: String) = Unit
        override suspend fun rename(stopId: String, name: String) = Unit
        override suspend fun reorder(stopIds: List<String>) = Unit
    }
    private var nearbyRequests = 0
    private val stopMap = object : StopMapRepository {
        override suspend fun stops(bounds: GeoBounds, withBus: Boolean) =
            listOf(MapStop("Köln Neumarkt", NEUMARKT.location, listOf(L3, L18, Line("136", TransportMode.BUS), Line("S12", TransportMode.SUBURBAN))))
                .filter { it.location in bounds }
    }
    private val stops = object : StopRepository {
        override suspend fun search(query: String) = emptyList<Stop>()
        override suspend fun nearby(point: GeoPoint): List<Stop> {
            nearbyRequests++
            return listOf(HBF, NEUMARKT)
        }
    }
    private val journeys = object : JourneyRepository {
        override suspend fun search(query: JourneyQuery, cursor: String?): JourneyPage {
            queries += query
            if (journeysFail) error("offline")
            return JourneyPage(listOf(journey("weg", 3, L18, cancelled = true), journey("a", 6, L18), journey("b", 12, L3)), null, null)
        }
        override fun cached(journeyId: String): Journey? = null
    }
    private val alerts = object : AlertRepository {
        override suspend fun alerts(forceRefresh: Boolean) = AlertsSnapshot(alertList.toList(), NOW)
        override suspend fun alertsFor(lineId: String) = emptyList<ServiceAlert>()
    }
    private val location = object : LocationProvider {
        override fun hasPermission() = permission
        override suspend fun currentLocation() = if (permission) here else null
    }
    private val clock = object : Clock { override fun now() = NOW }
    private var placesFail = false
    private val placeQueries = mutableListOf<String>()
    private val places = object : PlaceRepository {
        override suspend fun search(query: String): List<Place> {
            placeQueries += query
            if (placesFail) error("offline")
            return listOf(EHRENFELD)
        }
    }

    private val trackedState = MutableStateFlow<List<TrackedJourney>>(emptyList())
    private val tracked = object : TrackedJourneyRepository {
        override fun observe() = trackedState.map { list -> list.map { it.journey } }
        override suspend fun all() = trackedState.value
        override suspend fun track(journey: Journey) { trackedState.value = trackedState.value + TrackedJourney(journey) }
        override suspend fun untrack(journeyId: String) { trackedState.value = trackedState.value.filterNot { it.journey.id == journeyId } }
        override suspend fun update(tracked: TrackedJourney) = Unit
        override suspend fun removeArrivedBefore(time: Instant) = Unit
    }

    private val settingsState = MutableStateFlow(de.cologne.navigator.core.model.AppSettings())
    private val settings = object : de.cologne.navigator.core.data.SettingsRepository {
        override val settings = settingsState
        override suspend fun setThemeMode(mode: de.cologne.navigator.core.model.ThemeMode) = Unit
        override suspend fun setMapLines(lineIds: Set<String>) = Unit
        override suspend fun setReminderLeadMinutes(minutes: Int) = Unit
        override suspend fun setHome(point: GeoPoint?) { settingsState.value = settingsState.value.copy(home = point) }
    }

    private fun viewModel() = HomeViewModel(savedRepo, favoritesRepo, stopMap, stops, journeys, alerts, location, clock, places, tracked, settings)

    @Test
    fun `Schnellsuche schlaegt Ziele vor, ohne Standort abzufragen`() = runTest(main.dispatcher) {
        val vm = viewModel()
        vm.onQuickQueryChange("E")
        assertEquals(QuickSuggestions.Idle, vm.state.value.quickSearch.suggestions)
        vm.onQuickQueryChange("Ehrenf")
        advanceTimeBy(400)
        assertEquals(QuickSuggestions.Results(listOf(EHRENFELD)), vm.state.value.quickSearch.suggestions)
        assertEquals(listOf("Ehrenf"), placeQueries)

        vm.selectQuickDestination(EHRENFELD)
        assertEquals(EHRENFELD, vm.state.value.quickSearch.destination)
        assertEquals("Köln Ehrenfeld Bf", vm.state.value.quickSearch.query)

        // Weitertippen hebt die Auswahl auf
        vm.onQuickQueryChange("Köln Ehrenfeld")
        assertNull(vm.state.value.quickSearch.destination)
        vm.clearQuickSearch()
        assertEquals(QuickSearchState(), vm.state.value.quickSearch)
    }

    @Test
    fun `Standort wird beim Antippen von Wohin vorab ermittelt`() = runTest(main.dispatcher) {
        val vm = viewModel()
        vm.prefetchLocation()
        assertNull(vm.prefetchedLocation()) // ohne Freigabe nichts

        permission = true
        here = GeoPoint(50.94, 6.95)
        vm.prefetchLocation()
        assertEquals(GeoPoint(50.94, 6.95), vm.prefetchedLocation())
    }

    @Test
    fun `Schnellsuche sucht ab dem vorab ermittelten Standort`() = runTest(main.dispatcher) {
        permission = true
        here = GeoPoint(50.94, 6.95)
        val vm = viewModel()
        vm.prefetchLocation()
        here = null // spätere Abfragen würden scheitern: es muss der vorab ermittelte Standort sein
        vm.selectQuickDestination(EHRENFELD)
        val query = vm.quickQuery()!!
        assertEquals(Place.Kind.CURRENT_LOCATION, query.from.kind)
        assertEquals(50.94, query.from.lat, 0.0001)
        assertEquals(EHRENFELD, query.to)
        assertNull(query.time)
    }

    @Test
    fun `Schnellsuche ohne Standort bleibt auf dem Startscreen mit Hinweis`() = runTest(main.dispatcher) {
        val vm = viewModel()
        vm.selectQuickDestination(EHRENFELD)
        assertNull(vm.quickQuery())
        assertTrue(vm.state.value.locationError)
        assertEquals(EHRENFELD, vm.state.value.quickSearch.destination)
    }

    @Test
    fun `Schnellsuche bei Fehler erneut versuchen`() = runTest(main.dispatcher) {
        placesFail = true
        val vm = viewModel()
        vm.onQuickQueryChange("Ehrenfeld")
        advanceTimeBy(400)
        assertEquals(QuickSuggestions.Error, vm.state.value.quickSearch.suggestions)
        placesFail = false
        vm.retryQuickSearch()
        advanceTimeBy(400)
        assertTrue(vm.state.value.quickSearch.suggestions is QuickSuggestions.Results)
    }

    @Test
    fun `gespeicherte Suche zeigt die naechste nicht ausfallende Verbindung`() = runTest(main.dispatcher) {
        saved.value = listOf(SavedSearch(1, "Zur Arbeit", Route(Place("Neumarkt", 50.9, 6.9, stopId = NEUMARKT.id), EHRENFELD)))
        val vm = viewModel()
        vm.refresh()
        val preview = vm.state.value.savedSearches.single().preview
        assertEquals("a", (preview as ConnectionPreview.Next).journey.id)
    }

    @Test
    fun `Fehler beim Laden der Verbindung wird angezeigt statt abzustuerzen`() = runTest(main.dispatcher) {
        journeysFail = true
        saved.value = listOf(SavedSearch(1, "Zur Arbeit", Route(Place("Neumarkt", 50.9, 6.9, stopId = NEUMARKT.id), EHRENFELD)))
        val vm = viewModel()
        vm.refresh()
        assertEquals(ConnectionPreview.Unavailable, vm.state.value.savedSearches.single().preview)
    }

    @Test
    fun `Suche ab aktuellem Standort braucht die Berechtigung`() = runTest(main.dispatcher) {
        val route = Route(Place.currentLocation(GeoPoint(0.0, 0.0)), EHRENFELD)
        saved.value = listOf(SavedSearch(1, "Nach Hause", route))
        val vm = viewModel()
        vm.refresh()
        assertEquals(ConnectionPreview.NeedsLocation, vm.state.value.savedSearches.single().preview)
        assertTrue(queries.isEmpty())

        // Mit Berechtigung: Standort wird eingesetzt
        permission = true
        here = GeoPoint(50.94, 6.95)
        vm.refresh()
        assertTrue(vm.state.value.savedSearches.single().preview is ConnectionPreview.Next)
        assertEquals(50.94, queries.last().from.lat, 0.0001)
        assertEquals(50.94, vm.queryFor(route)!!.from.lat, 0.0001)
    }

    @Test
    fun `Meldung auf einer Linie der naechsten Verbindung erscheint als Hinweis`() = runTest(main.dispatcher) {
        alertList += ServiceAlert("kvb:18", AlertSource.KVB, listOf(L18), "Linie 18. Störung", "")
        alertList += ServiceAlert("kvb:7", AlertSource.KVB, listOf(Line("7", TransportMode.TRAM)), "Linie 7. Umleitung", "")
        saved.value = listOf(SavedSearch(1, "Zur Arbeit", Route(Place("Neumarkt", 50.9, 6.9, stopId = NEUMARKT.id), EHRENFELD)))
        val vm = viewModel()
        vm.refresh()
        val hints = vm.state.value.alertHints
        assertEquals(listOf("kvb:18"), hints.map { it.first.id })
        assertEquals("Zur Arbeit", hints.single().second)
    }

    @Test
    fun `Favoriten zeigen alle Linien ohne Abfrage, S-Bahn zuerst`() = runTest(main.dispatcher) {
        favoriteStops.value = listOf(NEUMARKT, HBF)
        val vm = viewModel()
        assertEquals(listOf("S12", "3", "18", "136"), vm.state.value.favorites.first().lines!!.map { it.name })
        assertEquals("unbekannter Halt", emptyList<Line>(), vm.state.value.favorites.last().lines)

        // Umbenannt: Zuordnung über die Lage; später hinzugefügt: Linien sofort da
        favoriteStops.value = listOf(HBF, NEUMARKT.copy(id = "neu", name = "Arbeit"))
        assertEquals(4, vm.state.value.favorites.last().lines!!.size)
        assertTrue(queries.isEmpty())
    }

    @Test
    fun `In der Naehe sortiert nach Entfernung, ohne Berechtigung Hinweis`() = runTest(main.dispatcher) {
        val without = viewModel()
        assertEquals(NearbySection.NoPermission, without.state.value.nearby)

        permission = true
        here = GeoPoint(50.93577, 6.947732) // am Neumarkt
        val vm = viewModel()
        vm.refresh()
        val nearby = vm.state.value.nearby as NearbySection.Loaded
        assertEquals(listOf("Köln Neumarkt", "Köln Hbf"), nearby.stops.map { it.stop.name })
        assertEquals(listOf("S12", "3", "18", "136"), nearby.stops.first().lines!!.map { it.name })

        // Kaum bewegt: keine neue Abfrage; weiter weg oder von Hand aktualisiert: neu
        assertEquals(1, nearbyRequests)
        vm.refresh()
        assertEquals(1, nearbyRequests)
        vm.refresh(userInitiated = true)
        assertEquals(2, nearbyRequests)
        here = GeoPoint(50.943, 6.9587)
        vm.refresh()
        assertEquals(3, nearbyRequests)
    }

    @Test
    fun `ohne gespeicherte Suchen und Favoriten erklaert der Startscreen sich selbst`() = runTest(main.dispatcher) {
        val vm = viewModel()
        vm.refresh()
        assertTrue(vm.state.value.isEmpty)
        assertNull(vm.state.value.alertHints.firstOrNull())
    }

    @Test
    fun `Aktualisieren nur, wenn die Daten aelter als eine Minute sind`() = runTest(main.dispatcher) {
        saved.value = listOf(SavedSearch(1, "Zur Arbeit", Route(Place("Neumarkt", 50.9, 6.9, stopId = NEUMARKT.id), EHRENFELD)))
        val vm = viewModel()
        vm.refreshIfStale()
        vm.refreshIfStale()
        assertEquals(1, queries.size)
    }

    @Test
    fun `Meine Fahrten erscheinen auf dem Startscreen und lassen sich entfernen`() = runTest(main.dispatcher) {
        trackedState.value = listOf(TrackedJourney(journey("t1", 20, L18)), TrackedJourney(journey("t2", 40, L3)))
        val vm = viewModel()
        assertEquals(listOf("t1", "t2"), vm.state.value.myTrips.map { it.id })
        vm.untrack("t1")
        assertEquals(listOf("t2"), vm.state.value.myTrips.map { it.id })
    }
}
