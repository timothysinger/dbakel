package de.cologne.navigator.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DepartureBoard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.graphics.vector.ImageVector
import de.cologne.navigator.feature.alerts.AlertsRoute
import de.cologne.navigator.feature.departures.DeparturesRoute
import de.cologne.navigator.feature.home.HomeRoute
import de.cologne.navigator.feature.journey.JourneyRoute
import de.cologne.navigator.feature.lines.LinesRoute
import kotlin.reflect.KClass

/** Die fünf Bereiche der unteren Navigationsleiste. */
enum class TopLevelDestination(
    val label: String,
    val icon: ImageVector,
    val route: Any,
    val routeClass: KClass<*>,
) {
    HOME("Start", Icons.Default.Home, HomeRoute, HomeRoute::class),
    JOURNEY("Verbindung", Icons.Default.Route, JourneyRoute, JourneyRoute::class),
    DEPARTURES("Abfahrten", Icons.Default.DepartureBoard, DeparturesRoute, DeparturesRoute::class),
    LINES("Linien", Icons.Default.Timeline, LinesRoute, LinesRoute::class),
    ALERTS("Meldungen", Icons.Default.Warning, AlertsRoute, AlertsRoute::class),
}
