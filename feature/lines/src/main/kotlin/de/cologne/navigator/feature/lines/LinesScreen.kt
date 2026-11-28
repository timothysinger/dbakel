package de.cologne.navigator.feature.lines

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import de.cologne.navigator.core.ui.component.PlaceholderScreen
import kotlinx.serialization.Serializable

/** Navigationsziel „Linien“. */
@Serializable
data object LinesRoute

fun NavGraphBuilder.linesScreen() {
    composable<LinesRoute> {
        LinesScreen()
    }
}

@Composable
fun LinesScreen(modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = "Linien",
        description = "Alle Linien mit Haltestellen und Verlauf auf der Karte.",
        icon = Icons.Default.Timeline,
        modifier = modifier,
    )
}
