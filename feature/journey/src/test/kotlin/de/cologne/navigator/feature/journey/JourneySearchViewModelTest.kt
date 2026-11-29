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

    private fun viewModel() = JourneySearchViewModel(places, location, stops, saved, FakeFavoriteStopsRepository())

    @Test
    fun `Schnellsuche vom Startscreen sucht ab dem aktuellen Standort`() = runTest(main.dispatcher) {
        location.location = GeoPoint(50.93, 6.95)
        val vm = viewModel()
        val query = vm.quickSearch(EHRENFELD)!!
        assertEquals(EHRENFELD, query.to)
        assertEquals(Place.Kind.CURRENT_LOCATION, query.from.kind)
        assertEquals(50.93, query.from.lat, 0.0001)
        assertNull(query.time)
        assertEquals(EHRENFELD, vm.form.value.to)
    }

    @Test
    fun `Schnellsuche nutzt den schon ermittelten Standort, auch ohne Freigabe hier`() = runTest(main.dispatcher) {
        location.permission = false
        val vm = viewModel()
        val query = vm.quickSearch(EHRENFELD, knownLocation = GeoPoint(50.95, 6.96))!!
        assertEquals(50.95, query.from.lat, 0.0001)
        assertFalse(vm.form.value.locating)
    }

    @Test
    fun `Schnellsuche ohne Standort behaelt das Ziel und zeigt den Hinweis`() = runTest(main.dispatcher) {
        location.permission = false
        val vm = viewModel()
        assertNull(vm.quickSearch(EHRENFELD))
        assertEquals(EHRENFELD, vm.form.value.to)
        assertNull(vm.form.value.from)
        assertTrue(vm.form.value.locationError)
    }

    @Test
    fun `Ortsauswahl zeigt Haltestellen in der Naehe, naechste zuerst`() = runTest(main.dispatcher) {
        location.location = GeoPoint(50.93577, 6.947732) // am Neumarkt
        val vm = viewModel()
        vm.openPicker(PlaceField.FROM)
        assertEquals(NearbyPlaces.Loading, vm.form.value.picker?.nearby)
        runCurrent()

        val loaded = vm.form.value.picker?.nearby as NearbyPlaces.Loaded
        assertEquals(listOf("Köln Neumarkt", "Köln Poststr."), loaded.places.map { it.place.name })
        assertEquals(Place.Kind.STOP, loaded.places.first().place.kind)
        assertTrue(loaded.places.first().distanceMeters < 1.0)

        vm.selectPlace(loaded.places.first().place)
        assertEquals("de-DELFI_de:05315:11111:1:11", vm.form.value.from?.stopId)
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
