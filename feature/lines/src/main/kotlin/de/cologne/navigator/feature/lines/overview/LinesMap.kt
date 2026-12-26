package de.cologne.navigator.feature.lines.overview

import de.cologne.navigator.core.ui.component.SheetShape
import de.cologne.navigator.core.ui.theme.card
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.state.ToggleableState
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.TextButton
import androidx.compose.material3.SmallFloatingActionButton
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
 * Karte aller Linien der gewählten Region: Linien lassen sich einzeln oder gesammelt ein- und ausblenden.
 * Ohne gespeicherten Verlauf verbinden die Linien die Halte laut Fahrplan geradlinig; mit „Genaue Verläufe“ lädt
 * die Karte fehlende oder alte Verläufe der eingeblendeten Linien von Transitous nach.
 */
@Composable
internal fun LinesMap(state: LinesUiState, actions: LinesMapActions) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val visibleLines = remember(state.allGroups, state.visibleOnMap) {
        state.allGroups.flatMap { it.lines }.filter { it.id in state.visibleOnMap }
    }
    val segments = remember(visibleLines) { visibleLines.toSegments() }
    val markers = remember(visibleLines) { visibleLines.toMarkers() }

    BoxWithConstraints(Modifier.fillMaxSize().testTag("linesMap")) {
        RouteMap(
            segments = segments,
            markers = markers,
            modifier = Modifier.fillMaxSize(),
            // Je Region einmal einpassen; Ein- und Ausblenden lässt den Ausschnitt stehen
            fitKey = state.regionId,
            defaultCenter = state.regionCenter,
            avoidLines = false,
        )
        // Ein kleiner Knopf statt einer Leiste: die Karte bleibt frei
        SmallFloatingActionButton(
            onClick = { picking = !picking },
            // Links oben: rechts oben sitzt „Karte zentrieren“
            modifier = Modifier.align(Alignment.TopStart).padding(12.dp).testTag("pickLines"),
            containerColor = MaterialTheme.colorScheme.card,
            contentColor = MaterialTheme.colorScheme.primary,
        ) {
            Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    "Linien (${state.visibleOnMap.size})",
                    Modifier.padding(start = 6.dp),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        state.shapeProgress?.let { (done, total) ->
            Surface(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 64.dp).testTag("shapeProgress"),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.card,
                shadowElevation = 4.dp,
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    Text("Verläufe laden … $done/$total", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        if (picking) {
            LinePicker(
                state,
                actions,
                onClose = { picking = false },
                modifier = Modifier.align(Alignment.BottomCenter).heightIn(max = maxHeight * 0.65f),
            )
        }
    }
}

private val TransportMode.pluralLabel: String
    get() = when (this) {
        TransportMode.SUBWAY -> "U-Bahnen"
        TransportMode.LIGHT_RAIL -> "Stadtbahnen"
        TransportMode.TRAM -> "Straßenbahnen"
        TransportMode.SUBURBAN -> "S-Bahnen"
        TransportMode.REGIONAL -> "Regionalzüge"
        TransportMode.BUS -> "Busse"
        else -> label
    }

/**
 * Auswahl: oben „Alle“ / „Keine“, je Verkehrsmittel ein Kästchen für alle Linien dieser Art
 * und die Linienboxen zum einzelnen Ein- und Ausblenden (ausgeblendete blass).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinePicker(state: LinesUiState, actions: LinesMapActions, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth().testTag("linePicker"),
        shape = SheetShape,
        color = MaterialTheme.colorScheme.card,
        shadowElevation = 8.dp,
    ) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Linien auf der Karte", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = actions.showAll, modifier = Modifier.testTag("showAllLines")) { Text("Alle") }
                TextButton(onClick = actions.hideAll, modifier = Modifier.testTag("hideAllLines")) { Text("Keine") }
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Auswahl schließen") }
            }
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                item(key = "precise") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(value = state.preciseShapes, role = Role.Switch, onValueChange = actions.setPreciseShapes)
                            .padding(vertical = 4.dp)
                            .testTag("preciseShapes"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Genaue Verläufe", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Echte Streckenverläufe der eingeblendeten Linien von Transitous laden (nur fehlende oder " +
                                    "ältere als eine Woche). Aus: Linien gerade von Halt zu Halt.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = state.preciseShapes, onCheckedChange = null, modifier = Modifier.padding(start = 12.dp))
                    }
                }
                state.allGroups.forEach { group ->
                    item(key = "pick-header-${group.mode}") {
                        val ids = group.lines.map { it.id }
                        val shown = ids.count { it in state.visibleOnMap }
                        val toggle = when (shown) {
                            ids.size -> ToggleableState.On
                            0 -> ToggleableState.Off
                            else -> ToggleableState.Indeterminate
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .triStateToggleable(state = toggle, role = Role.Checkbox) { actions.toggleMode(group.mode) }
                                .padding(top = 8.dp)
                                .testTag("mapMode:${group.mode}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TriStateCheckbox(state = toggle, onClick = null)
                            Icon(group.mode.icon, contentDescription = null, modifier = Modifier.padding(start = 8.dp).size(18.dp))
                            Text(
                                "Alle ${group.mode.pluralLabel}",
                                Modifier.weight(1f).padding(start = 6.dp),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text("$shown/${ids.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    item(key = "pick-${group.mode}") {
                        var expanded by rememberSaveable(group.mode) { mutableStateOf(group.lines.size <= COLLAPSE_ABOVE) }
                        if (!expanded) {
                            TextButton(onClick = { expanded = true }, modifier = Modifier.testTag("expand:${group.mode}")) {
                                Text("${group.lines.size} ${group.mode.pluralLabel} einzeln zeigen")
                            }
                            return@item
                        }
                        FlowRow(
                            Modifier.padding(start = 4.dp, top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            group.lines.forEach { line ->
                                val visible = line.id in state.visibleOnMap
                                Box(
                                    Modifier
                                        .clickable(role = Role.Checkbox) { actions.toggleLine(line.id) }
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "${line.line.mode.label} ${line.line.name}" + line.place?.let { " ($it)" }.orEmpty()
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

/** Größere Gruppen (z. B. hunderte Busse) erst auf Wunsch einzeln zeigen. */
private const val COLLAPSE_ABOVE = 150

private fun TransitLine.argb(): Long = line.color ?: (line.mode.fallbackColor().toArgb().toLong() and 0xFFFFFFFFL)

/**
 * Je Richtung der Streckenverlauf aus der App-Datei, ohne Verlauf geradlinig durch die Halte
 * (Richtungen mit gleicher Haltefolge nur einmal).
 */
private fun List<TransitLine>.toSegments(): List<MapSegment> = flatMap { line ->
    line.directions
        .distinctBy { d -> d.stops.map { it.name }.sorted() }
        .filter { it.stops.size >= 2 }
        .map { d -> MapSegment(
                d.geometry.takeIf { it.size >= 2 } ?: d.stops.map { it.location },
                line.argb(),
                // Viele Linien übereinander: etwas zurückgenommen, damit Halte und Namen lesbar bleiben
                muted = true,
                label = line.line.name,
                labelTextColor = line.line.textColor,
            ) }
}

/** Halte der eingeblendeten Linien, jeder Name nur einmal; Endhalte klein mit Namen, die übrigen dezent. */
private fun List<TransitLine>.toMarkers(): List<MapMarker> {
    val terminals = flatMap { l -> l.directions.flatMap { d -> listOfNotNull(d.stops.firstOrNull(), d.stops.lastOrNull()) } }
        .map { it.name }.toSet()
    return flatMap { line -> line.directions.flatMap { d -> d.stops.map { it to line } } }
        .distinctBy { (stop, _) -> stop.name }
        .map { (stop, line) ->
            // Endhalte so klein wie Zwischenhalte, aber immer sichtbar und beschriftet
            val terminal = stop.name in terminals
            MapMarker(stop.location, line.argb(), subtle = !terminal, compact = terminal, name = stop.name)
        }
}
