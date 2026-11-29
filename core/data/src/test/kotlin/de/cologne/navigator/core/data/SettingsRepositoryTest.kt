package de.cologne.navigator.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import de.cologne.navigator.core.model.AppSettings
import de.cologne.navigator.core.model.JourneyOptions
import de.cologne.navigator.core.model.ThemeMode
import de.cologne.navigator.core.model.TransportMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun TestScope.store() = PreferenceDataStoreFactory.create(scope = backgroundScope) {
        folder.newFile("settings.preferences_pb").also { it.delete() }
    }

    @Test
    fun `ohne gespeicherte Werte gelten die Standards`() = runTest {
        val repo = DataStoreSettingsRepository(store())
        assertEquals(AppSettings(), repo.settings.first())
    }

    @Test
    fun `Design und Optionen werden gespeichert und gelesen`() = runTest {
        val repo = DataStoreSettingsRepository(store())
        val options = JourneyOptions(modes = setOf(TransportMode.TRAM, TransportMode.BUS), maxWalkMinutes = 5, wheelchairAccessible = true)
        repo.setThemeMode(ThemeMode.DARK)
        repo.setDefaultOptions(options)
        assertEquals(AppSettings(ThemeMode.DARK, options), repo.settings.first())

        // Zurück auf „Standard“ beim Fußweg
        repo.setDefaultOptions(options.copy(maxWalkMinutes = null))
        assertEquals(null, repo.settings.first().defaultOptions.maxWalkMinutes)
    }

    @Test
    fun `unbekannte Werte aus alten Versionen werden ignoriert`() = runTest {
        val store = store()
        store.edit {
            it[stringPreferencesKey("theme")] = "PINK"
            it[stringSetPreferencesKey("default_modes")] = setOf("TELEPORT", "WALK")
        }
        val settings = DataStoreSettingsRepository(store).settings.first()
        assertEquals(ThemeMode.SYSTEM, settings.themeMode)
        assertEquals(JourneyOptions.DEFAULT_MODES, settings.defaultOptions.modes)
    }
}
