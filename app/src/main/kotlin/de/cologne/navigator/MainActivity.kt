package de.cologne.navigator

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import de.cologne.navigator.core.data.SettingsRepository
import de.cologne.navigator.core.model.AppSettings
import de.cologne.navigator.core.model.ThemeMode
import de.cologne.navigator.core.ui.theme.CologneNavigatorTheme
import de.cologne.navigator.navigation.CologneNavigatorAppUi
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var settings: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val appSettings by settings.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            val dark = when (appSettings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            CologneNavigatorTheme(darkTheme = dark) {
                CologneNavigatorAppUi()
            }
        }
    }
}
