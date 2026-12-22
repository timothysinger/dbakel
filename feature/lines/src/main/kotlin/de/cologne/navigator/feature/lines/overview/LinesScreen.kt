package de.cologne.navigator.feature.lines.overview

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.filled.Place
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import de.cologne.navigator.core.model.TransportMode
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cologne.navigator.core.model.TransitLine
import de.cologne.navigator.core.ui.component.LineBadge
import de.cologne.navigator.core.ui.component.StatusMessage
import de.cologne.navigator.core.ui.component.label
import de.cologne.navigator.core.ui.theme.DelayColors

@Composable
fun LinesScreen(
    onOpenLine: (String) -> Unit,
    onPickRegion: () -> Unit = {},
    /** Ansicht „Meldungen“; kommt aus `feature:alerts` und wird von `app` eingesetzt. */
    alertsContent: @Composable () -> Unit = {},
    /** Gleich die Meldungen der KVB zeigen (Hinweis auf dem Startscreen angetippt). */
    openAlerts: Boolean = false,
    onAlertsOpened: () -> Unit = {},
    viewModel: LinesViewModel = hiltViewModel(),
) {
    LaunchedEffect(openAlerts) {
        if (openAlerts) {
            viewModel.showKvbAlerts()
            onAlertsOpened()
        }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LinesContent(
        state,
        viewModel::onQueryChange,
        onOpenLine,
        mapActions = LinesMapActions(
            toggleLine = viewModel::toggleLine,
            toggleMode = viewModel::toggleMode,
            showAll = viewModel::showAllLines,
            hideAll = viewModel::hideAllLines,
            setPreciseShapes = viewModel::setPreciseShapes,
        ),
        onPickRegion = onPickRegion,
        onSelectView = viewModel::setView,
        onShowKvbAlerts = viewModel::showKvbAlerts,
        alertsContent = alertsContent,
    )
}

internal class LinesMapActions(
    val toggleLine: (String) -> Unit = {},
    val toggleMode: (TransportMode) -> Unit = {},
    val showAll: () -> Unit = {},
    val hideAll: () -> Unit = {},
    val setPreciseShapes: (Boolean) -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LinesContent(
    state: LinesUiState,
    onQueryChange: (String) -> Unit,
    onOpenLine: (String) -> Unit,
    mapActions: LinesMapActions = LinesMapActions(),
    onPickRegion: () -> Unit = {},
    onSelectView: (LinesView) -> Unit = {},
    onShowKvbAlerts: () -> Unit = {},
    alertsContent: @Composable () -> Unit = {},
) {
    Column(Modifier.fillMaxSize()) {
        // Gewählte Region; Antippen öffnet die Auswahl
        if (state.regionName.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onPickRegion)
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp)
                    .testTag("linesRegion"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Place, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Text(state.regionName, Modifier.weight(1f).padding(start = 6.dp), style = MaterialTheme.typography.titleSmall)
                Text("Ändern", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(8.dp))
            }
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
            LinesView.entries.forEachIndexed { index, view ->
                SegmentedButton(
                    selected = state.view == view,
                    onClick = { onSelectView(view) },
                    shape = SegmentedButtonDefaults.itemShape(index, LinesView.entries.size),
                    // Kein Symbol: „Meldungen“ bleibt so auch auf schmalen Displays einzeilig
                    icon = {},
                    modifier = Modifier.testTag("linesView:$view"),
                ) { Text(view.label, maxLines = 1, softWrap = false) }
            }
        }
        when (state.view) {
            LinesView.MAP -> if (state.isLoading) LoadingIndicator() else LinesMap(state, mapActions)
            LinesView.LIST -> LinesList(state, onQueryChange, onOpenLine)
            LinesView.ALERTS -> if (state.showKvbAlerts) {
                alertsContent()
            } else {
                StatusMessage(
                    "Noch keine Meldungen für diese Region",
                    Modifier.testTag("noAlertsForRegion"),
                    detail = "Meldungen gibt es in der App bisher nur für die KVB in der Region Rhein-Sieg (VRS).",
                    actionLabel = "Meldungen der KVB zeigen",
                    onAction = onShowKvbAlerts,
                )
            }
        }
    }
}

private val LinesView.label: String
    get() = when (this) {
        LinesView.MAP -> "Karte"
        LinesView.LIST -> "Liste"
        LinesView.ALERTS -> "Meldungen"
    }

@Composable
private fun LoadingIndicator() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
private fun LinesList(state: LinesUiState, onQueryChange: (String) -> Unit, onOpenLine: (String) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth().padding(16.dp).testTag("lineSearchField"),
            placeholder = { Text("Linie oder Haltestelle") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Default.Clear, contentDescription = "Suche löschen") }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        )
        if (state.isLoading) {
            LoadingIndicator()
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize().testTag("lineList")) {
            if (state.groups.isEmpty()) {
                item { Text("Keine Linie gefunden.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            state.groups.forEach { group ->
                item(key = "header-${group.mode}") {
                    Text(
                        group.mode.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
                items(group.lines, key = { it.id }) { line ->
                    LineRow(line, hasAlert = line.id in state.linesWithAlerts) { onOpenLine(line.id) }
                }
            }
        }
    }
}

@Composable
private fun LineRow(line: TransitLine, hasAlert: Boolean, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick).testTag("line:${line.id}"),
        leadingContent = { LineBadge(line.line, Modifier.widthIn(min = 80.dp)) },
        headlineContent = {
            val terminals = line.terminals
            Text(
                terminals?.let { (a, b) -> "${a.short()} ↔ ${b.short()}" } ?: line.line.name,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        // Gleichnamige Linien der Region: Ort dazu
        supportingContent = line.place?.let { place -> { Text(place) } },
        trailingContent = if (hasAlert) {
            { Icon(Icons.Default.Warning, contentDescription = "Aktuelle Meldung", tint = DelayColors.Minor) }
        } else {
            null
        },
    )
    HorizontalDivider(Modifier.padding(start = 112.dp))
}

/** „Köln Weiden West“ -> „Weiden West“; andere Orte bleiben vollständig. */
internal fun String.short() = removePrefix("Köln ")
