package de.cologne.navigator.feature.home

import de.cologne.navigator.core.data.LineRepository
import de.cologne.navigator.core.data.LocationProvider
import de.cologne.navigator.core.model.GeoPoint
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
        override suspend fun resolveStop(stop: LineStop): Stop? = resolved
        override suspend fun trip(tripId: String): Leg.Transit? = null
    }
    private var permission = true
    private val location = object : LocationProvider {
        override fun hasPermission() = permission
        override suspend fun currentLocation() = if (permission) GeoPoint(50.94, 6.95) else null
    }

    @Test
    fun `Halte aus den Liniendaten, jeder einmal mit seinen Linien`() = runTest(main.dispatcher) {
        val vm = StopPickerViewModel(repo, location)
        val stops = vm.state.value.stops.associateBy { it.name }
        assertEquals(setOf("Köln Neumarkt", "Köln Rudolfplatz", "Köln Hohenlind"), stops.keys)
        assertEquals(listOf("1", "18", "136"), stops.getValue("Köln Neumarkt").lines.map { it.name })
        assertTrue(stops.getValue("Köln Neumarkt").rail)
        assertFalse("nur Bus", stops.getValue("Köln Hohenlind").rail)
        assertEquals(listOf("1", "18"), vm.state.value.railLines.map { it.line.name })
        assertEquals(GeoPoint(50.94, 6.95), vm.state.value.here)
        assertTrue(vm.state.value.locationKnown)
    }

    @Test
    fun `Auswahl bestaetigen nutzt die Transitous-Haltestelle mit dem Namen aus dem Fahrplan`() = runTest(main.dispatcher) {
        val vm = StopPickerViewModel(repo, location)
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
        val vm = StopPickerViewModel(repo, location)
        vm.select(vm.state.value.stops.first { it.name == "Köln Hohenlind" })
        val place = vm.confirm()!!
        assertNull(place.stopId)
        assertEquals(Place.Kind.ADDRESS, place.kind)
        assertEquals(50.925, place.lat, 1e-9)
        assertEquals("Köln Hohenlind", place.name)
    }

    @Test
    fun `ohne Standortfreigabe ganz Koeln`() = runTest(main.dispatcher) {
        permission = false
        val vm = StopPickerViewModel(repo, location)
        assertNull(vm.state.value.here)
        assertTrue(vm.state.value.locationKnown)
    }
}
