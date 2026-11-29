package de.cologne.navigator.core.ui.component

import androidx.compose.runtime.compositionLocalOf
import de.cologne.navigator.core.model.Line

/**
 * Öffnet die Seite einer Linie, wenn eine Linienbox angetippt wird.
 * Die App stellt ihn bereit; ohne ihn (z. B. in Vorschauen) sind Linienboxen nicht antippbar.
 */
class LineNavigator(
    /** Gibt es die Linie in der Linienübersicht? Nur dann ist die Box antippbar. */
    val canOpen: (Line) -> Boolean,
    val open: (Line) -> Unit,
)

val LocalLineNavigator = compositionLocalOf<LineNavigator?> { null }

/** ID einer Linie in der Linienübersicht, z. B. `TRAM:18` (wie [de.cologne.navigator.core.model.TransitLine.id]). */
val Line.overviewId: String get() = "$mode:$name"
