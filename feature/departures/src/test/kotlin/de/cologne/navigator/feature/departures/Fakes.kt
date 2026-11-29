package de.cologne.navigator.feature.departures

import de.cologne.navigator.core.data.DepartureRepository
import de.cologne.navigator.core.data.FavoriteStopsRepository
import de.cologne.navigator.core.data.LocationProvider
import de.cologne.navigator.core.data.StopRepository
import de.cologne.navigator.core.model.Departure
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.TransportMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(val dispatcher: TestDispatcher = UnconfinedTestDispatcher()) : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)
    override fun finished(description: Description) = Dispatchers.resetMain()
}

val NEUMARKT = Stop("de-DELFI_de:05315:11111:1:11", "Köln Neumarkt", 50.93577, 6.947732, setOf(TransportMode.TRAM))
val POSTSTR = Stop("de-DELFI_de:05315:11112:1:11", "Köln Poststr.", 50.93168, 6.95005, setOf(TransportMode.TRAM))
val NOW: Instant = Instant.parse("2026-11-28T20:30:00Z")

fun departure(line: String, mode: TransportMode, inMinutes: Int, delay: Int = 0) = Departure(
    tripId = "$line-$inMinutes",
    line = Line(line, mode),
    headsign = "Ziel $line",
    scheduledTime = NOW + inMinutes.minutes,
    estimatedTime = NOW + (inMinutes + delay).minutes,
    isRealtime = true,
    isCancelled = false,
    track = "1",
)

class FakeStopRepository : StopRepository {
    var results: List<Stop> = listOf(NEUMARKT)
    var nearbyResults: List<Stop> = listOf(POSTSTR, NEUMARKT)
    var fail = false
    val queries = mutableListOf<String>()

    override suspend fun search(query: String): List<Stop> {
        queries += query
        if (fail) error("offline")
        return results
    }

    override suspend fun nearby(point: GeoPoint): List<Stop> {
        if (fail) error("offline")
        return nearbyResults
    }
}

class FakeDepartureRepository : DepartureRepository {
    var departures: List<Departure> = emptyList()
    var fail = false
    var calls = 0
    var lastTime: kotlinx.datetime.Instant? = null

    override suspend fun departures(stopId: String, time: kotlinx.datetime.Instant?): List<Departure> {
        calls++
        lastTime = time
        if (fail) error("offline")
        return departures
    }
}

class FakeFavoriteStopsRepository : FavoriteStopsRepository {
    val favorites = MutableStateFlow<List<Stop>>(emptyList())
    override fun observeFavorites() = favorites
    override fun observeIsFavorite(stopId: String) = favorites.map { list -> list.any { it.id == stopId } }
    override suspend fun add(stop: Stop) { favorites.value = favorites.value + stop }
    override suspend fun remove(stopId: String) { favorites.value = favorites.value.filterNot { it.id == stopId } }
    override suspend fun rename(stopId: String, name: String) { favorites.value = favorites.value.map { if (it.id == stopId) it.copy(name = name) else it } }
    override suspend fun reorder(stopIds: List<String>) { favorites.value = stopIds.mapNotNull { id -> favorites.value.firstOrNull { it.id == id } } }
}

class FakeLocationProvider(var permission: Boolean = false, var location: GeoPoint? = null) : LocationProvider {
    override fun hasPermission() = permission
    override suspend fun currentLocation() = if (permission) location else null
}

class FixedClock(var now: Instant = NOW) : Clock {
    override fun now() = now
}
