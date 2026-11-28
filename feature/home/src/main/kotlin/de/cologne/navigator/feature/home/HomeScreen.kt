package de.cologne.navigator.feature.home

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import de.cologne.navigator.core.ui.component.PlaceholderScreen
import kotlinx.serialization.Serializable

/** Navigationsziel „Start“. */
@Serializable
data object HomeRoute

fun NavGraphBuilder.homeScreen(onOpenSettings: () -> Unit) {
    composable<HomeRoute> {
        HomeScreen(onOpenSettings = onOpenSettings)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onOpenSettings: () -> Unit, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Cologne Navigator") },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Einstellungen")
                    }
                },
            )
        },
    ) { padding ->
        PlaceholderScreen(
            title = "Start",
            description = "Gespeicherte Suchen, Favoriten und Haltestellen in der Nähe erscheinen hier.",
            icon = Icons.Default.Home,
            modifier = Modifier.padding(padding),
        )
    }
}
