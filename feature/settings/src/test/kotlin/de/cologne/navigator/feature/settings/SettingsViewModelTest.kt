package de.cologne.navigator.feature.settings

import de.cologne.navigator.core.data.FavoriteStopsRepository
import de.cologne.navigator.core.data.SavedSearchRepository
import de.cologne.navigator.core.data.SettingsRepository
import de.cologne.navigator.core.model.AppSettings
import de.cologne.navigator.core.model.JourneyOptions
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.Route
import de.cologne.navigator.core.model.SavedSearch
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.ThemeMode
import de.cologne.navigator.core.model.TransportMode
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
        override suspend fun setDefaultOptions(options: JourneyOptions) { settingsState.value = settingsState.value.copy(defaultOptions = options) }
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

    private fun viewModel() = SettingsViewModel(settings, savedRepo, favoritesRepo)

    /** `stateIn(WhileSubscribed)` braucht einen Abonnenten. */
    private fun kotlinx.coroutines.test.TestScope.subscribe(vm: SettingsViewModel) =
        backgroundScope.launch(dispatcher) { vm.state.collect {} }

    @Test
    fun `Design und Standard-Optionen werden gespeichert`() = runTest(dispatcher) {
        val vm = viewModel()
        subscribe(vm)
        vm.setThemeMode(ThemeMode.DARK)
        vm.toggleDefaultMode(TransportMode.LONG_DISTANCE)
        vm.setDefaultMaxWalk(10)
        vm.setDefaultWheelchair(true)
        val s = vm.state.value.settings
        assertEquals(ThemeMode.DARK, s.themeMode)
        assertTrue(TransportMode.LONG_DISTANCE in s.defaultOptions.modes)
        assertEquals(10, s.defaultOptions.maxWalkMinutes)
        assertTrue(s.defaultOptions.wheelchairAccessible)

        vm.resetDefaultOptions()
        assertEquals(JourneyOptions(), vm.state.value.settings.defaultOptions)
    }

    @Test
    fun `das letzte Verkehrsmittel laesst sich nicht abwaehlen`() = runTest(dispatcher) {
        settingsState.value = AppSettings(defaultOptions = JourneyOptions(modes = setOf(TransportMode.TRAM)))
        val vm = viewModel()
        subscribe(vm)
        vm.toggleDefaultMode(TransportMode.TRAM)
        assertEquals(setOf(TransportMode.TRAM), vm.state.value.settings.defaultOptions.modes)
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
