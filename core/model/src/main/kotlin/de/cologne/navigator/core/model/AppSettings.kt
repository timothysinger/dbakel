package de.cologne.navigator.core.model

/** Hell, dunkel oder wie im System eingestellt. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Einstellungen der App (Screen „Einstellungen“). */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** Vorbelegung der Optionen in der Verbindungssuche. */
    val defaultOptions: JourneyOptions = JourneyOptions(),
)
