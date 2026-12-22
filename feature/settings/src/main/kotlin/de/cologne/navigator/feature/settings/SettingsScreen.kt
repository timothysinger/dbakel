package de.cologne.navigator.feature.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.FilledTonalButton
import de.cologne.navigator.core.ui.component.IconBadge
import de.cologne.navigator.core.ui.component.groupedItem
import de.cologne.navigator.core.ui.component.groupedListColors
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Switch
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Slider
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.preciseShapes
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import de.cologne.navigator.core.model.MAX_REMINDER_LEAD_MINUTES
import kotlin.math.roundToInt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import de.cologne.navigator.core.model.ThemeMode
import de.cologne.navigator.core.ui.component.SectionHeader
import de.cologne.navigator.core.ui.component.label
import kotlinx.serialization.Serializable

/** Navigationsziel „Einstellungen“. */
@Serializable
data object SettingsRoute

fun NavGraphBuilder.settingsScreen(onBack: () -> Unit, onEditHome: () -> Unit = {}, onPickRegion: () -> Unit = {}) {
    composable<SettingsRoute> {
        SettingsScreen(onBack = onBack, onEditHome = onEditHome, onPickRegion = onPickRegion)
    }
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onEditHome: () -> Unit = {},
    onPickRegion: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SettingsContent(
        state = state,
        onBack = onBack,
        actions = SettingsActions(
            setTheme = viewModel::setThemeMode,
            pickRegion = onPickRegion,
            setPreciseShapes = viewModel::setPreciseShapes,
            setReminderLead = viewModel::setReminderLead,
            editHome = onEditHome,
            removeHome = viewModel::removeHome,
            moveSaved = viewModel::moveSavedSearch,
            renameSaved = viewModel::renameSavedSearch,
            deleteSaved = viewModel::deleteSavedSearch,
            moveFavorite = viewModel::moveFavorite,
            renameFavorite = viewModel::renameFavorite,
            deleteFavorite = viewModel::deleteFavorite,
            clearRecent = viewModel::clearRecent,
        ),
    )
}

internal class SettingsActions(
    val setTheme: (ThemeMode) -> Unit = {},
    val pickRegion: () -> Unit = {},
    val setPreciseShapes: (Boolean) -> Unit = {},
    val setReminderLead: (Int) -> Unit = {},
    val editHome: () -> Unit = {},
    val removeHome: () -> Unit = {},
    val moveSaved: (Long, Int) -> Unit = { _, _ -> },
    val renameSaved: (Long, String) -> Unit = { _, _ -> },
    val deleteSaved: (Long) -> Unit = {},
    val moveFavorite: (String, Int) -> Unit = { _, _ -> },
    val renameFavorite: (String, String) -> Unit = { _, _ -> },
    val deleteFavorite: (String) -> Unit = {},
    val clearRecent: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsContent(state: SettingsUiState, onBack: () -> Unit, actions: SettingsActions) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Einstellungen") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize().testTag("settings"),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            themeSection(state.settings.themeMode, actions.setTheme)
            item { RegionSection(state.regionName, state.settings.preciseShapes, actions.pickRegion, actions.setPreciseShapes) }
            item { HomeSection(state.settings.home, actions.editHome, actions.removeHome) }
            item { MyTripsSection(state.settings.reminderLeadMinutes, actions.setReminderLead) }
            reorderableSection(
                title = "Gespeicherte Suchen",
                empty = "Noch keine. Über den Stern in den Verbindungen speicherst du eine Suche.",
                items = state.savedSearches.map { s ->
                    ManagedItem(s.id.toString(), s.name, "${s.route.from.name} → ${s.route.to.name}")
                },
                tagPrefix = "settingsSaved",
                renameTitle = "Suche umbenennen",
                onMove = { key, by -> actions.moveSaved(key.toLong(), by) },
                onRename = { key, name -> actions.renameSaved(key.toLong(), name) },
                onDelete = { actions.deleteSaved(it.toLong()) },
            )
            reorderableSection(
                title = "Favoriten",
                empty = "Noch keine. Über den Stern in der Abfahrtstafel wird eine Haltestelle Favorit.",
                items = state.favorites.map { ManagedItem(it.id, it.name, null) },
                tagPrefix = "settingsFavorite",
                renameTitle = "Favorit umbenennen",
                onMove = actions.moveFavorite,
                onRename = actions.renameFavorite,
                onDelete = actions.deleteFavorite,
            )
            item { HistorySection(state.hasRecent, actions.clearRecent) }
            item { AboutSection() }
        }
    }
}

// --- Design ---

private fun LazyListScope.themeSection(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    item { SectionHeader("Design") }
    item {
        Column(Modifier.selectableGroup()) {
            ThemeMode.entries.forEachIndexed { index, mode ->
                Row(
                    Modifier
                        .groupedItem(index, ThemeMode.entries.size)
                        .heightIn(min = 56.dp)
                        .selectable(selected = mode == selected, onClick = { onSelect(mode) }, role = Role.RadioButton)
                        .padding(horizontal = 16.dp)
                        .testTag("theme:$mode"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = mode == selected, onClick = null)
                    Text(mode.label, Modifier.padding(start = 16.dp), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

private val ThemeMode.label: String
    get() = when (this) {
        ThemeMode.SYSTEM -> "Wie im System"
        ThemeMode.LIGHT -> "Hell"
        ThemeMode.DARK -> "Dunkel"
    }

// --- Region ---

@Composable
private fun RegionSection(regionName: String, precise: Boolean, onPick: () -> Unit, onPrecise: (Boolean) -> Unit) {
    Column {
        SectionHeader("Region der Linienübersicht")
        ListItem(
            colors = groupedListColors(),
            modifier = Modifier.groupedItem(0, 2).clickable(onClickLabel = "Region ändern", role = Role.Button, onClick = onPick).testTag("settingsRegion"),
            leadingContent = { IconBadge(Icons.Default.Place) },
            headlineContent = { Text(regionName.ifEmpty { "…" }) },
            supportingContent = { Text("Verbund oder Kreis · Antippen zum Ändern") },
        )
        ListItem(
            colors = groupedListColors(),
            modifier = Modifier
                .groupedItem(1, 2)
                .toggleable(value = precise, role = Role.Switch, onValueChange = onPrecise)
                .testTag("settingsPreciseShapes"),
            headlineContent = { Text("Genaue Linienverläufe") },
            supportingContent = {
                Text(
                    "Die Linienkarte lädt für die eingeblendeten Linien dieser Region die echten Streckenverläufe von " +
                        "Transitous, wenn keiner gespeichert oder er älter als eine Woche ist. Aus: Linien gerade von Halt zu Halt. " +
                        "Verläufe aus Liniendetails, Fahrtverläufen und Verbindungen werden immer gespeichert.",
                )
            },
            trailingContent = { Switch(checked = precise, onCheckedChange = null) },
        )
    }
}

// --- Home ---

@Composable
private fun HomeSection(home: GeoPoint?, onEdit: () -> Unit, onRemove: () -> Unit) {
    Column {
        SectionHeader("Home")
        ListItem(
            colors = groupedListColors(),
            modifier = Modifier
                .groupedItem(0, 1)
                .clickable(onClickLabel = if (home == null) "Home festlegen" else "Home ändern", role = Role.Button, onClick = onEdit)
                .testTag("settingsHome"),
            leadingContent = { IconBadge(Icons.Default.Home) },
            headlineContent = { Text(if (home == null) "Noch nicht festgelegt" else "Festgelegt") },
            supportingContent = {
                Text(
                    if (home == null) "Auf der Karte wählen, dann gibt es „Home“ bei Start und Ziel"
                    else "%.5f, %.5f · Antippen zum Ändern".format(java.util.Locale.GERMANY, home.lat, home.lon),
                )
            },
            trailingContent = {
                if (home != null) {
                    IconButton(onClick = onRemove) { Icon(Icons.Default.Delete, contentDescription = "Home entfernen") }
                }
            },
        )
    }
}

// --- Meine Fahrten ---

@Composable
private fun MyTripsSection(leadMinutes: Int, onSelect: (Int) -> Unit) {
    // Beim Ziehen nur anzeigen, gespeichert wird beim Loslassen
    var value by remember(leadMinutes) { mutableFloatStateOf(leadMinutes.toFloat()) }
    val minutes = value.roundToInt()
    Column {
        SectionHeader("Meine Fahrten")
        Column(Modifier.groupedItem(0, 1).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Erinnerung vor Fahrtbeginn", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text(
                    if (minutes == 0) "zur Abfahrt" else "$minutes min vorher",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Slider(
                value = value,
                onValueChange = { value = it },
                onValueChangeFinished = { onSelect(value.roundToInt()) },
                valueRange = 0f..MAX_REMINDER_LEAD_MINUTES.toFloat(),
                steps = MAX_REMINDER_LEAD_MINUTES - 1,
                // 29 Punkte wären unruhig; eingerastet wird trotzdem auf ganze Minuten
                colors = SliderDefaults.colors(activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
                modifier = Modifier.testTag("reminderLead").semantics {
                    stateDescription = if (minutes == 0) "zur Abfahrt" else "$minutes Minuten vorher"
                },
            )
            Text(
                "Gilt ab dem ersten Schritt einer Fahrt, auch wenn das ein Fußweg ist. Einen Halt vor jedem Umstieg " +
                    "und vor dem Ziel kommt außerdem ein Hinweis, nach Live-Daten.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// --- Gespeicherte Suchen und Favoriten ---

internal data class ManagedItem(val key: String, val name: String, val detail: String?)

private fun LazyListScope.reorderableSection(
    title: String,
    empty: String,
    items: List<ManagedItem>,
    tagPrefix: String,
    renameTitle: String,
    onMove: (String, Int) -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit,
) {
    item { SectionHeader(title) }
    if (items.isEmpty()) {
        item {
            Text(
                empty,
                Modifier.groupedItem(0, 1).padding(16.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    itemsIndexed(items, key = { _, it -> "$tagPrefix-${it.key}" }) { index, item ->
        var menu by remember { mutableStateOf(false) }
        var renaming by remember { mutableStateOf(false) }
        ListItem(
            colors = groupedListColors(),
            modifier = Modifier.groupedItem(index, items.size).testTag("$tagPrefix:${item.name}"),
            headlineContent = { Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = item.detail?.let { d -> { Text(d, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onMove(item.key, -1) }, enabled = index > 0) {
                        Icon(Icons.Default.KeyboardArrowUp, contentDescription = "${item.name} nach oben")
                    }
                    IconButton(onClick = { onMove(item.key, 1) }, enabled = index < items.lastIndex) {
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "${item.name} nach unten")
                    }
                    Box {
                        IconButton(onClick = { menu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Mehr zu ${item.name}")
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Umbenennen") }, onClick = { menu = false; renaming = true })
                            DropdownMenuItem(
                                text = { Text("Löschen") },
                                onClick = { menu = false; onDelete(item.key) },
                                modifier = Modifier.testTag("delete:${item.name}"),
                            )
                        }
                    }
                }
            },
        )
        if (renaming) {
            RenameDialog(
                title = renameTitle,
                initial = item.name,
                onConfirm = { onRename(item.key, it); renaming = false },
                onDismiss = { renaming = false },
            )
        }
    }
}

@Composable
private fun RenameDialog(title: String, initial: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Name") })
        },
        confirmButton = { TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

// --- Verlauf ---

@Composable
private fun HistorySection(hasRecent: Boolean, onClear: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Column {
        SectionHeader("Verlauf")
        Column(Modifier.groupedItem(0, 1).padding(16.dp)) {
            Text(
                if (hasRecent) "Die zuletzt gesuchten Verbindungen stehen in der Verbindungssuche." else "Der Suchverlauf ist leer.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilledTonalButton(
                onClick = { confirm = true },
                enabled = hasRecent,
                modifier = Modifier.padding(top = 8.dp).testTag("clearRecent"),
            ) { Text("Suchverlauf löschen") }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Suchverlauf löschen?") },
            text = { Text("Gespeicherte Suchen und Favoriten bleiben erhalten.") },
            confirmButton = { TextButton(onClick = { onClear(); confirm = false }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Abbrechen") } },
        )
    }
}

// --- Datenquellen und Lizenzen ---

private data class Source(val name: String, val use: String, val url: String)

private val SOURCES = listOf(
    Source(
        "Transitous",
        "Verbindungen, Abfahrten, Haltestellen, Echtzeit. Nicht-kommerzieller Dienst ohne Gewähr. " +
            "Daten der Verkehrsverbünde (Liste der Quellen) und © OpenStreetMap-Mitwirkende (ODbL)",
        "https://transitous.org/sources/",
    ),
    Source("GTFS für Deutschland / DELFI e.V.", "Linien und Haltestellenfolgen (CC BY 4.0)", "https://gtfs.de"),
    Source("KVB Betriebslage", "Störungsmeldungen der KVB (Webseite)", "https://www.kvb.koeln/fahrtinfo/betriebslage/"),
    Source("zuginfo.nrw", "Meldungen zu S-Bahn und Regionalverkehr (Link)", "https://www.zuginfo.nrw"),
    Source("OpenFreeMap", "Kartenkacheln, © OpenStreetMap-Mitwirkende (ODbL)", "https://openfreemap.org"),
    Source("MapLibre", "Kartenbibliothek (BSD-Lizenz)", "https://maplibre.org"),
    Source("Plus Jakarta Sans", "Schrift der App (SIL Open Font License 1.1)", "https://github.com/tokotype/PlusJakartaSans"),
    Source("DBakel", "Quellcode dieser App (GPL-3.0)", "https://github.com/timothysinger/dbakel"),
)

@Composable
private fun AboutSection() {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
    }
    Column {
        SectionHeader("Datenquellen und Lizenzen")
        SOURCES.forEachIndexed { index, source ->
            ListItem(
                colors = groupedListColors(),
                modifier = Modifier
                    .groupedItem(index, SOURCES.size)
                    .testTag("source:${source.name}")
                    .clickable(onClickLabel = "Webseite öffnen", role = Role.Button) { runCatching { uriHandler.openUri(source.url) } },
                headlineContent = { Text(source.name) },
                supportingContent = { Text(source.use) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
            )
        }
        Text(
            "DBakel" + (version?.let { " $it" } ?: "") + " · nur für den Eigengebrauch",
            Modifier.padding(20.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
