package de.cologne.navigator.core.data

import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import de.cologne.navigator.core.model.AppSettings
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Region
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
    /** Eingeblendete Linien der Linienkarte, für die gewählte Region. */
    suspend fun setMapLines(lineIds: Set<String>)
    suspend fun setRegion(id: String) {}

    /** „Genaue Verläufe“ für eine Region ein- oder ausschalten. */
    suspend fun setPreciseShapes(region: String, enabled: Boolean) {}
    suspend fun setReminderLeadMinutes(minutes: Int)

    /** Ort „Home“ festlegen; `null` entfernt ihn. */
    suspend fun setHome(point: GeoPoint?)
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
        store.edit { it[mapLinesKey(it[REGION] ?: Region.DEFAULT_ID)] = lineIds }
    }

    override suspend fun setRegion(id: String) {
        store.edit { it[REGION] = id }
    }

    override suspend fun setPreciseShapes(region: String, enabled: Boolean) {
        store.edit {
            val current = it[PRECISE_SHAPES].orEmpty()
            it[PRECISE_SHAPES] = if (enabled) current + region else current - region
        }
    }

    override suspend fun setReminderLeadMinutes(minutes: Int) {
        store.edit { it[REMINDER_LEAD] = minutes.coerceIn(0, MAX_REMINDER_LEAD_MINUTES) }
    }

    override suspend fun setHome(point: GeoPoint?) {
        store.edit {
            if (point == null) {
                it.remove(HOME_LAT)
                it.remove(HOME_LON)
            } else {
                it[HOME_LAT] = point.lat
                it[HOME_LON] = point.lon
            }
        }
    }

    private fun Preferences.toSettings(): AppSettings {
        val region = this[REGION] ?: Region.DEFAULT_ID
        return AppSettings(
        themeMode = this[THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
        region = region,
        // Auswahl von vor den Regionen galt für Köln (VRS)
        mapLines = this[mapLinesKey(region)] ?: this[MAP_LINES].takeIf { region == Region.DEFAULT_ID },
        preciseShapeRegions = this[PRECISE_SHAPES].orEmpty(),
        reminderLeadMinutes = this[REMINDER_LEAD] ?: DEFAULT_REMINDER_LEAD_MINUTES,
        home = this[HOME_LAT]?.let { lat -> this[HOME_LON]?.let { lon -> GeoPoint(lat, lon) } },
        )
    }

    private companion object {
        val THEME = stringPreferencesKey("theme")
        val MAP_LINES = stringSetPreferencesKey("map_lines")
        val REGION = stringPreferencesKey("region")
        val PRECISE_SHAPES = stringSetPreferencesKey("precise_shape_regions")

        fun mapLinesKey(region: String) = stringSetPreferencesKey("map_lines_$region")
        val REMINDER_LEAD = intPreferencesKey("reminder_lead_minutes")
        val HOME_LAT = doublePreferencesKey("home_lat")
        val HOME_LON = doublePreferencesKey("home_lon")
    }
}
