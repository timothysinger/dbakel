package de.cologne.navigator.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import de.cologne.navigator.core.model.AppSettings
import de.cologne.navigator.core.model.JourneyOptions
import de.cologne.navigator.core.model.ThemeMode
import de.cologne.navigator.core.model.TransportMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setDefaultOptions(options: JourneyOptions)
}

internal class DataStoreSettingsRepository @Inject constructor(
    private val store: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = store.data
        // Defekte Datei: lieber mit Standardwerten weiter als abstürzen
        .catch { e -> if (e is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw e }
        .map { it.toSettings() }

    override suspend fun setThemeMode(mode: ThemeMode) {
        store.edit { it[THEME] = mode.name }
    }

    override suspend fun setDefaultOptions(options: JourneyOptions) {
        store.edit { prefs ->
            prefs[MODES] = options.modes.map { it.name }.toSet()
            if (options.maxWalkMinutes == null) prefs.remove(MAX_WALK) else prefs[MAX_WALK] = options.maxWalkMinutes!!
            prefs[WHEELCHAIR] = options.wheelchairAccessible
        }
    }

    private fun Preferences.toSettings(): AppSettings {
        val theme = this[THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM
        val modes = this[MODES]
            ?.mapNotNull { runCatching { TransportMode.valueOf(it) }.getOrNull() }
            ?.filter { it in JourneyOptions.SELECTABLE_MODES }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }
            ?: JourneyOptions.DEFAULT_MODES
        return AppSettings(
            themeMode = theme,
            defaultOptions = JourneyOptions(
                modes = modes,
                maxWalkMinutes = this[MAX_WALK],
                wheelchairAccessible = this[WHEELCHAIR] ?: false,
            ),
        )
    }

    private companion object {
        val THEME = stringPreferencesKey("theme")
        val MODES = stringSetPreferencesKey("default_modes")
        val MAX_WALK = intPreferencesKey("default_max_walk")
        val WHEELCHAIR = booleanPreferencesKey("default_wheelchair")
    }
}
