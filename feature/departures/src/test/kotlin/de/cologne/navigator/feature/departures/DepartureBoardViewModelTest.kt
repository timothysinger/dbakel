package de.cologne.navigator.feature.departures

import androidx.lifecycle.SavedStateHandle
import de.cologne.navigator.core.data.AlertRepository
import de.cologne.navigator.core.data.AlertsSnapshot
import de.cologne.navigator.core.model.AlertSource
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.ServiceAlert
import de.cologne.navigator.core.model.TransportMode
import de.cologne.navigator.feature.departures.board.DepartureBoardViewModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

class DepartureBoardViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val departures = FakeDepartureRepository()
    private val favorites = FakeFavoriteStopsRepository()
    private val clock = FixedClock()

    private fun viewModel(extra: Map<String, Any?> = emptyMap()) = DepartureBoardViewModel(
        SavedStateHandle(
            mapOf("stopId" to NEUMARKT.id, "name" to NEUMARKT.name, "lat" to NEUMARKT.lat, "lon" to NEUMARKT.lon) + extra,
        ),
        departures,
        favorites,
        clock,
        object : AlertRepository {
            val list = listOf(ServiceAlert("a", AlertSource.KVB, listOf(Line("18", TransportMode.TRAM)), "Störung", ""))
            override suspend fun alerts(forceRefresh: Boolean) = AlertsSnapshot(list, NOW)
            override suspend fun alertsFor(lineId: String) = list
        },
        location,
    )

    private val location = FakeLocationProvider()

    @Test
    fun `Verbindung hierher vom aktuellen Standort, ohne Standort Hinweis`() = runTest {
        val vm = viewModel()
        assertEquals(null, vm.routeHere())
        assertTrue(vm.state.value.locationError)

        location.permission = true
        location.location = de.cologne.navigator.core.model.GeoPoint(50.94, 6.95)
        val query = vm.routeHere()!!
        assertEquals(de.cologne.navigator.core.model.Place.Kind.CURRENT_LOCATION, query.from.kind)
        assertEquals(NEUMARKT.id, query.to.stopId)
        assertEquals(null, query.time)
        assertFalse(vm.state.value.locationError)
    }

    private val tram = departure("18", TransportMode.TRAM, inMinutes = 2, delay = 3)
    private val bus = departure("136", TransportMode.BUS, inMinutes = 5)

    @Test
    fun `aus dem Fahrtverlauf Abfahrten ab der Zeit der Fahrt, Fahrt hervorgehoben, Jetzt wechselt zurueck`() = runTest {
        // Fahrt kommt um +40 an; eine andere Abfahrt kurz davor darf nicht erscheinen, eine danach schon
        val own = departure("4", TransportMode.TRAM, inMinutes = 40)
        val before = departure("13", TransportMode.TRAM, inMinutes = 38, delay = 1)
        val after = departure("18", TransportMode.TRAM, inMinutes = 42)
        departures.departures = listOf(before, own, after)
        val at = NOW + 40.minutes
        val vm = viewModel(mapOf("timeIso" to at.toString(), "highlightTripId" to own.tripId))
        vm.refresh()
        assertEquals(listOf(own, after), vm.state.value.departures)
        assertEquals(at, vm.state.value.atTime)
        assertEquals(own.tripId, vm.state.value.highlightTripId)
        assertEquals(at - 2.minutes, departures.lastTime)

        departures.departures = listOf(tram, bus)
        vm.showNow()
        assertEquals(null, vm.state.value.atTime)
        assertEquals(null, vm.state.value.highlightTripId)
        assertEquals(null, departures.lastTime)
        assertEquals(listOf(tram, bus), vm.state.value.departures)
    }

    @Test
    fun `laedt Abfahrten und merkt sich den Zeitpunkt`() = runTest {
        departures.departures = listOf(tram, bus)
        val vm = viewModel()
        assertTrue(vm.state.value.isLoading)
        assertEquals("Köln Neumarkt", vm.state.value.stop.name)

        vm.refresh()

        val state = vm.state.value
        assertFalse(state.isLoading)
        assertEquals(listOf(tram, bus), state.visibleDepartures)
        assertEquals(clock.now, state.lastUpdated)
        assertEquals(listOf(TransportMode.TRAM, TransportMode.BUS), state.availableModes)
    }

    @Test
    fun `bei Fehler bleiben die alten Daten sichtbar`() = runTest {
        departures.departures = listOf(tram)
        val vm = viewModel()
        vm.refresh()
        val firstUpdate = vm.state.value.lastUpdated

        departures.fail = true
        clock.now += 1.minutes
        vm.refresh(userInitiated = true)

        val state = vm.state.value
        assertTrue(state.hasError)
        assertFalse(state.isRefreshing)
        assertEquals(listOf(tram), state.departures)
        assertEquals(firstUpdate, state.lastUpdated)

        departures.fail = false
        vm.refresh()
        assertFalse(vm.state.value.hasError)
    }

    @Test
    fun `Filter nach Verkehrsmittel`() = runTest {
        departures.departures = listOf(tram, bus)
        val vm = viewModel()
        vm.refresh()

        vm.toggleMode(TransportMode.BUS)
        assertEquals(listOf(bus), vm.state.value.visibleDepartures)

        vm.toggleMode(TransportMode.TRAM)
        assertEquals(listOf(tram, bus), vm.state.value.visibleDepartures)

        vm.toggleMode(TransportMode.BUS)
        vm.toggleMode(TransportMode.TRAM)
        assertEquals("ohne Auswahl alles", listOf(tram, bus), vm.state.value.visibleDepartures)
    }

    @Test
    fun `Linien mit Meldung sind markiert`() = runTest {
        assertEquals(setOf("TRAM:18"), viewModel().state.value.linesWithAlerts)
    }

    @Test
    fun `Favorit an- und abwaehlen`() = runTest {
        val vm = viewModel()
        assertFalse(vm.state.value.isFavorite)

        vm.toggleFavorite()
        assertTrue(vm.state.value.isFavorite)
        assertEquals(listOf(NEUMARKT.id), favorites.favorites.value.map { it.id })

        vm.toggleFavorite()
        assertFalse(vm.state.value.isFavorite)
    }
}
