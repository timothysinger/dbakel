package de.cologne.navigator.feature.departures

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DepartureBoard
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import de.cologne.navigator.core.ui.component.PlaceholderScreen
import kotlinx.serialization.Serializable

/** Navigationsziel „Abfahrten“. */
@Serializable
data object DeparturesRoute

fun NavGraphBuilder.departuresScreen() {
    composable<DeparturesRoute> {
        DeparturesScreen()
    }
}

@Composable
fun DeparturesScreen(modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = "Abfahrten",
        description = "Live-Abfahrten an einer Haltestelle.",
        icon = Icons.Default.DepartureBoard,
        modifier = modifier,
    )
}
