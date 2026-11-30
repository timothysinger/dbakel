package de.cologne.navigator.core.model

/** Hell, dunkel oder wie im System eingestellt. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Einstellungen der App (Screen „Einstellungen“). */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** Auf der Linienkarte eingeblendete Linien (IDs wie `TRAM:18`); `null` = noch nie gewählt (Standard: Stadtbahnen). */
    val mapLines: Set<String>? = null,
)
