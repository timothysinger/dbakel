package de.cologne.navigator

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import de.cologne.navigator.core.ui.theme.CologneNavigatorTheme
import de.cologne.navigator.navigation.CologneNavigatorAppUi

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            CologneNavigatorTheme {
                CologneNavigatorAppUi()
            }
        }
    }
}
