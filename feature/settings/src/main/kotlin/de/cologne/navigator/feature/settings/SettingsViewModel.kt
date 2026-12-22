package de.cologne.navigator.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cologne.navigator.core.data.FavoriteStopsRepository
import de.cologne.navigator.core.data.LineRepository
import de.cologne.navigator.core.model.Region
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import de.cologne.navigator.core.data.SavedSearchRepository
import de.cologne.navigator.core.data.SettingsRepository
import de.cologne.navigator.core.model.AppSettings
import de.cologne.navigator.core.model.SavedSearch
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val savedSearches: List<SavedSearch> = emptyList(),
    val favorites: List<Stop> = emptyList(),
    val hasRecent: Boolean = false,
    /** Name der gewählten Region. */
    val regionName: String = "",
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val savedSearches: SavedSearchRepository,
    private val favorites: FavoriteStopsRepository,
    private val lines: LineRepository,
) : ViewModel() {

    private val regions = MutableStateFlow<List<Region>>(emptyList())

    val state: StateFlow<SettingsUiState> = combine(
        settings.settings,
        savedSearches.observeSaved(),
        favorites.observeFavorites(),
        savedSearches.observeRecent(limit = 1),
        regions,
    ) { s, saved, favs, recent, all ->
        SettingsUiState(s, saved, favs, recent.isNotEmpty(), all.firstOrNull { it.id == s.region }?.name ?: s.region)
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    init {
        viewModelScope.launch { regions.value = runCatching { lines.regions() }.getOrDefault(emptyList()) }
    }

    // --- Design ---

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settings.setThemeMode(mode) }

    // --- Region ---

    fun setPreciseShapes(enabled: Boolean) = viewModelScope.launch {
        settings.setPreciseShapes(settings.settings.first().region, enabled)
    }

    // --- Meine Fahrten ---

    fun setReminderLead(minutes: Int) = viewModelScope.launch { settings.setReminderLeadMinutes(minutes) }

    // --- Home ---

    fun removeHome() = viewModelScope.launch { settings.setHome(null) }

    // --- Gespeicherte Suchen ---

    fun moveSavedSearch(id: Long, by: Int) = viewModelScope.launch {
        val ids = state.value.savedSearches.map { it.id }
        moved(ids, id, by)?.let { savedSearches.reorder(it) }
    }

    fun renameSavedSearch(id: Long, name: String) = viewModelScope.launch {
        if (name.isNotBlank()) savedSearches.rename(id, name)
    }

    fun deleteSavedSearch(id: Long) = viewModelScope.launch { savedSearches.delete(id) }

    // --- Favoriten ---

    fun moveFavorite(stopId: String, by: Int) = viewModelScope.launch {
        val ids = state.value.favorites.map { it.id }
        moved(ids, stopId, by)?.let { favorites.reorder(it) }
    }

    fun renameFavorite(stopId: String, name: String) = viewModelScope.launch {
        if (name.isNotBlank()) favorites.rename(stopId, name)
    }

    fun deleteFavorite(stopId: String) = viewModelScope.launch { favorites.remove(stopId) }

    // --- Verlauf ---

    fun clearRecent() = viewModelScope.launch { savedSearches.clearRecent() }
}

/** Liste mit [item] um [by] Stellen verschoben; `null`, wenn sich nichts ändert. */
internal fun <T> moved(list: List<T>, item: T, by: Int): List<T>? {
    val from = list.indexOf(item)
    if (from < 0) return null
    val to = (from + by).coerceIn(0, list.lastIndex)
    if (to == from) return null
    return list.toMutableList().apply { add(to, removeAt(from)) }
}
