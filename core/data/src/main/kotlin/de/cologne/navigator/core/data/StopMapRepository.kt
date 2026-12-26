package de.cologne.navigator.core.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.cologne.navigator.core.model.GeoBounds
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.MapStop
import de.cologne.navigator.core.model.TransportMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.floor

/** Haltestellen ganz Deutschlands, unabhängig von der gewählten Region und ohne Netz. */
interface StopMapRepository {
    /** Halte in [bounds]: alle mit Bahnverkehr, reine Bushalte nur [withBus] (dafür muss der Ausschnitt klein sein). */
    suspend fun stops(bounds: GeoBounds, withBus: Boolean): List<MapStop>

    /**
     * Alle Linien an einer Haltestelle, sortiert: S-Bahn, U-Bahn, Stadtbahn, Straßenbahn, Regionalzug, Bus. Zugeordnet wird über den Namen
     * in der Nähe, sonst (umbenannte Favoriten, andere Schreibweise) der nächste Halt. Leer, wenn keiner passt.
     */
    suspend fun linesAt(name: String, location: GeoPoint): List<Line> {
        val near = stops(GeoBounds(location.lat, location.lon, location.lat, location.lon).padded(SAME_NAME_DEGREES), withBus = true)
        val matches = near.filter { it.name == name }.ifEmpty {
            listOfNotNull(near.minByOrNull { it.location.distanceTo(location) }?.takeIf { it.location.distanceTo(location) <= NEAREST_METERS })
        }
        return matches.flatMap { it.lines }.distinctBy { it.mode to it.name }.sortedBy { LINE_ORDER.indexOf(it.mode) }
    }

    private companion object {
        /** Gut 400 m nach Norden und Süden, etwa 300 m nach Osten und Westen. */
        const val SAME_NAME_DEGREES = 0.004
        const val NEAREST_METERS = 150.0
        val LINE_ORDER = listOf(
            TransportMode.SUBURBAN,
            TransportMode.SUBWAY,
            TransportMode.LIGHT_RAIL,
            TransportMode.TRAM,
            TransportMode.REGIONAL,
            TransportMode.BUS,
        )
    }
}

/** Dateien aus `assets/stops` (erzeugt von `tools/gtfs-import/build_stops.py`); `null`, wenn es die Kachel nicht gibt. */
fun interface StopTilesSource {
    fun read(path: String): String?
}

internal class AssetStopTilesSource @Inject constructor(@ApplicationContext private val context: Context) : StopTilesSource {
    override fun read(path: String): String? =
        runCatching { context.assets.open("stops/$path").bufferedReader().use { it.readText() } }.getOrNull()
}

@Singleton
internal class DefaultStopMapRepository @Inject constructor(private val source: StopTilesSource) : StopMapRepository {

    private val mutex = Mutex()
    private var rail: List<MapStop>? = null

    /** Zuletzt benutzte Buskacheln. */
    private val tiles = object : LinkedHashMap<String, List<MapStop>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, List<MapStop>>) = size > MAX_TILES
    }

    override suspend fun stops(bounds: GeoBounds, withBus: Boolean): List<MapStop> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val all = rail ?: load("rail.json").also { rail = it }
            val found = all.filterTo(mutableListOf()) { it.location in bounds }
            if (withBus) {
                for (y in tile(bounds.south)..tile(bounds.north)) for (x in tile(bounds.west)..tile(bounds.east)) {
                    tiles.getOrPut("${y}_$x") { load("bus/${y}_$x.json") }.filterTo(found) { it.location in bounds }
                }
            }
            found
        }
    }

    private fun load(path: String) = source.read(path)?.let(::parseMapStops).orEmpty()

    private fun tile(degrees: Double) = floor(degrees * TILES_PER_DEGREE).toInt()

    private companion object {
        /** Wie in `build_stops.py`. */
        const val TILES_PER_DEGREE = 4
        const val MAX_TILES = 24
    }
}

@Serializable
private data class StopTileDto(val lines: List<List<String?>>, val stops: List<JsonArray>)

internal fun parseMapStops(text: String): List<MapStop> {
    val file = regionJson.decodeFromString(StopTileDto.serializer(), text)
    return file.stops.map { s ->
        val location = GeoPoint(s[1].jsonPrimitive.double, s[2].jsonPrimitive.double)
        MapStop(
            name = s[0].jsonPrimitive.contentOrNull.orEmpty(),
            location = location,
            lines = s[3].jsonArray.mapNotNull { index ->
                // Einträge gelten für mehrere Orte (die „1“ in Köln und in Dresden): Verkehrsmittel je Halt bestimmen
                val l = file.lines[index.jsonPrimitive.int]
                val name = l[0].orEmpty()
                modeOf(l[1].orEmpty(), name, location)?.let { Line(name, it, l.getOrNull(2).toArgb(), l.getOrNull(3).toArgb()) }
            },
        )
    }
}
