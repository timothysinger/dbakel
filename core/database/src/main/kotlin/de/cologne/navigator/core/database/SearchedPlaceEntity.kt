package de.cologne.navigator.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

/**
 * Ein Ort, den der Nutzer in einer Suche gewählt hat (Abfahrten, Route, „Wohin?“). Dient dazu, bekannte
 * Haltestellen in späteren Suchen weiter oben zu zeigen.
 *
 * @property key Transitous-ID der Haltestelle, sonst gerundete Koordinaten
 * @property kind Name von `Place.Kind`
 */
@Entity(tableName = "searched_places")
data class SearchedPlaceEntity(
    @PrimaryKey val key: String,
    val name: String,
    val stopId: String?,
    val lat: Double,
    val lon: Double,
    val kind: String,
    val count: Int,
    val lastUsedEpochMillis: Long,
)

@Dao
interface SearchedPlaceDao {
    @Query("SELECT * FROM searched_places ORDER BY lastUsedEpochMillis DESC")
    suspend fun all(): List<SearchedPlaceEntity>

    @Query("SELECT * FROM searched_places WHERE `key` = :key")
    suspend fun find(key: String): SearchedPlaceEntity?

    @Upsert
    suspend fun upsert(entity: SearchedPlaceEntity)

    /** Behält nur die [keep] zuletzt genutzten Einträge. */
    @Query("DELETE FROM searched_places WHERE `key` NOT IN (SELECT `key` FROM searched_places ORDER BY lastUsedEpochMillis DESC LIMIT :keep)")
    suspend fun trim(keep: Int)
}
