package de.cologne.navigator.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Verfolgte Verbindung („Meine Fahrten“). Die Verbindung liegt als JSON in [journeyJson] (Format gehört zu
 * `core:data`); Abfahrt und Ankunft stehen zum Sortieren und Aufräumen zusätzlich als Zahl daneben.
 */
@Entity(tableName = "tracked_journeys")
data class TrackedJourneyEntity(
    @PrimaryKey val id: String,
    val journeyJson: String,
    val departureEpochMillis: Long,
    val arrivalEpochMillis: Long,
    /** Schon gezeigte Benachrichtigungen (Schlüssel, durch Zeilenumbruch getrennt). */
    val notifiedKeys: String = "",
    /** Letzte Aktualisierung mit Live-Daten. */
    val lastRefreshEpochMillis: Long? = null,
)

@Dao
interface TrackedJourneyDao {
    @Query("SELECT * FROM tracked_journeys ORDER BY departureEpochMillis")
    fun observeAll(): Flow<List<TrackedJourneyEntity>>

    @Query("SELECT * FROM tracked_journeys ORDER BY departureEpochMillis")
    suspend fun getAll(): List<TrackedJourneyEntity>

    /** Schon verfolgt: unverändert lassen (gezeigte Benachrichtigungen bleiben gezeigt). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: TrackedJourneyEntity)

    /** Nur vorhandene Einträge; eine inzwischen entfernte Fahrt kommt so nicht zurück. */
    @Update
    suspend fun update(entity: TrackedJourneyEntity)

    @Query("DELETE FROM tracked_journeys WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM tracked_journeys WHERE arrivalEpochMillis < :epochMillis")
    suspend fun deleteArrivedBefore(epochMillis: Long)
}
