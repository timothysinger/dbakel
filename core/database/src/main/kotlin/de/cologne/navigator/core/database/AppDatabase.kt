package de.cologne.navigator.core.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [FavoriteStopEntity::class, SavedSearchEntity::class, RecentSearchEntity::class, TrackedJourneyEntity::class],
    version = 3,
    exportSchema = true,
    autoMigrations = [
        // 1 -> 2: gespeicherte Suchen und Verlauf (nur neue Tabellen)
        AutoMigration(from = 1, to = 2),
        // 2 -> 3: „Meine Fahrten“ (nur neue Tabelle)
        AutoMigration(from = 2, to = 3),
    ],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun favoriteStopDao(): FavoriteStopDao
    abstract fun savedSearchDao(): SavedSearchDao
    abstract fun recentSearchDao(): RecentSearchDao
    abstract fun trackedJourneyDao(): TrackedJourneyDao
}
