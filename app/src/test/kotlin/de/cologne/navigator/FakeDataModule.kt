package de.cologne.navigator

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import de.cologne.navigator.core.data.AlertRepository
import de.cologne.navigator.core.data.AlertsSnapshot
import de.cologne.navigator.core.data.DepartureRepository
import de.cologne.navigator.core.data.FavoriteStopsRepository
import de.cologne.navigator.core.data.JourneyRepository
import de.cologne.navigator.core.data.LineRepository
import de.cologne.navigator.core.data.PlaceRepository
import de.cologne.navigator.core.data.SavedSearchRepository
import de.cologne.navigator.core.data.LocationProvider
import de.cologne.navigator.core.data.StopMapRepository
import de.cologne.navigator.core.data.StopRepository
import de.cologne.navigator.core.model.GeoBounds
import de.cologne.navigator.core.model.MapStop
import de.cologne.navigator.core.data.NetworkMonitor
import de.cologne.navigator.core.data.SettingsRepository
import de.cologne.navigator.core.data.tracking.TrackedJourney
import de.cologne.navigator.core.data.tracking.TrackedJourneyRepository
import de.cologne.navigator.core.model.AppSettings
import de.cologne.navigator.core.model.ThemeMode
import de.cologne.navigator.core.data.di.DataModule
import de.cologne.navigator.core.model.AlertSource
import de.cologne.navigator.core.model.Departure
import de.cologne.navigator.core.model.ServiceAlert
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Journey
import de.cologne.navigator.core.model.JourneyPage
import de.cologne.navigator.core.model.JourneyQuery
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.model.LegStop
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.LineDirection
import de.cologne.navigator.core.model.LineStop
import de.cologne.navigator.core.model.TransitLine
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.Route
import de.cologne.navigator.core.model.SavedSearch
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.TransportMode
import de.cologne.navigator.core.model.urbanRailMode
import de.cologne.navigator.core.model.toPlace
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Clock
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

/** Netzstatus zum Umschalten im Test. */
class TestNetworkMonitor : NetworkMonitor {
    val online = MutableStateFlow(true)
    override val isOnline = online
}

val TEST_EHRENFELD = Place("Köln Ehrenfeld Bf", 50.9516, 6.9177, stopId = "de-DELFI_de:05315:14201", area = "Ehrenfeld, Köln")
val TEST_NEUMARKT = Stop("de-DELFI_de:05315:11111:1:11", "Köln Neumarkt", 50.93577, 6.947732, setOf(TransportMode.LIGHT_RAIL, TransportMode.BUS))

val TEST_PLAERRER = Stop("de-DELFI_de:09564:510", "Nürnberg Plärrer", 49.44809, 11.0648, setOf(TransportMode.SUBWAY, TransportMode.TRAM))
val TEST_POSTPLATZ = Stop("de-DELFI_de:14612:37", "Dresden Postplatz", 51.05083, 13.73352, setOf(TransportMode.TRAM))

/** Ersetzt Transitous, Room und Standort durch feste Testdaten. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [DataModule::class])
object FakeDataModule {

    @Provides
    @Singleton
    fun stops(): StopRepository = object : StopRepository {
        override suspend fun search(query: String) =
            listOf(TEST_PLAERRER, TEST_POSTPLATZ).filter { it.name.contains(query, ignoreCase = true) }
                .ifEmpty { listOf(TEST_NEUMARKT, Stop("x", "Köln Neusser Str./Gürtel", 50.96, 6.95, setOf(TransportMode.LIGHT_RAIL))) }
        override suspend fun nearby(point: GeoPoint) = emptyList<Stop>()
    }

    @Provides
    @Singleton
    fun departures(clock: Clock): DepartureRepository = object : DepartureRepository {
        override suspend fun departures(stopId: String, time: kotlinx.datetime.Instant?): List<Departure> {
            val now = clock.now()
            fun dep(line: Line, headsign: String, inMin: Int, delay: Int, track: String?, realtime: Boolean = true, cancelled: Boolean = false) =
                Departure("$headsign-$inMin", line, headsign, now + inMin.minutes, now + (inMin + delay).minutes, realtime, cancelled, track)
            // Eingeordnet wie in der App nach Name und Lage
            fun urban(name: String, stop: Stop) = Line(name, urbanRailMode(name, GeoPoint(stop.lat, stop.lon)))
            when (stopId) {
                TEST_PLAERRER.id -> return listOf(
                    dep(urban("U2", TEST_PLAERRER), "Röthenbach", 1, 0, "2"),
                    dep(urban("4", TEST_PLAERRER), "Am Wegfeld", 3, 1, null),
                    dep(urban("U3", TEST_PLAERRER), "Nordwestring", 4, 0, "1"),
                    dep(urban("6", TEST_PLAERRER), "Doku-Zentrum", 7, 0, null),
                    dep(urban("U1", TEST_PLAERRER), "Fürth Hardhöhe", 8, 0, "1"),
                )
                TEST_POSTPLATZ.id -> return listOf(
                    dep(urban("4", TEST_POSTPLATZ), "Radebeul West", 1, 0, null),
                    dep(urban("11", TEST_POSTPLATZ), "Bühlau", 3, 2, null),
                    dep(Line("68", TransportMode.BUS), "Goppeln", 5, 0, null),
                    dep(urban("2", TEST_POSTPLATZ), "Gorbitz", 6, 0, null),
                )
            }
            val l1 = Line("1", TransportMode.LIGHT_RAIL, 0xFFE1081C, 0xFFFFFFFF)
            val l18 = Line("18", TransportMode.LIGHT_RAIL, 0xFF85D1F5, 0xFF000000)
            val l7 = Line("7", TransportMode.LIGHT_RAIL, 0xFFF39B9A, 0xFFFFFFFF)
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
        override suspend fun rename(stopId: String, name: String) { favorites.value = favorites.value.map { if (it.id == stopId) it.copy(name = name) else it } }
        override suspend fun reorder(stopIds: List<String>) { favorites.value = stopIds.mapNotNull { id -> favorites.value.firstOrNull { it.id == id } } }
    }

    @Provides
    @Singleton
    fun places(): PlaceRepository = object : PlaceRepository {
        override suspend fun search(query: String): List<Place> = when {
            query.contains("Neumarkt", ignoreCase = true) -> listOf(TEST_NEUMARKT.toPlace())
            else -> listOf(TEST_EHRENFELD, Place("Ehrenfeldgürtel", 50.951, 6.918, area = "Ehrenfeld, Köln"))
        }
    }

    @Provides
    @Singleton
    fun journeys(clock: Clock): JourneyRepository = object : JourneyRepository {
        private val cache = mutableMapOf<String, Journey>()
        override suspend fun search(query: JourneyQuery, cursor: String?): JourneyPage {
            val now = clock.now()
            fun stop(name: String, lat: Double, lon: Double, t: kotlinx.datetime.Instant, track: String? = null) =
                LegStop(name, null, lat, lon, t, t, track)
            val l3 = Line("3", TransportMode.LIGHT_RAIL, 0xFFF39B9A, 0xFFFFFFFF)
            val l18 = Line("18", TransportMode.LIGHT_RAIL, 0xFF85D1F5, 0xFF000000)
            val re8 = Line("RE8", TransportMode.REGIONAL, 0xFF0062AE, 0xFFFFFFFF)
            val t1 = now + 3.minutes
            val direct = Journey(
                "direct",
                listOf(
                    Leg.Transit(
                        stop("Köln Neumarkt", 50.9357, 6.9477, t1, "1"), stop("Köln Ehrenfeld Venloer Str./Gürtel", 50.9475, 6.9175, t1 + 10.minutes, "2"),
                        t1 + 2.minutes, t1 + 12.minutes, emptyList(), t1, t1 + 10.minutes, l3, "Köln Bocklemünd", "trip-3",
                        listOf(stop("Köln Rudolfplatz", 50.9365, 6.9395, t1 + 3.minutes), stop("Köln Friesenplatz", 50.9405, 6.9395, t1 + 5.minutes)),
                        isRealtime = true, isCancelled = false,
                    ),
                    Leg.Walk(
                        stop("Köln Ehrenfeld Venloer Str./Gürtel", 50.9475, 6.9175, t1 + 12.minutes), stop("Köln Ehrenfeld Bf", 50.9516, 6.9177, t1 + 17.minutes),
                        t1 + 12.minutes, t1 + 17.minutes, emptyList(), 420.0,
                    ),
                ),
            )
            val t2 = now + 9.minutes
            val transfer = Journey(
                "transfer",
                listOf(
                    Leg.Transit(
                        stop("Köln Neumarkt", 50.9357, 6.9477, t2, "1"), stop("Köln Dom/Hbf", 50.9418, 6.9576, t2 + 3.minutes, "1"),
                        t2, t2 + 3.minutes, emptyList(), t2, t2 + 3.minutes, l18, "Köln Thielenbruch", "trip-18", emptyList(),
                        isRealtime = true, isCancelled = false,
                    ),
                    Leg.Walk(stop("Köln Dom/Hbf", 50.9418, 6.9576, t2 + 3.minutes), stop("Köln Hbf", 50.943, 6.9587, t2 + 5.minutes), t2 + 3.minutes, t2 + 5.minutes, emptyList(), 216.0),
                    Leg.Transit(
                        stop("Köln Hbf", 50.943, 6.9587, t2 + 5.minutes, "4"), stop("Köln Ehrenfeld Bf", 50.9516, 6.9177, t2 + 9.minutes, "2"),
                        t2 + 6.minutes, t2 + 10.minutes, emptyList(), t2 + 5.minutes, t2 + 9.minutes, re8, "Rommerskirchen", "trip-re8", emptyList(),
                        isRealtime = true, isCancelled = false,
                    ),
                ),
            )
            return JourneyPage(listOf(direct, transfer), earlierCursor = "E", laterCursor = "L")
                .also { page -> page.journeys.forEach { cache[it.id] = it } }
        }
        override fun cached(journeyId: String) = cache[journeyId]
    }

    @Provides
    @Singleton
    fun savedSearches(): SavedSearchRepository = object : SavedSearchRepository {
        val saved = MutableStateFlow<List<SavedSearch>>(emptyList())
        val recent = MutableStateFlow<List<Route>>(emptyList())
        override fun observeSaved() = saved
        override suspend fun save(name: String, route: Route): Long {
            val id = saved.value.size + 1L
            saved.value = saved.value + SavedSearch(id, name, route)
            return id
        }
        override suspend fun rename(id: Long, name: String) { saved.value = saved.value.map { if (it.id == id) it.copy(name = name) else it } }
        override suspend fun delete(id: Long) { saved.value = saved.value.filterNot { it.id == id } }
        override suspend fun reorder(ids: List<Long>) { saved.value = ids.mapNotNull { id -> saved.value.firstOrNull { it.id == id } } }
        override fun observeRecent(limit: Int) = recent
        override suspend fun addRecent(route: Route) { recent.value = listOf(route) + recent.value.filterNot { it == route } }
        override suspend fun clearRecent() { recent.value = emptyList() }
    }

    @Provides
    @Singleton
    fun lines(clock: Clock): LineRepository = object : LineRepository {
        val l18 = TransitLine(
            Line("18", TransportMode.LIGHT_RAIL, 0xFF85D1F5, 0xFF000000),
            listOf(
                LineDirection("Köln Klettenbergpark", listOf(LineStop("Köln Thielenbruch", 50.98, 7.07), LineStop("Köln Neumarkt", 50.9357, 6.9477), LineStop("Köln Klettenbergpark", 50.91, 6.92))),
                LineDirection("Köln Thielenbruch", listOf(LineStop("Köln Klettenbergpark", 50.91, 6.92), LineStop("Köln Neumarkt", 50.9357, 6.9477), LineStop("Köln Thielenbruch", 50.98, 7.07))),
            ),
        )
        val l1 = TransitLine(
            Line("1", TransportMode.LIGHT_RAIL, 0xFFE1081C, 0xFFFFFFFF),
            listOf(LineDirection("Köln Weiden West", listOf(LineStop("Bergisch Gladbach Bensberg", 50.96, 7.16), LineStop("Köln Neumarkt", 50.9357, 6.9477), LineStop("Köln Weiden West", 50.94, 6.82)))),
        )
        val all = listOf(l1, l18)
        override suspend fun lines() = all
        override suspend fun line(id: String) = all.firstOrNull { it.id == id }
        override suspend fun linesAt(stopName: String) = all.filter { l -> l.directions.any { d -> d.stops.any { it.name == stopName } } }
        override suspend fun liveTrip(line: TransitLine, direction: LineDirection): Leg.Transit? = null
        override suspend fun resolveStop(stop: LineStop): Stop? = TEST_NEUMARKT.takeIf { stop.name == TEST_NEUMARKT.name }
        override suspend fun trip(tripId: String): Leg.Transit {
            val now = clock.now()
            fun s(name: String, min: Int, track: String?) = LegStop(name, "id-$name", 50.93, 6.94, now + min.minutes, now + (min + 2).minutes, track)
            return Leg.Transit(
                s("Köln Neumarkt", 0, "4"), s("Köln Weiden West", 20, "1"), now + 2.minutes, now + 22.minutes, emptyList(),
                now, now + 20.minutes, Line("1", TransportMode.LIGHT_RAIL, 0xFFE1081C, 0xFFFFFFFF), "Köln Weiden West", tripId,
                listOf(s("Köln Rudolfplatz", 3, "2"), s("Köln Moltkestr.", 5, "2"), s("Köln Aachener Str./Gürtel", 8, "2")),
                isRealtime = true, isCancelled = false,
            )
        }
    }

    @Provides
    @Singleton
    fun alerts(clock: Clock): AlertRepository = object : AlertRepository {
        val list = listOf(
            ServiceAlert("kvb:18", AlertSource.KVB, listOf(Line("18", TransportMode.LIGHT_RAIL, 0xFF85D1F5, 0xFF000000)), "Linie 18. Störung zwischen Neumarkt und Appellhofplatz", "Zwischen Neumarkt und Appellhofplatz fahren Ersatzbusse."),
            ServiceAlert("kvb:136", AlertSource.KVB, listOf(Line("136", TransportMode.BUS)), "Linie 136. Umleitung", "Die Haltestelle Moltkestr. ist verlegt."),
        )
        override suspend fun alerts(forceRefresh: Boolean) = AlertsSnapshot(list, clock.now())
        override suspend fun alertsFor(lineId: String) = list.filter { a -> a.lines.any { it.key == lineId } }
    }

    @Provides
    @Singleton
    fun stopMap(): StopMapRepository = object : StopMapRepository {
        override suspend fun stops(bounds: GeoBounds, withBus: Boolean) = listOf(
            // Mehr Linien, als in eine Zeile passen
            MapStop(
                TEST_NEUMARKT.name, GeoPoint(TEST_NEUMARKT.lat, TEST_NEUMARKT.lon),
                listOf("1", "3", "4", "7", "9", "16", "18").map { Line(it, TransportMode.LIGHT_RAIL, 0xFFE1081C, 0xFFFFFFFF) } +
                    Line("S12", TransportMode.SUBURBAN) + listOf("136", "146").map { Line(it, TransportMode.BUS) },
            ),
        ).filter { it.location in bounds }
    }

    @Provides
    @Singleton
    fun tracked(): TrackedJourneyRepository = FakeTrackedJourneyRepository()

    @Provides
    @Singleton
    fun settings(): SettingsRepository = object : SettingsRepository {
        val state = MutableStateFlow(AppSettings())
        override val settings = state
        override suspend fun setThemeMode(mode: ThemeMode) { state.value = state.value.copy(themeMode = mode) }
        override suspend fun setMapLines(lineIds: Set<String>) { state.value = state.value.copy(mapLines = lineIds) }
        override suspend fun setReminderLeadMinutes(minutes: Int) { state.value = state.value.copy(reminderLeadMinutes = minutes) }
        override suspend fun setHome(point: de.cologne.navigator.core.model.GeoPoint?) { state.value = state.value.copy(home = point) }
    }

    @Provides
    @Singleton
    fun network(): NetworkMonitor = TestNetworkMonitor()

    @Provides
    fun location(): LocationProvider = object : LocationProvider {
        override fun hasPermission() = false
        override suspend fun currentLocation(): GeoPoint? = null
    }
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
