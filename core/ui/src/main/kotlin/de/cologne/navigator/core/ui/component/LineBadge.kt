package de.cologne.navigator.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

/** Blau des U-Bahn-Symbols (weißes U auf blauem Quadrat). */
private val SubwaySymbolBlue = Color(0xFF0065AE)

/** Grün des S-Bahn-Symbols (weißes S auf grünem Kreis). */
private val SuburbanSymbolGreen = Color(0xFF008D4F)

/**
 * Liniennummer in Linienfarbe mit Symbol davor: U-Bahn-Symbol bei Stadtbahnen, S-Bahn-Symbol bei S-Bahnen
 * (dann ohne doppeltes „S“, also [Ⓢ 12]). Busse und Züge ohne Symbol.
 */
@Composable
fun LineBadge(line: Line, modifier: Modifier = Modifier) {
    Row(
        modifier.semantics(mergeDescendants = true) { contentDescription = "${line.mode.label} ${line.name}" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when (line.mode) {
            TransportMode.TRAM -> ModeSymbol("U", SubwaySymbolBlue, RoundedCornerShape(3.dp))
            TransportMode.SUBURBAN -> ModeSymbol("S", SuburbanSymbolGreen, CircleShape)
            else -> Unit
        }
        LineBadge(
            name = line.displayNumber,
            color = line.color?.let { Color(it) } ?: line.mode.fallbackColor(),
            textColor = line.textColor?.let { Color(it) } ?: Color.White,
            describe = false,
        )
    }
}

/** Nummer für das Badge: bei S-Bahnen ohne führendes „S“, weil das Symbol davorsteht. */
val Line.displayNumber: String
    get() = if (mode == TransportMode.SUBURBAN && SUBURBAN_NAME.matches(name)) name.drop(1) else name

private val SUBURBAN_NAME = Regex("^S\\d+$")

@Composable
private fun ModeSymbol(letter: String, background: Color, shape: Shape) {
    Box(Modifier.size(20.dp).background(background, shape), contentAlignment = Alignment.Center) {
        Text(letter, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 13.sp)
    }
}

@Composable
fun LineBadge(
    name: String,
    color: Color,
    textColor: Color = Color.White,
    modifier: Modifier = Modifier,
    describe: Boolean = true,
) {
    Text(
        text = name,
        color = textColor,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = modifier
            .then(if (describe) Modifier.semantics { contentDescription = "Linie $name" } else Modifier)
            .background(color, RoundedCornerShape(6.dp))
            .defaultMinSize(minWidth = 40.dp)
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .wrapContentSize(Alignment.Center),
    )
}

@Preview
@Composable
private fun LineBadgePreview() {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LineBadge(Line("18", TransportMode.TRAM, color = 0xFF85D1F5, textColor = 0xFF000000))
        LineBadge(Line("S12", TransportMode.SUBURBAN, color = 0xFF4DB857))
        LineBadge(Line("136", TransportMode.BUS))
    }
}
