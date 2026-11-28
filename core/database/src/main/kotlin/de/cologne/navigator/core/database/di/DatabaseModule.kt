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
}
