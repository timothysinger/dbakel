package de.cologne.navigator.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Zeile einer senkrechten Linie in Linienfarbe mit Punkt, daneben der Inhalt.
 * [top]/[bottom] steuern, ob die Linie nach oben bzw. unten weitergeht (aus bei Start und Ende).
 */
@Composable
fun TimelineRow(
    color: Color,
    modifier: Modifier = Modifier,
    top: Boolean = true,
    bottom: Boolean = true,
    dot: Boolean = true,
    smallDot: Boolean = false,
    content: @Composable () -> Unit,
) {
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(start = 16.dp, end = 16.dp)) {
        Box(Modifier.width(56.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
            Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.width(4.dp).weight(1f).background(if (top) color else Color.Transparent))
                Box(Modifier.width(4.dp).weight(1f).background(if (bottom) color else Color.Transparent))
            }
            if (dot) {
                val size = if (smallDot) 8.dp else 14.dp
                Box(Modifier.size(size).background(Color.White, CircleShape).padding(2.dp).background(color, CircleShape))
            }
        }
        Box(Modifier.weight(1f).padding(start = 12.dp)) { content() }
    }
}
