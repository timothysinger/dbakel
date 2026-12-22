package de.cologne.navigator.feature.home

import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import de.cologne.navigator.core.model.JourneyQuery
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.feature.home.picker.DepartureStopPickerScreen
import de.cologne.navigator.feature.home.picker.StopPickerPurpose
import de.cologne.navigator.feature.home.picker.StopPickerScreen
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Navigationsziel „Start“. */
@Serializable
data object HomeRoute

/** Ziel der Schnellsuche auf der Karte wählen. */
@Serializable
data object StopPickerRoute

/** Start ([from]) oder Ziel für die Suchmaske von „Route“ auf der Karte wählen. */
@Serializable
data class JourneyStopPickerRoute(val from: Boolean)

/** Haltestelle für die Abfahrtstafel auf der Karte wählen. */
@Serializable
data object DepartureStopPickerRoute

/** Schlüssel im `savedStateHandle` des Startscreens: auf der Karte gewähltes Ziel (JSON). */
private const val PICKED_DESTINATION = "pickedDestination"
private val PickJson = Json { ignoreUnknownKeys = true }

/** Auf dem Eintrag des Startscreens aufrufen: Er übernimmt [place] als Ziel und startet die Schnellsuche. */
fun NavBackStackEntry.setPickedDestination(place: Place) {
    savedStateHandle[PICKED_DESTINATION] = PickJson.encodeToString(Place.serializer(), place)
}

fun NavGraphBuilder.homeScreen(
    onOpenSettings: () -> Unit,
    onRunSearch: (JourneyQuery) -> Unit,
    onOpenStop: (Stop) -> Unit,
    onOpenAlerts: () -> Unit,
    onPickOnMap: () -> Unit,
    /** Fahrt aus „Meine Fahrten“ öffnen (alle IDs, Stelle der angetippten). */
    onOpenJourney: (List<String>, Int) -> Unit = { _, _ -> },
    onConfigureHome: () -> Unit = {},
) {
    composable<HomeRoute> { entry ->
        val pickedJson by entry.savedStateHandle.getStateFlow<String?>(PICKED_DESTINATION, null).collectAsStateWithLifecycle()
        HomeScreen(
            onOpenSettings = onOpenSettings,
            onRunSearch = onRunSearch,
            onOpenStop = onOpenStop,
            onOpenAlerts = onOpenAlerts,
            onPickOnMap = onPickOnMap,
            pickedDestination = pickedJson?.let { runCatching { PickJson.decodeFromString(Place.serializer(), it) }.getOrNull() },
            onPickedConsumed = { entry.savedStateHandle[PICKED_DESTINATION] = null },
            onOpenJourney = onOpenJourney,
            onConfigureHome = onConfigureHome,
        )
    }
}

fun NavGraphBuilder.stopPickerScreen(onBack: () -> Unit, onPicked: (Place) -> Unit) {
    composable<StopPickerRoute> { StopPickerScreen(onBack = onBack, onPicked = onPicked) }
}

fun NavGraphBuilder.journeyStopPickerScreen(onBack: () -> Unit, onPicked: (Place) -> Unit) {
    composable<JourneyStopPickerRoute> { entry ->
        val purpose = if (entry.toRoute<JourneyStopPickerRoute>().from) StopPickerPurpose.FROM else StopPickerPurpose.TO
        StopPickerScreen(onBack = onBack, onPicked = onPicked, purpose = purpose)
    }
}

fun NavGraphBuilder.departureStopPickerScreen(onBack: () -> Unit, onOpenStop: (Stop) -> Unit) {
    composable<DepartureStopPickerRoute> { DepartureStopPickerScreen(onBack = onBack, onOpenStop = onOpenStop) }
}
