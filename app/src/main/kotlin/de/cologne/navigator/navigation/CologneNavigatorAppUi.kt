package de.cologne.navigator.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cologne.navigator.core.ui.component.LineNavigator
import de.cologne.navigator.core.ui.component.LocalLineNavigator
import de.cologne.navigator.core.ui.component.overviewId
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import de.cologne.navigator.feature.alerts.alertsScreen
import de.cologne.navigator.feature.departures.DepartureBoardRoute
import de.cologne.navigator.feature.departures.departureBoardScreen
import de.cologne.navigator.feature.departures.departuresScreen
import de.cologne.navigator.feature.home.HomeRoute
import de.cologne.navigator.feature.home.homeScreen
import de.cologne.navigator.feature.journey.JourneyDetailRoute
import de.cologne.navigator.feature.journey.JourneyResultsRoute
import de.cologne.navigator.feature.journey.journeyDetailScreen
import de.cologne.navigator.feature.journey.journeyResultsScreen
import de.cologne.navigator.feature.journey.journeyScreen
import de.cologne.navigator.feature.lines.LineDetailRoute
import de.cologne.navigator.feature.lines.TripRoute
import de.cologne.navigator.feature.lines.lineDetailScreen
import de.cologne.navigator.feature.lines.linesScreen
import de.cologne.navigator.feature.lines.tripScreen
import de.cologne.navigator.feature.settings.SettingsRoute
import de.cologne.navigator.feature.settings.settingsScreen

@Composable
fun CologneNavigatorAppUi(
    navController: NavHostController = rememberNavController(),
    knownLines: KnownLinesViewModel = hiltViewModel(),
) {
    val lineIds by knownLines.ids.collectAsStateWithLifecycle()
    // Jede Linienbox öffnet die Seite ihrer Linie; „Zurück“ führt auf die Seite davor
    val lineNavigator = remember(lineIds, navController) {
        LineNavigator(
            canOpen = { it.overviewId in lineIds },
            open = { navController.navigate(LineDetailRoute(it.overviewId)) },
        )
    }
    CompositionLocalProvider(LocalLineNavigator provides lineNavigator) {
        AppScaffold(navController)
    }
}

@Composable
private fun AppScaffold(navController: NavHostController) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = currentDestination?.hasRoute(SettingsRoute::class) != true

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    TopLevelDestination.entries.forEach { destination ->
                        NavigationBarItem(
                            selected = currentDestination.isOn(destination),
                            onClick = { navController.navigateToTopLevel(destination) },
                            icon = { Icon(destination.icon, contentDescription = null) },
                            // Immer einzeilig, auch auf schmalen Displays
                            label = { Text(destination.label, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            modifier = Modifier.padding(padding),
        ) {
            homeScreen(onOpenSettings = { navController.navigate(SettingsRoute) })
            journeyScreen(onSearch = { query -> navController.navigate(JourneyResultsRoute(query)) })
            journeyResultsScreen(
                onBack = navController::popBackStack,
                onOpenJourney = { id -> navController.navigate(JourneyDetailRoute(id)) },
            )
            journeyDetailScreen(onBack = navController::popBackStack)
            departuresScreen(onOpenStop = { stop -> navController.navigate(DepartureBoardRoute(stop)) })
            departureBoardScreen(
                onBack = navController::popBackStack,
                onOpenTrip = { tripId -> navController.navigate(TripRoute(tripId)) },
            )
            linesScreen(onOpenLine = { id -> navController.navigate(LineDetailRoute(id)) })
            lineDetailScreen(
                onBack = navController::popBackStack,
                onOpenStop = { stop -> navController.navigate(DepartureBoardRoute(stop)) },
            )
            tripScreen(
                onBack = navController::popBackStack,
                onOpenLine = { id -> navController.navigate(LineDetailRoute(id)) },
            )
            alertsScreen()
            settingsScreen(onBack = navController::popBackStack)
        }
    }
}

private fun NavDestination?.isOn(destination: TopLevelDestination): Boolean =
    this?.hierarchy?.any { dest -> destination.routeClasses.any { dest.hasRoute(it) } } == true

private fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
