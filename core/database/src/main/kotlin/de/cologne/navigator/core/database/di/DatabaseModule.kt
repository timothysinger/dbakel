package de.cologne.navigator.core.database.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import de.cologne.navigator.core.database.AppDatabase
import de.cologne.navigator.core.database.FavoriteStopDao
import de.cologne.navigator.core.database.LineShapeDao
import de.cologne.navigator.core.database.RecentSearchDao
import de.cologne.navigator.core.database.SavedSearchDao
import de.cologne.navigator.core.database.SearchedPlaceDao
import de.cologne.navigator.core.database.TrackedJourneyDao
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "cologne-navigator.db").build()

    @Provides
    fun provideFavoriteStopDao(db: AppDatabase): FavoriteStopDao = db.favoriteStopDao()

    @Provides
    fun provideSavedSearchDao(db: AppDatabase): SavedSearchDao = db.savedSearchDao()

    @Provides
    fun provideRecentSearchDao(db: AppDatabase): RecentSearchDao = db.recentSearchDao()

    @Provides
    fun provideTrackedJourneyDao(db: AppDatabase): TrackedJourneyDao = db.trackedJourneyDao()

    @Provides
    fun provideLineShapeDao(db: AppDatabase): LineShapeDao = db.lineShapeDao()

    @Provides
    fun provideSearchedPlaceDao(db: AppDatabase): SearchedPlaceDao = db.searchedPlaceDao()
}
