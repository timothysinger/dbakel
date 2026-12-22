package de.cologne.navigator.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.PrimaryKey
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Gespeicherter Streckenverlauf einer Linienrichtung, einmal von Transitous geholt (Liniendetail, Fahrtverlauf,
 * Verbindungen oder „Genaue Verläufe“ auf der Linienkarte). Gilt für alle Regionen, in denen die Linie vorkommt.
 *
 * @property key Verkehrsmittel, Name, erster und letzter Halt der Richtung, z. B. `TRAM:18|Köln Buchheim|Bonn Hbf`
 * @property polyline Verlauf als Google-Polyline (Genauigkeit 5)
 */
@Entity(tableName = "line_shapes")
data class LineShapeEntity(
    @PrimaryKey val key: String,
    val polyline: String,
    val color: Long? = null,
    val textColor: Long? = null,
    val fetchedEpochMillis: Long,
)

@Dao
interface LineShapeDao {
    @Query("SELECT * FROM line_shapes")
    fun observeAll(): Flow<List<LineShapeEntity>>

    @Upsert
    suspend fun upsert(entity: LineShapeEntity)
}
