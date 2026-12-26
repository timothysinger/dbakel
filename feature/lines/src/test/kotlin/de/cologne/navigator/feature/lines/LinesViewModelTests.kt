package de.cologne.navigator.feature.lines

import androidx.lifecycle.SavedStateHandle
import de.cologne.navigator.core.data.AlertRepository
import de.cologne.navigator.core.data.AlertsSnapshot
import de.cologne.navigator.core.data.LineRepository
import kotlinx.coroutines.flow.MutableStateFlow
import de.cologne.navigator.core.model.ThemeMode
import de.cologne.navigator.core.model.AppSettings
import de.cologne.navigator.core.data.SettingsRepository
import de.cologne.navigator.core.model.AlertSource
import de.cologne.navigator.core.model.ServiceAlert
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.model.LegStop
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.LineDirection
import de.cologne.navigator.core.model.LineStop
import de.cologne.navigator.core.model.Region
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.TransitLine
import de.cologne.navigator.core.model.TransportMode
import de.cologne.navigator.feature.lines.detail.Geometry
import de.cologne.navigator.feature.lines.detail.LineDetailEvent
import de.cologne.navigator.feature.lines.detail.LineDetailViewModel
import de.cologne.navigator.feature.lines.overview.LinesView
import de.cologne.navigator.feature.lines.overview.LinesViewModel
import de.cologne.navigator.feature.lines.trip.TripViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private fun stop(name: String, lat: Double = 50.9, lon: Double = 6.9) = LineStop(name, lat, lon)

private val L18 = TransitLine(
    Line("18", TransportMode.TRAM, 0xFF85D1F5),
    listOf(
        LineDirection("Köln Klettenbergpark", listOf(stop("Köln Thielenbruch"), stop("Köln Neumarkt"), stop("Köln Klettenbergpark"))),
        LineDirection("Köln Thielenbruch", listOf(stop("Köln Klettenbergpark"), stop("Köln Neumarkt"), stop("Köln Thielenbruch"))),
    ),
)
private val L1 = TransitLine(
    Line("1", TransportMode.TRAM, 0xFFE1081C),
    listOf(LineDirection("Köln Weiden West", listOf(stop("Bensberg"), stop("Köln Neumarkt"), stop("Köln Weiden West")))),
)
private val S12 = TransitLine(Line("S12", TransportMode.SUBURBAN), listOf(LineDirection("Hennef Bf", listOf(stop("Horrem"), stop("Köln Ehrenfeld Bf"), stop("Hennef Bf")))))
private val B136 = TransitLine(Line("136", TransportMode.BUS), listOf(LineDirection("Köln Hohenlind", listOf(stop("Köln Neumarkt"), stop("Köln Hohenlind")))))

private fun liveLeg(line: Line): Leg.Transit {
    val t = Instant.parse("2026-11-28T20:00:00Z")
    val s = { n: String -> LegStop(n, null, 50.9, 6.9, t, t, null) }
    return Leg.Transit(s("Köln Thielenbruch"), s("Köln Klettenbergpark"), t, t, listOf(GeoPoint(50.9, 6.9), GeoPoint(50.95, 7.0), GeoPoint(51.0, 7.1)), t, t, line, "Köln Klettenbergpark", "trip-1", emptyList(), true, false)
}

private class FakeLineRepository : LineRepository {
    val all = listOf(L1, L18, S12, B136)
    var live: Leg.Transit? = null
    var resolved: Stop? = Stop("de-DELFI_x", "Köln Neumarkt", 50.93, 6.94)
    val liveRequests = mutableListOf<String>()
    override suspend fun lines() = all
    override suspend fun line(id: String) = all.firstOrNull { it.id == id }
    override suspend fun linesAt(stopName: String) = all.filter { l -> l.directions.any { d -> d.stops.any { it.name == stopName } } }
    override suspend fun liveTrip(line: TransitLine, direction: LineDirection): Leg.Transit? {
        liveRequests += direction.headsign
        return live
    }
    override suspend fun resolveStop(stop: LineStop) = resolved
    override suspend fun trip(tripId: String) = if (tripId == "trip-1") liveLeg(L18.line) else null
    override suspend fun regions() = listOf(
        Region("vrs", "Rhein-Sieg (VRS)", "NW", center = GeoPoint(50.9, 7.0)),
        Region("vbb", "Berlin-Brandenburg (VBB)", "BE", center = GeoPoint(52.5, 13.4)),
    )

    /** Linien von „vbb“; solange `null`, laden sie noch. */
    val berlin = MutableStateFlow<List<TransitLine>?>(listOf(B136))
    var region: () -> String = { "vrs" }
    override val currentLines get() = if (region() == "vbb") berlin.filterNotNull() else flowOf(all)
    val refreshed = mutableListOf<Set<String>>()
    override suspend fun refreshShapes(lines: List<TransitLine>, onProgress: (done: Int, total: Int) -> Unit): Int {
        refreshed += lines.map { it.id }.toSet()
        onProgress(0, lines.size)
        return 0
    }
}

private class FakeAlertRepository : AlertRepository {
    val alerts = listOf(ServiceAlert("a1", AlertSource.KVB, listOf(Line("18", TransportMode.TRAM)), "Störung Linie 18", "Busse fahren."))
    override suspend fun alerts(forceRefresh: Boolean) = AlertsSnapshot(alerts, Instant.parse("2026-11-29T08:00:00Z"))
    override suspend fun alertsFor(lineId: String) = alerts.filter { a -> a.lines.any { it.key == lineId } }
}

@OptIn(ExperimentalCoroutinesApi::class)
class LinesViewModelTests {

    private val repo = FakeLineRepository()
    private val alertRepo = FakeAlertRepository()
    private val settings = object : SettingsRepository {
        val state = MutableStateFlow(AppSettings())
        override val settings = state
        override suspend fun setThemeMode(mode: ThemeMode) { state.value = state.value.copy(themeMode = mode) }
        override suspend fun setMapLines(lineIds: Set<String>) { state.value = state.value.copy(mapLines = lineIds) }
        override suspend fun setReminderLeadMinutes(minutes: Int) { state.value = state.value.copy(reminderLeadMinutes = minutes) }
        override suspend fun setHome(point: de.cologne.navigator.core.model.GeoPoint?) { state.value = state.value.copy(home = point) }
        override suspend fun setPreciseShapes(region: String, enabled: Boolean) {
            val s = state.value
            state.value = s.copy(preciseShapeRegions = if (enabled) s.preciseShapeRegions + region else s.preciseShapeRegions - region)
        }
    }

    @Test
    fun `genaue Verlaeufe nur mit Schalter und offener Karte, fuer die eingeblendeten Linien`() = runTest {
        val vm = LinesViewModel(repo, alertRepo, settings)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        assertEquals("Rhein-Sieg (VRS)", vm.state.value.regionName)

        vm.setView(LinesView.MAP)
        assertTrue("Schalter aus: nichts laden", repo.refreshed.isEmpty())

        vm.setPreciseShapes(true)
        assertTrue(vm.state.value.preciseShapes)
        assertEquals(listOf(setOf("TRAM:1", "TRAM:18")), repo.refreshed)

        // Liste statt Karte: nichts Neues; zurück zur Karte mit anderer Auswahl lädt deren Linien
        vm.setView(LinesView.LIST)
        vm.toggleLine("SUBURBAN:S12")
        vm.setView(LinesView.MAP)
        assertEquals(setOf("TRAM:1", "TRAM:18", "SUBURBAN:S12"), repo.refreshed.last())
    }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @Test
    fun `Linienkarte zeigt anfangs alle Stadtbahnen, Auswahl wird gespeichert`() = runTest {
        val vm = LinesViewModel(repo, alertRepo, settings)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        assertEquals(setOf("TRAM:1", "TRAM:18"), vm.state.value.visibleOnMap)
        assertTrue(vm.state.value.allVisible(TransportMode.TRAM))

        vm.toggleLine("TRAM:18")
        assertEquals(setOf("TRAM:1"), vm.state.value.visibleOnMap)
        assertEquals(setOf("TRAM:1"), settings.state.value.mapLines)

        // Schnelleinstellung Busse: einblenden, beim zweiten Tippen wieder aus
        vm.toggleMode(TransportMode.BUS)
        assertEquals(setOf("TRAM:1", "BUS:136"), vm.state.value.visibleOnMap)
        assertTrue(vm.state.value.allVisible(TransportMode.BUS))
        vm.toggleMode(TransportMode.BUS)
        assertEquals(setOf("TRAM:1"), vm.state.value.visibleOnMap)

        // Stadtbahnen nicht alle sichtbar: Tippen blendet alle ein
        vm.toggleMode(TransportMode.TRAM)
        assertEquals(setOf("TRAM:1", "TRAM:18"), vm.state.value.visibleOnMap)

        vm.showAllLines()
        assertEquals(setOf("TRAM:1", "TRAM:18", "SUBURBAN:S12", "BUS:136"), vm.state.value.visibleOnMap)
        vm.hideAllLines()
        assertTrue(vm.state.value.visibleOnMap.isEmpty())

    }

    @Test
    fun `Karte ist die Standardansicht, KVB-Meldungen nur im VRS`() = runTest {
        val vm = LinesViewModel(repo, alertRepo, settings)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        assertEquals(LinesView.MAP, vm.state.value.view)
        assertEquals(listOf(LinesView.MAP, LinesView.LIST, LinesView.ALERTS), LinesView.entries)
        assertTrue(vm.state.value.showKvbAlerts)
        assertEquals(setOf("TRAM:18"), vm.state.value.linesWithAlerts)

        vm.setView(LinesView.ALERTS)
        assertEquals(LinesView.ALERTS, vm.state.value.view)

        settings.state.value = settings.state.value.copy(region = "vbb")
        assertEquals(false, vm.state.value.showKvbAlerts)
        assertTrue(vm.state.value.linesWithAlerts.isEmpty())
        // Auf Wunsch (oder über den Hinweis auf dem Startscreen) trotzdem
        vm.showKvbAlerts()
        assertEquals(LinesView.ALERTS, vm.state.value.view)
        assertTrue(vm.state.value.showKvbAlerts)
    }

    @Test
    fun `Regionswechsel laedt die Linien neu, nie mit denen der alten Region`() = runTest {
        repo.region = { settings.state.value.region }
        repo.berlin.value = null
        val vm = LinesViewModel(repo, alertRepo, settings)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        assertEquals("vrs", vm.state.value.regionId)
        assertEquals(GeoPoint(50.9, 7.0), vm.state.value.regionCenter)

        settings.state.value = settings.state.value.copy(region = "vbb")
        assertTrue("bis die neuen Linien da sind", vm.state.value.isLoading)
        assertTrue(vm.state.value.allGroups.isEmpty())

        repo.berlin.value = listOf(B136)
        val s = vm.state.value
        assertEquals("vbb", s.regionId)
        assertEquals("Berlin-Brandenburg (VBB)", s.regionName)
        assertEquals(GeoPoint(52.5, 13.4), s.regionCenter)
        assertEquals(listOf("BUS:136"), s.allGroups.flatMap { it.lines }.map { it.id })
    }

    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `Uebersicht gruppiert nach Stadtbahn, S-Bahn, Bus`() = runTest {
        val vm = LinesViewModel(repo, alertRepo, settings)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        val s = vm.state.value
        assertEquals(listOf(TransportMode.TRAM, TransportMode.SUBURBAN, TransportMode.BUS), s.groups.map { it.mode })
        assertEquals(listOf("1", "18"), s.groups.first().lines.map { it.line.name })
    }

    @Test
    fun `U-, Stadt- und Strassenbahnen sind eigene Gruppen und anfangs alle auf der Karte`() = runTest {
        fun line(name: String, mode: TransportMode) = TransitLine(Line(name, mode), listOf(LineDirection("B", listOf(stop("A"), stop("B")))))
        repo.berlin.value = listOf(line("M10", TransportMode.TRAM), line("U8", TransportMode.SUBWAY), line("S7", TransportMode.SUBURBAN))
        repo.region = { "vbb" }
        settings.state.value = AppSettings(region = "vbb")
        val vm = LinesViewModel(repo, alertRepo, settings)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        val s = vm.state.value
        assertEquals(listOf(TransportMode.SUBWAY, TransportMode.TRAM, TransportMode.SUBURBAN), s.groups.map { it.mode })
        assertEquals(setOf("TRAM:U8", "TRAM:M10"), s.visibleOnMap)
    }

    @Test
    fun `Uebersicht markiert Linien mit Meldung, Detail zeigt sie`() = runTest {
        val vm = LinesViewModel(repo, alertRepo, settings)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        assertEquals(setOf("TRAM:18"), vm.state.value.linesWithAlerts)
        assertEquals(listOf("Störung Linie 18"), detail().state.value.alerts.map { it.title })
        assertTrue(detail(L1.id).state.value.alerts.isEmpty())
    }

    @Test
    fun `Suche nach Nummer und nach Halt`() = runTest {
        val vm = LinesViewModel(repo, alertRepo, settings)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        vm.onQueryChange("s12")
        assertEquals(listOf("S12"), vm.state.value.groups.flatMap { it.lines }.map { it.line.name })
        vm.onQueryChange("1")
        assertEquals(listOf("1", "18", "136"), vm.state.value.groups.flatMap { it.lines }.map { it.line.name })
        vm.onQueryChange("Ehrenfeld")
        assertEquals(listOf("S12"), vm.state.value.groups.flatMap { it.lines }.map { it.line.name })
    }

    private fun detail(id: String = L18.id) = LineDetailViewModel(SavedStateHandle(mapOf("lineId" to id)), repo, alertRepo)

    @Test
    fun `Detail ohne aktuelle Fahrt zeigt gerade Verbindungen und Umsteigelinien`() = runTest {
        val vm = detail()
        val s = vm.state.value
        assertEquals(L18, s.line)
        assertEquals(Geometry.Straight, s.geometry)
        assertEquals(setOf("1", "136"), s.transfers.getValue("Köln Neumarkt").map { it.line.name }.toSet())
        assertTrue(s.transfers.getValue("Köln Thielenbruch").isEmpty())
    }

    @Test
    fun `Richtung wechseln laedt die Geometrie neu`() = runTest {
        repo.live = liveLeg(L18.line)
        val vm = detail()
        assertTrue(vm.state.value.geometry is Geometry.Live)
        vm.selectDirection(1)
        assertEquals("Köln Thielenbruch", vm.state.value.direction?.headsign)
        assertEquals(listOf("Köln Klettenbergpark", "Köln Thielenbruch"), repo.liveRequests)
        vm.selectDirection(1)
        assertEquals("gleiche Richtung lädt nicht erneut", 2, repo.liveRequests.size)
    }

    @Test
    fun `unbekannte Linie`() = runTest {
        assertTrue(detail("TRAM:99").state.value.notFound)
    }

    @Test
    fun `Halt antippen oeffnet Abfahrten oder meldet Fehler`() = runTest {
        val vm = detail()
        val first = async(UnconfinedTestDispatcher(testScheduler)) { vm.events.first() }
        vm.openStop(stop("Köln Neumarkt"))
        assertEquals(LineDetailEvent.OpenStop(repo.resolved!!), first.await())
        assertNull(vm.state.value.resolvingStop)

        repo.resolved = null
        val second = async(UnconfinedTestDispatcher(testScheduler)) { vm.events.first() }
        vm.openStop(stop("Köln Neumarkt"))
        assertEquals(LineDetailEvent.StopNotFound("Köln Neumarkt"), second.await())
    }

    @Test
    fun `Fahrtverlauf mit Verweis auf die Linie`() = runTest {
        val vm = TripViewModel(SavedStateHandle(mapOf("tripId" to "trip-1")), repo)
        val s = vm.state.value
        assertEquals("18", s.trip?.line?.name)
        assertEquals("TRAM:18", s.lineId)

        val missing = TripViewModel(SavedStateHandle(mapOf("tripId" to "weg")), repo)
        assertTrue(missing.state.value.hasError)
    }
}
