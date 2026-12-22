package de.cologne.navigator.feature.departures

import de.cologne.navigator.core.model.JourneyQuery
import kotlinx.datetime.Instant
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

/**
 * Abfahrtstafel einer Haltestelle; mit [timeIso] ab dieser Zeit statt ab jetzt (z. B. aus dem Fahrtverlauf:
 * wenn die Fahrt an diesem Halt ist). [highlightTripId] markiert diese Fahrt in der Liste.
 */
@Serializable
data class DepartureBoardRoute(
    val stopId: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val timeIso: String? = null,
    val highlightTripId: String? = null,
) {
    constructor(stop: Stop, time: Instant? = null, highlightTripId: String? = null) :
        this(stop.id, stop.name, stop.lat, stop.lon, time?.toString(), highlightTripId)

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

/** Zeit, ab der die Tafel zeigt; `null` = jetzt. */
internal fun SavedStateHandle.boardTime(): Instant? = get<String>("timeIso")?.let { runCatching { Instant.parse(it) }.getOrNull() }

internal fun SavedStateHandle.boardHighlightTrip(): String? = get<String>("highlightTripId")

fun NavGraphBuilder.departuresScreen(onOpenStop: (Stop) -> Unit, onPickOnMap: () -> Unit) {
    composable<DeparturesRoute> {
        StopSearchScreen(onOpenStop = onOpenStop, onPickOnMap = onPickOnMap)
    }
}

fun NavGraphBuilder.departureBoardScreen(
    onBack: () -> Unit,
    onOpenTrip: (String) -> Unit,
    onRouteHere: (JourneyQuery) -> Unit,
) {
    composable<DepartureBoardRoute> {
        DepartureBoardScreen(onBack = onBack, onOpenTrip = onOpenTrip, onRouteHere = onRouteHere)
    }
}
