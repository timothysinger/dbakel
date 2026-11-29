package de.cologne.navigator.core.data

import de.cologne.navigator.core.database.FavoriteStopDao
import de.cologne.navigator.core.database.FavoriteStopEntity
import de.cologne.navigator.core.database.toStop
import de.cologne.navigator.core.model.Stop
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

interface FavoriteStopsRepository {
    fun observeFavorites(): Flow<List<Stop>>
    fun observeIsFavorite(stopId: String): Flow<Boolean>
    suspend fun add(stop: Stop)
    suspend fun remove(stopId: String)
    suspend fun rename(stopId: String, name: String)

    /** Neue Reihenfolge, z. B. nach Verschieben in den Einstellungen. */
    suspend fun reorder(stopIds: List<String>)
}

internal class RoomFavoriteStopsRepository @Inject constructor(
    private val dao: FavoriteStopDao,
) : FavoriteStopsRepository {

    override fun observeFavorites() = dao.observeAll().map { list -> list.map { it.toStop() } }

    override fun observeIsFavorite(stopId: String) =
        dao.observeAll().map { list -> list.any { it.stopId == stopId } }

    override suspend fun add(stop: Stop) {
        val next = (dao.observeAll().first().maxOfOrNull { it.position } ?: -1) + 1
        dao.upsert(FavoriteStopEntity(stop.id, stop.name, stop.lat, stop.lon, position = next))
    }

    override suspend fun remove(stopId: String) = dao.delete(stopId)

    override suspend fun rename(stopId: String, name: String) {
        if (name.isNotBlank()) dao.rename(stopId, name.trim())
    }

    override suspend fun reorder(stopIds: List<String>) =
        stopIds.forEachIndexed { index, id -> dao.setPosition(id, index) }
}
