package de.cologne.navigator.feature.journey.results

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.cologne.navigator.core.model.Journey
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.ui.component.LineBadge
import de.cologne.navigator.core.ui.component.TimeWithDelay
import de.cologne.navigator.core.ui.format.formatDuration
import de.cologne.navigator.core.ui.format.toClock
import de.cologne.navigator.core.ui.theme.DelayColors
import de.cologne.navigator.core.ui.theme.NoticeColors
import kotlin.time.Duration.Companion.minutes

/** Umstiege unter dieser Zeit gelten als knapp. */
internal val TIGHT_TRANSFER = 3.minutes

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun JourneyCard(journey: Journey, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val first = journey.transitLegs.firstOrNull()
    val last = journey.transitLegs.lastOrNull()
    val notices = journeyNotices(journey)
    val description = buildString {
        append("Ab ${journey.departure.toClock()}, an ${journey.arrival.toClock()}, ${formatDuration(journey.duration)}, ")
        append(if (journey.transfers == 0) "ohne Umstieg" else "${journey.transfers} Umstiege")
        journey.transitLegs.joinTo(this, prefix = ", mit ", separator = ", ") { it.line.name }
        notices.forEach { append(". ${it.text}") }
    }

    Card(onClick = onClick, modifier = modifier.fillMaxWidth().semantics { contentDescription = description }.testTag("journeyCard")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (first != null) {
                    TimeWithDelay(first.scheduledStart, first.start, first.isRealtime, cancelled = journey.isCancelled)
                } else {
                    Text(journey.departure.toClock(), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
                }
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.padding(horizontal = 8.dp).size(16.dp))
                if (last != null) {
                    TimeWithDelay(last.scheduledEnd, last.end, last.isRealtime)
                } else {
                    Text(journey.arrival.toClock(), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
                }
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text(formatDuration(journey.duration), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(
                        when (journey.transfers) { 0 -> "direkt"; 1 -> "1 Umstieg"; else -> "${journey.transfers} Umstiege" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            LegChain(journey.legs)
            first?.let {
                Text(
                    "ab ${it.from.name}" + (it.from.track?.let { t -> ", Gleis $t" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            notices.forEach { NoticeRow(it) }
        }
    }
}

/** Kette aus Fußwegen und Linien-Badges: 🚶 3 › [3] › 🚶 2 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LegChain(legs: List<Leg>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        legs.forEachIndexed { index, leg ->
            if (index > 0) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp).align(Alignment.CenterVertically),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when (leg) {
                is Leg.Walk -> Row(Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Filled.DirectionsWalk, contentDescription = "Fußweg", modifier = Modifier.size(18.dp))
                    Text("${leg.duration.inWholeMinutes.coerceAtLeast(1)}", style = MaterialTheme.typography.labelMedium)
                }
                is Leg.Transit -> LineBadge(leg.line, Modifier.align(Alignment.CenterVertically))
            }
        }
        Spacer(Modifier.width(0.dp))
    }
}

/** Hinweis an einer Verbindung; [isWarning] = rot, sonst gelber Hinweis. */
internal data class JourneyNotice(val text: String, val isWarning: Boolean)

internal fun journeyNotices(journey: Journey): List<JourneyNotice> = buildList {
    if (journey.isCancelled) add(JourneyNotice("Fahrt fällt aus", isWarning = true))
    journey.shortestTransfer?.let {
        if (it < TIGHT_TRANSFER) add(JourneyNotice("Knapper Umstieg: ${it.inWholeMinutes.coerceAtLeast(0)} min", isWarning = true))
    }
    if (journey.transitLegs.isNotEmpty() && !journey.hasRealtime) {
        add(JourneyNotice("Keine Live-Daten – Zeiten laut Fahrplan", isWarning = false))
    }
}

@Composable
internal fun NoticeRow(notice: JourneyNotice, modifier: Modifier = Modifier) {
    val dark = isSystemInDarkTheme()
    val iconColor = when {
        notice.isWarning -> DelayColors.Major
        dark -> NoticeColors.IconDark
        else -> NoticeColors.IconLight
    }
    val textColor = when {
        notice.isWarning -> DelayColors.Major
        dark -> NoticeColors.TextDark
        else -> NoticeColors.TextLight
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (notice.isWarning) Icons.Default.Warning else Icons.Default.Info,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(16.dp),
        )
        Text(notice.text, style = MaterialTheme.typography.bodySmall, color = textColor, modifier = Modifier.padding(start = 4.dp))
    }
}
