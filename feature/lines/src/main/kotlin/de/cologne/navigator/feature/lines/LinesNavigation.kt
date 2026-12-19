package de.cologne.navigator.feature.lines

import kotlinx.datetime.Instant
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

/** Liniendetail; [lineId] z. B. `TRAM:18` oder bei gleichnamigen Linien der Region `BUS:1@Essen`. */
@Serializable
data class LineDetailRoute(val lineId: String)

/** Verlauf einer konkreten Fahrt, z. B. aus der Abfahrtstafel. */
@Serializable
data class TripRoute(val tripId: String)

internal fun SavedStateHandle.lineId(): String = checkNotNull(get<String>("lineId"))
internal fun SavedStateHandle.tripId(): String = checkNotNull(get<String>("tripId"))

fun NavGraphBuilder.linesScreen(onOpenLine: (String) -> Unit, onPickRegion: () -> Unit = {}) {
    composable<LinesRoute> { LinesScreen(onOpenLine = onOpenLine, onPickRegion = onPickRegion) }
}

fun NavGraphBuilder.lineDetailScreen(onBack: () -> Unit, onOpenStop: (Stop) -> Unit) {
    composable<LineDetailRoute> { LineDetailScreen(onBack = onBack, onOpenStop = onOpenStop) }
}

/** [onOpenStop]: Halt angetippt – Abfahrten dort ab der Zeit, zu der die Fahrt dort ist; [tripId] zum Hervorheben. */
fun NavGraphBuilder.tripScreen(
    onBack: () -> Unit,
    onOpenLine: (String) -> Unit,
    onOpenStop: (stop: Stop, time: Instant?, tripId: String) -> Unit,
) {
    composable<TripRoute> { TripScreen(onBack = onBack, onOpenLine = onOpenLine, onOpenStop = onOpenStop) }
}
