package de.cologne.navigator.feature.home

import de.cologne.navigator.core.model.GeoPoint
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import de.cologne.navigator.core.model.JourneyQuery
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.Stop
import kotlinx.serialization.Serializable

/** Navigationsziel „Start“. */
@Serializable
data object HomeRoute

fun NavGraphBuilder.homeScreen(
    onOpenSettings: () -> Unit,
    onQuickSearch: (Place, GeoPoint?) -> Unit,
    onRunSearch: (JourneyQuery) -> Unit,
    onOpenStop: (Stop) -> Unit,
    onOpenAlerts: () -> Unit,
) {
    composable<HomeRoute> {
        HomeScreen(
            onOpenSettings = onOpenSettings,
            onQuickSearch = onQuickSearch,
            onRunSearch = onRunSearch,
            onOpenStop = onOpenStop,
            onOpenAlerts = onOpenAlerts,
        )
    }
}
