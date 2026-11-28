package de.cologne.navigator

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import de.cologne.navigator.core.data.DepartureRepository
import de.cologne.navigator.core.data.FavoriteStopsRepository
import de.cologne.navigator.core.data.LocationProvider
import de.cologne.navigator.core.data.StopRepository
import de.cologne.navigator.core.data.di.DataModule
import de.cologne.navigator.core.model.Departure
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.TransportMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Clock
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

val TEST_NEUMARKT = Stop("de-DELFI_de:05315:11111:1:11", "Köln Neumarkt", 50.93577, 6.947732, setOf(TransportMode.TRAM, TransportMode.BUS))

/** Ersetzt Transitous, Room und Standort durch feste Testdaten. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [DataModule::class])
object FakeDataModule {

    @Provides
    @Singleton
    fun stops(): StopRepository = object : StopRepository {
        override suspend fun search(query: String) =
            listOf(TEST_NEUMARKT, Stop("x", "Köln Neusser Str./Gürtel", 50.96, 6.95, setOf(TransportMode.TRAM)))
        override suspend fun nearby(point: GeoPoint) = emptyList<Stop>()
    }

    @Provides
    @Singleton
    fun departures(clock: Clock): DepartureRepository = object : DepartureRepository {
        override suspend fun departures(stopId: String): List<Departure> {
            val now = clock.now()
            fun dep(line: Line, headsign: String, inMin: Int, delay: Int, track: String?, realtime: Boolean = true, cancelled: Boolean = false) =
                Departure("$headsign-$inMin", line, headsign, now + inMin.minutes, now + (inMin + delay).minutes, realtime, cancelled, track)
            val l1 = Line("1", TransportMode.TRAM, 0xFFE1081C, 0xFFFFFFFF)
            val l18 = Line("18", TransportMode.TRAM, 0xFF85D1F5, 0xFF000000)
            val l7 = Line("7", TransportMode.TRAM, 0xFFF39B9A, 0xFFFFFFFF)
            val b136 = Line("136", TransportMode.BUS, 0xFFBC866D, 0xFFFFFFFF)
            return listOf(
                dep(l18, "Köln Klettenberg Klettenbergpark", 0, 0, "2"),
                dep(l1, "Köln Weiden West", 2, 14, "4"),
                dep(b136, "Köln Lindenthal Hohenlind", 4, 0, null),
                dep(l7, "Köln Zündorf", 6, 1, "3"),
                dep(l18, "Bonn Hbf", 9, 3, "2"),
                dep(l1, "Bensberg", 11, 0, "3", realtime = false),
                dep(l7, "Köln Frechen-Benzelrath", 14, 0, "4", cancelled = true),
                dep(l18, "Köln Thielenbruch", 75, 0, "1"),
            )
        }
    }

    @Provides
    @Singleton
    fun favorites(): FavoriteStopsRepository = object : FavoriteStopsRepository {
        val favorites = MutableStateFlow<List<Stop>>(emptyList())
        override fun observeFavorites() = favorites
        override fun observeIsFavorite(stopId: String) = favorites.map { list -> list.any { it.id == stopId } }
        override suspend fun add(stop: Stop) { favorites.value = favorites.value + stop }
        override suspend fun remove(stopId: String) { favorites.value = favorites.value.filterNot { it.id == stopId } }
    }

    @Provides
    fun location(): LocationProvider = object : LocationProvider {
        override fun hasPermission() = false
        override suspend fun currentLocation(): GeoPoint? = null
    }
}
