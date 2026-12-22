package de.cologne.navigator.core.ui.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import de.cologne.navigator.core.model.Line

/**
 * Linienboxen in genau einer Zeile. Passen nicht alle hinein, steht am Ende „+N“ für die übrigen.
 * Die Boxen sind hier nicht antippbar; Vorlesehilfen bekommen alle Linien genannt.
 */
@Composable
fun LineBadgeRow(lines: List<Line>, modifier: Modifier = Modifier) {
    val description = "Linien: " + lines.joinToString { "${it.mode.label} ${it.name}" }
    SubcomposeLayout(modifier.clearAndSetSemantics { contentDescription = description }) { constraints ->
        val gap = 6.dp.roundToPx()
        val loose = Constraints()
        // Nur so viele Boxen messen, wie nebeneinander passen, plus eine
        val badges = mutableListOf<Placeable>()
        var used = 0
        for ((i, line) in lines.withIndex()) {
            val badge = subcompose(i) { LineBadge(line, openable = false) }.first().measure(loose)
            badges += badge
            used += badge.width + if (i > 0) gap else 0
            if (used > constraints.maxWidth) break
        }
        val more = mutableMapOf<Int, Placeable>()
        fun moreLabel(hidden: Int) = more.getOrPut(hidden) {
            subcompose("more-$hidden") {
                Text(
                    "+$hidden",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
            }.first().measure(loose)
        }
        val shown = badgesThatFit(badges.map { it.width }, lines.size, gap, constraints.maxWidth) { moreLabel(it).width }
        val row = badges.take(shown) + listOfNotNull((lines.size - shown).takeIf { it > 0 }?.let(::moreLabel))
        val height = row.maxOfOrNull { it.height } ?: 0
        layout(constraints.maxWidth, height) {
            var x = 0
            row.forEach { p ->
                p.placeRelative(x, (height - p.height) / 2)
                x += p.width + gap
            }
        }
    }
}

/**
 * Wie viele Boxen in [available] passen. [widths] sind die Breiten der ersten Boxen von insgesamt [total];
 * bleiben welche übrig, muss dahinter noch der Hinweis auf die übrigen Platz haben ([moreWidth]).
 */
internal fun badgesThatFit(widths: List<Int>, total: Int, gap: Int, available: Int, moreWidth: (hidden: Int) -> Int): Int {
    fun width(count: Int) = widths.take(count).sum() + gap * (count - 1).coerceAtLeast(0)
    if (widths.size == total && width(total) <= available) return total
    var count = minOf(widths.size, total - 1)
    while (count > 0 && width(count) + gap + moreWidth(total - count) > available) count--
    return count.coerceAtLeast(0)
}
