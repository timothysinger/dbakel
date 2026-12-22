package de.cologne.navigator.navigation

import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.ScaffoldDefaults
import de.cologne.navigator.core.ui.theme.SystemBarIcons
import de.cologne.navigator.core.ui.theme.BrandColors
import de.cologne.navigator.core.ui.theme.card
import de.cologne.navigator.feature.journey.setJourneyPrefill
import de.cologne.navigator.feature.journey.setShownJourney
import de.cologne.navigator.feature.home.setPickedDestination
import de.cologne.navigator.feature.home.stopPickerScreen
import de.cologne.navigator.feature.home.DepartureStopPickerRoute
import de.cologne.navigator.feature.home.departureStopPickerScreen
import de.cologne.navigator.feature.home.JourneyStopPickerRoute
import de.cologne.navigator.feature.home.StopPickerRoute
import de.cologne.navigator.feature.home.journeyStopPickerScreen
import de.cologne.navigator.feature.journey.setPickedPlace
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.cologne.navigator.core.ui.component.LocalIsOnline
import de.cologne.navigator.feature.journey.JourneyRoute
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.navigation.NavGraph
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import de.cologne.navigator.feature.alerts.AlertsScreen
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
import de.cologne.navigator.feature.lines.LinesRoute
import de.cologne.navigator.feature.lines.openLineAlerts
import de.cologne.navigator.feature.lines.TripRoute
import de.cologne.navigator.feature.lines.lineDetailScreen
import de.cologne.navigator.feature.lines.linesScreen
import de.cologne.navigator.feature.lines.tripScreen
import de.cologne.navigator.feature.settings.SettingsRoute
import de.cologne.navigator.feature.settings.HomeLocationRoute
import de.cologne.navigator.feature.settings.homeLocationScreen
import de.cologne.navigator.feature.settings.RegionPickerRoute
import de.cologne.navigator.feature.settings.regionPickerScreen
import de.cologne.navigator.feature.settings.settingsScreen

@Composable
fun CologneNavigatorAppUi(
    navController: NavHostController = rememberNavController(),
    knownLines: KnownLinesViewModel = hiltViewModel(),
    appStatus: AppStatusViewModel = hiltViewModel(),
    /** Fahrt aus „Meine Fahrten“, die gleich geöffnet wird (aus einer Benachrichtigung). */
    openJourneyId: String? = null,
) {
    LaunchedEffect(openJourneyId) {
        if (openJourneyId != null) navController.navigate(JourneyDetailRoute(listOf(openJourneyId), 0))
    }
    val lineIds by knownLines.ids.collectAsStateWithLifecycle()
    val isOnline by appStatus.isOnline.collectAsStateWithLifecycle()
    // Jede Linienbox öffnet die Seite ihrer Linie; „Zurück“ führt auf die Seite davor
    val lineNavigator = remember(lineIds, navController) {
        LineNavigator(
            canOpen = { it.overviewId in lineIds },
            open = { navController.navigate(LineDetailRoute(it.overviewId)) },
        )
    }
    CompositionLocalProvider(LocalLineNavigator provides lineNavigator, LocalIsOnline provides isOnline) {
        AppScaffold(navController, isOnline)
    }
}

@Composable
private fun AppScaffold(navController: NavHostController, isOnline: Boolean) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = currentDestination?.hasRoute(SettingsRoute::class) != true &&
        currentDestination?.hasRoute(HomeLocationRoute::class) != true &&
        currentDestination?.hasRoute(RegionPickerRoute::class) != true

    // Der Kopf des Startscreens ist violett (vor dem ersten Ziel ist es ebenfalls der Startscreen)
    SystemBarIcons(darkHeader = currentDestination == null || currentDestination.hasRoute(HomeRoute::class))

    Scaffold(
        // Oben nichts: Titelleisten und Seitenköpfe reichen bis unter die Statusleiste und halten den Abstand selbst
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
        bottomBar = {
            Column {
                if (!isOnline) OfflineBanner(withInsets = !showBottomBar)
                if (showBottomBar) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.card) {
                        TopLevelDestination.entries.forEach { destination ->
                            NavigationBarItem(
                                selected = currentDestination.isOn(destination),
                                onClick = { navController.onTabSelected(destination) },
                                icon = { Icon(destination.icon, contentDescription = null) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = BrandColors.OnViolet,
                                    indicatorColor = BrandColors.Violet,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                ),
                                // Immer einzeilig, auch auf schmalen Displays
                                label = { Text(destination.label, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip) },
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            // Der Abstand zur Navigationsleiste ist hier schon berücksichtigt; ohne consumeWindowInsets rechnen
            // Seiten mit eigenem Scaffold ihn ein zweites Mal ein
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            homeScreen(
                onOpenSettings = { navController.navigate(SettingsRoute) },
                onOpenJourney = { ids, index -> navController.navigate(JourneyDetailRoute(ids, index)) },
                onRunSearch = { query -> navController.navigate(JourneyResultsRoute(query)) },
                onOpenStop = { stop -> navController.navigate(DepartureBoardRoute(stop)) },
                onOpenAlerts = {
                    // Tab „Linien“ mit der Ansicht „Meldungen“
                    navController.navigate(LinesRoute) {
                        popUpTo(navController.graph.findStartDestination().id)
                        launchSingleTop = true
                    }
                    navController.currentBackStackEntry?.openLineAlerts()
                },
                onPickOnMap = { navController.navigate(StopPickerRoute) },
                onConfigureHome = { navController.navigate(HomeLocationRoute) },
            )
            stopPickerScreen(
                onBack = navController::popBackStack,
                onPicked = { place ->
                    // Zurück zum Startscreen; der übernimmt das Ziel und sucht (wie die Schnellsuche)
                    navController.previousBackStackEntry?.setPickedDestination(place)
                    navController.popBackStack()
                },
            )
            journeyStopPickerScreen(
                onBack = navController::popBackStack,
                onPicked = { place ->
                    // Zurück zur Suchmaske; die trägt den Ort in das Feld ein, dessen Auswahl offen war
                    navController.previousBackStackEntry?.setPickedPlace(place)
                    navController.popBackStack()
                },
            )
            journeyScreen(
                onPickOnMap = { from -> navController.navigate(JourneyStopPickerRoute(from)) },
                onSearch = { query -> navController.navigate(JourneyResultsRoute(query)) },
                onConfigureHome = { navController.navigate(HomeLocationRoute) },
            )
            journeyResultsScreen(
                onBack = navController::popBackStack,
                onOpenJourney = { ids, index -> navController.navigate(JourneyDetailRoute(ids, index)) },
                onEditSearch = { query ->
                    // Frische Suchmaske im Tab „Route“, gefüllt mit dieser Suche
                    navController.navigate(JourneyRoute) {
                        popUpTo(navController.graph.findStartDestination().id)
                        launchSingleTop = true
                    }
                    navController.currentBackStackEntry?.setJourneyPrefill(query)
                },
            )
            journeyDetailScreen(
                onBack = navController::popBackStack,
                // Zurück in der Ergebnisliste zur zuletzt gezeigten Verbindung scrollen
                onShowJourney = { id -> navController.previousBackStackEntry?.setShownJourney(id) },
            )
            departuresScreen(
                onOpenStop = { stop -> navController.navigate(DepartureBoardRoute(stop)) },
                onPickOnMap = { navController.navigate(DepartureStopPickerRoute) },
            )
            departureStopPickerScreen(
                onBack = navController::popBackStack,
                // Die Karte schließt sich dabei: Zurück aus der Abfahrtstafel führt zur Haltestellensuche
                onOpenStop = { stop ->
                    navController.navigate(DepartureBoardRoute(stop)) { popUpTo<DepartureStopPickerRoute> { inclusive = true } }
                },
            )
            departureBoardScreen(
                onBack = navController::popBackStack,
                onOpenTrip = { tripId -> navController.navigate(TripRoute(tripId)) },
                onRouteHere = { query -> navController.navigate(JourneyResultsRoute(query)) },
            )
            linesScreen(
                onOpenLine = { id -> navController.navigate(LineDetailRoute(id)) },
                onPickRegion = { navController.navigate(RegionPickerRoute) },
                alertsContent = { AlertsScreen() },
            )
            lineDetailScreen(
                onBack = navController::popBackStack,
                onOpenStop = { stop -> navController.navigate(DepartureBoardRoute(stop)) },
            )
            tripScreen(
                onBack = navController::popBackStack,
                onOpenLine = { id -> navController.navigate(LineDetailRoute(id)) },
                onOpenStop = { stop, time, tripId -> navController.navigate(DepartureBoardRoute(stop, time, tripId)) },
            )
            settingsScreen(
                onBack = navController::popBackStack,
                onEditHome = { navController.navigate(HomeLocationRoute) },
                onPickRegion = { navController.navigate(RegionPickerRoute) },
            )
            regionPickerScreen(onBack = navController::popBackStack, onPicked = navController::popBackStack)
            homeLocationScreen(onBack = navController::popBackStack, onSaved = navController::popBackStack)
        }
    }
}

/** Schmale Leiste über der Navigation, solange das Gerät kein Internet hat. */
@Composable
private fun OfflineBanner(withInsets: Boolean) {
    Surface(color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (withInsets) Modifier.navigationBarsPadding() else Modifier)
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("offlineBanner")
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.WifiOff, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
                "Keine Internetverbindung – Daten sind evtl. nicht aktuell",
                Modifier.padding(start = 8.dp),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

private fun NavDestination?.isOn(destination: TopLevelDestination): Boolean =
    this?.hierarchy?.any { dest -> destination.routeClasses.any { dest.hasRoute(it) } } == true

/**
 * Tippen auf einen Tab: Normalerweise öffnet sich die zuletzt gesehene Ansicht dieses Tabs, auch wenn die zu
 * einem anderen Bereich gehört (z. B. eine Linie, die aus der Abfahrtstafel geöffnet wurde).
 * War man schon dort – der Tab ist markiert oder die aktuelle Ansicht wurde von ihm aus geöffnet –,
 * führt das Tippen zur Standardansicht des Tabs zurück.
 */
private fun NavHostController.onTabSelected(destination: TopLevelDestination) {
    val stack = currentBackStack.value.filter { it.destination !is NavGraph }
    val current = stack.lastOrNull()?.destination
    // Bereich, von dem aus die aktuellen Ansichten geöffnet wurden: erste Ansicht über „Start“, sonst „Start“
    val rootTab = stack.getOrNull(1)?.destination
        ?.let { first -> TopLevelDestination.entries.firstOrNull { first.hasRoute(it.route::class) } }
        ?: TopLevelDestination.HOME
    when {
        destination == rootTab -> popBackStack(destination.route, inclusive = false)
        current.isOn(destination) -> navigate(destination.route) {
            // Aktuellen Stapel für seinen Tab merken, den angetippten Tab aber frisch öffnen
            popUpTo(graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
        }
        else -> navigateToTopLevel(destination)
    }
}

private fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
