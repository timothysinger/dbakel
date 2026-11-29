package de.cologne.navigator.feature.alerts

import de.cologne.navigator.core.data.AlertRepository
import de.cologne.navigator.core.data.AlertsSnapshot
import de.cologne.navigator.core.model.AlertSource
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.ServiceAlert
import de.cologne.navigator.core.model.TransportMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AlertsViewModelTest {

    private class Repo : AlertRepository {
        var fail = false
        val forced = mutableListOf<Boolean>()
        val list = listOf(
            ServiceAlert("b", AlertSource.KVB, listOf(Line("136", TransportMode.BUS)), "Umleitung 136", ""),
            ServiceAlert("t", AlertSource.KVB, listOf(Line("18", TransportMode.TRAM)), "Störung 18", "Busse"),
            ServiceAlert("m", AlertSource.KVB, listOf(Line("131", TransportMode.BUS), Line("134", TransportMode.BUS)), "Ritterstr.", "verlegt"),
        )
        override suspend fun alerts(forceRefresh: Boolean): AlertsSnapshot {
            forced += forceRefresh
            if (fail) error("offline")
            return AlertsSnapshot(list, Instant.parse("2026-11-29T08:00:00Z"))
        }
        override suspend fun alertsFor(lineId: String) = emptyList<ServiceAlert>()
    }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `Bahnen zuerst, Filter mit Anzahl`() = runTest {
        val vm = AlertsViewModel(Repo())
        val s = vm.state.value
        assertEquals(listOf("t", "m", "b"), s.alerts.map { it.id })
        assertEquals(3, s.count(AlertFilter.ALL))
        assertEquals(1, s.count(AlertFilter.TRAM))
        assertEquals(2, s.count(AlertFilter.BUS))
        vm.setFilter(AlertFilter.BUS)
        assertEquals(listOf("m", "b"), vm.state.value.visible.map { it.id })
    }

    @Test
    fun `Aktualisieren erzwingt neues Laden, Fehler wird angezeigt`() = runTest {
        val repo = Repo()
        val vm = AlertsViewModel(repo)
        repo.fail = true
        vm.refresh()
        assertEquals(listOf(false, true), repo.forced)
        assertTrue(vm.state.value.hasError)
        assertEquals("alte Meldungen bleiben", 3, vm.state.value.alerts.size)
    }
}
