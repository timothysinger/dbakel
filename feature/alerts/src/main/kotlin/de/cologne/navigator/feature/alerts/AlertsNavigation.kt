package de.cologne.navigator.feature.alerts

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** Meldungen, Einstieg in den Bereich „Infos“. */
@Serializable
data object AlertsRoute

fun NavGraphBuilder.alertsScreen() {
    composable<AlertsRoute> { AlertsScreen() }
}
