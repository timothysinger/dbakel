package de.cologne.navigator.feature.departures.board

import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.PaddingValues
import de.cologne.navigator.core.ui.component.groupedItem
import de.cologne.navigator.core.model.JourneyQuery
import androidx.compose.material.icons.filled.Directions
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.Manifest
import de.cologne.navigator.core.ui.format.formatDayAndTime
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.filled.DepartureBoard
import de.cologne.navigator.core.ui.component.StatusMessage
import de.cologne.navigator.core.ui.component.ErrorMessage
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import de.cologne.navigator.core.model.Departure
import de.cologne.navigator.core.model.TransportMode
import de.cologne.navigator.core.ui.component.LineBadge
import de.cologne.navigator.core.ui.component.icon
import de.cologne.navigator.core.ui.component.label
import de.cologne.navigator.core.ui.format.delayLabel
import de.cologne.navigator.core.ui.format.relativeDeparture
import de.cologne.navigator.core.ui.format.toClock
import de.cologne.navigator.core.ui.theme.DelayColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlin.time.Duration.Companion.seconds

private val AUTO_REFRESH = 30.seconds
private val CLOCK_TICK = 15.seconds

@Composable
fun DepartureBoardScreen(
    onBack: () -> Unit,
    onOpenTrip: (String) -> Unit,
    /** „Verbindung hierher“: Suche vom aktuellen Standort zu dieser Haltestelle. */
    onRouteHere: (JourneyQuery) -> Unit = {},
    viewModel: DepartureBoardViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val routePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        scope.launch { viewModel.routeHere()?.let(onRouteHere) }
    }
    val routeHere = {
        if (viewModel.hasLocationPermission()) {
            scope.launch { viewModel.routeHere()?.let(onRouteHere) }
        } else {
            routePermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
        Unit
    }

    // Aktualisieren, solange der Screen sichtbar ist
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                viewModel.refresh()
                delay(AUTO_REFRESH)
            }
        }
    }
    var now by remember { mutableStateOf(Clock.System.now()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            now = Clock.System.now()
            delay(CLOCK_TICK)
        }
    }

    DepartureBoardContent(
        state = state,
        now = now,
        onBack = onBack,
        onRefresh = { viewModel.refresh(userInitiated = true) },
        onToggleMode = viewModel::toggleMode,
        onToggleFavorite = viewModel::toggleFavorite,
        onOpenTrip = onOpenTrip,
        onShowNow = viewModel::showNow,
        onRouteHere = routeHere,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DepartureBoardContent(
    state: DepartureBoardUiState,
    now: Instant,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onToggleMode: (TransportMode) -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenTrip: (String) -> Unit = {},
    onShowNow: () -> Unit = {},
    onRouteHere: () -> Unit = {},
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(state.stop.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        state.lastUpdated?.let {
                            Text(
                                "Stand ${it.toClock()}" + if (state.hasError) " · Aktualisierung fehlgeschlagen" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.hasError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                    }
                },
                actions = {
                    IconButton(onClick = onRouteHere, enabled = !state.locating, modifier = Modifier.testTag("routeHere")) {
                        if (state.locating) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Directions, contentDescription = "Verbindung hierher")
                        }
                    }
                    IconButton(onClick = onToggleFavorite) {
                        if (state.isFavorite) {
                            Icon(Icons.Default.Star, contentDescription = "Favorit entfernen", tint = MaterialTheme.colorScheme.primary)
                        } else {
                            Icon(Icons.Default.StarBorder, contentDescription = "Als Favorit speichern")
                        }
                    }
                },
            )
        },
        // Die untere Navigationsleiste der App liefert die Insets bereits
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            when {
                state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                state.departures.isEmpty() -> EmptyState(hasError = state.hasError, onRetry = onRefresh)
                else -> LazyColumn(Modifier.fillMaxSize().testTag("departureList"), contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp)) {
                    if (state.locationError) {
                        item {
                            Text(
                                "Standort nicht verfügbar. Ist die Standortfreigabe aktiv?",
                                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    state.atTime?.let { at -> item { AtTimeHint(at, onShowNow) } }
                    if (state.availableModes.size > 1) {
                        item { ModeFilter(state.availableModes, state.selectedModes, onToggleMode) }
                    }
                    itemsIndexed(state.visibleDepartures, key = { _, it -> it.tripId + it.scheduledTime }) { index, departure ->
                        DepartureRow(
                            departure,
                            now,
                            index = index,
                            count = state.visibleDepartures.size,
                            hasAlert = "${departure.line.mode}:${departure.line.name}" in state.linesWithAlerts,
                            onClick = { onOpenTrip(departure.tripId) },
                            highlighted = departure.tripId == state.highlightTripId,
                        )
                    }
                }
            }
        }
    }
}

/** Hinweis, dass die Tafel nicht ab jetzt zeigt, mit Knopf zurück zu „jetzt“. */
@Composable
private fun AtTimeHint(at: Instant, onShowNow: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp).testTag("atTimeHint"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Text(
            "Abfahrten ab ${formatDayAndTime(at, Clock.System.now())}",
            Modifier.weight(1f).padding(start = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
        TextButton(onClick = onShowNow) { Text("Jetzt") }
    }
}

@Composable
private fun ModeFilter(
    modes: List<TransportMode>,
    selected: Set<TransportMode>,
    onToggle: (TransportMode) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(modes) { mode ->
            FilterChip(
                selected = mode in selected,
                onClick = { onToggle(mode) },
                label = { Text(mode.label) },
                leadingIcon = { Icon(mode.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
        }
    }
}

@Composable
internal fun DepartureRow(
    departure: Departure,
    now: Instant,
    /** Stelle in der Liste, für die runden Ecken der Gruppe. */
    index: Int = 0,
    count: Int = 1,
    hasAlert: Boolean = false,
    onClick: () -> Unit = {},
    /** Die Fahrt, von der aus die Tafel geöffnet wurde. */
    highlighted: Boolean = false,
) {
    val delay = departure.delayMinutes
    val timeColor = when {
        departure.isCancelled -> DelayColors.Major
        delay == null -> MaterialTheme.colorScheme.onSurface
        delay <= 0 -> DelayColors.OnTime
        delay < 5 -> DelayColors.Minor
        else -> DelayColors.Major
    }
    val description = buildString {
        append("${departure.line.mode.label} ${departure.line.name} nach ${departure.headsign}, ")
        if (departure.isCancelled) append("fällt aus") else append(relativeDeparture(departure.estimatedTime, now))
        delay?.takeIf { it > 0 }?.let { append(", $it Minuten Verspätung") }
        departure.track?.let { append(", Gleis $it") }
    }

    Row(
        modifier = Modifier
            .groupedItem(index, count)
            .then(if (highlighted) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)
            .clickable(onClick = onClick)
            .testTag("departure:${departure.line.name}:${departure.headsign}")
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineBadge(departure.line, Modifier.widthIn(min = 80.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                departure.headsign,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textDecoration = if (departure.isCancelled) TextDecoration.LineThrough else null,
            )
            val details = listOfNotNull(
                departure.track?.let { "Gleis $it" },
                if (!departure.isRealtime) "Planzeit" else null,
            ).joinToString(" · ")
            if (details.isNotEmpty() || hasAlert) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hasAlert) {
                        Icon(Icons.Default.Warning, contentDescription = "Meldung zur Linie", tint = DelayColors.Minor, modifier = Modifier.size(14.dp))
                        Text(if (details.isEmpty()) " Meldung" else " ", style = MaterialTheme.typography.bodySmall, color = DelayColors.Minor)
                    }
                    Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            if (departure.isCancelled) {
                Text("fällt aus", color = timeColor, fontWeight = FontWeight.Bold)
            } else {
                Text(
                    relativeDeparture(departure.estimatedTime, now),
                    color = timeColor,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    departure.scheduledTime.toClock(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textDecoration = if (delay != null && delay != 0) TextDecoration.LineThrough else null,
                )
                delayLabel(delay)?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = timeColor, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun EmptyState(hasError: Boolean, onRetry: () -> Unit) {
    // Scrollbar, damit Pull to refresh auch im leeren Zustand funktioniert
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            if (hasError) {
                ErrorMessage("Die Abfahrten konnten nicht geladen werden.", onRetry = onRetry)
            } else {
                StatusMessage(
                    "Keine Abfahrten in nächster Zeit",
                    detail = "Vielleicht fährt hier gerade nichts, z. B. nachts.",
                    icon = Icons.Default.DepartureBoard,
                )
            }
        }
    }
}
