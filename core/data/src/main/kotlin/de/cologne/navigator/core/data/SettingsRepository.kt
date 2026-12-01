package de.cologne.navigator.core.data

import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import de.cologne.navigator.core.model.AppSettings
import de.cologne.navigator.core.model.DEFAULT_REMINDER_LEAD_MINUTES
import de.cologne.navigator.core.model.MAX_REMINDER_LEAD_MINUTES
import de.cologne.navigator.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setMapLines(lineIds: Set<String>)
    suspend fun setReminderLeadMinutes(minutes: Int)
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

    override suspend fun setMapLines(lineIds: Set<String>) {
        store.edit { it[MAP_LINES] = lineIds }
    }

    override suspend fun setReminderLeadMinutes(minutes: Int) {
        store.edit { it[REMINDER_LEAD] = minutes.coerceIn(0, MAX_REMINDER_LEAD_MINUTES) }
    }

    private fun Preferences.toSettings() = AppSettings(
        themeMode = this[THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
        mapLines = this[MAP_LINES],
        reminderLeadMinutes = this[REMINDER_LEAD] ?: DEFAULT_REMINDER_LEAD_MINUTES,
    )

    private companion object {
        val THEME = stringPreferencesKey("theme")
        val MAP_LINES = stringSetPreferencesKey("map_lines")
        val REMINDER_LEAD = intPreferencesKey("reminder_lead_minutes")
    }
}
