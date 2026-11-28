package de.cologne.navigator.core.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.model.LineDirection
import de.cologne.navigator.core.model.LineStop
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.TransitLine
import de.cologne.navigator.core.network.TransitousApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

interface LineRepository {
    /** Alle Linien, sortiert: Stadtbahn, S-Bahn, Bus, jeweils nach Nummer. */
    suspend fun lines(): List<TransitLine>

    suspend fun line(id: String): TransitLine?

    /** Linien, die an einem Halt (gleicher Name) halten, für Umsteigehinweise. */
    suspend fun linesAt(stopName: String): List<TransitLine>

    /**
     * Eine aktuelle Fahrt der Linie in dieser Richtung, mit Streckengeometrie und Echtzeit.
     * `null`, wenn gerade keine fährt oder Transitous nicht erreichbar ist.
     */
    suspend fun liveTrip(line: TransitLine, direction: LineDirection): Leg.Transit?

    /** Transitous-Haltestelle zu einem Halt aus dem Fahrplan, z. B. um die Abfahrten zu öffnen. */
    suspend fun resolveStop(stop: LineStop): Stop?

    /** Verlauf einer bestimmten Fahrt, z. B. aus der Abfahrtstafel. */
    suspend fun trip(tripId: String): Leg.Transit?
}

/** Quelle der Liniendatei; im Test durch einen festen Text ersetzbar. */
fun interface LinesSource {
    fun read(): String
}

internal class AssetLinesSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : LinesSource {
    override fun read(): String = context.assets.open("lines.json").bufferedReader().use { it.readText() }
}

@Singleton
internal class DefaultLineRepository @Inject constructor(
    private val source: LinesSource,
    private val api: TransitousApi,
) : LineRepository {

    private val mutex = Mutex()
    private var cached: List<TransitLine>? = null
    private var byStopName: Map<String, List<TransitLine>> = emptyMap()
    private val liveTrips = ConcurrentHashMap<String, Leg.Transit>()

    override suspend fun lines(): List<TransitLine> = mutex.withLock {
        cached ?: withContext(Dispatchers.IO) { parseLines(source.read()) }.also { lines ->
            cached = lines
            byStopName = lines
                .flatMap { line -> line.directions.flatMap { it.stops }.map { it.name to line } }
                .groupBy({ it.first }, { it.second })
                .mapValues { (_, l) -> l.distinctBy { it.id } }
        }
    }

    override suspend fun line(id: String) = lines().firstOrNull { it.id == id }

    override suspend fun linesAt(stopName: String): List<TransitLine> {
        lines()
        return byStopName[stopName].orEmpty()
    }

    override suspend fun liveTrip(line: TransitLine, direction: LineDirection): Leg.Transit? {
        val key = "${line.id}>${direction.headsign}"
        liveTrips[key]?.let { return it }
        // Erste Halte der Richtung probieren: an der Endhaltestelle fährt manchmal gerade nichts ab
        for (stop in direction.stops.take(3)) {
            val trip = runCatching { findTrip(line, direction, stop) }.getOrNull()
            if (trip != null) {
                liveTrips[key] = trip
                return trip
            }
        }
        return null
    }

    private suspend fun findTrip(line: TransitLine, direction: LineDirection, stop: LineStop): Leg.Transit? {
        val resolved = api.resolveStop(stop.name, stop.location) ?: return null
        val departures = api.departures(resolved.id, count = 80)
            .filter { it.line.name == line.line.name && it.line.mode == line.line.mode && !it.isCancelled }
        // Bevorzugt eine Fahrt bis zur Endhaltestelle dieser Richtung
        val ordered = departures.sortedByDescending { it.headsign == direction.headsign }
        for (departure in ordered.take(3)) {
            val trip = api.trip(departure.tripId) ?: continue
            val stopNames = (listOf(trip.from) + trip.intermediateStops + trip.to).map { it.name }
            // Fährt die Fahrt in diese Richtung? Nächster Halt der Richtung muss nach dem aktuellen kommen.
            val next = direction.stops.getOrNull(direction.stops.indexOf(stop) + 1)?.name
            val here = stopNames.indexOf(stop.name)
            if (trip.to.name == direction.headsign || next == null || here < 0 || stopNames.indexOf(next) > here) return trip
        }
        return null
    }

    override suspend fun resolveStop(stop: LineStop): Stop? = api.resolveStop(stop.name, stop.location)

    override suspend fun trip(tripId: String): Leg.Transit? = api.trip(tripId)
}
