package de.cologne.navigator.feature.journey.detail

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

/** Höchstens so viele Punkte sind gleichzeitig zu sehen. */
internal const val MAX_VISIBLE_DOTS = 7

/**
 * Erster sichtbarer Punkt: Der aktive steht möglichst in der Mitte des Fensters, am Anfang und Ende rückt er
 * an den Rand (das Fenster bleibt innerhalb der Liste).
 */
internal fun dotWindowStart(count: Int, current: Int, maxVisible: Int = MAX_VISIBLE_DOTS): Int {
    val visible = min(count, maxVisible)
    return (current - visible / 2).coerceIn(0, count - visible)
}

/**
 * Seitenanzeige mit „wandernden“ Punkten: Bis [maxVisible] Verbindungen ein Punkt je Verbindung, darüber ein
 * Fenster, das beim Wechseln mitgleitet. Gibt es links oder rechts noch mehr, werden die Punkte dort kleiner.
 */
@Composable
internal fun PageDots(count: Int, current: Int, modifier: Modifier = Modifier, maxVisible: Int = MAX_VISIBLE_DOTS) {
    val visible = min(count, maxVisible)
    val start by animateFloatAsState(dotWindowStart(count, current, maxVisible).toFloat(), label = "dotWindow")
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    val step = 14.dp
    Canvas(
        modifier
            .size(width = step * visible, height = 10.dp)
            .testTag("pageDots")
            .semantics { contentDescription = "Verbindung ${current + 1} von $count" },
    ) {
        val stepPx = step.toPx()
        val radius = 3.5.dp.toPx()
        val activeRadius = 4.5.dp.toPx()
        // Wie weit es links bzw. rechts noch weitergeht (0…1, gleitet mit)
        val moreLeft = start.coerceIn(0f, 1f)
        val moreRight = (count - visible - start).coerceIn(0f, 1f)
        for (i in 0 until count) {
            val slot = i - start
            if (slot < -1f || slot > visible) continue
            // Außerhalb des Fensters ausblenden
            val alpha = (1f - max(-slot, slot - (visible - 1))).coerceIn(0f, 1f)
            if (alpha <= 0f) continue
            // Randpunkte kleiner, wenn es dahinter weitergeht: äußerster halb, zweiter drei Viertel
            val shrinkLeft = 1f - moreLeft * edgeShrink(slot)
            val shrinkRight = 1f - moreRight * edgeShrink(visible - 1 - slot)
            val scale = min(shrinkLeft, shrinkRight)
            val active = i == current
            drawCircle(
                color = if (active) activeColor else inactiveColor,
                radius = (if (active) activeRadius else radius) * scale,
                center = Offset(stepPx * (slot + 0.5f), size.height / 2),
                alpha = alpha,
            )
        }
    }
}

/** Verkleinerung eines Punkts im Abstand [slotsFromEdge] (in Punkten) vom Fensterrand. */
private fun edgeShrink(slotsFromEdge: Float): Float = when {
    slotsFromEdge <= 0f -> 0.5f
    slotsFromEdge >= 2f -> 0f
    else -> 0.5f - 0.25f * slotsFromEdge
}
