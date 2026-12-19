package de.cologne.navigator.feature.journey

import androidx.lifecycle.SavedStateHandle
import de.cologne.navigator.core.model.JourneyPage
import de.cologne.navigator.feature.journey.detail.JourneyDetailViewModel
import de.cologne.navigator.feature.journey.detail.dotWindowStart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import kotlinx.coroutines.test.runTest
import de.cologne.navigator.core.data.tracking.TrackedJourney
import org.junit.Test

class JourneyDetailViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val journeys = FakeJourneyRepository()
    private val tracked = FakeTrackedJourneyRepository()

    private fun viewModel(ids: List<String>, index: Int): JourneyDetailViewModel {
        val route = JourneyDetailRoute(ids, index)
        return JourneyDetailViewModel(
            SavedStateHandle(mapOf("journeyIdsJson" to route.journeyIdsJson, "index" to route.index)),
            journeys,
            tracked,
            FakeLineRepository(),
        )
    }

    @Test
    fun `alle Verbindungen der Liste in Reihenfolge, Start bei der angetippten`() {
        journeys.pages[null] = JourneyPage(listOf(journey("a", 0), journey("b", 10), journey("c", 20)), null, null)
        val vm = viewModel(listOf("a", "b", "c"), 1)
        assertEquals(listOf("a", "b", "c"), vm.journeys.value!!.map { it.id })
        assertEquals(1, vm.initialPage(vm.journeys.value!!))
    }

    @Test
    fun `fehlende Verbindungen werden ausgelassen, Start bleibt bei der angetippten`() {
        journeys.pages[null] = JourneyPage(listOf(journey("b", 10), journey("c", 20)), null, null)
        val vm = viewModel(listOf("a", "b", "c"), 2)
        assertEquals(listOf("b", "c"), vm.journeys.value!!.map { it.id })
        assertEquals(1, vm.initialPage(vm.journeys.value!!))
    }

    @Test
    fun `keine Verbindung mehr im Speicher`() {
        journeys.pages[null] = JourneyPage(emptyList(), null, null)
        val vm = viewModel(listOf("a"), 0)
        assertTrue(vm.journeys.value!!.isEmpty())
        assertEquals(0, vm.initialPage(vm.journeys.value!!))
    }

    @Test
    fun `verfolgen und wieder entfernen`() = runTest {
        journeys.pages[null] = JourneyPage(listOf(journey("a", 0), journey("b", 10)), null, null)
        val vm = viewModel(listOf("a", "b"), 0)
        vm.toggleTracked(vm.journeys.value!![1])
        assertEquals(setOf("b"), vm.trackedIds.value)
        assertEquals(listOf("b"), tracked.entries.value.map { it.journey.id })
        vm.toggleTracked(vm.journeys.value!![1])
        assertTrue(vm.trackedIds.value.isEmpty())
    }

    @Test
    fun `verfolgte Fahrt kommt auch ohne Suche aus Meine Fahrten, mit Live-Stand`() = runTest {
        journeys.pages[null] = JourneyPage(emptyList(), null, null)
        tracked.track(journey("x", 30, line = "9"))
        val vm = viewModel(listOf("x"), 0)
        assertEquals(listOf("x"), vm.journeys.value!!.map { it.id })
        // Live-Daten aktualisiert: die Seite zeigt den neuen Stand
        val later = journey("x", 35, line = "9")
        tracked.update(TrackedJourney(later))
        assertEquals(later.departure, vm.journeys.value!!.single().departure)
    }

    @Test
    fun `Fenster der Punkte gleitet mit und bleibt in der Liste`() {
        assertEquals(0, dotWindowStart(count = 5, current = 4))
        assertEquals(0, dotWindowStart(count = 12, current = 2))
        assertEquals(2, dotWindowStart(count = 12, current = 5))
        assertEquals(5, dotWindowStart(count = 12, current = 11))
    }
}
