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

    @Query("DELETE FROM favorite_stops WHERE stopId = :stopId")
    suspend fun delete(stopId: String)
}
