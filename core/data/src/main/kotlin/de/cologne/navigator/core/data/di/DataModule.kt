package de.cologne.navigator.core.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import de.cologne.navigator.core.data.DepartureRepository
import de.cologne.navigator.core.data.FavoriteStopsRepository
import de.cologne.navigator.core.data.FusedLocationProvider
import de.cologne.navigator.core.data.AlertRepository
import de.cologne.navigator.core.data.AssetLinesSource
import de.cologne.navigator.core.data.DefaultAlertRepository
import de.cologne.navigator.core.data.DefaultLineRepository
import de.cologne.navigator.core.data.JourneyRepository
import de.cologne.navigator.core.data.LineRepository
import de.cologne.navigator.core.data.LinesSource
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
}

@Module
@InstallIn(SingletonComponent::class)
internal object ClockModule {
    @dagger.Provides
    fun clock(): kotlinx.datetime.Clock = kotlinx.datetime.Clock.System
}
