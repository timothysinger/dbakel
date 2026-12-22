package de.cologne.navigator.feature.home

import de.cologne.navigator.core.data.LineRepository
import de.cologne.navigator.core.data.LocationProvider
import de.cologne.navigator.core.data.StopMapRepository
import de.cologne.navigator.core.data.StopRepository
import de.cologne.navigator.core.model.GeoBounds
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.MapStop
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.LineDirection
import de.cologne.navigator.core.model.LineStop
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.TransitLine
import de.cologne.navigator.core.model.TransportMode
import de.cologne.navigator.feature.home.picker.StopPickerViewModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class StopPickerViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val neumarkt = LineStop("Köln Neumarkt", 50.9357, 6.9477)
    private val rudolfplatz = LineStop("Köln Rudolfplatz", 50.9365, 6.9395)
    private val hohenlind = LineStop("Köln Hohenlind", 50.925, 6.905)
    private val tram18 = TransitLine(Line("18", TransportMode.TRAM), listOf(LineDirection("A", listOf(neumarkt, rudolfplatz))))
    private val tram1 = TransitLine(Line("1", TransportMode.TRAM), listOf(LineDirection("B", listOf(rudolfplatz, neumarkt))))
    private val bus136 = TransitLine(Line("136", TransportMode.BUS), listOf(LineDirection("C", listOf(neumarkt, hohenlind))))

    private var resolved: Stop? = Stop("de-DELFI_neumarkt", "Köln Neumarkt (Transitous)", 50.9357, 6.9477)
    private val repo = object : LineRepository {
        override suspend fun lines() = listOf(tram1, tram18, bus136)
        override suspend fun line(id: String) = null
        override suspend fun linesAt(stopName: String) = emptyList<TransitLine>()
        override suspend fun liveTrip(line: TransitLine, direction: LineDirection): Leg.Transit? = null
        override suspend fun resolveStop(stop: LineStop): Stop? = if (offline) error("offline") else resolved
        override suspend fun trip(tripId: String): Leg.Transit? = null
    }
    private var offline = false
    private val remembered = mutableListOf<Stop>()
    private val stopSearch = object : StopRepository {
        override suspend fun search(query: String) = emptyList<Stop>()
        override suspend fun nearby(point: GeoPoint) = emptyList<Stop>()
        override suspend fun remember(stop: Stop) { remembered += stop }
    }
    private var permission = true
    private val location = object : LocationProvider {
        override fun hasPermission() = permission
        override suspend fun currentLocation() = if (permission) GeoPoint(50.94, 6.95) else null
    }

    private val requests = mutableListOf<Boolean>()
    private val stopMap = object : StopMapRepository {
        val all = listOf(
            MapStop("Köln Neumarkt", neumarkt.location, listOf(tram1.line, tram18.line, bus136.line)),
            MapStop("Köln Hohenlind", hohenlind.location, listOf(bus136.line)),
        )
        override suspend fun stops(bounds: GeoBounds, withBus: Boolean): List<MapStop> {
            requests += withBus
            return all.filter { it.location in bounds && (withBus || it.rail) }
        }
    }
    private val cologne = GeoBounds(50.90, 6.90, 50.96, 6.98)

    private fun viewModel() = StopPickerViewModel(repo, stopMap, location, stopSearch).apply { onViewportChange(cologne, 13.0) }

    @Test
    fun `Bushalte erst beim Hineinzoomen, nachgeladen wird nur bei Bedarf`() = runTest(main.dispatcher) {
        val vm = StopPickerViewModel(repo, stopMap, location, stopSearch)
        assertTrue(vm.state.value.stops.isEmpty())
        assertEquals(listOf("1", "18"), vm.state.value.railLines.map { it.line.name })
        assertEquals(GeoPoint(50.94, 6.95), vm.state.value.here)
        assertTrue(vm.state.value.locationKnown)

        vm.onViewportChange(cologne, 11.0)
        assertEquals(listOf("Köln Neumarkt"), vm.state.value.stops.map { it.name })
        vm.onViewportChange(cologne, 12.0)
        assertEquals(listOf("Köln Neumarkt", "Köln Hohenlind"), vm.state.value.stops.map { it.name })

        // Etwas verschoben (im Rand): nichts Neues; weit weg: neu geladen
        vm.onViewportChange(GeoBounds(50.91, 6.91, 50.97, 6.99), 12.5)
        assertEquals(listOf(false, true), requests)
        vm.onViewportChange(GeoBounds(52.50, 13.35, 52.54, 13.43), 12.5)
        assertEquals(3, requests.size)
        assertTrue(vm.state.value.stops.isEmpty())
    }

    @Test
    fun `Auswahl bestaetigen nutzt die Transitous-Haltestelle mit dem Namen aus dem Fahrplan`() = runTest(main.dispatcher) {
        val vm = viewModel()
        assertNull(vm.confirm())
        vm.select(vm.state.value.stops.first { it.name == "Köln Neumarkt" })
        val place = vm.confirm()!!
        assertEquals("de-DELFI_neumarkt", place.stopId)
        assertEquals("Köln Neumarkt", place.name)
        assertFalse(vm.state.value.confirming)
    }

    @Test
    fun `ohne passende Haltestelle wird zu den Koordinaten gesucht`() = runTest(main.dispatcher) {
        resolved = null
        val vm = viewModel()
        vm.select(vm.state.value.stops.first { it.name == "Köln Hohenlind" })
        val place = vm.confirm()!!
        assertNull(place.stopId)
        assertEquals(Place.Kind.ADDRESS, place.kind)
        assertEquals(50.925, place.lat, 1e-9)
        assertEquals("Köln Hohenlind", place.name)
    }

    @Test
    fun `fuer die Abfahrtstafel braucht es eine Transitous-Haltestelle, sonst steht der Grund da`() = runTest(main.dispatcher) {
        val vm = viewModel()
        assertNull(vm.confirmStop())
        vm.select(vm.state.value.stops.first { it.name == "Köln Neumarkt" })
        val stop = vm.confirmStop()!!
        assertEquals("de-DELFI_neumarkt", stop.id)
        assertEquals("Köln Neumarkt", stop.name)
        assertEquals(listOf(stop), remembered)
        assertNull(vm.state.value.error)

        resolved = null
        assertNull(vm.confirmStop())
        val notFound = vm.state.value.error!!
        offline = true
        assertNull(vm.confirmStop())
        assertTrue(vm.state.value.error!! != notFound)
        assertFalse(vm.state.value.confirming)
        // Andere Auswahl: Hinweis verschwindet
        vm.select(null)
        assertNull(vm.state.value.error)
        assertEquals(1, remembered.size)
    }

    @Test
    fun `ohne Standortfreigabe bekannt, dass es keinen gibt`() = runTest(main.dispatcher) {
        permission = false
        val vm = viewModel()
        assertNull(vm.state.value.here)
        assertTrue(vm.state.value.locationKnown)
    }
}
