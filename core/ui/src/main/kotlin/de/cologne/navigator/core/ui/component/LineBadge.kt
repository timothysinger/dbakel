package de.cologne.navigator.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.TransportMode

/** Ersatzfarbe, wenn die Daten keine Linienfarbe liefern. */
fun TransportMode.fallbackColor(): Color = when (this) {
    TransportMode.TRAM -> Color(0xFFE2001A)
    TransportMode.BUS -> Color(0xFF6A1B9A)
    TransportMode.SUBURBAN -> Color(0xFF008D4F)
    TransportMode.REGIONAL -> Color(0xFF616161)
    TransportMode.LONG_DISTANCE -> Color(0xFF8B0000)
    TransportMode.WALK, TransportMode.OTHER -> Color(0xFF455A64)
}

/** Liniennummer in Linienfarbe, z. B. „18“ oder „S12“. */
@Composable
fun LineBadge(line: Line, modifier: Modifier = Modifier) {
    LineBadge(
        name = line.name,
        color = line.color?.let { Color(it) } ?: line.mode.fallbackColor(),
        textColor = line.textColor?.let { Color(it) } ?: Color.White,
        modifier = modifier,
    )
}

@Composable
fun LineBadge(
    name: String,
    color: Color,
    textColor: Color = Color.White,
    modifier: Modifier = Modifier,
) {
    Text(
        text = name,
        color = textColor,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = modifier
            .semantics { contentDescription = "Linie $name" }
            .background(color, RoundedCornerShape(6.dp))
            .defaultMinSize(minWidth = 40.dp)
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .wrapContentSize(Alignment.Center),
    )
}

@Preview
@Composable
private fun LineBadgePreview() {
    LineBadge(Line("18", TransportMode.TRAM, color = 0xFF85D1F5, textColor = 0xFF000000))
}
