package de.cologne.navigator.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Gespeicherte Suche („Zuhause → Arbeit“).
 * Start, Ziel und Optionen liegen als JSON in [routeJson]; das Format gehört zu `core:data`.
 */
@Entity(tableName = "saved_searches")
data class SavedSearchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val routeJson: String,
    val position: Int,
)

/** Zuletzt gesuchte Verbindung; [key] fasst Start und Ziel zusammen, damit jede nur einmal vorkommt. */
@Entity(tableName = "recent_searches")
data class RecentSearchEntity(
    @PrimaryKey val key: String,
    val routeJson: String,
    val lastUsedEpochMillis: Long,
)

@Dao
interface SavedSearchDao {
    @Query("SELECT * FROM saved_searches ORDER BY position")
    fun observeAll(): Flow<List<SavedSearchEntity>>

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM saved_searches")
    suspend fun nextPosition(): Int

    @Upsert
    suspend fun upsert(entity: SavedSearchEntity): Long

    @Query("UPDATE saved_searches SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("UPDATE saved_searches SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Long, position: Int)

    @Query("DELETE FROM saved_searches WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface RecentSearchDao {
    @Query("SELECT * FROM recent_searches ORDER BY lastUsedEpochMillis DESC LIMIT :limit")
    fun observeLatest(limit: Int): Flow<List<RecentSearchEntity>>

    @Upsert
    suspend fun upsert(entity: RecentSearchEntity)

    /** Behält nur die [keep] neuesten Einträge. */
    @Query(
        "DELETE FROM recent_searches WHERE key NOT IN " +
            "(SELECT key FROM recent_searches ORDER BY lastUsedEpochMillis DESC LIMIT :keep)",
    )
    suspend fun trim(keep: Int)

    @Query("DELETE FROM recent_searches")
    suspend fun clear()
}
