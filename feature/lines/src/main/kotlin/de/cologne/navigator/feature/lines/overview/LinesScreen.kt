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
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.automirrored.filled.List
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
import de.cologne.navigator.core.ui.component.label
import de.cologne.navigator.core.ui.theme.DelayColors

@Composable
fun LinesScreen(
    onOpenLine: (String) -> Unit,
    onPickRegion: () -> Unit = {},
    viewModel: LinesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LinesContent(
        state,
        viewModel::onQueryChange,
        onOpenLine,
        mapActions = LinesMapActions(
            setShowMap = viewModel::setShowMap,
            toggleLine = viewModel::toggleLine,
            toggleMode = viewModel::toggleMode,
            showAll = viewModel::showAllLines,
            hideAll = viewModel::hideAllLines,
            setPreciseShapes = viewModel::setPreciseShapes,
        ),
        onPickRegion = onPickRegion,
    )
}

internal class LinesMapActions(
    val setShowMap: (Boolean) -> Unit = {},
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
        // Liste oder Karte
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
            SegmentedButton(
                selected = !state.showMap,
                onClick = { mapActions.setShowMap(false) },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("linesViewList"),
            ) { Text("Liste") }
            SegmentedButton(
                selected = state.showMap,
                onClick = { mapActions.setShowMap(true) },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                icon = { Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("linesViewMap"),
            ) { Text("Karte") }
        }
        if (state.showMap) {
            if (state.isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else {
                LinesMap(state, mapActions)
            }
            return@Column
        }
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
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return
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
