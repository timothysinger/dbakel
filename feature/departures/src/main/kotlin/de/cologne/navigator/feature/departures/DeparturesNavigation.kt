package de.cologne.navigator.feature.departures

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.feature.departures.board.DepartureBoardScreen
import de.cologne.navigator.feature.departures.search.StopSearchScreen
import kotlinx.serialization.Serializable

/** Haltestellensuche, Einstieg in den Bereich „Abfahrten“. */
@Serializable
data object DeparturesRoute

/** Abfahrtstafel einer Haltestelle. */
@Serializable
data class DepartureBoardRoute(
    val stopId: String,
    val name: String,
    val lat: Double,
    val lon: Double,
) {
    constructor(stop: Stop) : this(stop.id, stop.name, stop.lat, stop.lon)

    fun toStop() = Stop(id = stopId, name = name, lat = lat, lon = lon)
}

/**
 * Liest die Haltestelle aus den Navigationsargumenten.
 * Die typsichere Navigation legt jedes Feld von [DepartureBoardRoute] unter seinem Namen ab;
 * direktes Lesen statt `toRoute()` hält das ViewModel ohne Android-Klassen testbar.
 */
internal fun SavedStateHandle.boardStop() = Stop(
    id = checkNotNull(get<String>("stopId")),
    name = checkNotNull(get<String>("name")),
    lat = checkNotNull(get<Double>("lat")),
    lon = checkNotNull(get<Double>("lon")),
)

fun NavGraphBuilder.departuresScreen(onOpenStop: (Stop) -> Unit) {
    composable<DeparturesRoute> {
        StopSearchScreen(onOpenStop = onOpenStop)
    }
}

fun NavGraphBuilder.departureBoardScreen(onBack: () -> Unit, onOpenTrip: (String) -> Unit) {
    composable<DepartureBoardRoute> {
        DepartureBoardScreen(onBack = onBack, onOpenTrip = onOpenTrip)
    }
}
