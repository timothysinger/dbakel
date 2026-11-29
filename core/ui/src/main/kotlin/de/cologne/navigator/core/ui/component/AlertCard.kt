package de.cologne.navigator.core.ui.component

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.cologne.navigator.core.model.ServiceAlert

/** Meldung mit Linienboxen, Titel und aufklappbarer Beschreibung. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlertCard(alert: ServiceAlert, modifier: Modifier = Modifier, showLines: Boolean = true) {
    var expanded by rememberSaveable(alert.id) { mutableStateOf(false) }
    val canExpand = alert.description.isNotBlank()
    Card(
        onClick = { if (canExpand) expanded = !expanded },
        modifier = modifier.fillMaxWidth().testTag("alert:${alert.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (showLines) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    alert.lines.forEach { LineBadge(it) }
                }
            }
            Row(verticalAlignment = Alignment.Top) {
                Text(alert.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (canExpand) {
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Weniger anzeigen" else "Mehr anzeigen",
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            if (expanded) {
                Text(alert.description, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
