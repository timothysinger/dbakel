package de.cologne.navigator.feature.alerts

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import de.cologne.navigator.core.ui.component.PlaceholderScreen
import kotlinx.serialization.Serializable

/** Navigationsziel „Meldungen“. */
@Serializable
data object AlertsRoute

fun NavGraphBuilder.alertsScreen() {
    composable<AlertsRoute> {
        AlertsScreen()
    }
}

@Composable
fun AlertsScreen(modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = "Meldungen",
        description = "Aktuelle Meldungen von KVB und DB.",
        icon = Icons.Default.Warning,
        modifier = modifier,
    )
}
