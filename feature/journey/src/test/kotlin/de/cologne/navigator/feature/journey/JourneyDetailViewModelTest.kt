package de.cologne.navigator.feature.journey

import androidx.lifecycle.SavedStateHandle
import de.cologne.navigator.core.model.JourneyPage
import de.cologne.navigator.feature.journey.detail.JourneyDetailViewModel
import de.cologne.navigator.feature.journey.detail.dotWindowStart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyDetailViewModelTest {

    private val journeys = FakeJourneyRepository()

    private fun viewModel(ids: List<String>, index: Int): JourneyDetailViewModel {
        val route = JourneyDetailRoute(ids, index)
        return JourneyDetailViewModel(
            SavedStateHandle(mapOf("journeyIdsJson" to route.journeyIdsJson, "index" to route.index)),
            journeys,
        )
    }

    @Test
    fun `alle Verbindungen der Liste in Reihenfolge, Start bei der angetippten`() {
        journeys.pages[null] = JourneyPage(listOf(journey("a", 0), journey("b", 10), journey("c", 20)), null, null)
        val vm = viewModel(listOf("a", "b", "c"), 1)
        assertEquals(listOf("a", "b", "c"), vm.journeys.map { it.id })
        assertEquals(1, vm.initialPage)
    }

    @Test
    fun `fehlende Verbindungen werden ausgelassen, Start bleibt bei der angetippten`() {
        journeys.pages[null] = JourneyPage(listOf(journey("b", 10), journey("c", 20)), null, null)
        val vm = viewModel(listOf("a", "b", "c"), 2)
        assertEquals(listOf("b", "c"), vm.journeys.map { it.id })
        assertEquals(1, vm.initialPage)
    }

    @Test
    fun `keine Verbindung mehr im Speicher`() {
        journeys.pages[null] = JourneyPage(emptyList(), null, null)
        val vm = viewModel(listOf("a"), 0)
        assertTrue(vm.journeys.isEmpty())
        assertEquals(0, vm.initialPage)
    }

    @Test
    fun `Fenster der Punkte gleitet mit und bleibt in der Liste`() {
        assertEquals(0, dotWindowStart(count = 5, current = 4))
        assertEquals(0, dotWindowStart(count = 12, current = 2))
        assertEquals(2, dotWindowStart(count = 12, current = 5))
        assertEquals(5, dotWindowStart(count = 12, current = 11))
    }
}
