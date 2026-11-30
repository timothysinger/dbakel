package de.cologne.navigator.navigation

import de.cologne.navigator.feature.home.StopPickerRoute
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DepartureBoard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.graphics.vector.ImageVector
import de.cologne.navigator.feature.alerts.AlertsRoute
import de.cologne.navigator.feature.departures.DepartureBoardRoute
import de.cologne.navigator.feature.departures.DeparturesRoute
import de.cologne.navigator.feature.home.HomeRoute
import de.cologne.navigator.feature.journey.JourneyDetailRoute
import de.cologne.navigator.feature.journey.JourneyResultsRoute
import de.cologne.navigator.feature.journey.JourneyRoute
import de.cologne.navigator.feature.lines.LineDetailRoute
import de.cologne.navigator.feature.lines.LinesRoute
import de.cologne.navigator.feature.lines.TripRoute
import kotlin.reflect.KClass

/** Die fünf Bereiche der unteren Navigationsleiste. */
enum class TopLevelDestination(
    val label: String,
    val icon: ImageVector,
    val route: Any,
    /** Alle Ziele, bei denen dieser Bereich in der Leiste markiert ist. */
    val routeClasses: List<KClass<*>>,
) {
    HOME("Start", Icons.Default.Home, HomeRoute, listOf(HomeRoute::class, StopPickerRoute::class)),
    JOURNEY(
        "Route",
        Icons.Default.Route,
        JourneyRoute,
        listOf(JourneyRoute::class, JourneyResultsRoute::class, JourneyDetailRoute::class),
    ),
    DEPARTURES(
        "Abfahrten",
        Icons.Default.DepartureBoard,
        DeparturesRoute,
        listOf(DeparturesRoute::class, DepartureBoardRoute::class, TripRoute::class),
    ),
    LINES("Linien", Icons.Default.Timeline, LinesRoute, listOf(LinesRoute::class, LineDetailRoute::class)),
    ALERTS("Infos", Icons.Default.Warning, AlertsRoute, listOf(AlertsRoute::class)),
}
