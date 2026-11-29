package de.cologne.navigator.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey
import de.cologne.navigator.core.model.Stop

@Entity(tableName = "favorite_stops")
data class FavoriteStopEntity(
    @PrimaryKey val stopId: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    /** Reihenfolge auf dem Startscreen. */
    val position: Int,
)

fun FavoriteStopEntity.toStop() = Stop(id = stopId, name = name, lat = lat, lon = lon)
