package de.cologne.navigator.feature.settings

import de.cologne.navigator.core.data.FavoriteStopsRepository
import de.cologne.navigator.core.data.SavedSearchRepository
import de.cologne.navigator.core.data.SettingsRepository
import de.cologne.navigator.core.model.AppSettings
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.Route
import de.cologne.navigator.core.model.SavedSearch
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private val settingsState = MutableStateFlow(AppSettings())
    private val saved = MutableStateFlow<List<SavedSearch>>(emptyList())
    private val recent = MutableStateFlow<List<Route>>(emptyList())
    private val favorites = MutableStateFlow<List<Stop>>(emptyList())

    private val settings = object : SettingsRepository {
        override val settings = settingsState
        override suspend fun setThemeMode(mode: ThemeMode) { settingsState.value = settingsState.value.copy(themeMode = mode) }
        override suspend fun setMapLines(lineIds: Set<String>) { settingsState.value = settingsState.value.copy(mapLines = lineIds) }
        override suspend fun setReminderLeadMinutes(minutes: Int) { settingsState.value = settingsState.value.copy(reminderLeadMinutes = minutes) }
        override suspend fun setHome(point: de.cologne.navigator.core.model.GeoPoint?) { settingsState.value = settingsState.value.copy(home = point) }
    }
    private val savedRepo = object : SavedSearchRepository {
        override fun observeSaved() = saved
        override suspend fun save(name: String, route: Route) = 0L
        override suspend fun rename(id: Long, name: String) { saved.value = saved.value.map { if (it.id == id) it.copy(name = name) else it } }
        override suspend fun delete(id: Long) { saved.value = saved.value.filterNot { it.id == id } }
        override suspend fun reorder(ids: List<Long>) { saved.value = ids.map { id -> saved.value.first { it.id == id } } }
        override fun observeRecent(limit: Int) = recent.map { it.take(limit) }
        override suspend fun addRecent(route: Route) = Unit
        override suspend fun clearRecent() { recent.value = emptyList() }
    }
    private val favoritesRepo = object : FavoriteStopsRepository {
        override fun observeFavorites() = favorites
        override fun observeIsFavorite(stopId: String) = favorites.map { l -> l.any { it.id == stopId } }
        override suspend fun add(stop: Stop) = Unit
        override suspend fun remove(stopId: String) { favorites.value = favorites.value.filterNot { it.id == stopId } }
        override suspend fun rename(stopId: String, name: String) { favorites.value = favorites.value.map { if (it.id == stopId) it.copy(name = name) else it } }
        override suspend fun reorder(stopIds: List<String>) { favorites.value = stopIds.map { id -> favorites.value.first { it.id == id } } }
    }

    private val a = Place("A", 50.0, 6.0, stopId = "a")
    private val b = Place("B", 50.1, 6.1, stopId = "b")

    private val linesRepo = object : de.cologne.navigator.core.data.LineRepository {
        override suspend fun lines() = emptyList<de.cologne.navigator.core.model.TransitLine>()
        override suspend fun regions() = listOf(de.cologne.navigator.core.model.Region("vrs", "Rhein-Sieg (VRS)", "NW"))
        override suspend fun line(id: String) = null
        override suspend fun linesAt(stopName: String) = emptyList<de.cologne.navigator.core.model.TransitLine>()
        override suspend fun liveTrip(line: de.cologne.navigator.core.model.TransitLine, direction: de.cologne.navigator.core.model.LineDirection) = null
        override suspend fun resolveStop(stop: de.cologne.navigator.core.model.LineStop) = null
        override suspend fun trip(tripId: String) = null
    }

    private fun viewModel() = SettingsViewModel(settings, savedRepo, favoritesRepo, linesRepo)

    /** `stateIn(WhileSubscribed)` braucht einen Abonnenten. */
    private fun kotlinx.coroutines.test.TestScope.subscribe(vm: SettingsViewModel) =
        backgroundScope.launch(dispatcher) { vm.state.collect {} }

    @Test
    fun `Design wird gespeichert`() = runTest(dispatcher) {
        val vm = viewModel()
        subscribe(vm)
        vm.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, vm.state.value.settings.themeMode)
    }

    @Test
    fun `Vorlauf der Erinnerung fuer Meine Fahrten, Standard 5 min`() = runTest(dispatcher) {
        val vm = viewModel()
        subscribe(vm)
        assertEquals(5, vm.state.value.settings.reminderLeadMinutes)
        vm.setReminderLead(10)
        assertEquals(10, vm.state.value.settings.reminderLeadMinutes)
    }

    @Test
    fun `gespeicherte Suchen sortieren, umbenennen und loeschen`() = runTest(dispatcher) {
        saved.value = listOf(SavedSearch(1, "Eins", Route(a, b)), SavedSearch(2, "Zwei", Route(b, a)), SavedSearch(3, "Drei", Route(a, a)))
        val vm = viewModel()
        subscribe(vm)
        vm.moveSavedSearch(3, -1)
        assertEquals(listOf(1L, 3L, 2L), vm.state.value.savedSearches.map { it.id })
        vm.moveSavedSearch(1, -1) // schon oben: keine Änderung
        assertEquals(listOf(1L, 3L, 2L), vm.state.value.savedSearches.map { it.id })
        vm.renameSavedSearch(2, "Heim")
        vm.renameSavedSearch(1, "  ") // leerer Name wird ignoriert
        assertEquals(listOf("Eins", "Drei", "Heim"), vm.state.value.savedSearches.map { it.name })
        vm.deleteSavedSearch(3)
        assertEquals(listOf(1L, 2L), vm.state.value.savedSearches.map { it.id })
    }

    @Test
    fun `Favoriten sortieren, umbenennen und loeschen`() = runTest(dispatcher) {
        favorites.value = listOf(Stop("x", "Neumarkt", 0.0, 0.0), Stop("y", "Hbf", 0.0, 0.0))
        val vm = viewModel()
        subscribe(vm)
        vm.moveFavorite("x", 1)
        assertEquals(listOf("y", "x"), vm.state.value.favorites.map { it.id })
        vm.renameFavorite("x", "Arbeit")
        assertEquals("Arbeit", vm.state.value.favorites.last().name)
        vm.deleteFavorite("y")
        assertEquals(listOf("x"), vm.state.value.favorites.map { it.id })
    }

    @Test
    fun `Verlauf loeschen`() = runTest(dispatcher) {
        recent.value = listOf(Route(a, b))
        val vm = viewModel()
        subscribe(vm)
        assertTrue(vm.state.value.hasRecent)
        vm.clearRecent()
        assertFalse(vm.state.value.hasRecent)
    }

    @Test
    fun `Verschieben am Rand und mit unbekanntem Eintrag`() {
        assertEquals(listOf(2, 1, 3), moved(listOf(1, 2, 3), 2, -5))
        assertNull(moved(listOf(1, 2, 3), 3, 1))
        assertNull(moved(listOf(1, 2, 3), 9, 1))
    }
}
