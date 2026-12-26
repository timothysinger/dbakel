package de.cologne.navigator.feature.journey.search

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.statusBarsPadding
import de.cologne.navigator.core.ui.component.ScreenTitle
import de.cologne.navigator.core.ui.component.groupedItem
import de.cologne.navigator.core.ui.component.IconBadge
import de.cologne.navigator.core.ui.component.SearchField
import de.cologne.navigator.core.ui.component.PrimaryButton
import de.cologne.navigator.core.ui.component.AppCard
import de.cologne.navigator.core.ui.component.groupedListColors
import de.cologne.navigator.core.ui.component.StatusMessage
import de.cologne.navigator.core.ui.component.ErrorMessage
import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Accessible
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.TripOrigin
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cologne.navigator.core.model.JourneyOptions
import de.cologne.navigator.core.model.JourneyQuery
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.Route
import de.cologne.navigator.core.model.SavedSearch
import de.cologne.navigator.core.model.TransportMode
import de.cologne.navigator.core.ui.component.SectionHeader
import de.cologne.navigator.core.ui.component.icon
import de.cologne.navigator.core.ui.component.label
import de.cologne.navigator.core.ui.format.formatDayAndTime
import de.cologne.navigator.core.ui.format.formatDistance
import de.cologne.navigator.feature.journey.icon
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock

private val LOCATION_PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

@Composable
fun JourneySearchScreen(
    onSearch: (JourneyQuery) -> Unit,
    /** Aus „Suche anpassen“ in den Ergebnissen: Formular damit füllen. */
    prefill: JourneyQuery? = null,
    /** „Home“ ist noch nicht festgelegt: Karte zum Festlegen öffnen. */
    onConfigureHome: () -> Unit = {},
    /** Karte zur Ortsauswahl öffnen; `true` = Start, `false` = Ziel. */
    onPickOnMap: (Boolean) -> Unit = {},
    /** Auf der Karte gewählter Ort; geht in das Feld, dessen Ortsauswahl offen ist. */
    pickedPlace: Place? = null,
    onPickedConsumed: () -> Unit = {},
    viewModel: JourneySearchViewModel = hiltViewModel(),
) {
    LaunchedEffect(prefill) { prefill?.let(viewModel::fillFrom) }
    LaunchedEffect(pickedPlace) {
        val place = pickedPlace ?: return@LaunchedEffect
        onPickedConsumed()
        viewModel.selectPlace(place)
    }
    val form by viewModel.form.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    val favorites by viewModel.favoritePlaces.collectAsStateWithLifecycle()
    val home by viewModel.home.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.selectCurrentLocation()
    }
    val nearbyPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.loadPickerNearby()
    }
    // Für gespeicherte Suchen mit „Aktueller Standort“: nach der Berechtigung erneut starten
    var pendingRoute by remember { mutableStateOf<Route?>(null) }
    val routePermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        pendingRoute?.let { route -> scope.launch { viewModel.queryFor(route)?.let(onSearch) } }
        pendingRoute = null
    }

    fun runRoute(route: Route) {
        val needsLocation = route.from.kind == Place.Kind.CURRENT_LOCATION || route.to.kind == Place.Kind.CURRENT_LOCATION
        if (needsLocation && !viewModel.hasLocationPermission()) {
            pendingRoute = route
            routePermissionLauncher.launch(LOCATION_PERMISSIONS)
        } else {
            scope.launch { viewModel.queryFor(route)?.let(onSearch) }
        }
    }

    val picker = form.picker
    if (picker != null) {
        BackHandler { viewModel.closePicker() }
        PlacePicker(
            state = picker,
            favorites = favorites,
            homeSet = home != null,
            onHome = { if (!viewModel.selectHome()) onConfigureHome() },
            onPickOnMap = { onPickOnMap(picker.field == PlaceField.FROM) },
            onQueryChange = viewModel::onPickerQueryChange,
            onSelect = viewModel::selectPlace,
            onCurrentLocation = {
                if (viewModel.hasLocationPermission()) viewModel.selectCurrentLocation()
                else permissionLauncher.launch(LOCATION_PERMISSIONS)
            },
            onRequestNearby = { nearbyPermissionLauncher.launch(LOCATION_PERMISSIONS) },
            onRetryNearby = viewModel::loadPickerNearby,
            onClose = viewModel::closePicker,
        )
    } else {
        JourneyForm(
            form = form,
            saved = saved,
            recent = recent,
            onOpenPicker = viewModel::openPicker,
            onSwap = viewModel::swap,
            onTimeChange = viewModel::setTime,
            onToggleOptions = viewModel::toggleOptions,
            onToggleMode = viewModel::toggleMode,
            onMaxWalk = viewModel::setMaxWalk,
            onWheelchair = viewModel::setWheelchair,
            onSearch = { viewModel.buildQuery()?.let(onSearch) },
            onRunRoute = ::runRoute,
            onEditRoute = viewModel::fillFrom,
            onRenameSaved = viewModel::renameSaved,
            onDeleteSaved = viewModel::deleteSaved,
        )
    }
}

@Composable
internal fun JourneyForm(
    form: JourneyFormState,
    saved: List<SavedSearch>,
    recent: List<Route>,
    onOpenPicker: (PlaceField) -> Unit,
    onSwap: () -> Unit,
    onTimeChange: (TimeChoice) -> Unit,
    onToggleOptions: () -> Unit,
    onToggleMode: (TransportMode) -> Unit,
    onMaxWalk: (Int?) -> Unit,
    onWheelchair: (Boolean) -> Unit,
    onSearch: () -> Unit,
    onRunRoute: (Route) -> Unit,
    onEditRoute: (Route) -> Unit,
    onRenameSaved: (Long, String) -> Unit,
    onDeleteSaved: (Long) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().testTag("journeyForm"), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { ScreenTitle("Wohin geht’s?") }
        item {
            AppCard(Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        PlaceRow("Von", form.from, Modifier.testTag("fromField")) { onOpenPicker(PlaceField.FROM) }
                        HorizontalDivider(Modifier.padding(start = 56.dp))
                        PlaceRow("Nach", form.to, Modifier.testTag("toField")) { onOpenPicker(PlaceField.TO) }
                    }
                    FilledTonalIconButton(onClick = onSwap, modifier = Modifier.padding(end = 12.dp)) { Icon(Icons.Default.SwapVert, contentDescription = "Start und Ziel tauschen") }
                }
            }
        }
        if (form.locating) {
            item {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text("Standort wird ermittelt …", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (form.locationError) {
            item {
                Text(
                    "Standort nicht verfügbar. Ist die Standortfreigabe aktiv?",
                    Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        item { TimeSelector(form.time, onTimeChange) }
        item { OptionsSection(form.options, form.optionsExpanded, onToggleOptions, onToggleMode, onMaxWalk, onWheelchair) }
        item {
            PrimaryButton(
                onClick = onSearch,
                enabled = form.canSearch,
                modifier = Modifier.fillMaxWidth().padding(16.dp).testTag("searchButton"),
            ) {
                Icon(Icons.Default.Search, contentDescription = null)
                Text("Verbindungen suchen", Modifier.padding(start = 8.dp))
            }
        }
        savedSection(saved, onRunRoute, onEditRoute, onRenameSaved, onDeleteSaved)
        recentSection(recent, onRunRoute, onEditRoute)
    }
}

@Composable
private fun PlaceRow(label: String, place: Place?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    ListItem(
        colors = groupedListColors(),
        modifier = modifier.clickable(onClick = onClick),
        overlineContent = { Text(label) },
        headlineContent = {
            Text(
                place?.name ?: "Haltestelle, Adresse oder Ort",
                color = if (place == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (place == null) null else FontWeight.SemiBold,
            )
        },
        leadingContent = { Icon(place?.icon ?: Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
    )
}

@Composable
private fun TimeSelector(time: TimeChoice, onChange: (TimeChoice) -> Unit) {
    var dialogFor by remember { mutableStateOf<Boolean?>(null) } // true = Ankunft, false = Abfahrt
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = time == TimeChoice.Now, onClick = { onChange(TimeChoice.Now) }, label = { Text("Jetzt") })
            FilterChip(selected = time is TimeChoice.Departure, onClick = { dialogFor = false }, label = { Text("Abfahrt") })
            FilterChip(selected = time is TimeChoice.Arrival, onClick = { dialogFor = true }, label = { Text("Ankunft") })
        }
        val at = when (time) {
            is TimeChoice.Departure -> "Abfahrt " + formatDayAndTime(time.at, Clock.System.now())
            is TimeChoice.Arrival -> "Ankunft " + formatDayAndTime(time.at, Clock.System.now())
            TimeChoice.Now -> null
        }
        if (at != null) {
            TextButton(onClick = { dialogFor = time is TimeChoice.Arrival }) { Text(at) }
        }
    }
    dialogFor?.let { arrival ->
        val initial = when (time) {
            is TimeChoice.Departure -> time.at
            is TimeChoice.Arrival -> time.at
            TimeChoice.Now -> Clock.System.now()
        }
        DateTimeDialog(
            title = if (arrival) "Ankunft" else "Abfahrt",
            initial = initial,
            onConfirm = { instant ->
                onChange(if (arrival) TimeChoice.Arrival(instant) else TimeChoice.Departure(instant))
                dialogFor = null
            },
            onDismiss = { dialogFor = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OptionsSection(
    options: JourneyOptions,
    expanded: Boolean,
    onToggle: () -> Unit,
    onToggleMode: (TransportMode) -> Unit,
    onMaxWalk: (Int?) -> Unit,
    onWheelchair: (Boolean) -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        TextButton(onClick = onToggle) {
            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("Optionen", Modifier.padding(horizontal = 8.dp))
            Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
        }
        if (!expanded) return@Column
        AppCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Verkehrsmittel", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    JourneyOptions.SELECTABLE_MODES.sortedBy { it.ordinal }.forEach { mode ->
                        FilterChip(
                            selected = mode in options.modes,
                            onClick = { onToggleMode(mode) },
                            // TRAM steht in den Optionen für U-, Stadt- und Straßenbahn zusammen
                            label = { Text(if (mode == TransportMode.TRAM) "U-Bahn & Tram" else mode.label) },
                            leadingIcon = { Icon(mode.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        )
                    }
                }
                Text("Fußweg zur ersten und von der letzten Haltestelle", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf<Int?>(null, 5, 10, 15).forEach { minutes ->
                        FilterChip(
                            selected = options.maxWalkMinutes == minutes,
                            onClick = { onMaxWalk(minutes) },
                            label = { Text(minutes?.let { "max. $it min" } ?: "Standard") },
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Accessible, contentDescription = null)
                    Text("Nur barrierefreie Wege", Modifier.weight(1f).padding(start = 8.dp))
                    Switch(checked = options.wheelchairAccessible, onCheckedChange = onWheelchair)
                }
            }
        }
    }
}

private fun LazyListScope.savedSection(
    saved: List<SavedSearch>,
    onRun: (Route) -> Unit,
    onEdit: (Route) -> Unit,
    onRename: (Long, String) -> Unit,
    onDelete: (Long) -> Unit,
) {
    if (saved.isEmpty()) return
    item { SectionHeader("Gespeicherte Suchen") }
    itemsIndexed(saved, key = { _, it -> "saved-${it.id}" }) { index, search ->
        var menu by remember { mutableStateOf(false) }
        var renaming by remember { mutableStateOf(false) }
        ListItem(
            colors = groupedListColors(),
            modifier = Modifier.groupedItem(index, saved.size).clickable { onRun(search.route) }.testTag("saved:${search.name}"),
            leadingContent = { IconBadge(Icons.Default.Star) },
            headlineContent = { Text(search.name, fontWeight = FontWeight.SemiBold) },
            supportingContent = { RouteText(search.route) },
            trailingContent = {
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Mehr zu ${search.name}") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Bearbeiten") }, onClick = { menu = false; onEdit(search.route) })
                        DropdownMenuItem(text = { Text("Umbenennen") }, onClick = { menu = false; renaming = true })
                        DropdownMenuItem(text = { Text("Löschen") }, onClick = { menu = false; onDelete(search.id) })
                    }
                }
            },
        )
        if (renaming) {
            NameDialog(
                title = "Suche umbenennen",
                initial = search.name,
                onConfirm = { onRename(search.id, it); renaming = false },
                onDismiss = { renaming = false },
            )
        }
    }
}

private fun LazyListScope.recentSection(recent: List<Route>, onRun: (Route) -> Unit, onEdit: (Route) -> Unit) {
    if (recent.isEmpty()) return
    item { SectionHeader("Zuletzt gesucht") }
    itemsIndexed(recent, key = { _, it -> "recent-${it.from.apiValue}-${it.to.apiValue}-${it.from.kind}-${it.to.kind}" }) { index, route ->
        ListItem(
            colors = groupedListColors(),
            modifier = Modifier.groupedItem(index, recent.size).clickable { onRun(route) },
            leadingContent = { IconBadge(Icons.Default.History) },
            headlineContent = { RouteText(route) },
            trailingContent = {
                TextButton(onClick = { onEdit(route) }) { Text("Ändern") }
            },
        )
    }
}

/** Start und Ziel untereinander, damit auch lange Namen lesbar bleiben. */
@Composable
private fun RouteText(route: Route) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        RouteLine(Icons.Default.TripOrigin, "von", route.from.name)
        RouteLine(Icons.Default.LocationOn, "nach", route.to.name)
    }
}

@Composable
private fun RouteLine(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, name: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = description, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(name, Modifier.padding(start = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun NameDialog(title: String, initial: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("Name") },
                modifier = Modifier.testTag("nameField"),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@Composable
private fun PlacePicker(
    state: PickerState,
    favorites: List<Place>,
    homeSet: Boolean,
    onHome: () -> Unit,
    onPickOnMap: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSelect: (Place) -> Unit,
    onCurrentLocation: () -> Unit,
    onRequestNearby: () -> Unit,
    onRetryNearby: () -> Unit,
    onClose: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") }
            SearchField(
                value = state.query,
                onValueChange = onQueryChange,
                placeholder = if (state.field == PlaceField.FROM) "Von: Haltestelle, Adresse, Ort" else "Nach: Haltestelle, Adresse, Ort",
                modifier = Modifier.weight(1f).focusRequester(focus).testTag("placeSearchField"),
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Default.Clear, contentDescription = "Eingabe löschen") }
                    }
                },
            )
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            when (val s = state.suggestions) {
                Suggestions.Idle -> {
                    item {
                        ListItem(
                            colors = groupedListColors(),
                            modifier = Modifier.groupedItem(0, 3).clickable(onClick = onCurrentLocation).testTag("currentLocation"),
                            leadingContent = { IconBadge(Icons.Default.MyLocation) },
                            headlineContent = { Text("Aktueller Standort") },
                        )
                    }
                    item {
                        ListItem(
                            colors = groupedListColors(),
                            modifier = Modifier.groupedItem(1, 3).clickable(onClick = onHome).testTag("homePlace"),
                            leadingContent = { IconBadge(Icons.Default.Home) },
                            headlineContent = { Text(Place.HOME_NAME) },
                            supportingContent = if (homeSet) null else { { Text("Noch nicht festgelegt – auf der Karte wählen") } },
                        )
                    }
                    item {
                        ListItem(
                            colors = groupedListColors(),
                            modifier = Modifier.groupedItem(2, 3).clickable(onClick = onPickOnMap).testTag("pickPlaceOnMap"),
                            leadingContent = { IconBadge(Icons.Default.Map) },
                            headlineContent = { Text("Auf der Karte wählen") },
                        )
                    }
                    nearbySection(state.nearby, onSelect, onRequestNearby, onRetryNearby)
                    if (favorites.isNotEmpty()) {
                        item { SectionHeader("Favoriten") }
                        itemsIndexed(favorites, key = { _, it -> "fav-" + it.apiValue }) { index, place -> PlaceItem(place, index, favorites.size, onSelect) }
                    }
                }
                Suggestions.Loading -> item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(32.dp)) }
                }
                Suggestions.Error -> item {
                    ErrorMessage("Die Ortssuche hat nicht geantwortet.", onRetry = { onQueryChange(state.query) })
                }
                is Suggestions.Results -> {
                    if (s.places.isEmpty()) item { StatusMessage("Nichts gefunden", detail = "Haltestelle, Adresse oder Ort anders schreiben.") }
                    itemsIndexed(s.places, key = { _, it -> "${it.kind}-${it.apiValue}-${it.name}" }) { index, place -> PlaceItem(place, index, s.places.size, onSelect) }
                }
            }
        }
    }
}

private fun LazyListScope.nearbySection(
    nearby: NearbyPlaces,
    onSelect: (Place) -> Unit,
    onRequest: () -> Unit,
    onRetry: () -> Unit,
) {
    item { SectionHeader("In der Nähe") }
    when (nearby) {
        NearbyPlaces.NoPermission -> item {
            TextButton(onClick = onRequest, modifier = Modifier.padding(horizontal = 8.dp).testTag("nearbyPermission")) {
                Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Haltestellen in der Nähe anzeigen", Modifier.padding(start = 8.dp))
            }
        }
        NearbyPlaces.Loading -> item {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) }
        }
        NearbyPlaces.Unavailable -> item {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Standort oder Daten gerade nicht verfügbar.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onRetry) { Text("Erneut") }
            }
        }
        is NearbyPlaces.Loaded -> {
            if (nearby.places.isEmpty()) {
                item { Text("Keine Haltestellen in der Nähe.", Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            itemsIndexed(nearby.places, key = { _, it -> "near-" + it.place.apiValue }) { index, item ->
                PlaceItem(item.place, index, nearby.places.size, onSelect, distanceMeters = item.distanceMeters)
            }
        }
    }
}

@Composable
private fun PlaceItem(place: Place, index: Int, count: Int, onSelect: (Place) -> Unit, distanceMeters: Double? = null) {
    ListItem(
        colors = groupedListColors(),
        modifier = Modifier.groupedItem(index, count).clickable { onSelect(place) }.testTag("place:${place.name}"),
        leadingContent = { IconBadge(place.icon) },
        headlineContent = { Text(place.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = place.area?.let { area -> { Text(area, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
        trailingContent = distanceMeters?.let { d -> { Text(formatDistance(d), style = MaterialTheme.typography.labelMedium) } },
    )
}
