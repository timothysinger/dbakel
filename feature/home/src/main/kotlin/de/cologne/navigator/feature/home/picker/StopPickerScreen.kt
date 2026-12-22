package de.cologne.navigator.feature.home.picker

import de.cologne.navigator.core.ui.theme.card
import de.cologne.navigator.core.ui.component.PrimaryButton
import de.cologne.navigator.core.ui.component.SheetShape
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DepartureBoard
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cologne.navigator.core.map.MapMarker
import de.cologne.navigator.core.map.MapSegment
import de.cologne.navigator.core.map.RouteMap
import de.cologne.navigator.core.model.GeoBounds
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.MapStop
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.TransportMode
import de.cologne.navigator.core.ui.component.LineBadge
import de.cologne.navigator.core.ui.component.fallbackColor
import kotlinx.coroutines.launch

/** Wofür der Halt gewählt wird; bestimmt nur die Texte. */
enum class StopPickerPurpose(val title: String, val confirm: String, val icon: ImageVector) {
    /** Ziel der Schnellsuche auf dem Startscreen, danach wird sofort gesucht. */
    QUICK_SEARCH("Ziel wählen", "Verbindung suchen", Icons.Default.Search),
    /** Start oder Ziel in der Suchmaske von „Route“. */
    FROM("Start wählen", "Als Start übernehmen", Icons.Default.Check),
    TO("Ziel wählen", "Als Ziel übernehmen", Icons.Default.Check),
    /** Haltestellensuche im Bereich „Abfahrten“, danach öffnet sich die Abfahrtstafel. */
    DEPARTURES("Haltestelle wählen", "Abfahrten anzeigen", Icons.Default.DepartureBoard),
}

/** Halt auf der Karte wählen: antippen, dann bestätigen. */
@Composable
fun StopPickerScreen(
    onBack: () -> Unit,
    onPicked: (Place) -> Unit,
    purpose: StopPickerPurpose = StopPickerPurpose.QUICK_SEARCH,
    viewModel: StopPickerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    StopPickerContent(
        state = state,
        purpose = purpose,
        onBack = onBack,
        onSelect = viewModel::select,
        onViewportChange = viewModel::onViewportChange,
        onConfirm = { scope.launch { viewModel.confirm()?.let(onPicked) } },
    )
}

/** Halt auf der Karte wählen und seine Abfahrten öffnen. */
@Composable
fun DepartureStopPickerScreen(
    onBack: () -> Unit,
    onOpenStop: (Stop) -> Unit,
    viewModel: StopPickerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    StopPickerContent(
        state = state,
        purpose = StopPickerPurpose.DEPARTURES,
        onBack = onBack,
        onSelect = viewModel::select,
        onViewportChange = viewModel::onViewportChange,
        onConfirm = { scope.launch { viewModel.confirmStop()?.let(onOpenStop) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StopPickerContent(
    state: StopPickerUiState,
    purpose: StopPickerPurpose,
    onBack: () -> Unit,
    onSelect: (MapStop?) -> Unit,
    onConfirm: () -> Unit,
    onViewportChange: (GeoBounds, Double) -> Unit = { _, _ -> },
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(purpose.title) },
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
                // Der gewählte Halt bleibt auch außerhalb des geladenen Ausschnitts sichtbar
                val chosen = state.selected
                (state.stops.filter { it.id != chosen?.id } + listOfNotNull(chosen)).map { stop ->
                    val selected = stop == chosen
                    MapMarker(
                        point = stop.location,
                        color = stop.color(),
                        // Bahnhalte immer klein sichtbar, Bushalte erst beim Hineinzoomen; Namen erst bei Zoom,
                        // die der Bushalte noch etwas später als ihre Punkte
                        subtle = !stop.rail && !selected,
                        compact = stop.rail && !selected,
                        lateLabel = !selected,
                        emphasized = selected,
                        name = stop.name,
                        id = stop.id,
                    )
                } + listOfNotNull(state.here?.let { MapMarker(it, 0xFF1A73E8, kind = MapMarker.Kind.ORIGIN) })
            }
            RouteMap(
                segments = segments,
                markers = markers,
                modifier = Modifier.fillMaxSize(),
                // Einmal einpassen, sobald Region und Standort bekannt sind: um den Standort, sonst Mitte der Region
                fitKey = !state.isLoading && state.locationKnown,
                fitPoints = listOfNotNull(state.here),
                defaultCenter = state.regionCenter,
                avoidLines = false,
                onMapClick = { onSelect(null) },
                onMarkerClick = { id -> state.stops.firstOrNull { it.id == id }?.let(onSelect) },
                onViewportChange = onViewportChange,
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
                SelectedStopCard(selected, purpose, state.confirming, state.error, onConfirm, Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectedStopCard(stop: MapStop, purpose: StopPickerPurpose, confirming: Boolean, error: String?, onConfirm: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth().testTag("pickedStop"),
        shape = SheetShape,
        color = MaterialTheme.colorScheme.card,
        shadowElevation = 8.dp,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stop.name, style = MaterialTheme.typography.titleLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                stop.lines.forEach { LineBadge(it, openable = false) }
            }
            if (error != null) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            PrimaryButton(
                onClick = onConfirm,
                enabled = !confirming,
                modifier = Modifier.fillMaxWidth().testTag("pickedStopSearch"),
            ) {
                if (confirming) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(purpose.icon, contentDescription = null)
                }
                Text(purpose.confirm, Modifier.padding(start = 8.dp))
            }
        }
    }
}

private fun Line.argb(): Long = color ?: (mode.fallbackColor().toArgb().toLong() and 0xFFFFFFFFL)

/** Farbe des Punkts: erste Bahn am Halt, sonst die erste Linie. */
private fun MapStop.color(): Long =
    (lines.firstOrNull { it.mode != TransportMode.BUS } ?: lines.firstOrNull())?.argb()
        ?: 0xFF455A64
