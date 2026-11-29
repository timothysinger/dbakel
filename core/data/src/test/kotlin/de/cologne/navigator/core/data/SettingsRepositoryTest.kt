package de.cologne.navigator.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import de.cologne.navigator.core.model.AppSettings
import de.cologne.navigator.core.model.ThemeMode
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
    fun `ohne gespeicherte Werte gilt das Design des Systems`() = runTest {
        assertEquals(AppSettings(), DataStoreSettingsRepository(store()).settings.first())
    }

    @Test
    fun `Design wird gespeichert und gelesen`() = runTest {
        val repo = DataStoreSettingsRepository(store())
        repo.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, repo.settings.first().themeMode)
    }

    @Test
    fun `unbekannter Wert wird ignoriert`() = runTest {
        val store = store()
        store.edit { it[stringPreferencesKey("theme")] = "PINK" }
        assertEquals(ThemeMode.SYSTEM, DataStoreSettingsRepository(store).settings.first().themeMode)
    }
}
