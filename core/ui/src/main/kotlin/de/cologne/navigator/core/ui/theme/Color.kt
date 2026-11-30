package de.cologne.navigator.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Rot im Stil des Kölner ÖPNV, Primärfarbe der App. */
internal val CologneRed = Color(0xFFE2001A)
internal val CologneRedDark = Color(0xFFFF5A5F)

/** `true`, wenn das aktuelle Farbschema dunkel ist. */
@Composable
@ReadOnlyComposable
fun isDarkScheme(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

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
