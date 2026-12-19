package de.cologne.navigator.core.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.cologne.navigator.core.database.LineShapeDao
import de.cologne.navigator.core.database.LineShapeEntity
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.model.LineDirection
import de.cologne.navigator.core.model.LineStop
import de.cologne.navigator.core.model.Region
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.TransitLine
import de.cologne.navigator.core.model.decodePolyline
import de.cologne.navigator.core.model.encodePolyline
import de.cologne.navigator.core.network.TransitousApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds

interface LineRepository {
    /** Alle Linien der gewählten Region, sortiert: U-/Stadtbahn, S-Bahn, Regionalzug, Bus, jeweils nach Nummer. */
    suspend fun lines(): List<TransitLine>

    /** Wie [lines], neu bei Regionswechsel und sobald neue Streckenverläufe gespeichert sind. */
    val currentLines: Flow<List<TransitLine>> get() = flow { emit(lines()) }

    /** Alle Regionen zur Auswahl. */
    suspend fun regions(): List<Region> = emptyList()

    /** Die gewählte Region (z. B. ihre Mitte für Karten ohne Standort). */
    suspend fun currentRegion(): Region? = null

    suspend fun line(id: String): TransitLine?

    /** Linien, die an einem Halt (gleicher Name) halten, für Umsteigehinweise. */
    suspend fun linesAt(stopName: String): List<TransitLine>

    /**
     * Eine aktuelle Fahrt der Linie in dieser Richtung, mit Streckengeometrie und Echtzeit.
     * `null`, wenn gerade keine fährt oder Transitous nicht erreichbar ist. Ihr Verlauf wird gespeichert.
     */
    suspend fun liveTrip(line: TransitLine, direction: LineDirection): Leg.Transit?

    /** Transitous-Haltestelle zu einem Halt aus dem Fahrplan, z. B. um die Abfahrten zu öffnen. */
    suspend fun resolveStop(stop: LineStop): Stop?

    /** Verlauf einer bestimmten Fahrt, z. B. aus der Abfahrtstafel. Gehört sie zu einer Linie der Region, wird ihr Verlauf gespeichert. */
    suspend fun trip(tripId: String): Leg.Transit?

    /**
     * Verläufe der Linien dieser Verbindungsabschnitte speichern: nur Linien der gewählten Region, deren Verlauf
     * fehlt oder älter als [SHAPE_MAX_AGE_DAYS] Tage ist (je Abschnitt dann eine Anfrage an Transitous).
     */
    suspend fun rememberLegs(legs: List<Leg.Transit>) {}

    /** Linienrichtung ohne frischen gespeicherten Verlauf (fehlt oder älter als [SHAPE_MAX_AGE_DAYS] Tage)? */
    suspend fun needsShape(line: TransitLine, direction: LineDirection): Boolean = false

    /**
     * „Genaue Verläufe“: fehlende oder alte Verläufe dieser Linien von Transitous holen, eine Richtung nach der
     * anderen mit Pause. Gibt die Zahl der neu gespeicherten Verläufe zurück.
     */
    suspend fun refreshShapes(lines: List<TransitLine>, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): Int = 0
}

/** So lange gilt ein gespeicherter Streckenverlauf als aktuell. */
const val SHAPE_MAX_AGE_DAYS = 7

/** Quelle der Liniendateien (je Region eine); im Test durch feste Texte ersetzbar. */
interface LinesSource {
    /** Inhalt von `regions/index.json`. */
    fun index(): String

    /** Inhalt von `regions/<id>.json`. */
    fun region(id: String): String
}

internal class AssetLinesSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : LinesSource {
    override fun index(): String = read("regions/index.json")
    override fun region(id: String): String = read("regions/$id.json")
    private fun read(path: String) = context.assets.open(path).bufferedReader().use { it.readText() }
}

/** Gespeicherter Streckenverlauf einer Linienrichtung. */
data class CachedShape(
    val geometry: List<GeoPoint>,
    val color: Long?,
    val textColor: Long?,
    val fetchedAt: Instant,
)

/** Speicher der Streckenverläufe (Room); Schlüssel siehe [shapeKey]. */
interface LineShapeStore {
    fun observe(): Flow<Map<String, CachedShape>>
    suspend fun save(key: String, shape: CachedShape)
}

internal class RoomLineShapeStore @Inject constructor(private val dao: LineShapeDao) : LineShapeStore {
    override fun observe(): Flow<Map<String, CachedShape>> = dao.observeAll().map { rows ->
        rows.associate { row ->
            row.key to CachedShape(
                geometry = runCatching { decodePolyline(row.polyline, precision = 5) }.getOrDefault(emptyList()),
                color = row.color,
                textColor = row.textColor,
                fetchedAt = Instant.fromEpochMilliseconds(row.fetchedEpochMillis),
            )
        }
    }

    override suspend fun save(key: String, shape: CachedShape) = dao.upsert(
        LineShapeEntity(key, encodePolyline(shape.geometry, precision = 5), shape.color, shape.textColor, shape.fetchedAt.toEpochMilliseconds()),
    )
}

/** Für Tests: Verläufe nur im Speicher. */
class InMemoryLineShapeStore : LineShapeStore {
    private val shapes = MutableStateFlow<Map<String, CachedShape>>(emptyMap())
    override fun observe(): Flow<Map<String, CachedShape>> = shapes
    override suspend fun save(key: String, shape: CachedShape) = shapes.update { it + (key to shape) }
}

/** Schlüssel einer Linienrichtung: Verkehrsmittel, Name, erster und letzter Halt (gilt regionsübergreifend). */
internal fun shapeKey(line: TransitLine, direction: LineDirection): String =
    "${line.line.mode}:${line.line.name}|${direction.stops.firstOrNull()?.name.orEmpty()}|${direction.stops.lastOrNull()?.name.orEmpty()}"

private class RegionLines(val id: String, val lines: List<TransitLine>) {
    val byStopName: Map<String, List<TransitLine>> = lines
        .flatMap { line -> line.directions.flatMap { it.stops }.map { it.name to line } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, l) -> l.distinctBy { it.id } }
}

@Singleton
internal class DefaultLineRepository @Inject constructor(
    private val source: LinesSource,
    private val api: TransitousApi,
    private val settings: SettingsRepository,
    private val shapes: LineShapeStore,
    private val clock: Clock,
) : LineRepository {

    private val mutex = Mutex()
    private var regionIndex: List<Region>? = null
    private var loaded: RegionLines? = null
    private val liveTrips = ConcurrentHashMap<String, Leg.Transit>()

    private val regionId = settings.settings.map { it.region }.distinctUntilChanged()

    override val currentLines: Flow<List<TransitLine>> =
        combine(regionId.map { load(it).lines }, shapes.observe()) { lines, cached -> lines.withShapes(cached) }

    override suspend fun lines(): List<TransitLine> = currentLines.first()

    override suspend fun regions(): List<Region> = mutex.withLock {
        regionIndex ?: withContext(Dispatchers.IO) { runCatching { parseRegionIndex(source.index()) }.getOrDefault(emptyList()) }
            .also { regionIndex = it }
    }

    override suspend fun currentRegion(): Region? {
        val id = base().id
        return regions().firstOrNull { it.id == id }
    }

    private suspend fun load(id: String): RegionLines {
        val known = regions().map { it.id }
        val resolved = if (id in known || known.isEmpty()) id else Region.DEFAULT_ID
        return mutex.withLock {
            loaded?.takeIf { it.id == resolved }
                ?: withContext(Dispatchers.IO) { RegionLines(resolved, runCatching { parseLines(source.region(resolved)) }.getOrDefault(emptyList())) }
                    .also { loaded = it }
        }
    }

    private suspend fun base(): RegionLines = load(regionId.first())

    private fun List<TransitLine>.withShapes(cached: Map<String, CachedShape>): List<TransitLine> {
        if (cached.isEmpty()) return this
        return map { line ->
            var color = line.line.color to line.line.textColor
            val directions = line.directions.map { d ->
                val shape = cached[shapeKey(line, d)] ?: return@map d
                if (color.first == null && shape.color != null) color = shape.color to shape.textColor
                if (shape.geometry.size >= 2) d.copy(geometry = shape.geometry) else d
            }
            line.copy(line = line.line.copy(color = color.first, textColor = color.second), directions = directions)
        }
    }

    override suspend fun line(id: String) = lines().firstOrNull { it.id == id }

    override suspend fun linesAt(stopName: String): List<TransitLine> = base().byStopName[stopName].orEmpty()

    override suspend fun liveTrip(line: TransitLine, direction: LineDirection): Leg.Transit? {
        val key = "${line.id}>${direction.headsign}"
        liveTrips[key]?.let { return it }
        val trip = findTrip(line, direction) ?: return null
        liveTrips[key] = trip
        remember(line, direction, trip)
        return trip
    }

    /** Erste Halte der Richtung probieren: an der Endhaltestelle fährt manchmal gerade nichts ab. */
    private suspend fun findTrip(line: TransitLine, direction: LineDirection): Leg.Transit? {
        for (stop in direction.stops.take(3)) {
            val trip = runCatching { findTripAt(line, direction, stop) }.getOrNull()
            if (trip != null) return trip
        }
        return null
    }

    private suspend fun findTripAt(line: TransitLine, direction: LineDirection, stop: LineStop): Leg.Transit? {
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

    override suspend fun trip(tripId: String): Leg.Transit? {
        val trip = api.trip(tripId) ?: return null
        runCatching { matchDirection(trip)?.let { (line, direction) -> remember(line, direction, trip) } }
        return trip
    }

    override suspend fun rememberLegs(legs: List<Leg.Transit>) {
        val cached = shapes.observe().first()
        for (leg in legs.distinctBy { it.tripId }) {
            val (line, direction) = matchDirection(leg) ?: continue
            if (cached[shapeKey(line, direction)]?.isFresh() == true) continue
            val trip = runCatching { api.trip(leg.tripId) }.getOrNull() ?: continue
            remember(line, direction, trip)
            delay(REQUEST_PAUSE)
        }
    }

    override suspend fun needsShape(line: TransitLine, direction: LineDirection): Boolean =
        shapes.observe().first()[shapeKey(line, direction)]?.isFresh() != true

    override suspend fun refreshShapes(lines: List<TransitLine>, onProgress: (done: Int, total: Int) -> Unit): Int {
        val cached = shapes.observe().first()
        val todo = lines.flatMap { line -> line.directions.map { line to it } }
            .filter { (line, d) -> d.stops.size >= 2 && cached[shapeKey(line, d)]?.isFresh() != true }
        var saved = 0
        todo.forEachIndexed { i, (line, direction) ->
            onProgress(i, todo.size)
            val trip = findTrip(line, direction)
            if (trip != null && remember(line, direction, trip)) saved++
            delay(REQUEST_PAUSE)
        }
        onProgress(todo.size, todo.size)
        return saved
    }

    private fun CachedShape.isFresh() = clock.now() - fetchedAt < SHAPE_MAX_AGE_DAYS.days

    /** Linie und Richtung der Region, zu der eine Fahrt (oder ein Teil davon) passt: gleiche Linie, Halte in Reihenfolge. */
    private suspend fun matchDirection(leg: Leg.Transit): Pair<TransitLine, LineDirection>? {
        val names = (listOf(leg.from) + leg.intermediateStops + leg.to).map { it.name }
        return base().lines
            .filter { it.line.name == leg.line.name && it.line.mode == leg.line.mode }
            .flatMap { line -> line.directions.map { Triple(line, it, inOrderMatches(it.stops.map { s -> s.name }, names)) } }
            .filter { (_, _, score) -> score >= minOf(2, names.size) }
            .maxByOrNull { it.third }
            ?.let { (line, direction, _) -> line to direction }
    }

    /** Verlauf einer Fahrt für diese Linienrichtung speichern, wenn er sie ausreichend abdeckt. */
    private suspend fun remember(line: TransitLine, direction: LineDirection, trip: Leg.Transit): Boolean {
        if (trip.geometry.size < 2) return false
        val names = (listOf(trip.from) + trip.intermediateStops + trip.to).map { it.name }
        val covered = inOrderMatches(direction.stops.map { it.name }, names)
        if (covered < maxOf(2, direction.stops.size / 2)) return false
        shapes.save(shapeKey(line, direction), CachedShape(trip.geometry, trip.line.color, trip.line.textColor, clock.now()))
        return true
    }

    private companion object {
        /** Pause zwischen Anfragen an Transitous (wenig Last). */
        val REQUEST_PAUSE = 300.milliseconds
    }
}

/** Wie viele Halte von [wanted] der Reihe nach in [names] vorkommen (Schleifen erlaubt). */
internal fun inOrderMatches(wanted: List<String>, names: List<String>): Int {
    var pos = 0
    var hits = 0
    for (name in wanted) {
        val found = names.subList(pos, names.size).indexOf(name)
        if (found >= 0) {
            hits++
            pos += found + 1
        }
    }
    return hits
}
