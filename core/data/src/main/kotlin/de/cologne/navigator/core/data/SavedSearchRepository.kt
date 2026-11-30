package de.cologne.navigator.core.data

import de.cologne.navigator.core.database.RecentSearchDao
import de.cologne.navigator.core.database.RecentSearchEntity
import de.cologne.navigator.core.database.SavedSearchDao
import de.cologne.navigator.core.database.SavedSearchEntity
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.Route
import de.cologne.navigator.core.model.SavedSearch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Clock
import kotlinx.serialization.json.Json
import javax.inject.Inject

interface SavedSearchRepository {
    fun observeSaved(): Flow<List<SavedSearch>>
    suspend fun save(name: String, route: Route): Long
    suspend fun rename(id: Long, name: String)
    suspend fun delete(id: Long)

    /** Neue Reihenfolge, z. B. nach Verschieben in den Einstellungen. */
    suspend fun reorder(ids: List<Long>)

    /** Zuletzt gesuchte Verbindungen, neueste zuerst. */
    fun observeRecent(limit: Int = 8): Flow<List<Route>>
    suspend fun addRecent(route: Route)
    suspend fun clearRecent()
}

internal class RoomSavedSearchRepository @Inject constructor(
    private val saved: SavedSearchDao,
    private val recent: RecentSearchDao,
    private val clock: Clock,
) : SavedSearchRepository {

    private val json = Json { ignoreUnknownKeys = true }

    private fun Route.encode() = json.encodeToString(Route.serializer(), this)

    /** Kaputte Einträge (z. B. nach Formatänderung) werden übersprungen statt die App abstürzen zu lassen. */
    private fun decode(text: String): Route? = runCatching { json.decodeFromString(Route.serializer(), text) }.getOrNull()

    override fun observeSaved() = saved.observeAll().map { list ->
        list.mapNotNull { e -> decode(e.routeJson)?.let { SavedSearch(e.id, e.name, it) } }
    }

    override suspend fun save(name: String, route: Route): Long =
        saved.upsert(SavedSearchEntity(name = name.trim(), routeJson = route.encode(), position = saved.nextPosition()))

    override suspend fun rename(id: Long, name: String) = saved.rename(id, name.trim())

    override suspend fun delete(id: Long) = saved.delete(id)

    override suspend fun reorder(ids: List<Long>) = ids.forEachIndexed { index, id -> saved.setPosition(id, index) }

    override fun observeRecent(limit: Int) = recent.observeLatest(limit).map { list -> list.mapNotNull { decode(it.routeJson) } }

    override suspend fun addRecent(route: Route) {
        // Der aktuelle Standort ändert sich ständig; als Verlauf nur mit festem Namen sinnvoll
        val key = "${route.from.kind}:${route.from.apiValueForKey()}>${route.to.kind}:${route.to.apiValueForKey()}"
        recent.upsert(RecentSearchEntity(key, route.encode(), clock.now().toEpochMilliseconds()))
        recent.trim(keep = MAX_RECENT)
    }

    override suspend fun clearRecent() = recent.clear()

    private fun Place.apiValueForKey() =
        if (kind == Place.Kind.CURRENT_LOCATION) "here" else apiValue

    private companion object {
        const val MAX_RECENT = 20
    }
}
