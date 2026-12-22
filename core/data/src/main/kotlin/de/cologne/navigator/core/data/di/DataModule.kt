package de.cologne.navigator.core.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import de.cologne.navigator.core.data.DepartureRepository
import de.cologne.navigator.core.data.FavoriteStopsRepository
import de.cologne.navigator.core.data.FusedLocationProvider
import de.cologne.navigator.core.data.AlertRepository
import de.cologne.navigator.core.data.AssetStopTilesSource
import de.cologne.navigator.core.data.DefaultStopMapRepository
import de.cologne.navigator.core.data.StopMapRepository
import de.cologne.navigator.core.data.StopTilesSource
import de.cologne.navigator.core.data.AssetLinesSource
import de.cologne.navigator.core.data.DefaultAlertRepository
import de.cologne.navigator.core.data.DefaultLineRepository
import de.cologne.navigator.core.data.JourneyRepository
import de.cologne.navigator.core.data.LineRepository
import de.cologne.navigator.core.data.LinesSource
import de.cologne.navigator.core.data.LineShapeStore
import de.cologne.navigator.core.data.RoomLineShapeStore
import de.cologne.navigator.core.data.RoomSearchHistoryStore
import de.cologne.navigator.core.data.SearchHistoryStore
import de.cologne.navigator.core.data.PlaceRepository
import de.cologne.navigator.core.data.RoomSavedSearchRepository
import de.cologne.navigator.core.data.SavedSearchRepository
import de.cologne.navigator.core.data.TransitousJourneyRepository
import de.cologne.navigator.core.data.TransitousPlaceRepository
import de.cologne.navigator.core.data.LocationProvider
import de.cologne.navigator.core.data.RoomFavoriteStopsRepository
import de.cologne.navigator.core.data.StopRepository
import de.cologne.navigator.core.data.TransitousDepartureRepository
import de.cologne.navigator.core.data.TransitousStopRepository
import de.cologne.navigator.core.data.ConnectivityNetworkMonitor
import de.cologne.navigator.core.data.DataStoreSettingsRepository
import de.cologne.navigator.core.data.NetworkMonitor
import de.cologne.navigator.core.data.SettingsRepository
import de.cologne.navigator.core.data.tracking.RoomTrackedJourneyRepository
import de.cologne.navigator.core.data.tracking.TrackedJourneyRepository
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds internal abstract fun stops(impl: TransitousStopRepository): StopRepository
    @Binds internal abstract fun departures(impl: TransitousDepartureRepository): DepartureRepository
    @Binds internal abstract fun favorites(impl: RoomFavoriteStopsRepository): FavoriteStopsRepository
    @Binds internal abstract fun location(impl: FusedLocationProvider): LocationProvider
    @Binds internal abstract fun places(impl: TransitousPlaceRepository): PlaceRepository
    @Binds internal abstract fun journeys(impl: TransitousJourneyRepository): JourneyRepository
    @Binds internal abstract fun savedSearches(impl: RoomSavedSearchRepository): SavedSearchRepository
    @Binds internal abstract fun lines(impl: DefaultLineRepository): LineRepository
    @Binds internal abstract fun alerts(impl: DefaultAlertRepository): AlertRepository
    @Binds internal abstract fun linesSource(impl: AssetLinesSource): LinesSource
    @Binds internal abstract fun stopMap(impl: DefaultStopMapRepository): StopMapRepository
    @Binds internal abstract fun stopTiles(impl: AssetStopTilesSource): StopTilesSource
    @Binds internal abstract fun lineShapes(impl: RoomLineShapeStore): LineShapeStore
    @Binds internal abstract fun searchHistory(impl: RoomSearchHistoryStore): SearchHistoryStore
    @Binds internal abstract fun settings(impl: DataStoreSettingsRepository): SettingsRepository
    @Binds internal abstract fun network(impl: ConnectivityNetworkMonitor): NetworkMonitor
    @Binds internal abstract fun tracked(impl: RoomTrackedJourneyRepository): TrackedJourneyRepository
}

@Module
@InstallIn(SingletonComponent::class)
internal object SettingsStoreModule {
    @dagger.Provides
    @Singleton
    fun settingsStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }
}

@Module
@InstallIn(SingletonComponent::class)
internal object ClockModule {
    @dagger.Provides
    fun clock(): kotlinx.datetime.Clock = kotlinx.datetime.Clock.System
}
