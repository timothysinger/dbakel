package de.cologne.navigator.feature.journey.search

import de.cologne.navigator.core.model.GeoPoint
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cologne.navigator.core.data.FavoriteStopsRepository
import de.cologne.navigator.core.data.LocationProvider
import de.cologne.navigator.core.data.PlaceRepository
import de.cologne.navigator.core.data.SavedSearchRepository
import de.cologne.navigator.core.data.StopRepository
import de.cologne.navigator.core.data.SettingsRepository
import de.cologne.navigator.core.model.JourneyOptions
import de.cologne.navigator.core.model.JourneyQuery
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.Route
import de.cologne.navigator.core.model.SavedSearch
import de.cologne.navigator.core.model.TransportMode
import de.cologne.navigator.core.model.location
import de.cologne.navigator.core.model.toPlace
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Instant
import javax.inject.Inject

enum class PlaceField { FROM, TO }

sealed interface TimeChoice {
    data object Now : TimeChoice
    data class Departure(val at: Instant) : TimeChoice
    data class Arrival(val at: Instant) : TimeChoice
}

sealed interface Suggestions {
    data object Idle : Suggestions
    data object Loading : Suggestions
    data class Results(val places: List<Place>) : Suggestions
    data object Error : Suggestions
}

data class NearbyPlace(val place: Place, val distanceMeters: Double)

/** Haltestellen in der Nähe, wie im Bereich „Abfahrten“. */
sealed interface NearbyPlaces {
    data object NoPermission : NearbyPlaces
    data object Loading : NearbyPlaces
    data class Loaded(val places: List<NearbyPlace>) : NearbyPlaces
    data object Unavailable : NearbyPlaces
}

/** Ortsauswahl für Start oder Ziel, solange sie offen ist. */
data class PickerState(
    val field: PlaceField,
    val query: String = "",
    val suggestions: Suggestions = Suggestions.Idle,
    val nearby: NearbyPlaces = NearbyPlaces.NoPermission,
)

data class JourneyFormState(
    val from: Place? = null,
    val to: Place? = null,
    val time: TimeChoice = TimeChoice.Now,
    val options: JourneyOptions = JourneyOptions(),
    val optionsExpanded: Boolean = false,
    val picker: PickerState? = null,
    val locating: Boolean = false,
    val locationError: Boolean = false,
) {
    val canSearch: Boolean get() = from != null && to != null && !locating
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class JourneySearchViewModel @Inject constructor(
    private val places: PlaceRepository,
    private val location: LocationProvider,
    private val stops: StopRepository,
    private val savedSearches: SavedSearchRepository,
    favorites: FavoriteStopsRepository,
    settings: SettingsRepository,
) : ViewModel() {

    private val _form = MutableStateFlow(JourneyFormState())
    val form: StateFlow<JourneyFormState> = _form.asStateFlow()

    val saved: StateFlow<List<SavedSearch>> = savedSearches.observeSaved()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recent: StateFlow<List<Route>> = savedSearches.observeRecent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Favoriten-Haltestellen als schnelle Vorschläge in der Ortsauswahl. */
    val favoritePlaces: StateFlow<List<Place>> = favorites.observeFavorites()
        .map { list -> list.map { it.toPlace() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Festgelegter Ort „Home“, `null` = noch nicht festgelegt. */
    val home: StateFlow<GeoPoint?> = settings.settings
        .map { it.home }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** „Home“ angetippt, aber noch nicht festgelegt: Nach dem Festlegen in dieses Feld übernehmen. */
    private var pendingHomeField: PlaceField? = null

    init {
        viewModelScope.launch {
            home.collect { point ->
                val field = pendingHomeField
                if (point != null && field != null) {
                    pendingHomeField = null
                    _form.update { it.withPlace(field, Place.home(point)).copy(picker = null) }
                }
            }
        }
    }

    /**
     * „Home“ in der Ortsauswahl: übernehmen, wenn festgelegt; sonst `false` (der Screen öffnet dann die Karte zum
     * Festlegen, danach wird Home automatisch übernommen).
     */
    fun selectHome(): Boolean {
        val field = _form.value.picker?.field ?: return true
        val point = home.value
        if (point == null) {
            pendingHomeField = field
            return false
        }
        selectPlace(Place.home(point))
        return true
    }

    private var suggestJob: Job? = null

    fun hasLocationPermission() = location.hasPermission()

    // --- Ortsauswahl ---

    private var nearbyJob: Job? = null

    fun openPicker(field: PlaceField) {
        _form.update { it.copy(picker = PickerState(field), locationError = false) }
        loadPickerNearby()
    }

    /** Haltestellen in der Nähe für die offene Ortsauswahl laden, z. B. nach erteilter Berechtigung. */
    fun loadPickerNearby() {
        nearbyJob?.cancel()
        if (!location.hasPermission()) {
            updateNearby(NearbyPlaces.NoPermission)
            return
        }
        updateNearby(NearbyPlaces.Loading)
        nearbyJob = viewModelScope.launch {
            val here = location.currentLocation()
            val result = if (here == null) {
                NearbyPlaces.Unavailable
            } else {
                runCatching { stops.nearby(here) }
                    .map { list ->
                        list.map { NearbyPlace(it.toPlace(), here.distanceTo(it.location)) }
                            .sortedBy { it.distanceMeters }
                            .take(MAX_NEARBY)
                    }
                    .fold({ NearbyPlaces.Loaded(it) }, { NearbyPlaces.Unavailable })
            }
            updateNearby(result)
        }
    }

    private fun updateNearby(nearby: NearbyPlaces) = _form.update { it.copy(picker = it.picker?.copy(nearby = nearby)) }

    fun closePicker() {
        suggestJob?.cancel()
        nearbyJob?.cancel()
        _form.update { it.copy(picker = null) }
    }

    fun onPickerQueryChange(text: String) {
        _form.update { it.copy(picker = it.picker?.copy(query = text)) }
        suggestJob?.cancel()
        val trimmed = text.trim()
        if (trimmed.length < MIN_QUERY_LENGTH) {
            _form.update { it.copy(picker = it.picker?.copy(suggestions = Suggestions.Idle)) }
            return
        }
        suggestJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            _form.update { it.copy(picker = it.picker?.copy(suggestions = Suggestions.Loading)) }
            val result = runCatching { places.search(trimmed) }
                .fold({ Suggestions.Results(it) }, { Suggestions.Error })
            _form.update { it.copy(picker = it.picker?.copy(suggestions = result)) }
        }
    }

    fun selectPlace(place: Place) {
        val field = _form.value.picker?.field ?: return
        suggestJob?.cancel()
        nearbyJob?.cancel()
        _form.update { it.withPlace(field, place).copy(picker = null) }
        viewModelScope.launch { places.remember(place) }
    }

    /** Aktuellen Standort für das offene Feld übernehmen; vorher ggf. Berechtigung im Screen anfragen. */
    fun selectCurrentLocation() {
        val field = _form.value.picker?.field ?: return
        suggestJob?.cancel()
        _form.update { it.copy(picker = null, locating = true, locationError = false) }
        viewModelScope.launch {
            val point = location.currentLocation()
            _form.update {
                if (point == null) it.copy(locating = false, locationError = true)
                else it.withPlace(field, Place.currentLocation(point)).copy(locating = false)
            }
        }
    }

    private fun JourneyFormState.withPlace(field: PlaceField, place: Place) = when (field) {
        PlaceField.FROM -> copy(from = place)
        PlaceField.TO -> copy(to = place)
    }

    fun swap() = _form.update { it.copy(from = it.to, to = it.from) }

    // --- Zeit und Optionen ---

    fun setTime(choice: TimeChoice) = _form.update { it.copy(time = choice) }

    fun toggleOptions() = _form.update { it.copy(optionsExpanded = !it.optionsExpanded) }

    fun toggleMode(mode: TransportMode) = _form.update {
        val modes = it.options.modes.let { m -> if (mode in m) m - mode else m + mode }
        // Mindestens ein Verkehrsmittel muss bleiben
        if (modes.isEmpty()) it else it.copy(options = it.options.copy(modes = modes))
    }

    fun setMaxWalk(minutes: Int?) = _form.update { it.copy(options = it.options.copy(maxWalkMinutes = minutes)) }

    fun setWheelchair(enabled: Boolean) = _form.update { it.copy(options = it.options.copy(wheelchairAccessible = enabled)) }

    // --- Suchen ---

    /** Suche aus dem Formular, `null` solange Start oder Ziel fehlen. */
    fun buildQuery(): JourneyQuery? {
        val f = _form.value
        val from = f.from ?: return null
        val to = f.to ?: return null
        return when (val t = f.time) {
            TimeChoice.Now -> JourneyQuery(from, to, options = f.options)
            is TimeChoice.Departure -> JourneyQuery(from, to, time = t.at, arriveBy = false, options = f.options)
            is TimeChoice.Arrival -> JourneyQuery(from, to, time = t.at, arriveBy = true, options = f.options)
        }
    }

    /**
     * Gespeicherte oder zuletzt gesuchte Verbindung ab jetzt suchen.
     * „Aktueller Standort“ wird dabei neu ermittelt. Liefert `null`, wenn das nicht gelingt.
     */
    suspend fun queryFor(route: Route): JourneyQuery? {
        // „Home“ immer mit dem aktuell festgelegten Ort (er kann sich seit dem Speichern geändert haben)
        val homePoint = home.value
        if (homePoint != null) {
            fun Place.withHome() = if (kind == Place.Kind.HOME) Place.home(homePoint) else this
            return queryForResolvedHome(route.copy(from = route.from.withHome(), to = route.to.withHome()))
        }
        return queryForResolvedHome(route)
    }

    private suspend fun queryForResolvedHome(route: Route): JourneyQuery? {
        val needsLocation = route.from.kind == Place.Kind.CURRENT_LOCATION || route.to.kind == Place.Kind.CURRENT_LOCATION
        if (!needsLocation) return route.toQuery()
        _form.update { it.copy(locating = true, locationError = false) }
        val point = location.currentLocation()
        _form.update { it.copy(locating = false, locationError = point == null) }
        point ?: return null
        fun Place.resolved() = if (kind == Place.Kind.CURRENT_LOCATION) Place.currentLocation(point) else this
        return route.copy(from = route.from.resolved(), to = route.to.resolved()).toQuery()
    }

    /** Übernimmt eine Suche vollständig ins Formular (Start, Ziel, Zeit, Optionen), z. B. aus „Suche anpassen“. */
    fun fillFrom(query: JourneyQuery) = _form.update {
        val time = query.time
        it.copy(
            from = query.from,
            to = query.to,
            options = query.options,
            time = when {
                time == null -> TimeChoice.Now
                query.arriveBy -> TimeChoice.Arrival(time)
                else -> TimeChoice.Departure(time)
            },
            picker = null,
            locationError = false,
        )
    }

    /** Übernimmt eine Verbindung ins Formular, z. B. zum Anpassen von Zeit oder Optionen. */
    fun fillFrom(route: Route) = _form.update { it.copy(from = route.from, to = route.to, options = route.options) }

    fun renameSaved(id: Long, name: String) = viewModelScope.launch { savedSearches.rename(id, name) }

    fun deleteSaved(id: Long) = viewModelScope.launch { savedSearches.delete(id) }

    internal companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
        const val MIN_QUERY_LENGTH = 2
        const val MAX_NEARBY = 5
    }
}
