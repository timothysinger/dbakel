package de.cologne.navigator.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.cologne.navigator.core.ui.theme.card

/** Oberkante der Sheets und unteren Leisten über Karten. */
val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/** Karte in der Kartenfarbe der App, ohne Schatten. */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    /** Andere Fläche, wenn die Karte selbst auf einem Sheet in Kartenfarbe liegt. */
    containerColor: Color = MaterialTheme.colorScheme.card,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CardDefaults.cardColors(
        containerColor = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
    )
    if (onClick != null) Card(onClick, modifier, colors = colors, content = content) else Card(modifier, colors = colors, content = content)
}

/**
 * Eintrag [index] von [count] einer Listengruppe: Die Einträge bilden zusammen eine Karte mit schmalen Fugen, nur
 * die Gruppe selbst ist außen stark gerundet. Vor `clickable` setzen, damit die Welle in der Form bleibt; Listeneinträge
 * brauchen dazu [groupedListColors].
 */
@Composable
fun Modifier.groupedItem(index: Int, count: Int): Modifier {
    val top = if (index == 0) 20.dp else 5.dp
    val bottom = if (index >= count - 1) 20.dp else 5.dp
    return fillMaxWidth()
        .padding(start = 16.dp, end = 16.dp, bottom = if (index >= count - 1) 0.dp else 2.dp)
        .clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
        .background(MaterialTheme.colorScheme.card)
}

/** Durchsichtige `ListItem`s, damit die Fläche aus [groupedItem] bzw. [AppCard] zu sehen ist. */
@Composable
fun groupedListColors(): ListItemColors = ListItemDefaults.colors(containerColor = Color.Transparent)

/** Symbol in einem runden, violett getönten Feld, links in Listen und Karten. */
@Composable
fun IconBadge(icon: ImageVector, modifier: Modifier = Modifier, contentDescription: String? = null) {
    Box(
        modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

/** Kurzer Wert auf farbig getöntem Grund, z. B. „in 5 min“ in der Farbe der Verspätung. */
@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.background(color.copy(alpha = 0.1f), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
        color = color,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        softWrap = false,
    )
}

/** Große Überschrift der Seiten ohne Titelleiste. */
@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 4.dp)) {
        Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
    }
}
