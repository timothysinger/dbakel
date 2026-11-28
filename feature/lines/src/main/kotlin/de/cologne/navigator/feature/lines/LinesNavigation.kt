package de.cologne.navigator.feature.lines

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.feature.lines.detail.LineDetailScreen
import de.cologne.navigator.feature.lines.overview.LinesScreen
import de.cologne.navigator.feature.lines.trip.TripScreen
import kotlinx.serialization.Serializable

/** Linienübersicht, Einstieg in den Bereich „Linien“. */
@Serializable
data object LinesRoute

/** Liniendetail; [lineId] z. B. `TRAM:18`. */
@Serializable
data class LineDetailRoute(val lineId: String)

/** Verlauf einer konkreten Fahrt, z. B. aus der Abfahrtstafel. */
@Serializable
data class TripRoute(val tripId: String)

internal fun SavedStateHandle.lineId(): String = checkNotNull(get<String>("lineId"))
internal fun SavedStateHandle.tripId(): String = checkNotNull(get<String>("tripId"))

fun NavGraphBuilder.linesScreen(onOpenLine: (String) -> Unit) {
    composable<LinesRoute> { LinesScreen(onOpenLine = onOpenLine) }
}

fun NavGraphBuilder.lineDetailScreen(onBack: () -> Unit, onOpenStop: (Stop) -> Unit) {
    composable<LineDetailRoute> { LineDetailScreen(onBack = onBack, onOpenStop = onOpenStop) }
}

fun NavGraphBuilder.tripScreen(onBack: () -> Unit, onOpenLine: (String) -> Unit) {
    composable<TripRoute> { TripScreen(onBack = onBack, onOpenLine = onOpenLine) }
}
