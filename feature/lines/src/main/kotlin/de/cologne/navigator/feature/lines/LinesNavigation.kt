package de.cologne.navigator.feature.lines

import kotlinx.datetime.Instant
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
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

private const val OPEN_ALERTS = "openAlerts"

/** Auf dem gerade geöffneten Eintrag [LinesRoute] aufrufen: Er zeigt die Ansicht „Meldungen“ (KVB). */
fun NavBackStackEntry.openLineAlerts() {
    savedStateHandle[OPEN_ALERTS] = true
}

/** [alertsContent]: Ansicht „Meldungen“ aus `feature:alerts` (Feature-Module hängen nicht voneinander ab). */
fun NavGraphBuilder.linesScreen(
    onOpenLine: (String) -> Unit,
    onPickRegion: () -> Unit = {},
    alertsContent: @Composable () -> Unit = {},
) {
    composable<LinesRoute> { entry ->
        val openAlerts by entry.savedStateHandle.getStateFlow(OPEN_ALERTS, false).collectAsStateWithLifecycle()
        LinesScreen(
            onOpenLine = onOpenLine,
            onPickRegion = onPickRegion,
            alertsContent = alertsContent,
            openAlerts = openAlerts,
            onAlertsOpened = { entry.savedStateHandle[OPEN_ALERTS] = false },
        )
    }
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
