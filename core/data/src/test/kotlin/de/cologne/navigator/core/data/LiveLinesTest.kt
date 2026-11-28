package de.cologne.navigator.core.data

import de.cologne.navigator.core.network.TransitousApi
import de.cologne.navigator.core.network.createTransitousClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Sucht mit dem echten Transitous-API aktuelle Fahrten für einige Linien.
 * `TRANSITOUS_LIVE=1 ./gradlew :core:data:testDebugUnitTest --tests '*LiveLinesTest*' -i`
 */
class LiveLinesTest {
    @Test
    fun `aktuelle Fahrten fuer Stadtbahn, S-Bahn und Bus`() = runBlocking {
        assumeTrue(System.getenv("TRANSITOUS_LIVE") == "1")
        val repo = DefaultLineRepository(
            { File("../../app/src/main/assets/lines.json").readText() },
            TransitousApi(createTransitousClient(OkHttp.create())),
        )
        for (id in listOf("TRAM:1", "TRAM:18", "TRAM:5", "SUBURBAN:S12", "BUS:136")) {
            val line = repo.line(id)!!
            line.directions.forEach { d ->
                val trip = repo.liveTrip(line, d)
                println("$id -> ${d.headsign}: " + (trip?.let { "${it.from.name} → ${it.to.name}, ${it.geometry.size} Punkte, Echtzeit=${it.isRealtime}" } ?: "keine Fahrt"))
            }
        }
        val neumarkt = repo.line("TRAM:1")!!.directions[0].stops.first { it.name == "Köln Neumarkt" }
        println("Neumarkt aufgelöst: ${repo.resolveStop(neumarkt)}")
    }
}
