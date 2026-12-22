package de.cologne.navigator.feature.journey

import de.cologne.navigator.core.data.FavoriteStopsRepository
import de.cologne.navigator.core.data.JourneyRepository
import de.cologne.navigator.core.data.LocationProvider
import de.cologne.navigator.core.data.PlaceRepository
import de.cologne.navigator.core.data.SavedSearchRepository
import de.cologne.navigator.core.data.StopRepository
import de.cologne.navigator.core.data.SettingsRepository
import de.cologne.navigator.core.model.AppSettings
import de.cologne.navigator.core.model.ThemeMode
import de.cologne.navigator.core.data.tracking.TrackedJourney
import de.cologne.navigator.core.data.tracking.TrackedJourneyRepository
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Journey
import de.cologne.navigator.core.model.JourneyPage
import de.cologne.navigator.core.model.JourneyQuery
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.model.LegStop
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.Route
import de.cologne.navigator.core.model.SavedSearch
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
import kotlinx.datetime.Instant
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(val dispatcher: TestDispatcher = UnconfinedTestDispatcher()) : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)
    override fun finished(description: Description) = Dispatchers.resetMain()
}

val NEUMARKT = Place("Köln Neumarkt", 50.93577, 6.947732, stopId = "de-DELFI_de:05315:11111:1:11")
val EHRENFELD = Place("Köln Ehrenfeld Bf", 50.9516, 6.9177, stopId = "de-DELFI_de:05315:14201")
val T0: Instant = Instant.parse("2026-11-28T20:30:00Z")

fun journey(id: String, startMinutes: Int, line: String = "3"): Journey {
    val start = T0 + startMinutes.minutes
    val stop = { name: String -> LegStop(name, null, 50.9, 6.9, start, start, null) }
    return Journey(
        id,
        listOf(
            Leg.Transit(
                stop("A"), stop("B"), start, start + 10.minutes, emptyList(), start, start + 10.minutes,
                Line(line, TransportMode.TRAM), "Ziel", "trip-$id", emptyList(), isRealtime = true, isCancelled = false,
            ),
        ),
    )
}

class FakePlaceRepository : PlaceRepository {
    var results = listOf(NEUMARKT)
    override suspend fun search(query: String) = results
}

class FakeStopRepository : StopRepository {
    var nearby = listOf(
        Stop("de-DELFI_de:05315:11112:1:11", "Köln Poststr.", 50.93168, 6.95005),
        Stop("de-DELFI_de:05315:11111:1:11", "Köln Neumarkt", 50.93577, 6.947732),
    )
    var fail = false
    override suspend fun search(query: String) = emptyList<Stop>()
    override suspend fun nearby(point: GeoPoint): List<Stop> {
        if (fail) error("offline")
        return nearby
    }
}

class FakeLocationProvider(var permission: Boolean = true, var location: GeoPoint? = GeoPoint(50.93, 6.95)) : LocationProvider {
    override fun hasPermission() = permission
    override suspend fun currentLocation() = if (permission) location else null
}

class FakeSavedSearchRepository : SavedSearchRepository {
    val saved = MutableStateFlow<List<SavedSearch>>(emptyList())
    val recent = MutableStateFlow<List<Route>>(emptyList())
    private var nextId = 1L
    override fun observeSaved() = saved
    override suspend fun save(name: String, route: Route): Long {
        val id = nextId++
        saved.value = saved.value + SavedSearch(id, name, route)
        return id
    }
    override suspend fun rename(id: Long, name: String) {
        saved.value = saved.value.map { if (it.id == id) it.copy(name = name) else it }
    }
    override suspend fun delete(id: Long) { saved.value = saved.value.filterNot { it.id == id } }
    override suspend fun reorder(ids: List<Long>) { saved.value = ids.mapNotNull { id -> saved.value.firstOrNull { it.id == id } } }
    override fun observeRecent(limit: Int) = recent.map { it.take(limit) }
    override suspend fun addRecent(route: Route) { recent.value = listOf(route) + recent.value.filterNot { it == route } }
    override suspend fun clearRecent() { recent.value = emptyList() }
}

class FakeFavoriteStopsRepository : FavoriteStopsRepository {
    val favorites = MutableStateFlow<List<Stop>>(emptyList())
    override fun observeFavorites() = favorites
    override fun observeIsFavorite(stopId: String) = favorites.map { l -> l.any { it.id == stopId } }
    override suspend fun add(stop: Stop) { favorites.value = favorites.value + stop }
    override suspend fun remove(stopId: String) { favorites.value = favorites.value.filterNot { it.id == stopId } }
    override suspend fun rename(stopId: String, name: String) { favorites.value = favorites.value.map { if (it.id == stopId) it.copy(name = name) else it } }
    override suspend fun reorder(stopIds: List<String>) { favorites.value = stopIds.mapNotNull { id -> favorites.value.firstOrNull { it.id == id } } }
}

class FakeJourneyRepository : JourneyRepository {
    /** Seiten nach Cursor; `null` = erste Seite. */
    val pages = mutableMapOf<String?, JourneyPage>()
    var fail = false
    val calls = mutableListOf<Pair<JourneyQuery, String?>>()
    override suspend fun search(query: JourneyQuery, cursor: String?): JourneyPage {
        calls += query to cursor
        if (fail) error("offline")
        return pages.getValue(cursor)
    }
    override fun cached(journeyId: String): Journey? =
        pages.values.flatMap { it.journeys }.firstOrNull { it.id == journeyId }
}

/** „Meine Fahrten“ im Speicher. */
class FakeTrackedJourneyRepository : TrackedJourneyRepository {
    val entries = MutableStateFlow<List<TrackedJourney>>(emptyList())
    override fun observe() = entries.map { list -> list.map { it.journey }.sortedBy { it.departure } }
    override suspend fun all() = entries.value
    override suspend fun track(journey: Journey) {
        if (entries.value.none { it.journey.id == journey.id }) entries.value = entries.value + TrackedJourney(journey)
    }
    override suspend fun untrack(journeyId: String) { entries.value = entries.value.filterNot { it.journey.id == journeyId } }
    override suspend fun update(tracked: TrackedJourney) {
        entries.value = entries.value.map { if (it.journey.id == tracked.journey.id) tracked else it }
    }
    override suspend fun removeArrivedBefore(time: kotlinx.datetime.Instant) {
        entries.value = entries.value.filterNot { it.journey.arrival < time }
    }
}

class FakeSettingsRepository : SettingsRepository {
    val state = MutableStateFlow(AppSettings())
    override val settings = state
    override suspend fun setThemeMode(mode: ThemeMode) { state.value = state.value.copy(themeMode = mode) }
    override suspend fun setMapLines(lineIds: Set<String>) { state.value = state.value.copy(mapLines = lineIds) }
    override suspend fun setReminderLeadMinutes(minutes: Int) { state.value = state.value.copy(reminderLeadMinutes = minutes) }
    override suspend fun setHome(point: GeoPoint?) { state.value = state.value.copy(home = point) }
}

class FakeLineRepository : de.cologne.navigator.core.data.LineRepository {
    val remembered = mutableListOf<List<de.cologne.navigator.core.model.Leg.Transit>>()
    override suspend fun lines() = emptyList<de.cologne.navigator.core.model.TransitLine>()
    override suspend fun line(id: String) = null
    override suspend fun linesAt(stopName: String) = emptyList<de.cologne.navigator.core.model.TransitLine>()
    override suspend fun liveTrip(line: de.cologne.navigator.core.model.TransitLine, direction: de.cologne.navigator.core.model.LineDirection) = null
    override suspend fun resolveStop(stop: de.cologne.navigator.core.model.LineStop) = null
    override suspend fun trip(tripId: String) = null
    override suspend fun rememberLegs(legs: List<de.cologne.navigator.core.model.Leg.Transit>) {
        remembered += legs
    }
}
