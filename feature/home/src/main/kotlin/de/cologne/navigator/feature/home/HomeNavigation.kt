package de.cologne.navigator.feature.home

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import de.cologne.navigator.core.model.JourneyQuery
import de.cologne.navigator.core.model.Stop
import kotlinx.serialization.Serializable

/** Navigationsziel „Start“. */
@Serializable
data object HomeRoute

fun NavGraphBuilder.homeScreen(
    onOpenSettings: () -> Unit,
    onWhereTo: () -> Unit,
    onRunSearch: (JourneyQuery) -> Unit,
    onOpenStop: (Stop) -> Unit,
    onOpenAlerts: () -> Unit,
) {
    composable<HomeRoute> {
        HomeScreen(
            onOpenSettings = onOpenSettings,
            onWhereTo = onWhereTo,
            onRunSearch = onRunSearch,
            onOpenStop = onOpenStop,
            onOpenAlerts = onOpenAlerts,
        )
    }
}
