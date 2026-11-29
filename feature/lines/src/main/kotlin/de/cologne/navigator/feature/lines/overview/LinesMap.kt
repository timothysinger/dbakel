package de.cologne.navigator.feature.lines.overview

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import de.cologne.navigator.core.map.MapMarker
import de.cologne.navigator.core.map.MapSegment
import de.cologne.navigator.core.map.RouteMap
import de.cologne.navigator.core.model.TransitLine
import de.cologne.navigator.core.model.TransportMode
import de.cologne.navigator.core.ui.component.LineBadge
import de.cologne.navigator.core.ui.component.fallbackColor
import de.cologne.navigator.core.ui.component.icon
import de.cologne.navigator.core.ui.component.label

/**
 * Karte aller Linien in Köln: Linien lassen sich einzeln oder gesammelt ein- und ausblenden.
 * Die Verläufe verbinden die Halte laut Fahrplan geradlinig (echte Gleisverläufe gibt es nur je Linie live).
 */
@Composable
internal fun LinesMap(state: LinesUiState, actions: LinesMapActions) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val visibleLines = remember(state.allGroups, state.visibleOnMap) {
        state.allGroups.flatMap { it.lines }.filter { it.id in state.visibleOnMap }
    }
    val segments = remember(visibleLines) { visibleLines.toSegments() }
    val markers = remember(visibleLines) { visibleLines.toMarkers() }

    Column(Modifier.fillMaxSize()) {
        QuickSettings(state, actions, onPick = { picking = !picking }, picking = picking)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            RouteMap(
                segments = segments,
                markers = markers,
                modifier = Modifier.fillMaxSize().testTag("linesMap"),
                // Einmal einpassen, sobald die Linien geladen sind; Ein- und Ausblenden lässt den Ausschnitt stehen
                fitKey = state.allGroups.isNotEmpty(),
                avoidLines = false,
            )
            if (picking) {
                LinePicker(
                    state,
                    onToggle = actions.toggleLine,
                    onClose = { picking = false },
                    modifier = Modifier.align(Alignment.BottomCenter).heightIn(max = maxHeight * 0.6f),
                )
            }
        }
    }
}

@Composable
private fun QuickSettings(state: LinesUiState, actions: LinesMapActions, onPick: () -> Unit, picking: Boolean) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            FilterChip(
                selected = picking,
                onClick = onPick,
                label = { Text("Linien wählen") },
                leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("pickLines"),
            )
        }
        state.allGroups.forEach { group ->
            item(key = "mode-${group.mode}") {
                FilterChip(
                    selected = state.allVisible(group.mode),
                    onClick = { actions.toggleMode(group.mode) },
                    label = { Text("Alle ${group.mode.pluralLabel}") },
                    leadingIcon = { Icon(group.mode.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("mapMode:${group.mode}"),
                )
            }
        }
        item {
            AssistChip(
                onClick = actions.showAll,
                label = { Text("Alle einblenden") },
                leadingIcon = { Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("showAllLines"),
            )
        }
        item {
            AssistChip(
                onClick = actions.hideAll,
                label = { Text("Alle ausblenden") },
                leadingIcon = { Icon(Icons.Default.VisibilityOff, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("hideAllLines"),
            )
        }
    }
}

private val TransportMode.pluralLabel: String
    get() = when (this) {
        TransportMode.TRAM -> "Stadtbahnen"
        TransportMode.SUBURBAN -> "S-Bahnen"
        TransportMode.BUS -> "Busse"
        else -> label
    }

/** Auswahl einzelner Linien: Linienboxen zum Antippen, ausgeblendete blass. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinePicker(state: LinesUiState, onToggle: (String) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth().testTag("linePicker"),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
    ) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Linien auf der Karte", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Auswahl schließen") }
            }
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                state.allGroups.forEach { group ->
                    item(key = "pick-header-${group.mode}") {
                        Text(
                            group.mode.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                        )
                    }
                    item(key = "pick-${group.mode}") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            group.lines.forEach { line ->
                                val visible = line.id in state.visibleOnMap
                                Box(
                                    Modifier
                                        .clickable(role = Role.Checkbox) { onToggle(line.id) }
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "${line.line.mode.label} ${line.line.name}"
                                            stateDescription = if (visible) "eingeblendet" else "ausgeblendet"
                                        }
                                        .alpha(if (visible) 1f else 0.3f)
                                        .testTag("pickLine:${line.id}"),
                                ) {
                                    LineBadge(line.line, openable = false)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun TransitLine.argb(): Long = line.color ?: (line.mode.fallbackColor().toArgb().toLong() and 0xFFFFFFFFL)

/** Je Richtung ein Linienzug durch die Halte (Richtungen mit gleicher Haltefolge nur einmal). */
private fun List<TransitLine>.toSegments(): List<MapSegment> = flatMap { line ->
    line.directions
        .distinctBy { d -> d.stops.map { it.name }.sorted() }
        .filter { it.stops.size >= 2 }
        .map { d -> MapSegment(d.stops.map { it.location }, line.argb()) }
}

/** Halte der eingeblendeten Linien, jeder Name nur einmal; Endhalte mit Namen, die übrigen dezent. */
private fun List<TransitLine>.toMarkers(): List<MapMarker> {
    val terminals = flatMap { l -> l.directions.flatMap { d -> listOfNotNull(d.stops.firstOrNull(), d.stops.lastOrNull()) } }
        .map { it.name }.toSet()
    return flatMap { line -> line.directions.flatMap { d -> d.stops.map { it to line } } }
        .distinctBy { (stop, _) -> stop.name }
        .map { (stop, line) -> MapMarker(stop.location, line.argb(), subtle = stop.name !in terminals, name = stop.name) }
}
