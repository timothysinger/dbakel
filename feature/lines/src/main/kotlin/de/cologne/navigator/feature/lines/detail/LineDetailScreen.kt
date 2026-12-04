package de.cologne.navigator.feature.lines.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cologne.navigator.core.map.MapMarker
import de.cologne.navigator.core.map.MapSegment
import de.cologne.navigator.core.map.MapWithSheet
import de.cologne.navigator.core.model.LineStop
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.TransitLine
import de.cologne.navigator.core.ui.component.AlertCard
import de.cologne.navigator.core.ui.component.LineBadge
import de.cologne.navigator.core.ui.component.TimelineRow
import de.cologne.navigator.core.ui.component.fallbackColor
import de.cologne.navigator.core.ui.component.label
import de.cologne.navigator.feature.lines.overview.short
import androidx.compose.ui.graphics.toArgb

@Composable
fun LineDetailScreen(
    onBack: () -> Unit,
    onOpenStop: (Stop) -> Unit,
    viewModel: LineDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is LineDetailEvent.OpenStop -> onOpenStop(event.stop)
                is LineDetailEvent.StopNotFound -> snackbar.showSnackbar("Abfahrten für ${event.name.short()} nicht gefunden")
            }
        }
    }
    LineDetailContent(state, snackbar, onBack, viewModel::selectDirection, viewModel::openStop)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LineDetailContent(
    state: LineDetailUiState,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onSelectDirection: (Int) -> Unit,
    onOpenStop: (LineStop) -> Unit,
) {
    val line = state.line
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (line != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LineBadge(line.line, openable = false)
                            Text(line.line.mode.label, Modifier.padding(start = 12.dp))
                        }
                    } else {
                        Text("Linie")
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        when {
            state.notFound -> Text("Linie nicht gefunden.", Modifier.padding(padding).padding(32.dp))
            line == null -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else -> LineDetailBody(state, line, Modifier.padding(padding), onSelectDirection, onOpenStop)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun LineDetailBody(
    state: LineDetailUiState,
    line: TransitLine,
    modifier: Modifier,
    onSelectDirection: (Int) -> Unit,
    onOpenStop: (LineStop) -> Unit,
) {
    val direction = state.direction ?: return
    val color = line.line.color?.let { Color(it) } ?: line.line.mode.fallbackColor()
    val colorArgb = color.toArgb().toLong() and 0xFFFFFFFFL

    val segments = remember(state.geometry, direction) {
        val live = (state.geometry as? Geometry.Live)?.trip?.geometry
        // Live-Fahrt, sonst der Verlauf aus der App-Datei, sonst geradlinig durch die Halte
        val points = live?.takeIf { it.size >= 2 } ?: direction.geometry.takeIf { it.size >= 2 } ?: direction.stops.map { it.location }
        listOf(MapSegment(points, colorArgb, label = line.line.name, labelTextColor = line.line.textColor))
    }
    val markers = remember(direction) {
        direction.stops.mapIndexed { i, s ->
            // Wie in der Verbindungskarte: Anfang und Ende normal, Zwischenhalte dezent
            MapMarker(s.location, colorArgb, subtle = i in 1 until direction.stops.lastIndex, name = s.name)
        }
    }

    MapWithSheet(segments, markers, modifier.testTag("lineDetail")) {
        item {
            DirectionSwitcher(
                headsign = direction.headsign,
                origin = direction.stops.firstOrNull()?.name,
                canSwitch = line.directions.size > 1,
                onSwitch = { onSelectDirection((state.directionIndex + 1) % line.directions.size) },
            )
        }
        items(state.alerts, key = { "alert-" + it.id }) { alert ->
            AlertCard(alert, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), showLines = alert.lines.size > 1)
        }
        // Hinweis nur, wenn auch die App-Datei keinen Verlauf kennt
        if (state.geometry is Geometry.Straight && direction.geometry.size < 2) {
            item {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "Gerade fährt keine Bahn dieser Linie; die Karte verbindet die Halte direkt.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
        }
        itemsIndexed(direction.stops, key = { i, s -> "$i-${s.name}" }) { index, stop ->
            val transfers = state.transfers[stop.name].orEmpty()
            TimelineRow(
                color = color,
                top = index > 0,
                bottom = index < direction.stops.lastIndex,
                smallDot = index in 1 until direction.stops.lastIndex,
                modifier = Modifier.clickable { onOpenStop(stop) }.testTag("lineStop:${stop.name}"),
            ) {
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stop.name,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (index == 0 || index == direction.stops.lastIndex) FontWeight.Bold else null,
                            modifier = Modifier.weight(1f),
                        )
                        if (state.resolvingStop == stop.name) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    }
                    if (transfers.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            transfers.take(MAX_TRANSFER_BADGES).forEach { LineBadge(it.line) }
                            if (transfers.size > MAX_TRANSFER_BADGES) {
                                Text("+${transfers.size - MAX_TRANSFER_BADGES}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.align(Alignment.CenterVertically))
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val MAX_TRANSFER_BADGES = 8

/** Aktuelle Richtung mit Knopf zum Umdrehen. */
@Composable
private fun DirectionSwitcher(headsign: String, origin: String?, canSwitch: Boolean, onSwitch: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Richtung", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "nach ${headsign.short()}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("directionHeadsign"),
                )
                origin?.let {
                    Text("ab ${it.short()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (canSwitch) {
                FilledTonalIconButton(onClick = onSwitch, modifier = Modifier.testTag("directionToggle")) {
                    Icon(Icons.Default.SwapVert, contentDescription = "Richtung wechseln")
                }
            }
        }
    }
}
