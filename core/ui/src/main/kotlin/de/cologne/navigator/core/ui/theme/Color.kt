package de.cologne.navigator.core.ui.theme

import androidx.compose.ui.graphics.Color

/** Rot im Stil des Kölner ÖPNV, Primärfarbe der App. */
internal val CologneRed = Color(0xFFE2001A)
internal val CologneRedDark = Color(0xFFFF5A5F)

/** Farben für Echtzeit-Angaben. */
object DelayColors {
    val OnTime = Color(0xFF2E7D32)
    val Minor = Color(0xFFEF6C00)
    val Major = Color(0xFFC62828)
}

/** Gelb für Hinweise ohne Alarm, z. B. „keine Live-Daten“. Text dunkler bzw. heller für Kontrast. */
object NoticeColors {
    val IconLight = Color(0xFFF9A825)
    val TextLight = Color(0xFF8A6300)
    val IconDark = Color(0xFFFFD54F)
    val TextDark = Color(0xFFFFE082)
}
