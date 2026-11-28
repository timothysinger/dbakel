package de.cologne.navigator.core.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [FavoriteStopEntity::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun favoriteStopDao(): FavoriteStopDao
}
