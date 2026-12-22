package de.cologne.navigator.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * Farben des App-Icons. [Violet] ist die Primärfarbe und steht im hellen wie im dunklen Design auf gefüllten
 * Flächen (Kopf des Startscreens, Hauptknöpfe, gewählter Tab), darauf immer [OnViolet].
 */
object BrandColors {
    /** Hintergrund des Icons (`ic_launcher_background`). */
    val Violet = Color(0xFF5B3FA8)
    val OnViolet = Color.White
    /** Schneckenhaus. */
    val Yellow = Color(0xFFFFC233)
    val OnYellow = Color(0xFF2B1D00)
}

/** `true`, wenn das aktuelle Farbschema dunkel ist. */
@Composable
@ReadOnlyComposable
fun isDarkScheme(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

/** Fläche von Karten, Listengruppen und Sheets; hebt sich vom getönten Hintergrund ab. */
val ColorScheme.card: Color
    get() = if (background.luminance() < 0.5f) surfaceContainer else surfaceContainerLowest

/**
 * Farben für Echtzeit-Angaben, im hellen und dunklen Design jeweils mit mindestens 4,5 : 1 Kontrast
 * zum Hintergrund (WCAG AA für normalen Text).
 */
object DelayColors {
    val OnTime: Color
        @Composable @ReadOnlyComposable get() = if (isDarkScheme()) Color(0xFF81C784) else Color(0xFF2E7D32)
    val Minor: Color
        @Composable @ReadOnlyComposable get() = if (isDarkScheme()) Color(0xFFFFB74D) else Color(0xFFB34700)
    val Major: Color
        @Composable @ReadOnlyComposable get() = if (isDarkScheme()) Color(0xFFFF8A80) else Color(0xFFC62828)
}

/** Gelb für Hinweise ohne Alarm, z. B. „keine Live-Daten“. Text dunkler bzw. heller für Kontrast. */
object NoticeColors {
    val IconLight = Color(0xFFF9A825)
    val TextLight = Color(0xFF8A6300)
    val IconDark = Color(0xFFFFD54F)
    val TextDark = Color(0xFFFFE082)
}
