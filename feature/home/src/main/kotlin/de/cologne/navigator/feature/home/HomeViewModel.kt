package de.cologne.navigator.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cologne.navigator.core.data.AlertRepository
import de.cologne.navigator.core.data.DepartureRepository
import de.cologne.navigator.core.data.FavoriteStopsRepository
import de.cologne.navigator.core.data.JourneyRepository
import de.cologne.navigator.core.data.LocationProvider
import de.cologne.navigator.core.data.PlaceRepository
import de.cologne.navigator.core.data.SavedSearchRepository
import de.cologne.navigator.core.data.StopRepository
import de.cologne.navigator.core.data.SettingsRepository
import de.cologne.navigator.core.data.tracking.TrackedJourneyRepository
import de.cologne.navigator.core.model.Departure
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Journey
import de.cologne.navigator.core.model.JourneyQuery
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.Route
import de.cologne.navigator.core.model.SavedSearch
import de.cologne.navigator.core.model.ServiceAlert
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.location
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import javax.inject.Inject
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Nächste Verbindung einer gespeicherten Suche. */
sealed interface ConnectionPreview {
    data object Loading : ConnectionPreview
    /** Start oder Ziel ist „Aktueller Standort“, die App darf ihn aber nicht abfragen. */
    data object NeedsLocation : ConnectionPreview
    data object Unavailable : ConnectionPreview
    data object NoConnection : ConnectionPreview
    data class Next(val journey: Journey) : ConnectionPreview
}

data class SavedSearchCard(
    val search: SavedSearch,
    val preview: ConnectionPreview = ConnectionPreview.Loading,
    /** Meldungen zu Linien der nächsten Verbindung. */
    val alerts: List<ServiceAlert> = emptyList(),
)

sealed interface DeparturesPreview {
    data object Loading : DeparturesPreview
    data object Unavailable : DeparturesPreview
    data class Loaded(val departures: List<Departure>) : DeparturesPreview
}

data class StopCard(
    val stop: Stop,
    val departures: DeparturesPreview = DeparturesPreview.Loading,
    val distanceMeters: Double? = null,
)

sealed interface NearbySection {
    data object NoPermission : NearbySection
    data object Loading : NearbySection
    data object Unavailable : NearbySection
    data class Loaded(val stops: List<StopCard>) : NearbySection
}

/** Vorschläge der Schnellsuche „Wohin?“. */
sealed interface QuickSuggestions {
    data object Idle : QuickSuggestions
    data object Loading : QuickSuggestions
    data class Results(val places: List<Place>) : QuickSuggestions
    data object Error : QuickSuggestions
}

/** Schnellsuche auf dem Startscreen: nur das Ziel; Start ist später der aktuelle Standort. */
data class QuickSearchState(
    val query: String = "",
    val suggestions: QuickSuggestions = QuickSuggestions.Idle,
    val destination: Place? = null,
)

data class HomeUiState(
    val quickSearch: QuickSearchState = QuickSearchState(),
    val savedSearches: List<SavedSearchCard> = emptyList(),
    /** „Meine Fahrten“: verfolgte Verbindungen (mit Live-Stand), nach Abfahrt sortiert. */
    val myTrips: List<Journey> = emptyList(),
    val favorites: List<StopCard> = emptyList(),
    val nearby: NearbySection = NearbySection.NoPermission,
    /** Linien mit aktueller Meldung (IDs wie `TRAM:18`). */
    val linesWithAlerts: Set<String> = emptySet(),
    val isRefreshing: Boolean = false,
    /** Wird gerade der Standort für eine gespeicherte Suche ermittelt? */
    val locating: Boolean = false,
    val locationError: Boolean = false,
    val lastUpdated: Instant? = null,
    /** Festgelegter Ort „Home“, `null` = noch nicht festgelegt. */
    val home: GeoPoint? = null,
) {
    /** Meldungen, die eine gespeicherte Suche betreffen, für den Hinweis oben; jede nur einmal. */
    val alertHints: List<Pair<ServiceAlert, String>>
        get() = savedSearches.flatMap { card -> card.alerts.map { it to card.search.name } }.distinctBy { it.first.id }

    /** Weder gespeicherte Suchen noch Favoriten: Erklärung anzeigen, wie man welche anlegt. */
    val isEmpty: Boolean get() = savedSearches.isEmpty() && favorites.isEmpty()
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val savedSearches: SavedSearchRepository,
    private val favorites: FavoriteStopsRepository,
    private val departures: DepartureRepository,
    private val stops: StopRepository,
    private val journeys: JourneyRepository,
    private val alerts: AlertRepository,
    private val location: LocationProvider,
    private val clock: Clock,
    private val places: PlaceRepository,
    private val tracked: TrackedJourneyRepository,
    private val settings: SettingsRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(
        HomeUiState(nearby = if (location.hasPermission()) NearbySection.Loading else NearbySection.NoPermission),
    )
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private var alertIds: Map<String, List<ServiceAlert>> = emptyMap()
    private var savedJob: Job? = null
    private var favoritesJob: Job? = null
    private var nearbyJob: Job? = null

    /** Erstes Laden ist angestoßen; danach lädt jede neue Karte ihre Daten sofort. */
    private var started = false
    private var lastRefresh: Instant? = null

    init {
        viewModelScope.launch {
            settings.settings.map { it.home }.distinctUntilChanged().collect { home -> _state.update { it.copy(home = home) } }
        }
        viewModelScope.launch {
            tracked.observe().collect { trips -> _state.update { it.copy(myTrips = trips) } }
        }
        viewModelScope.launch {
            savedSearches.observeSaved().distinctUntilChanged().collect { list ->
                _state.update { s ->
                    // Vorhandene Vorschau behalten, bis neu geladen ist
                    val old = s.savedSearches.associateBy { it.search.id }
                    s.copy(savedSearches = list.map { search -> old[search.id]?.takeIf { it.search.route == search.route }?.copy(search = search) ?: SavedSearchCard(search) })
                }
                if (started) loadSavedPreviews(onlyMissing = true)
            }
        }
        viewModelScope.launch {
            favorites.observeFavorites().distinctUntilChanged().collect { list ->
                _state.update { s ->
                    val old = s.favorites.associateBy { it.stop.id }
                    s.copy(favorites = list.map { stop -> old[stop.id]?.copy(stop = stop) ?: StopCard(stop) })
                }
                if (started) loadFavoriteDepartures(onlyMissing = true)
            }
        }
    }

    /** Beim Anzeigen des Screens: neu laden, wenn die Daten älter als eine Minute sind. */
    fun refreshIfStale() {
        val last = lastRefresh
        if (last == null || clock.now() - last >= STALE_AFTER) refresh()
    }

    /**
     * Alles neu laden: beim Öffnen, alle paar Minuten automatisch und per Pull to refresh ([userInitiated]).
     * Meldungen kommen aus dem Zwischenspeicher, solange er jung ist.
     */
    /** Fahrt aus „Meine Fahrten“ entfernen. */
    fun untrack(journeyId: String) = viewModelScope.launch { tracked.untrack(journeyId) }

    fun refresh(userInitiated: Boolean = false) {
        started = true
        lastRefresh = clock.now()
        if (userInitiated) _state.update { it.copy(isRefreshing = true) }
        viewModelScope.launch {
            coroutineScope {
                launch { loadAlerts(force = userInitiated) }
                launch { loadSavedPreviews(onlyMissing = false)?.join() }
                launch { loadFavoriteDepartures(onlyMissing = false)?.join() }
                if (location.hasPermission()) launch { loadNearby().join() }
            }
            _state.update { it.copy(isRefreshing = false, lastUpdated = clock.now()) }
        }
    }

    private suspend fun loadAlerts(force: Boolean = false) {
        val list = runCatching { alerts.alerts(forceRefresh = force).alerts }.getOrNull() ?: return
        alertIds = list.flatMap { a -> a.lines.map { it.id to a } }.groupBy({ it.first }, { it.second })
        _state.update { s ->
            s.copy(
                linesWithAlerts = alertIds.keys,
                savedSearches = s.savedSearches.map { it.copy(alerts = alertsFor(it.preview)) },
            )
        }
    }

    private fun alertsFor(preview: ConnectionPreview): List<ServiceAlert> =
        (preview as? ConnectionPreview.Next)?.journey?.transitLegs
            ?.flatMap { alertIds[it.line.id].orEmpty() }
            ?.distinctBy { it.id }
            .orEmpty()

    // --- Schnellsuche „Wohin?“ ---

    private var quickJob: Job? = null

    /** Texteingabe im Feld „Wohin?“; ändert der Nutzer den Text, gilt das gewählte Ziel nicht mehr. */
    fun onQuickQueryChange(text: String) {
        quickJob?.cancel()
        val trimmed = text.trim()
        val idle = trimmed.length < MIN_QUERY_LENGTH
        _state.update { it.copy(quickSearch = QuickSearchState(query = text, suggestions = if (idle) QuickSuggestions.Idle else QuickSuggestions.Loading)) }
        if (idle) return
        quickJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            val result = runCatching { places.search(trimmed) }
                .fold({ QuickSuggestions.Results(it) }, { QuickSuggestions.Error })
            _state.update { it.copy(quickSearch = it.quickSearch.copy(suggestions = result)) }
        }
    }

    /** Nach „Erneut versuchen“. */
    fun retryQuickSearch() = onQuickQueryChange(_state.value.quickSearch.query)

    fun selectQuickDestination(place: Place) {
        quickJob?.cancel()
        _state.update { it.copy(quickSearch = QuickSearchState(query = place.name, destination = place)) }
        viewModelScope.launch { places.remember(place) }
    }

    private var prefetched: Pair<GeoPoint, Instant>? = null
    private var prefetchJob: Job? = null

    /** Standort im Voraus ermitteln, sobald „Wohin?“ angetippt wird; nur mit Freigabe. */
    fun prefetchLocation() {
        if (!location.hasPermission() || prefetchJob?.isActive == true || prefetchedLocation() != null) return
        prefetchJob = viewModelScope.launch {
            location.currentLocation()?.let { prefetched = it to clock.now() }
        }
    }

    /** Vorab ermittelter Standort, wenn er noch frisch ist. */
    fun prefetchedLocation(): GeoPoint? =
        prefetched?.takeIf { (_, at) -> clock.now() - at < LOCATION_MAX_AGE }?.first

    /**
     * Suche für die Schnellsuche: gewähltes Ziel, Start = aktueller Standort, ab jetzt.
     * Nutzt den vorab ermittelten Standort oder wartet auf ihn; `null`, wenn er nicht zu bekommen ist
     * (dann zeigt der Startscreen den Hinweis).
     */
    suspend fun quickQuery(): JourneyQuery? {
        val destination = _state.value.quickSearch.destination ?: return null
        _state.update { it.copy(locating = true, locationError = false) }
        prefetchJob?.join()
        val point = prefetchedLocation() ?: if (location.hasPermission()) location.currentLocation() else null
        _state.update { it.copy(locating = false, locationError = point == null) }
        point ?: return null
        prefetched = point to clock.now()
        return JourneyQuery(from = Place.currentLocation(point), to = destination)
    }

    fun clearQuickSearch() {
        quickJob?.cancel()
        _state.update { it.copy(quickSearch = QuickSearchState()) }
    }

    // --- Gespeicherte Suchen ---

    private fun loadSavedPreviews(onlyMissing: Boolean): Job? {
        val cards = _state.value.savedSearches
            .filter { !onlyMissing || it.preview == ConnectionPreview.Loading }
        if (cards.isEmpty()) return null
        if (!onlyMissing) savedJob?.cancel()
        return viewModelScope.launch {
            // Standort nur einmal ermitteln, auch wenn mehrere Suchen ihn brauchen
            val needsLocation = cards.any { it.search.route.needsLocation }
            val here = if (needsLocation && location.hasPermission()) location.currentLocation() else null
            cards.map { card ->
                async {
                    val preview = previewFor(card.search.route, here)
                    _state.update { s ->
                        s.copy(
                            savedSearches = s.savedSearches.map {
                                if (it.search.id == card.search.id) it.copy(preview = preview, alerts = alertsFor(preview)) else it
                            },
                        )
                    }
                }
            }.awaitAll()
        }.also { savedJob = it }
    }

    private suspend fun previewFor(route: Route, here: GeoPoint?): ConnectionPreview {
        val resolved = when {
            !route.needsLocation -> route
            !location.hasPermission() -> return ConnectionPreview.NeedsLocation
            here == null -> return ConnectionPreview.Unavailable
            else -> route.withCurrentLocation(here)
        }
        val page = runCatching { journeys.search(resolved.toQuery()) }.getOrNull() ?: return ConnectionPreview.Unavailable
        val now = clock.now()
        val next = page.journeys
            .filter { !it.isCancelled && it.departure >= now - 1.minutes }
            .minByOrNull { it.departure }
        return next?.let { ConnectionPreview.Next(it) } ?: ConnectionPreview.NoConnection
    }

    /**
     * Suche für eine gespeicherte Verbindung ab jetzt; „Aktueller Standort“ wird neu ermittelt.
     * `null`, wenn das nicht gelingt (dann zeigt der Screen einen Hinweis).
     */
    suspend fun queryFor(route: Route): JourneyQuery? {
        if (!route.needsLocation) return route.toQuery()
        _state.update { it.copy(locating = true, locationError = false) }
        val point = location.currentLocation()
        _state.update { it.copy(locating = false, locationError = point == null) }
        return point?.let { route.withCurrentLocation(it).toQuery() }
    }

    fun hasLocationPermission() = location.hasPermission()

    // --- Favoriten ---

    private fun loadFavoriteDepartures(onlyMissing: Boolean): Job? {
        val cards = _state.value.favorites.filter { !onlyMissing || it.departures == DeparturesPreview.Loading }
        if (cards.isEmpty()) return null
        if (!onlyMissing) favoritesJob?.cancel()
        return viewModelScope.launch {
            cards.map { card ->
                async {
                    val preview = departuresAt(card.stop, FAVORITE_DEPARTURES)
                    _state.update { s ->
                        s.copy(favorites = s.favorites.map { if (it.stop.id == card.stop.id) it.copy(departures = preview) else it })
                    }
                }
            }.awaitAll()
        }.also { favoritesJob = it }
    }

    private suspend fun departuresAt(stop: Stop, count: Int): DeparturesPreview {
        val list = runCatching { departures.departures(stop.id) }.getOrNull() ?: return DeparturesPreview.Unavailable
        val now = clock.now()
        return DeparturesPreview.Loaded(list.filter { it.estimatedTime >= now - 30.seconds }.take(count))
    }

    // --- In der Nähe ---

    /** Nach erteilter Standortberechtigung oder zum Aktualisieren aufrufen. */
    fun loadNearby(): Job {
        nearbyJob?.cancel()
        return viewModelScope.launch {
            if (!location.hasPermission()) {
                _state.update { it.copy(nearby = NearbySection.NoPermission) }
                return@launch
            }
            if (_state.value.nearby !is NearbySection.Loaded) _state.update { it.copy(nearby = NearbySection.Loading) }
            val here = location.currentLocation()
            val found = here?.let { point ->
                runCatching { stops.nearby(point) }.getOrNull()
                    ?.map { StopCard(it, distanceMeters = point.distanceTo(it.location)) }
                    ?.sortedBy { it.distanceMeters }
                    ?.take(MAX_NEARBY)
            }
            if (found == null) {
                _state.update { it.copy(nearby = NearbySection.Unavailable) }
                return@launch
            }
            _state.update { it.copy(nearby = NearbySection.Loaded(found)) }
            found.map { card ->
                async {
                    val preview = departuresAt(card.stop, NEARBY_DEPARTURES)
                    _state.update { s ->
                        val loaded = s.nearby as? NearbySection.Loaded ?: return@update s
                        s.copy(nearby = NearbySection.Loaded(loaded.stops.map { if (it.stop.id == card.stop.id) it.copy(departures = preview) else it }))
                    }
                }
            }.awaitAll()
        }.also { nearbyJob = it }
    }

    internal companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
        const val MIN_QUERY_LENGTH = 2
        const val FAVORITE_DEPARTURES = 3
        const val NEARBY_DEPARTURES = 2
        const val MAX_NEARBY = 3
        val STALE_AFTER = 1.minutes
        val LOCATION_MAX_AGE = 2.minutes
    }
}

/** ID wie in der Linienübersicht, z. B. `TRAM:18`. */
internal val Line.id: String get() = "$mode:$name"
