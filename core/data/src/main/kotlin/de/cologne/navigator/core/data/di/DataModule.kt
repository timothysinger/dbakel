package de.cologne.navigator.core.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import de.cologne.navigator.core.data.DepartureRepository
import de.cologne.navigator.core.data.FavoriteStopsRepository
import de.cologne.navigator.core.data.FusedLocationProvider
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
}

@Module
@InstallIn(SingletonComponent::class)
internal object ClockModule {
    @dagger.Provides
    fun clock(): kotlinx.datetime.Clock = kotlinx.datetime.Clock.System
}
