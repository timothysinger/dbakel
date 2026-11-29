package de.cologne.navigator.feature.departures

import de.cologne.navigator.feature.departures.search.NearbyState
import de.cologne.navigator.feature.departures.search.SearchState
import de.cologne.navigator.feature.departures.search.StopSearchViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StopSearchViewModelTest {

    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val stops = FakeStopRepository()
    private val location = FakeLocationProvider()
    private val favorites = FakeFavoriteStopsRepository()

    private fun viewModel() = StopSearchViewModel(stops, location, favorites)

    @Test
    fun `sucht erst nach kurzer Pause und nur ab zwei Zeichen`() = runTest(main.dispatcher) {
        val vm = viewModel()
        backgroundScope.launch { vm.search.collect {} }

        vm.onQueryChange("N")
        advanceTimeBy(500); runCurrent()
        assertEquals(SearchState.Idle, vm.search.value)
        assertTrue(stops.queries.isEmpty())

        vm.onQueryChange("Ne")
        vm.onQueryChange("Neu")
        vm.onQueryChange("Neumarkt")
        advanceTimeBy(200); runCurrent()
        assertTrue("noch innerhalb der Pause", stops.queries.isEmpty())

        advanceTimeBy(200); runCurrent()
        assertEquals(listOf("Neumarkt"), stops.queries)
        assertEquals(SearchState.Results(listOf(NEUMARKT)), vm.search.value)
    }

    @Test
    fun `Fehler bei der Suche wird angezeigt`() = runTest(main.dispatcher) {
        stops.fail = true
        val vm = viewModel()
        backgroundScope.launch { vm.search.collect {} }

        vm.onQueryChange("Neumarkt")
        advanceTimeBy(400); runCurrent()
        assertEquals(SearchState.Error, vm.search.value)

        // „Erneut versuchen“ startet dieselbe Suche noch einmal
        stops.fail = false
        vm.retrySearch()
        advanceTimeBy(400); runCurrent()
        assertEquals(SearchState.Results(listOf(NEUMARKT)), vm.search.value)
        assertEquals(listOf("Neumarkt", "Neumarkt"), stops.queries)
    }

    @Test
    fun `ohne Berechtigung kein Standort`() = runTest(main.dispatcher) {
        val vm = viewModel()
        runCurrent()
        assertEquals(NearbyState.NoPermission, vm.nearby.value)
    }

    @Test
    fun `Haltestellen in der Naehe nach Entfernung sortiert`() = runTest(main.dispatcher) {
        location.permission = true
        location.location = NEUMARKT.let { de.cologne.navigator.core.model.GeoPoint(it.lat, it.lon) }
        val vm = viewModel()
        runCurrent()

        val loaded = vm.nearby.value as NearbyState.Loaded
        assertEquals(listOf(NEUMARKT, POSTSTR), loaded.stops.map { it.stop })
        assertTrue(loaded.stops.first().distanceMeters < 1.0)
    }

    @Test
    fun `Standort nicht ermittelbar`() = runTest(main.dispatcher) {
        location.permission = true
        location.location = null
        val vm = viewModel()
        runCurrent()
        assertEquals(NearbyState.Unavailable, vm.nearby.value)
    }
}
