package de.cologne.navigator.feature.journey.detail

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.datetime.Clock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import de.cologne.navigator.core.map.MapWithSheetLayout
import de.cologne.navigator.core.model.Journey
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.model.LegStop
import de.cologne.navigator.core.ui.component.LineBadge
import de.cologne.navigator.core.ui.component.TimeWithDelay
import de.cologne.navigator.core.ui.component.TimelineRow
import de.cologne.navigator.core.ui.component.fallbackColor
import de.cologne.navigator.core.ui.component.label
import de.cologne.navigator.core.ui.format.formatDistance
import de.cologne.navigator.core.ui.format.formatDuration
import de.cologne.navigator.core.ui.format.toClock
import de.cologne.navigator.core.ui.theme.DelayColors
import de.cologne.navigator.feature.journey.results.TIGHT_TRANSFER
import de.cologne.navigator.feature.journey.results.NoticeRow
import de.cologne.navigator.feature.journey.results.journeyNotices

@Composable
fun JourneyDetailScreen(
    onBack: () -> Unit,
    /** Nach Wischen zeigt die Seite diese Verbindung (ID); die Ergebnisliste scrollt beim Zurückgehen dorthin. */
    onShowJourney: (String) -> Unit = {},
    viewModel: JourneyDetailViewModel = hiltViewModel(),
) {
    val journeys by viewModel.journeys.collectAsStateWithLifecycle()
    val trackedIds by viewModel.trackedIds.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Ab Android 13 vor dem ersten Verfolgen nach Benachrichtigungen fragen
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val list = journeys
    if (list == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val initialPage = remember { viewModel.initialPage(list) }
    JourneyDetailContent(
        journeys = list,
        initialPage = initialPage,
        onBack = onBack,
        onShowJourney = onShowJourney,
        trackedIds = trackedIds,
        onShown = viewModel::onShown,
        onToggleTracked = { journey ->
            val adding = journey.id !in trackedIds
            if (adding && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            viewModel.toggleTracked(journey)
            Toast.makeText(
                context,
                if (adding) "In „Meine Fahrten“ – du bekommst Erinnerungen" else "Aus „Meine Fahrten“ entfernt",
                Toast.LENGTH_SHORT,
            ).show()
        },
    )
}

/**
 * Details einer Verbindung; Wischen nach links/rechts auf der Liste wechselt zur nächsten bzw. vorigen Verbindung
 * der Ergebnisliste. Die Karte bleibt stehen (eine Karte für alle Seiten) und zeigt die Verbindung, sobald die
 * Seite eingerastet ist. Unten zeigen Punkte, wo man in der Liste ist.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun JourneyDetailContent(
    journeys: List<Journey>,
    initialPage: Int,
    onBack: () -> Unit,
    onShowJourney: (String) -> Unit = {},
    /** Verbindungen in „Meine Fahrten“. */
    trackedIds: Set<String> = emptySet(),
    onToggleTracked: (Journey) -> Unit = {},
    /** Verbindung eingerastet (für die gespeicherten Linienverläufe). */
    onShown: (Journey) -> Unit = {},
) {
    val pagerState = rememberPagerState(initialPage = initialPage) { journeys.size }
    val journey = journeys.getOrNull(pagerState.currentPage)
    val currentOnShowJourney by rememberUpdatedState(onShowJourney)
    LaunchedEffect(pagerState, journeys) {
        snapshotFlow { pagerState.currentPage }.collect { page -> journeys.getOrNull(page)?.let { currentOnShowJourney(it.id) } }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (journey != null) {
                        Column {
                            Text("${journey.departure.toClock()} – ${journey.arrival.toClock()}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                formatDuration(journey.duration) + " · " +
                                    when (journey.transfers) { 0 -> "direkt"; 1 -> "1 Umstieg"; else -> "${journey.transfers} Umstiege" },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        Text("Verbindung")
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") } },
                actions = {
                    // Vergangene Fahrten lassen sich nicht mehr verfolgen
                    if (journey != null && journey.arrival > Clock.System.now()) {
                        val isTracked = journey.id in trackedIds
                        IconButton(onClick = { onToggleTracked(journey) }, modifier = Modifier.testTag("trackJourney")) {
                            Icon(
                                if (isTracked) Icons.Default.NotificationsActive else Icons.Default.NotificationsNone,
                                contentDescription = if (isTracked) "Aus „Meine Fahrten“ entfernen" else "Zu „Meine Fahrten“ hinzufügen",
                                tint = if (isTracked) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                            )
                        }
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        if (journeys.isEmpty()) {
            Text(
                "Diese Verbindung ist nicht mehr verfügbar. Bitte erneut suchen.",
                Modifier.padding(padding).padding(32.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Scaffold
        }
        // Karte erst nach dem Einrasten umstellen (nicht bei jedem halben Wischen neu zeichnen)
        val mapJourney = journeys[pagerState.settledPage.coerceIn(journeys.indices)]
        LaunchedEffect(mapJourney.id) { onShown(mapJourney) }
        Column(Modifier.padding(padding).fillMaxSize()) {
            MapWithSheetLayout(
                segments = remember(mapJourney) { mapJourney.mapSegments() },
                markers = remember(mapJourney) { mapJourney.mapMarkers() },
                modifier = Modifier.weight(1f).testTag("journeyDetail"),
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxWidth().weight(1f).testTag("journeyPager"),
                    key = { journeys[it].id },
                    verticalAlignment = Alignment.Top,
                ) { page ->
                    JourneyLegList(journeys[page])
                }
            }
            if (journeys.size > 1) {
                Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        PageDots(count = journeys.size, current = pagerState.currentPage)
                    }
                }
            }
        }
    }
}

@Composable
private fun JourneyLegList(journey: Journey) {
    LazyColumn(Modifier.fillMaxSize().testTag("journeyPage:${journey.id}")) {
        journeyNotices(journey).forEach { notice ->
            item { NoticeRow(notice, Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
        }
        itemsIndexed(journey.legs) { index, leg ->
            val previousTransit = journey.legs.take(index).lastOrNull { it is Leg.Transit } as Leg.Transit?
            when (leg) {
                is Leg.Walk -> WalkRow(leg)
                is Leg.Transit -> {
                    if (previousTransit != null) TransferRow(leg.start - previousTransit.end)
                    TransitSection(leg)
                }
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun WalkRow(leg: Leg.Walk) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.AutoMirrored.Filled.DirectionsWalk, contentDescription = null, modifier = Modifier.width(48.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "${formatDuration(leg.duration)} Fußweg" + (leg.distanceMeters?.let { " · ${formatDistance(it)}" } ?: ""),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text("bis ${leg.to.name}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TransferRow(time: kotlin.time.Duration) {
    val tight = time < TIGHT_TRANSFER
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.SyncAlt, contentDescription = null, modifier = Modifier.width(48.dp), tint = if (tight) DelayColors.Major else MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            "Umstieg: ${formatDuration(time)}" + if (tight) " – knapp!" else "",
            style = MaterialTheme.typography.bodySmall,
            color = if (tight) DelayColors.Major else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (tight) FontWeight.Bold else null,
        )
    }
}

@Composable
private fun TransitSection(leg: Leg.Transit) {
    var expanded by remember { mutableStateOf(false) }
    val color = leg.line.color?.let { Color(it) } ?: leg.line.mode.fallbackColor()
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            LineBadge(leg.line, Modifier.widthIn(min = 80.dp))
            Column(Modifier.padding(start = 12.dp)) {
                Text("${leg.line.mode.label} nach ${leg.headsign}", style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (leg.isCancelled) Text("fällt aus", color = DelayColors.Major, fontWeight = FontWeight.Bold)
            }
        }
        TimelineRow(color, top = false) {
            StopRow(leg.from, leg.scheduledStart, leg.start, leg.isRealtime, emphasized = true)
        }
        if (leg.intermediateStops.isNotEmpty()) {
            TimelineRow(color, dot = false) {
                Row(
                    Modifier.clickable { expanded = !expanded }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${leg.intermediateStops.size} Zwischenhalt" + (if (leg.intermediateStops.size == 1) "" else "e") + " · ${formatDuration(leg.duration)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = if (expanded) "Zwischenhalte ausblenden" else "Zwischenhalte zeigen")
                }
            }
            if (expanded) {
                leg.intermediateStops.forEach { stop ->
                    TimelineRow(color, smallDot = true) {
                        StopRow(stop, stop.scheduledTime, stop.time, leg.isRealtime, emphasized = false)
                    }
                }
            }
        }
        TimelineRow(color, bottom = false) {
            StopRow(leg.to, leg.scheduledEnd, leg.end, leg.isRealtime, emphasized = true)
        }
    }
}

@Composable
private fun StopRow(stop: LegStop, scheduled: kotlinx.datetime.Instant?, actual: kotlinx.datetime.Instant?, realtime: Boolean, emphasized: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = if (emphasized) 8.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                stop.name,
                style = if (emphasized) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
                fontWeight = if (emphasized) FontWeight.Medium else null,
                textDecoration = if (stop.isCancelled) TextDecoration.LineThrough else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (emphasized && stop.track != null) {
                Text("Gleis ${stop.track}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (scheduled != null && actual != null) {
            TimeWithDelay(
                scheduled,
                actual,
                realtime,
                style = if (emphasized) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 8.dp),
            )
        } else if (actual != null) {
            Text(actual.toClock(), modifier = Modifier.padding(start = 8.dp))
        }
    }
}
