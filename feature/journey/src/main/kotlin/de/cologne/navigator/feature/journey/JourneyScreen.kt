package de.cologne.navigator.feature.journey

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Route
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import de.cologne.navigator.core.ui.component.PlaceholderScreen
import kotlinx.serialization.Serializable

/** Navigationsziel „Verbindung“. */
@Serializable
data object JourneyRoute

fun NavGraphBuilder.journeyScreen() {
    composable<JourneyRoute> {
        JourneyScreen()
    }
}

@Composable
fun JourneyScreen(modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = "Verbindung",
        description = "Verbindungssuche mit Bus, Bahn und Fußwegen.",
        icon = Icons.Default.Route,
        modifier = modifier,
    )
}
