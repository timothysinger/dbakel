package de.cologne.navigator.core.model

/** Hell, dunkel oder wie im System eingestellt. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Einstellungen der App (Screen „Einstellungen“). */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** Auf der Linienkarte eingeblendete Linien (IDs wie `TRAM:18`); `null` = noch nie gewählt (Standard: Stadtbahnen). */
    val mapLines: Set<String>? = null,
    /** „Meine Fahrten“: so viele Minuten vor dem ersten Schritt einer Fahrt (auch einem Fußweg) erinnern. */
    val reminderLeadMinutes: Int = DEFAULT_REMINDER_LEAD_MINUTES,
    /** Festgelegter Ort „Home“; `null` = noch nicht festgelegt. */
    val home: GeoPoint? = null,
)

const val DEFAULT_REMINDER_LEAD_MINUTES = 5

/** Größte einstellbare Vorlaufzeit für die Erinnerung vor Fahrtbeginn (Minuten, Regler ab 0). */
const val MAX_REMINDER_LEAD_MINUTES = 30
