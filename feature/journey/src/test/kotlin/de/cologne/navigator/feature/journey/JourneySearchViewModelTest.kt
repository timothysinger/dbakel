package de.cologne.navigator.feature.journey

import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.JourneyOptions
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.Route
import de.cologne.navigator.core.model.TransportMode
import de.cologne.navigator.feature.journey.search.JourneySearchViewModel
import de.cologne.navigator.feature.journey.search.NearbyPlaces
import de.cologne.navigator.feature.journey.search.PlaceField
import de.cologne.navigator.feature.journey.search.Suggestions
import de.cologne.navigator.feature.journey.search.TimeChoice
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JourneySearchViewModelTest {

    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val places = FakePlaceRepository()
    private val location = FakeLocationProvider()
    private val saved = FakeSavedSearchRepository()
    private val stops = FakeStopRepository()

    private val settings = FakeSettingsRepository()

    private fun viewModel() = JourneySearchViewModel(places, location, stops, saved, FakeFavoriteStopsRepository(), settings)

    @Test
    fun `Home ohne Festlegung oeffnet die Karte und wird danach uebernommen`() = runTest(main.dispatcher) {
        val vm = viewModel()
        runCurrent()
        vm.openPicker(PlaceField.TO)
        assertEquals(false, vm.selectHome())
        settings.setHome(de.cologne.navigator.core.model.GeoPoint(50.95, 6.92))
        runCurrent()
        val to = vm.form.value.to
        assertEquals(de.cologne.navigator.core.model.Place.Kind.HOME, to?.kind)
        assertEquals("Home", to?.name)
        assertEquals(null, vm.form.value.picker)
    }

    @Test
    fun `festgelegtes Home direkt uebernehmen`() = runTest(main.dispatcher) {
        settings.setHome(de.cologne.navigator.core.model.GeoPoint(50.95, 6.92))
        val vm = viewModel()
        runCurrent()
        vm.openPicker(PlaceField.FROM)
        assertEquals(true, vm.selectHome())
        assertEquals(50.95, vm.form.value.from!!.lat, 0.0)
    }

    @Test
    fun `Suche anpassen fuellt Start, Ziel, Zeit und Optionen`() = runTest(main.dispatcher) {
        val vm = viewModel()
        val at = kotlinx.datetime.Instant.parse("2026-12-01T07:30:00Z")
        val options = JourneyOptions(modes = setOf(TransportMode.TRAM), maxWalkMinutes = 5)
        vm.fillFrom(de.cologne.navigator.core.model.JourneyQuery(NEUMARKT, EHRENFELD, time = at, arriveBy = true, options = options))
        val f = vm.form.value
        assertEquals(NEUMARKT, f.from)
        assertEquals(EHRENFELD, f.to)
        assertEquals(TimeChoice.Arrival(at), f.time)
        assertEquals(options, f.options)

        vm.fillFrom(de.cologne.navigator.core.model.JourneyQuery(EHRENFELD, NEUMARKT))
        assertEquals(TimeChoice.Now, vm.form.value.time)
        assertEquals(vm.buildQuery()?.to, NEUMARKT)
    }

    @Test
    fun `ohne Berechtigung keine Haltestellen in der Naehe`() = runTest(main.dispatcher) {
        location.permission = false
        val vm = viewModel()
        vm.openPicker(PlaceField.TO)
        runCurrent()
        assertEquals(NearbyPlaces.NoPermission, vm.form.value.picker?.nearby)
    }

    @Test
    fun `Fehler beim Laden der Naehe`() = runTest(main.dispatcher) {
        stops.fail = true
        val vm = viewModel()
        vm.openPicker(PlaceField.FROM)
        runCurrent()
        assertEquals(NearbyPlaces.Unavailable, vm.form.value.picker?.nearby)
    }

    @Test
    fun `Orte waehlen, tauschen und Suche bauen`() = runTest(main.dispatcher) {
        val vm = viewModel()
        assertNull(vm.buildQuery())
        assertFalse(vm.form.value.canSearch)

        vm.openPicker(PlaceField.FROM)
        vm.onPickerQueryChange("Neu")
        advanceTimeBy(400); runCurrent()
        assertEquals(Suggestions.Results(listOf(NEUMARKT)), vm.form.value.picker?.suggestions)
        vm.selectPlace(NEUMARKT)
        assertNull("Auswahl schließt sich", vm.form.value.picker)

        vm.openPicker(PlaceField.TO)
        vm.selectPlace(EHRENFELD)
        assertTrue(vm.form.value.canSearch)

        vm.swap()
        val query = vm.buildQuery()!!
        assertEquals(EHRENFELD, query.from)
        assertEquals(NEUMARKT, query.to)
        assertNull(query.time)
        assertFalse(query.arriveBy)
    }

    @Test
    fun `Ankunftszeit und Optionen landen in der Suche`() = runTest(main.dispatcher) {
        val vm = viewModel()
        vm.fillFrom(Route(NEUMARKT, EHRENFELD))
        vm.setTime(TimeChoice.Arrival(T0))
        vm.toggleMode(TransportMode.BUS)
        vm.setMaxWalk(10)
        vm.setWheelchair(true)

        val q = vm.buildQuery()!!
        assertEquals(T0, q.time)
        assertTrue(q.arriveBy)
        assertEquals(JourneyOptions.DEFAULT_MODES - TransportMode.BUS, q.options.modes)
        assertEquals(10, q.options.maxWalkMinutes)
        assertTrue(q.options.wheelchairAccessible)
    }

    @Test
    fun `das letzte Verkehrsmittel laesst sich nicht abwaehlen`() = runTest(main.dispatcher) {
        val vm = viewModel()
        (JourneyOptions.DEFAULT_MODES - TransportMode.TRAM).forEach(vm::toggleMode)
        assertEquals(setOf(TransportMode.TRAM), vm.form.value.options.modes)
        vm.toggleMode(TransportMode.TRAM)
        assertEquals(setOf(TransportMode.TRAM), vm.form.value.options.modes)
    }

    @Test
    fun `aktueller Standort als Start`() = runTest(main.dispatcher) {
        val vm = viewModel()
        vm.openPicker(PlaceField.FROM)
        vm.selectCurrentLocation()
        assertTrue(vm.form.value.locating)
        runCurrent()
        val from = vm.form.value.from!!
        assertEquals(Place.Kind.CURRENT_LOCATION, from.kind)
        assertEquals("50.93,6.95", from.apiValue)
        assertFalse(vm.form.value.locating)
    }

    @Test
    fun `ohne Standort gibt es einen Hinweis statt eines Starts`() = runTest(main.dispatcher) {
        location.location = null
        val vm = viewModel()
        vm.openPicker(PlaceField.FROM)
        vm.selectCurrentLocation()
        runCurrent()
        assertNull(vm.form.value.from)
        assertTrue(vm.form.value.locationError)
    }

    @Test
    fun `gespeicherte Suche mit aktuellem Standort ermittelt den Standort neu`() = runTest(main.dispatcher) {
        val vm = viewModel()
        val route = Route(Place.currentLocation(GeoPoint(1.0, 1.0)), EHRENFELD)
        location.location = GeoPoint(50.94, 6.96)

        val query = vm.queryFor(route)!!
        assertEquals("50.94,6.96", query.from.apiValue)
        assertEquals(EHRENFELD, query.to)
        assertNull("gespeicherte Suchen laufen ab jetzt", query.time)
    }

    @Test
    fun `gespeicherte Suche ohne Standort braucht keine Ortung`() = runTest(main.dispatcher) {
        location.permission = false
        val vm = viewModel()
        assertEquals(NEUMARKT, vm.queryFor(Route(NEUMARKT, EHRENFELD))!!.from)
    }
}
