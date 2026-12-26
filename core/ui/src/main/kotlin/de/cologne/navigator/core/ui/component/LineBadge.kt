package de.cologne.navigator.core.ui.component

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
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
    TransportMode.SUBWAY -> SubwaySymbolBlue
    TransportMode.LIGHT_RAIL, TransportMode.TRAM -> Color(0xFFE2001A)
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
 * Liniennummer in Linienfarbe; bei U-Bahnen und Stadtbahnen steht das U-Bahn-Symbol, bei S-Bahnen das
 * S-Bahn-Symbol mit in der Box (dann ohne doppelten Buchstaben, also [Ⓢ 12] und [U 2]). Straßenbahnen, Busse und
 * Züge ohne Symbol.
 */
@Composable
fun LineBadge(
    line: Line,
    modifier: Modifier = Modifier,
    /** `false`, wenn Antippen nicht zur Linie führen soll (z. B. im Titel der Linienseite selbst). */
    openable: Boolean = true,
) {
    val navigator = LocalLineNavigator.current
    val clickModifier = if (openable && navigator != null && navigator.canOpen(line)) {
        Modifier
            .clickable(onClickLabel = "Linie ${line.name} öffnen") { navigator.open(line) }
            .testTag("lineBadge:${line.overviewId}")
    } else {
        Modifier
    }
    val symbol: (@Composable () -> Unit)? = when (line.mode) {
        TransportMode.SUBWAY, TransportMode.LIGHT_RAIL -> { { ModeSymbol("U", SubwaySymbolBlue, RoundedCornerShape(3.dp)) } }
        TransportMode.SUBURBAN -> { { ModeSymbol("S", SuburbanSymbolGreen, CircleShape) } }
        else -> null
    }
    Box(modifier.then(clickModifier).semantics(mergeDescendants = true) { contentDescription = "${line.mode.label} ${line.name}" }) {
        LineBadge(
            name = line.displayNumber,
            color = line.color?.let { Color(it) } ?: line.mode.fallbackColor(),
            textColor = line.textColor?.let { Color(it) } ?: Color.White,
            describe = false,
            symbol = symbol,
        )
    }
}

/** Nummer für das Badge: bei S-Bahnen ohne führendes „S“, bei U-Bahnen ohne „U“, weil das Symbol davorsteht. */
val Line.displayNumber: String
    get() = when {
        mode == TransportMode.SUBURBAN && SUBURBAN_NAME.matches(name) -> name.drop(1)
        mode == TransportMode.SUBWAY -> name.removePrefix("U").trim()
        else -> name
    }

private val SUBURBAN_NAME = Regex("^S\\d+$")

@Composable
private fun ModeSymbol(letter: String, background: Color, shape: Shape) {
    // Weißer Rand, damit das Symbol auch auf blauen bzw. grünen Linienfarben erkennbar bleibt
    Box(
        Modifier.size(17.dp).background(Color.White, shape).padding(1.dp).background(background, shape),
        contentAlignment = Alignment.Center,
    ) {
        // Wächst nicht mit der Schriftgröße des Systems, sonst passt der Buchstabe nicht mehr ins Symbol
        val size = with(LocalDensity.current) { 11.dp.toSp() }
        Text(letter, color = Color.White, fontWeight = FontWeight.Bold, fontSize = size, lineHeight = size)
    }
}

@Composable
fun LineBadge(
    name: String,
    color: Color,
    textColor: Color = Color.White,
    modifier: Modifier = Modifier,
    describe: Boolean = true,
    /** Symbol links in der Box, z. B. U- oder S-Bahn-Zeichen. */
    symbol: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .then(if (describe) Modifier.semantics { contentDescription = "Linie $name" } else Modifier)
            .background(color, RoundedCornerShape(8.dp))
            .defaultMinSize(minWidth = 40.dp)
            .padding(start = if (symbol != null) 3.dp else 8.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
    ) {
        symbol?.invoke()
        Text(
            text = name,
            color = textColor,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Preview
@Composable
private fun LineBadgePreview() {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LineBadge(Line("U2", TransportMode.SUBWAY))
        LineBadge(Line("4", TransportMode.TRAM))
        LineBadge(Line("18", TransportMode.LIGHT_RAIL, color = 0xFF85D1F5, textColor = 0xFF000000))
        LineBadge(Line("S12", TransportMode.SUBURBAN, color = 0xFF4DB857))
        LineBadge(Line("136", TransportMode.BUS))
    }
}
