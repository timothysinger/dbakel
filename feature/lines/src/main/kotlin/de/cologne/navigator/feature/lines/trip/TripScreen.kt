package de.cologne.navigator.feature.lines.trip

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cologne.navigator.core.map.MapMarker
import de.cologne.navigator.core.map.MapSegment
import de.cologne.navigator.core.map.RouteMap
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.model.LegStop
import de.cologne.navigator.core.ui.component.LineBadge
import de.cologne.navigator.core.ui.component.TimeWithDelay
import de.cologne.navigator.core.ui.component.TimelineRow
import de.cologne.navigator.core.ui.component.fallbackColor
import kotlinx.datetime.Clock

@Composable
fun TripScreen(
    onBack: () -> Unit,
    onOpenLine: (String) -> Unit,
    viewModel: TripViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    TripContent(state, onBack, onOpenLine) { viewModel.refresh(userInitiated = true) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TripContent(state: TripUiState, onBack: () -> Unit, onOpenLine: (String) -> Unit, onRefresh: () -> Unit) {
    val trip = state.trip
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (trip != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LineBadge(trip.line)
                            Text("nach ${trip.headsign}", Modifier.padding(start = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    } else {
                        Text("Fahrt")
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") } },
                actions = {
                    state.lineId?.let { id ->
                        IconButton(onClick = { onOpenLine(id) }) { Icon(Icons.Default.Timeline, contentDescription = "Linie ansehen") }
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        PullToRefreshBox(state.isRefreshing, onRefresh, Modifier.padding(padding).fillMaxSize()) {
            when {
                state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                trip == null -> LazyColumn(Modifier.fillMaxSize()) {
                    item { Text("Fahrt konnte nicht geladen werden.", Modifier.padding(32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                else -> TripBody(trip)
            }
        }
    }
}

@Composable
private fun TripBody(trip: Leg.Transit) {
    val color = trip.line.color?.let { Color(it) } ?: trip.line.mode.fallbackColor()
    val argb = color.toArgb().toLong() and 0xFFFFFFFFL
    val stops = remember(trip) { listOf(trip.from) + trip.intermediateStops + trip.to }
    val now = Clock.System.now()
    val segments = remember(trip) {
        listOf(MapSegment(trip.geometry.ifEmpty { stops.map { GeoPoint(it.lat, it.lon) } }, argb))
    }
    val markers = remember(trip) { stops.mapIndexed { i, s -> MapMarker(GeoPoint(s.lat, s.lon), argb, emphasized = i == 0 || i == stops.lastIndex) } }

    LazyColumn(Modifier.fillMaxSize().testTag("tripDetail")) {
        item { RouteMap(segments, markers, Modifier.fillMaxWidth().height(260.dp)) }
        if (!trip.isRealtime) {
            item {
                Text(
                    "Keine Live-Daten",
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        itemsIndexed(stops) { index, stop ->
            val passed = stop.time?.let { it < now } == true && index < stops.lastIndex
            TimelineRow(
                color = if (passed) color.copy(alpha = 0.35f) else color,
                top = index > 0,
                bottom = index < stops.lastIndex,
                smallDot = index in 1 until stops.lastIndex,
            ) {
                TripStopRow(stop, trip.isRealtime, passed, emphasized = index == 0 || index == stops.lastIndex)
            }
        }
    }
}

@Composable
private fun TripStopRow(stop: LegStop, realtime: Boolean, passed: Boolean, emphasized: Boolean) {
    val alpha = if (passed) 0.5f else 1f
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                stop.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (emphasized) FontWeight.Bold else null,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                textDecoration = if (stop.isCancelled) TextDecoration.LineThrough else null,
            )
            stop.track?.let {
                Text("Gleis $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha))
            }
        }
        val scheduled = stop.scheduledTime
        val actual = stop.time
        if (scheduled != null && actual != null) {
            TimeWithDelay(scheduled, actual, realtime, cancelled = stop.isCancelled)
        }
    }
}
