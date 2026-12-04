package de.cologne.navigator.feature.journey

import androidx.lifecycle.SavedStateHandle
import de.cologne.navigator.core.model.JourneyPage
import de.cologne.navigator.core.model.JourneyQuery
import de.cologne.navigator.core.model.Route
import de.cologne.navigator.feature.journey.results.JourneyResultsViewModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class JourneyResultsViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val journeys = FakeJourneyRepository()
    private val saved = FakeSavedSearchRepository()
    private val query = JourneyQuery(NEUMARKT, EHRENFELD)

    private val handle = SavedStateHandle(mapOf("queryJson" to JourneyResultsRoute(query).queryJson))

    private fun viewModel() = JourneyResultsViewModel(handle, journeys, saved)

    @Test
    fun `in den Details gezeigte Verbindung kommt bei der Liste an`() = runTest {
        journeys.pages[null] = JourneyPage(listOf(journey("a", 0), journey("b", 10)), null, null)
        val vm = viewModel()
        assertNull(vm.shownJourneyId.value)
        handle[SHOWN_JOURNEY] = "b"
        assertEquals("b", vm.shownJourneyId.value)
        vm.consumeShownJourney()
        assertNull(vm.shownJourneyId.value)
    }

    @Test
    fun `laedt erste Seite und merkt sich die Suche im Verlauf`() = runTest {
        journeys.pages[null] = JourneyPage(listOf(journey("a", 0), journey("b", 10)), "E1", "L1")
        val vm = viewModel()

        val s = vm.state.value
        assertFalse(s.isLoading)
        assertEquals(listOf("a", "b"), s.journeys.map { it.id })
        assertEquals(query, journeys.calls.single().first)
        assertEquals(listOf(Route(NEUMARKT, EHRENFELD)), saved.recent.value)
        assertEquals("Neumarkt → Ehrenfeld Bf", s.suggestedName)
    }

    @Test
    fun `frueher und spaeter blaettern, ohne Doppelte`() = runTest {
        journeys.pages[null] = JourneyPage(listOf(journey("b", 10), journey("c", 20)), "E1", "L1")
        journeys.pages["L1"] = JourneyPage(listOf(journey("c", 20), journey("d", 30)), "E2", "L2")
        journeys.pages["E1"] = JourneyPage(listOf(journey("a", 0)), null, "L0")
        val vm = viewModel()

        vm.loadLater()
        assertEquals(listOf("b", "c", "d"), vm.state.value.journeys.map { it.id })
        assertEquals("L2", vm.state.value.laterCursor)

        vm.loadEarlier()
        assertEquals(listOf("a", "b", "c", "d"), vm.state.value.journeys.map { it.id })
        assertNull("keine früheren mehr", vm.state.value.earlierCursor)
    }

    @Test
    fun `Fehler beim Blaettern behaelt die Liste`() = runTest {
        journeys.pages[null] = JourneyPage(listOf(journey("a", 0)), null, "L1")
        val vm = viewModel()
        journeys.fail = true
        vm.loadLater()
        assertTrue(vm.state.value.pagingError)
        assertEquals(listOf("a"), vm.state.value.journeys.map { it.id })
    }

    @Test
    fun `Fehler beim ersten Laden`() = runTest {
        journeys.fail = true
        val vm = viewModel()
        assertTrue(vm.state.value.hasError)
        assertFalse(vm.state.value.isLoading)
    }

    @Test
    fun `Suche speichern und wieder entfernen`() = runTest {
        journeys.pages[null] = JourneyPage(emptyList(), null, null)
        val vm = viewModel()
        assertNull(vm.state.value.savedSearchId)

        vm.save("Zur Arbeit")
        val id = vm.state.value.savedSearchId
        assertEquals(saved.saved.value.single().id, id)
        assertEquals("Zur Arbeit", saved.saved.value.single().name)

        vm.unsave()
        assertNull(vm.state.value.savedSearchId)
        assertTrue(saved.saved.value.isEmpty())
    }
}
