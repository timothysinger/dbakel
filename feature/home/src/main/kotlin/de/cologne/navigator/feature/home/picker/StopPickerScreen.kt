package de.cologne.navigator.feature.home.picker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cologne.navigator.core.map.MapMarker
import de.cologne.navigator.core.map.MapSegment
import de.cologne.navigator.core.map.RouteMap
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.TransportMode
import de.cologne.navigator.core.ui.component.LineBadge
import de.cologne.navigator.core.ui.component.fallbackColor
import kotlinx.coroutines.launch

/** Ziel der Schnellsuche auf der Karte wählen: Halt antippen, dann „Verbindung suchen“. */
@Composable
fun StopPickerScreen(
    onBack: () -> Unit,
    onPicked: (Place) -> Unit,
    viewModel: StopPickerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    StopPickerContent(
        state = state,
        onBack = onBack,
        onSelect = viewModel::select,
        onConfirm = { scope.launch { viewModel.confirm()?.let(onPicked) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StopPickerContent(
    state: StopPickerUiState,
    onBack: () -> Unit,
    onSelect: (PickerStop?) -> Unit,
    onConfirm: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ziel wählen") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") }
                },
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize().testTag("stopPicker")) {
            val segments = remember(state.railLines) {
                state.railLines.flatMap { line ->
                    line.directions.distinctBy { d -> d.stops.map { it.name }.sorted() }.mapNotNull { d ->
                        val points = d.geometry.takeIf { it.size >= 2 } ?: d.stops.map { it.location }
                        if (points.size < 2) null else MapSegment(points, line.line.argb(), faint = true)
                    }
                }
            }
            val markers = remember(state.stops, state.selected, state.here) {
                // Index i in dieser Liste = state.stops[i]; der Standort kommt ans Ende
                state.stops.map { stop ->
                    val selected = stop == state.selected
                    MapMarker(
                        point = stop.location,
                        color = stop.color(),
                        // Stadtbahn/S-Bahn immer klein sichtbar, Bushalte erst beim Hineinzoomen; Namen erst bei Zoom
                        subtle = !stop.rail && !selected,
                        compact = stop.rail && !selected,
                        lateLabel = !selected,
                        emphasized = selected,
                        name = stop.name,
                    )
                } + listOfNotNull(state.here?.let { MapMarker(it, 0xFF1A73E8, kind = MapMarker.Kind.ORIGIN) })
            }
            RouteMap(
                segments = segments,
                markers = markers,
                modifier = Modifier.fillMaxSize(),
                // Einmal einpassen, sobald Halte und Standort da sind: um den Standort, sonst Mitte der Region
                fitKey = !state.isLoading && state.locationKnown,
                fitPoints = listOfNotNull(state.here),
                defaultCenter = state.regionCenter,
                avoidLines = false,
                onMapClick = { onSelect(null) },
                onMarkerClick = { index -> state.stops.getOrNull(index)?.let(onSelect) },
            )
            if (state.isLoading) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            }
            val selected = state.selected
            if (selected == null) {
                Surface(
                    modifier = Modifier.align(Alignment.TopCenter).padding(12.dp),
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    shadowElevation = 4.dp,
                ) {
                    Text(
                        "Tippe auf eine Haltestelle",
                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            } else {
                SelectedStopCard(selected, state.confirming, onConfirm, Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectedStopCard(stop: PickerStop, confirming: Boolean, onConfirm: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth().testTag("pickedStop"),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stop.name, style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                stop.lines.forEach { LineBadge(it, openable = false) }
            }
            Button(
                onClick = onConfirm,
                enabled = !confirming,
                modifier = Modifier.fillMaxWidth().testTag("pickedStopSearch"),
            ) {
                if (confirming) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Search, contentDescription = null)
                }
                Text("Verbindung suchen", Modifier.padding(start = 8.dp))
            }
        }
    }
}

private fun Line.argb(): Long = color ?: (mode.fallbackColor().toArgb().toLong() and 0xFFFFFFFFL)

/** Farbe des Punkts: erste Stadtbahn/S-Bahn am Halt, sonst die erste Linie. */
private fun PickerStop.color(): Long =
    (lines.firstOrNull { it.mode == TransportMode.TRAM || it.mode == TransportMode.SUBURBAN } ?: lines.firstOrNull())?.argb()
        ?: 0xFF455A64
