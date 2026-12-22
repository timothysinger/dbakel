package de.cologne.navigator.core.data

import de.cologne.navigator.core.database.SearchedPlaceDao
import de.cologne.navigator.core.database.SearchedPlaceEntity
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Place
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

/**
 * Mittelpunkt, zu dem Suchergebnisse gewichtet werden: der aktuelle Standort (kurz zwischengespeichert, damit die
 * Suche nicht auf GPS wartet), sonst die Mitte der gewählten Region, sonst Köln.
 */
@Singleton
class SearchOrigin @Inject constructor(
    private val location: LocationProvider,
    private val lines: LineRepository,
    private val clock: Clock,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private var cached: Pair<GeoPoint, Instant>? = null
    private var pending: Deferred<GeoPoint?>? = null

    suspend fun point(): GeoPoint {
        if (location.hasPermission()) {
            val fresh = mutex.withLock { cached?.takeIf { clock.now() - it.second < LOCATION_MAX_AGE }?.first }
            if (fresh != null) return fresh
            val request = mutex.withLock {
                pending?.takeIf { it.isActive } ?: scope.async { location.currentLocation() }.also { pending = it }
            }
            val here = withTimeoutOrNull(LOCATION_WAIT) { request.await() }
            if (here != null) {
                mutex.withLock { cached = here to clock.now() }
                return here
            }
            // Älterer Standort ist immer noch besser als die Regionsmitte
            mutex.withLock { cached?.first }?.let { return it }
        }
        return runCatching { lines.currentRegion()?.center }.getOrNull() ?: GeoPoint.COLOGNE_CENTER
    }

    private companion object {
        val LOCATION_MAX_AGE = 10.minutes
        const val LOCATION_WAIT = 1_500L
    }
}

/** Ein schon einmal gewählter Ort mit Gewicht (je höher, desto weiter oben in Suchergebnissen). */
data class KnownPlace(val name: String, val stopId: String?, val location: GeoPoint, val weight: Double)

/** Gespeicherte, vom Nutzer gewählte Orte. */
interface SearchHistoryStore {
    suspend fun all(): List<SearchedPlaceEntity>
    suspend fun record(place: Place, now: Instant)
}

internal class RoomSearchHistoryStore @Inject constructor(private val dao: SearchedPlaceDao) : SearchHistoryStore {
    override suspend fun all() = dao.all()

    override suspend fun record(place: Place, now: Instant) {
        val key = place.historyKey() ?: return
        val count = dao.find(key)?.count ?: 0
        dao.upsert(
            SearchedPlaceEntity(
                key = key, name = place.name, stopId = place.stopId, lat = place.lat, lon = place.lon,
                kind = place.kind.name, count = count + 1, lastUsedEpochMillis = now.toEpochMilliseconds(),
            ),
        )
        dao.trim(keep = MAX_ENTRIES)
    }

    private companion object {
        const val MAX_ENTRIES = 200
    }
}

/** Für Tests. */
class InMemorySearchHistoryStore : SearchHistoryStore {
    private val entries = linkedMapOf<String, SearchedPlaceEntity>()

    override suspend fun all() = entries.values.sortedByDescending { it.lastUsedEpochMillis }

    override suspend fun record(place: Place, now: Instant) {
        val key = place.historyKey() ?: return
        val count = entries[key]?.count ?: 0
        entries[key] = SearchedPlaceEntity(key, place.name, place.stopId, place.lat, place.lon, place.kind.name, count + 1, now.toEpochMilliseconds())
    }
}

/** Standort und „Home“ ändern sich bzw. haben einen eigenen Knopf; sie gehören nicht in den Verlauf. */
internal fun Place.historyKey(): String? = when (kind) {
    Place.Kind.CURRENT_LOCATION, Place.Kind.HOME -> null
    else -> stopId ?: String.format(Locale.ROOT, "%.4f,%.4f", lat, lon)
}

/**
 * Bekannte Orte aus allen Quellen: gewählte Orte (Häufigkeit, Aktualität), Favoriten, gespeicherte und zuletzt
 * gesuchte Verbindungen.
 */
@Singleton
class SearchHistory @Inject constructor(
    private val store: SearchHistoryStore,
    private val favorites: FavoriteStopsRepository,
    private val searches: SavedSearchRepository,
    private val clock: Clock,
) {
    suspend fun record(place: Place) {
        runCatching { store.record(place, clock.now()) }
    }

    suspend fun known(): List<KnownPlace> = runCatching {
        val now = clock.now().toEpochMilliseconds()
        buildList {
            store.all().forEach { e ->
                val days = (now - e.lastUsedEpochMillis).coerceAtLeast(0) / DAY_MILLIS.toDouble()
                // Häufigkeit zählt, verblasst aber über die Monate
                add(KnownPlace(e.name, e.stopId, GeoPoint(e.lat, e.lon), e.count / (1 + days / 60)))
            }
            favorites.observeFavorites().first().forEach { add(KnownPlace(it.name, it.id, GeoPoint(it.lat, it.lon), FAVORITE_WEIGHT)) }
            searches.observeSaved().first().forEach { s ->
                listOf(s.route.from, s.route.to).forEach { p -> p.asKnown(SAVED_WEIGHT)?.let(::add) }
            }
            searches.observeRecent(limit = 20).first().forEach { r ->
                listOf(r.from, r.to).forEach { p -> p.asKnown(RECENT_WEIGHT)?.let(::add) }
            }
        }
    }.getOrDefault(emptyList())

    private fun Place.asKnown(weight: Double) =
        if (historyKey() == null) null else KnownPlace(name, stopId, location, weight)

    private companion object {
        const val DAY_MILLIS = 86_400_000L
        const val FAVORITE_WEIGHT = 3.0
        const val SAVED_WEIGHT = 2.0
        const val RECENT_WEIGHT = 0.5
    }
}

/**
 * Zieht bekannte Orte nach oben (nach Gewicht), die übrigen behalten die Reihenfolge von Transitous.
 * Ein Ergebnis ist bekannt bei gleicher Haltestellen-ID oder gleichem Namen in der Nähe (Transitous liefert für
 * dieselbe Haltestelle manchmal verschiedene IDs).
 */
fun <T> rankByHistory(
    results: List<T>,
    known: List<KnownPlace>,
    id: (T) -> String?,
    name: (T) -> String,
    location: (T) -> GeoPoint,
): List<T> {
    if (known.isEmpty() || results.size < 2) return results
    val scored = results.mapIndexed { index, item ->
        val itemId = id(item)
        val itemName = name(item).normalized()
        val score = known.sumOf { k ->
            val same = (itemId != null && k.stopId == itemId) ||
                (k.name.normalized() == itemName && k.location.distanceTo(location(item)) < SAME_PLACE_METERS)
            if (same) k.weight else 0.0
        }
        Triple(item, score, index)
    }
    return scored.sortedWith(compareByDescending<Triple<T, Double, Int>> { it.second }.thenBy { it.third }).map { it.first }
}

private const val SAME_PLACE_METERS = 400.0

private fun String.normalized() = lowercase(Locale.GERMAN).trim()
