package de.cologne.navigator.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import de.cologne.navigator.core.ui.format.toClock
import de.cologne.navigator.core.ui.theme.DelayColors
import kotlinx.datetime.Instant

/** Farbe für eine Verspätung: grün pünktlich, orange unter 5 min, rot ab 5 min. */
@Composable
fun delayColor(delayMinutes: Int?, cancelled: Boolean = false): Color = when {
    cancelled -> DelayColors.Major
    delayMinutes == null -> LocalContentColor.current
    delayMinutes <= 0 -> DelayColors.OnTime
    delayMinutes < 5 -> DelayColors.Minor
    else -> DelayColors.Major
}

/**
 * Uhrzeit mit Echtzeit: bei Abweichung die Prognose farbig und die Planzeit durchgestrichen daneben,
 * sonst nur die Uhrzeit (grün, wenn Echtzeit pünktlich meldet).
 */
@Composable
fun TimeWithDelay(
    scheduled: Instant,
    actual: Instant,
    isRealtime: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    cancelled: Boolean = false,
) {
    val delay = if (isRealtime) ((actual - scheduled).inWholeSeconds / 60).toInt() else null
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            actual.toClock(),
            style = style,
            fontWeight = FontWeight.Bold,
            color = delayColor(delay, cancelled),
            textDecoration = if (cancelled) TextDecoration.LineThrough else null,
        )
        if (delay != null && delay != 0) {
            Text(
                scheduled.toClock(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textDecoration = TextDecoration.LineThrough,
            )
        }
    }
}
