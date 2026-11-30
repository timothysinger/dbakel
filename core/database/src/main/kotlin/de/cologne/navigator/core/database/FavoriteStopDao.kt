package de.cologne.navigator.core.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteStopDao {
    @Query("SELECT * FROM favorite_stops ORDER BY position")
    fun observeAll(): Flow<List<FavoriteStopEntity>>

    @Upsert
    suspend fun upsert(stop: FavoriteStopEntity)

    @Query("UPDATE favorite_stops SET name = :name WHERE stopId = :stopId")
    suspend fun rename(stopId: String, name: String)

    @Query("UPDATE favorite_stops SET position = :position WHERE stopId = :stopId")
    suspend fun setPosition(stopId: String, position: Int)

    @Query("DELETE FROM favorite_stops WHERE stopId = :stopId")
    suspend fun delete(stopId: String)
}
