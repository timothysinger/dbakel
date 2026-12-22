package de.cologne.navigator.feature.home

import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import de.cologne.navigator.core.ui.theme.BrandColors
import de.cologne.navigator.core.ui.component.groupedListColors
import de.cologne.navigator.core.ui.component.groupedItem
import de.cologne.navigator.core.ui.component.Pill
import de.cologne.navigator.core.ui.component.IconBadge
import de.cologne.navigator.core.ui.component.PrimaryButton
import de.cologne.navigator.core.ui.component.SearchField
import de.cologne.navigator.core.ui.component.AppCard
import de.cologne.navigator.core.ui.R as CoreUiR
import androidx.compose.material.icons.filled.Map
import de.cologne.navigator.core.model.GeoPoint
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.Home
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import de.cologne.navigator.core.ui.component.StatusMessage
import de.cologne.navigator.core.ui.component.ErrorMessage
import de.cologne.navigator.core.model.Place
import androidx.compose.material3.ListItem
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.DirectionsTransit
import androidx.compose.material.icons.filled.Clear
import androidx.compose.foundation.clickable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import de.cologne.navigator.core.model.Journey
import de.cologne.navigator.core.model.JourneyQuery
import de.cologne.navigator.core.model.Route
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.ui.component.LineBadge
import de.cologne.navigator.core.ui.component.LineBadgeRow
import de.cologne.navigator.core.ui.component.SectionHeader
import de.cologne.navigator.core.ui.component.TimeWithDelay
import de.cologne.navigator.core.ui.component.delayColor
import de.cologne.navigator.core.ui.format.formatDistance
import de.cologne.navigator.core.ui.format.formatDuration
import de.cologne.navigator.core.ui.format.relativeDeparture
import de.cologne.navigator.core.ui.format.toClock
import de.cologne.navigator.core.ui.theme.DelayColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlin.time.Duration.Companion.seconds

private val LOCATION_PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
private val AUTO_REFRESH = 60.seconds
private val CLOCK_TICK = 15.seconds

@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    onRunSearch: (JourneyQuery) -> Unit,
    onOpenStop: (Stop) -> Unit,
    onOpenAlerts: () -> Unit,
    /** Ziel auf der Karte wählen. */
    onPickOnMap: () -> Unit = {},
    /** Auf der Karte gewähltes Ziel; wird übernommen und die Suche startet sofort. */
    pickedDestination: Place? = null,
    onPickedConsumed: () -> Unit = {},
    /** Fahrt aus „Meine Fahrten“ öffnen: alle angezeigten Fahrten (IDs) und die Stelle der angetippten. */
    onOpenJourney: (List<String>, Int) -> Unit = { _, _ -> },
    /** „Home“ ist noch nicht festgelegt: Karte zum Festlegen öffnen. */
    onConfigureHome: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    // Aktualisieren, solange der Screen sichtbar ist
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                viewModel.refreshIfStale()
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

    val nearbyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.loadNearby()
    }
    // Gespeicherte Suche mit „Aktueller Standort“: nach der Berechtigung erneut starten
    var pendingRoute by remember { mutableStateOf<Route?>(null) }
    val routePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        pendingRoute?.let { route -> scope.launch { viewModel.queryFor(route)?.let(onRunSearch) } }
        pendingRoute = null
        viewModel.refresh()
    }

    // Standort schon beim Antippen von „Wohin?“ ermitteln, damit die Suche danach sofort losgeht;
    // ohne Freigabe einmal danach fragen
    var askedForLocation by remember { mutableStateOf(false) }
    val quickPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.prefetchLocation()
        viewModel.loadNearby()
    }
    // „Verbindung suchen“ ohne Standortfreigabe: erst fragen, dann suchen
    val quickSearchPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        scope.launch { viewModel.quickQuery()?.let(onRunSearch) }
        viewModel.loadNearby()
    }

    // Auf dem Startscreen bleiben, bis der Standort da ist; dann direkt die Verbindungen zeigen
    fun startQuickSearch() {
        if (viewModel.hasLocationPermission()) {
            scope.launch {
                viewModel.quickQuery()?.let { query ->
                    onRunSearch(query)
                    viewModel.clearQuickSearch()
                }
            }
        } else {
            quickSearchPermission.launch(LOCATION_PERMISSIONS)
        }
    }

    // Ziel von der Karte: ins Feld übernehmen und gleich suchen
    LaunchedEffect(pickedDestination) {
        val place = pickedDestination ?: return@LaunchedEffect
        onPickedConsumed()
        viewModel.selectQuickDestination(place)
        startQuickSearch()
    }

    // „Home“ angetippt, aber noch nicht festgelegt: nach dem Festlegen gleich dorthin suchen
    var homeRequested by rememberSaveable { mutableStateOf(false) }
    fun searchHome(point: GeoPoint) {
        viewModel.selectQuickDestination(Place.home(point))
        startQuickSearch()
    }
    LaunchedEffect(state.home) {
        val home = state.home ?: return@LaunchedEffect
        if (homeRequested) {
            homeRequested = false
            searchHome(home)
        }
    }

    HomeContent(
        state = state,
        now = now,
        onOpenSettings = onOpenSettings,
        quickSearch = QuickSearchActions(
            onQueryChange = viewModel::onQuickQueryChange,
            onSelect = viewModel::selectQuickDestination,
            onClear = viewModel::clearQuickSearch,
            onRetry = viewModel::retryQuickSearch,
            onFocus = {
                when {
                    viewModel.hasLocationPermission() -> viewModel.prefetchLocation()
                    !askedForLocation -> {
                        askedForLocation = true
                        quickPermission.launch(LOCATION_PERMISSIONS)
                    }
                }
            },
            onSearch = ::startQuickSearch,
            onPickOnMap = {
                // Standort schon jetzt ermitteln, für die Karte und die Suche danach
                if (viewModel.hasLocationPermission()) viewModel.prefetchLocation()
                onPickOnMap()
            },
            onHome = {
                if (viewModel.hasLocationPermission()) viewModel.prefetchLocation()
                val home = state.home
                if (home != null) {
                    searchHome(home)
                } else {
                    homeRequested = true
                    onConfigureHome()
                }
            },
        ),
        onRefresh = { viewModel.refresh(userInitiated = true) },
        onRunRoute = { route ->
            if (route.needsLocation && !viewModel.hasLocationPermission()) {
                pendingRoute = route
                routePermission.launch(LOCATION_PERMISSIONS)
            } else {
                scope.launch { viewModel.queryFor(route)?.let(onRunSearch) }
            }
        },
        onOpenStop = onOpenStop,
        onOpenAlerts = onOpenAlerts,
        onRequestLocation = { nearbyPermission.launch(LOCATION_PERMISSIONS) },
        onRetryNearby = { viewModel.loadNearby() },
        onOpenTrip = onOpenJourney,
        onUntrack = viewModel::untrack,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeContent(
    state: HomeUiState,
    now: Instant,
    onOpenSettings: () -> Unit,
    quickSearch: QuickSearchActions,
    onRefresh: () -> Unit,
    onRunRoute: (Route) -> Unit,
    onOpenStop: (Stop) -> Unit,
    onOpenAlerts: () -> Unit,
    onRequestLocation: () -> Unit,
    onRetryNearby: () -> Unit,
    onOpenTrip: (List<String>, Int) -> Unit = { _, _ -> },
    onUntrack: (String) -> Unit = {},
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("DBakel", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold) },
                // Geht ohne Kante in den violetten Kopf mit der Schnellsuche über
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BrandColors.Violet,
                    titleContentColor = BrandColors.OnViolet,
                    actionIconContentColor = BrandColors.OnViolet,
                ),
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Einstellungen")
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            LazyColumn(
                Modifier.fillMaxSize().testTag("home"),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                quickSearchSection(state.quickSearch, quickSearch, state.locating)
                if (state.locating) item { StatusLine("Standort wird ermittelt …", progress = true) }
                if (state.locationError) item { StatusLine("Standort nicht verfügbar. Ist die Standortfreigabe aktiv?", error = true) }
                items(state.alertHints, key = { "hint-" + it.first.id }) { (alert, searchName) ->
                    AlertHint(alert.title, searchName, onOpenAlerts)
                }
                // Vergangene Fahrten verschwinden (gelöscht werden sie beim nächsten Durchlauf der Erinnerungen)
                myTripsSection(state.myTrips.filter { it.arrival > now }, now, onOpenTrip, onUntrack)
                if (state.isEmpty) item { IntroCard() }
                savedSection(state.savedSearches, now, onRunRoute)
                favoritesSection(state.favorites, onOpenStop)
                nearbySection(state.nearby, onOpenStop, onRequestLocation, onRetryNearby)
            }
        }
    }
}

internal class QuickSearchActions(
    val onQueryChange: (String) -> Unit = {},
    val onSelect: (Place) -> Unit = {},
    val onClear: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onFocus: () -> Unit = {},
    val onSearch: () -> Unit = {},
    val onPickOnMap: () -> Unit = {},
    val onHome: () -> Unit = {},
)

/**
 * Schnellsuche „Wohin?“: nur das Ziel wählen, mit Vorschlägen beim Tippen. „Verbindung suchen“ öffnet den
 * Tab „Route“ mit dem aktuellen Standort als Start.
 */
private fun LazyListScope.quickSearchSection(state: QuickSearchState, actions: QuickSearchActions, locating: Boolean) {
    item {
        // Eigener Feldzustand, damit der Cursor nach Auswahl eines Vorschlags am Ende steht
        var field by remember { mutableStateOf(TextFieldValue(state.query, TextRange(state.query.length))) }
        if (field.text != state.query) field = TextFieldValue(state.query, TextRange(state.query.length))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                .background(BrandColors.Violet)
                .padding(top = 4.dp, bottom = 16.dp),
        ) {
            SearchField(
                value = field,
                onValueChange = {
                    field = it
                    if (it.text != state.query) actions.onQueryChange(it.text)
                },
                placeholder = "Wohin?",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .onFocusChanged { if (it.isFocused) actions.onFocus() }
                    .testTag("whereTo"),
                trailingIcon = {
                    Row(Modifier.padding(end = 4.dp)) {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = actions.onClear) { Icon(Icons.Default.Clear, contentDescription = "Ziel löschen") }
                        }
                        IconButton(onClick = actions.onHome, modifier = Modifier.testTag("quickHome")) {
                            Icon(Icons.Default.Home, contentDescription = "Nach Home")
                        }
                        IconButton(onClick = actions.onPickOnMap, modifier = Modifier.testTag("pickOnMap")) {
                            Icon(Icons.Default.Map, contentDescription = "Auf der Karte wählen")
                        }
                    }
                },
            )
            // Beim Tippen Platz für die Vorschläge direkt unter dem Feld lassen
            if (state.query.isEmpty() || state.destination != null) {
                PrimaryButton(
                    onClick = actions.onSearch,
                    enabled = state.destination != null && !locating,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandColors.Yellow,
                        contentColor = BrandColors.OnYellow,
                        disabledContainerColor = BrandColors.OnViolet.copy(alpha = 0.14f),
                        disabledContentColor = BrandColors.OnViolet.copy(alpha = 0.7f),
                    ),
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp).testTag("quickSearchButton"),
                ) {
                    Text("Verbindung suchen")
                }
                SnailOnRail(Modifier.padding(top = 14.dp))
            }
        }
    }
    if (state.destination == null) {
        when (val s = state.suggestions) {
            QuickSuggestions.Idle -> Unit
            QuickSuggestions.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                }
            }
            QuickSuggestions.Error -> item { ErrorMessage("Die Ortssuche hat nicht geantwortet.", onRetry = actions.onRetry) }
            is QuickSuggestions.Results -> {
                if (s.places.isEmpty()) {
                    item { StatusMessage("Nichts gefunden", detail = "Haltestelle, Adresse oder Ort anders schreiben.") }
                }
                val places = s.places.take(MAX_SUGGESTIONS)
                if (places.isNotEmpty()) item { Spacer(Modifier.height(12.dp)) }
                itemsIndexed(places, key = { _, it -> "quick-${it.kind}-${it.apiValue}-${it.name}" }) { index, place ->
                    ListItem(
                        colors = groupedListColors(),
                        modifier = Modifier.groupedItem(index, places.size).clickable { actions.onSelect(place) }.testTag("quickPlace:${place.name}"),
                        leadingContent = {
                            IconBadge(if (place.kind == Place.Kind.STOP) Icons.Default.DirectionsTransit else Icons.Default.LocationOn)
                        },
                        headlineContent = { Text(place.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = place.area?.let { area -> { Text(area, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                    )
                }
            }
        }
    }
}

/** Schnecke auf dem Gleis wie im App-Icon, nur Zierde. */
@Composable
private fun SnailOnRail(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Image(
            painterResource(CoreUiR.drawable.snail),
            contentDescription = null,
            modifier = Modifier.align(Alignment.End).padding(end = 36.dp).size(width = 60.dp, height = 32.dp),
        )
        Canvas(Modifier.fillMaxWidth().height(6.dp)) {
            val rail = 2.5.dp.toPx()
            drawRect(BrandColors.OnViolet, size = Size(size.width, rail))
            val sleeper = Size(6.dp.toPx(), size.height - rail)
            var x = 4.dp.toPx()
            while (x < size.width) {
                drawRect(BrandColors.OnViolet.copy(alpha = 0.5f), topLeft = Offset(x, rail), size = sleeper)
                x += 12.dp.toPx()
            }
        }
    }
}

private const val MAX_SUGGESTIONS = 6

@Composable
private fun StatusLine(text: String, progress: Boolean = false, error: Boolean = false) {
    Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (progress) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        Text(
            text,
            Modifier.padding(start = if (progress) 8.dp else 0.dp),
            style = MaterialTheme.typography.bodySmall,
            color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AlertHint(title: String, searchName: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).testTag("alertHint"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Betrifft „$searchName“", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun IntroCard() {
    AppCard(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp).testTag("homeIntro")) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Alles mit einem Tippen", style = MaterialTheme.typography.titleMedium)
            Text(
                "Speichere eine Suche über den Stern in den Verbindungen, z. B. „Zuhause → Arbeit“. " +
                    "Haltestellen werden Favoriten über den Stern in der Abfahrtstafel. Beides erscheint dann hier.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// --- Meine Fahrten ---

private fun LazyListScope.myTripsSection(
    trips: List<Journey>,
    now: Instant,
    onOpen: (List<String>, Int) -> Unit,
    onUntrack: (String) -> Unit,
) {
    if (trips.isEmpty()) return
    item { SectionHeader("Meine Fahrten") }
    itemsIndexed(trips, key = { _, it -> "trip-${it.id}" }) { index, journey ->
        MyTripItem(journey, now, onClick = { onOpen(trips.map { it.id }, index) }, onUntrack = { onUntrack(journey.id) })
    }
}

@Composable
private fun MyTripItem(journey: Journey, now: Instant, onClick: () -> Unit, onUntrack: () -> Unit) {
    AppCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
            .testTag("myTrip:${journey.id}"),
    ) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 16.dp, end = 4.dp)) {
            Column(Modifier.weight(1f).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Default.NotificationsActive)
                    Text(
                        "${journey.legs.first().from.name} → ${journey.legs.last().to.name}",
                        Modifier.padding(start = 12.dp),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                NextConnection(journey, now)
            }
            IconButton(onClick = onUntrack) {
                Icon(Icons.Default.Close, contentDescription = "Aus „Meine Fahrten“ entfernen")
            }
        }
    }
}

// --- Gespeicherte Suchen ---

private fun LazyListScope.savedSection(cards: List<SavedSearchCard>, now: Instant, onRun: (Route) -> Unit) {
    if (cards.isEmpty()) return
    item { SectionHeader("Gespeicherte Suchen") }
    items(cards, key = { "saved-${it.search.id}" }) { card ->
        SavedSearchItem(card, now, onClick = { onRun(card.search.route) })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedSearchItem(card: SavedSearchCard, now: Instant, onClick: () -> Unit) {
    AppCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
            .testTag("homeSaved:${card.search.name}"),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Default.Star)
                Text(
                    card.search.name,
                    Modifier.weight(1f).padding(start = 12.dp),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (card.alerts.isNotEmpty()) {
                    Icon(Icons.Default.Warning, contentDescription = "Meldung auf dieser Strecke", tint = DelayColors.Minor, modifier = Modifier.size(20.dp))
                }
            }
            when (val preview = card.preview) {
                ConnectionPreview.Loading -> PreviewText("Nächste Verbindung wird gesucht …")
                ConnectionPreview.NeedsLocation -> PreviewText("Tippen, um mit deinem Standort zu suchen")
                ConnectionPreview.Unavailable -> PreviewText("Nächste Verbindung gerade nicht abrufbar")
                ConnectionPreview.NoConnection -> PreviewText("Gerade keine Verbindung gefunden")
                is ConnectionPreview.Next -> NextConnection(preview.journey, now)
            }
        }
    }
}

@Composable
private fun PreviewText(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NextConnection(journey: Journey, now: Instant) {
    val first = journey.transitLegs.firstOrNull()
    val description = buildString {
        append("Nächste Verbindung ")
        append(relativeDeparture(journey.departure, now))
        append(", Abfahrt ${journey.departure.toClock()}, Ankunft ${journey.arrival.toClock()}, ")
        append("Dauer ${formatDuration(journey.duration)}")
        if (journey.transfers > 0) append(", ${journey.transfers} Umstieg" + if (journey.transfers > 1) "e" else "")
        journey.firstDepartureDelay?.takeIf { it > 0 }?.let { append(", $it Minuten Verspätung") }
    }
    Column(
        Modifier.semantics(mergeDescendants = true) { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Pill(relativeDeparture(journey.departure, now), delayColor(journey.firstDepartureDelay), Modifier.align(Alignment.CenterVertically))
            // Mit Fußweg zur ersten Haltestelle: Zeit, zu der man losgehen muss
            TimeWithDelay(journey.scheduledDeparture, journey.departure, first?.isRealtime == true, Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.bodyMedium)
            Text("→ ${journey.arrival.toClock()}", Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            Text(formatDuration(journey.duration), Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            journey.transitLegs.forEachIndexed { index, leg ->
                if (index > 0) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp).align(Alignment.CenterVertically),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LineBadge(leg.line)
            }
        }
    }
}

// --- Favoriten und In der Nähe ---

private fun LazyListScope.favoritesSection(cards: List<StopCard>, onOpen: (Stop) -> Unit) {
    if (cards.isEmpty()) return
    item { SectionHeader("Abfahrten (Favoriten)") }
    itemsIndexed(cards, key = { _, it -> "fav-" + it.stop.id }) { index, card ->
        StopItem(card, index, cards.size, favorite = true, onClick = { onOpen(card.stop) })
    }
}

private fun LazyListScope.nearbySection(
    nearby: NearbySection,
    onOpen: (Stop) -> Unit,
    onRequestLocation: () -> Unit,
    onRetry: () -> Unit,
) {
    item { SectionHeader("Abfahrten (In der Nähe)") }
    when (nearby) {
        NearbySection.NoPermission -> item {
            FilledTonalButton(onClick = onRequestLocation, modifier = Modifier.padding(horizontal = 16.dp).testTag("homeNearbyPermission")) {
                Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Haltestellen in der Nähe anzeigen", Modifier.padding(start = 8.dp))
            }
        }
        NearbySection.Loading -> item {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) }
        }
        NearbySection.Unavailable -> item {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Standort oder Daten gerade nicht verfügbar.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onRetry) { Text("Erneut versuchen") }
            }
        }
        is NearbySection.Loaded -> {
            if (nearby.stops.isEmpty()) {
                item {
                    Text(
                        "Keine Haltestellen in der Nähe.",
                        Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            itemsIndexed(nearby.stops, key = { _, it -> "near-" + it.stop.id }) { index, card ->
                StopItem(card, index, nearby.stops.size, favorite = false, onClick = { onOpen(card.stop) })
            }
        }
    }
}

/** Haltestelle mit ihren Linien in einer Zeile; Antippen öffnet die Abfahrtstafel. */
@Composable
private fun StopItem(card: StopCard, index: Int, count: Int, favorite: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .groupedItem(index, count)
            .clickable(onClick = onClick)
            .testTag((if (favorite) "homeFavorite:" else "homeNearby:") + card.stop.name)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                card.stop.name,
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            card.distanceMeters?.let {
                Text(
                    formatDistance(it),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { contentDescription = "${formatDistance(it)} entfernt" },
                )
            }
        }
        val lines = card.lines
        when {
            // Aus den Dateien der App, dauert nur einen Moment
            lines == null -> Unit
            lines.isEmpty() -> PreviewText("Antippen für die Abfahrten")
            else -> LineBadgeRow(lines, Modifier.fillMaxWidth())
        }
    }
}
