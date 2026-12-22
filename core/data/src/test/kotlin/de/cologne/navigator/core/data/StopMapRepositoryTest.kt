package de.cologne.navigator.core.data

import de.cologne.navigator.core.model.GeoBounds
import de.cologne.navigator.core.model.TransportMode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Mit den echten Dateien der App. */
class StopMapRepositoryTest {
    private val reads = mutableListOf<String>()
    private val repo = DefaultStopMapRepository { path ->
        reads += path
        File("../../app/src/main/assets/stops/$path").takeIf { it.exists() }?.readText()
    }
    private val cologne = GeoBounds(50.92, 6.92, 50.96, 6.98)

    @Test
    fun `Bushalte nur auf Wunsch, Kacheln werden wiederverwendet`() = runTest {
        val rail = repo.stops(cologne, withBus = false)
        assertTrue(rail.all { it.rail })
        val neumarkt = rail.single { it.name == "Köln Neumarkt" }
        assertTrue(neumarkt.lines.any { it.name == "18" && it.mode == TransportMode.TRAM && it.color != null })
        assertEquals(listOf("rail.json"), reads)

        val all = repo.stops(cologne, withBus = true)
        assertTrue(all.any { !it.rail })
        assertTrue(all.containsAll(rail))
        assertEquals("jeder Halt nur einmal", all.size, all.map { it.id }.toSet().size)
        val before = reads.size
        repo.stops(cologne, withBus = true)
        assertEquals(before, reads.size)
    }

    @Test
    fun `Halte in ganz Deutschland, auch ausserhalb der gewaehlten Region`() = runTest {
        val names = repo.stops(GeoBounds(47.0, 5.5, 55.2, 15.2), withBus = false).map { it.name }
        assertTrue(names.size > 10_000)
        listOf("Köln Neumarkt", "Essen Hbf").forEach { assertTrue(it, it in names) }
        assertTrue("Berlin", repo.stops(GeoBounds(52.50, 13.35, 52.54, 13.43), withBus = true).any { !it.rail })
        assertTrue("München", repo.stops(GeoBounds(48.12, 11.54, 48.16, 11.60), withBus = false).isNotEmpty())
    }

    @Test
    fun `ausserhalb Deutschlands leer`() = runTest {
        assertTrue(repo.stops(GeoBounds(40.0, 0.0, 40.1, 0.1), withBus = true).isEmpty())
        assertFalse(reads.isEmpty())
    }
}
