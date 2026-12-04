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
    fun `Linien der Karte werden gespeichert`() = runTest {
        val repo = DataStoreSettingsRepository(store())
        assertEquals(null, repo.settings.first().mapLines)
        repo.setMapLines(setOf("TRAM:18", "BUS:136"))
        assertEquals(setOf("TRAM:18", "BUS:136"), repo.settings.first().mapLines)
        repo.setMapLines(emptySet())
        assertEquals(emptySet<String>(), repo.settings.first().mapLines)
    }

    @Test
    fun `unbekannter Wert wird ignoriert`() = runTest {
        val store = store()
        store.edit { it[stringPreferencesKey("theme")] = "PINK" }
        assertEquals(ThemeMode.SYSTEM, DataStoreSettingsRepository(store).settings.first().themeMode)
    }

    @Test
    fun `Home wird gespeichert und wieder entfernt`() = runTest {
        val repo = DataStoreSettingsRepository(store())
        assertEquals(null, repo.settings.first().home)
        repo.setHome(de.cologne.navigator.core.model.GeoPoint(50.94, 6.95))
        assertEquals(de.cologne.navigator.core.model.GeoPoint(50.94, 6.95), repo.settings.first().home)
        repo.setHome(null)
        assertEquals(null, repo.settings.first().home)
    }
}
