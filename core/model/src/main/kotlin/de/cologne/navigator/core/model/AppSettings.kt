package de.cologne.navigator.core.model

/** Hell, dunkel oder wie im System eingestellt. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Einstellungen der App (Screen „Einstellungen“). */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** Gewählte Region der Linienübersicht ([Region.id]). */
    val region: String = Region.DEFAULT_ID,
    /**
     * Auf der Linienkarte eingeblendete Linien der gewählten Region (IDs wie `TRAM:18`);
     * `null` = dort noch nie gewählt (Standard: Stadtbahnen bzw. Züge).
     */
    val mapLines: Set<String>? = null,
    /** Regionen, in denen die Linienkarte genaue Streckenverläufe von Transitous nachlädt („Genaue Verläufe“). */
    val preciseShapeRegions: Set<String> = emptySet(),
    /** „Meine Fahrten“: so viele Minuten vor dem ersten Schritt einer Fahrt (auch einem Fußweg) erinnern. */
    val reminderLeadMinutes: Int = DEFAULT_REMINDER_LEAD_MINUTES,
    /** Festgelegter Ort „Home“; `null` = noch nicht festgelegt. */
    val home: GeoPoint? = null,
)

const val DEFAULT_REMINDER_LEAD_MINUTES = 5

/** Größte einstellbare Vorlaufzeit für die Erinnerung vor Fahrtbeginn (Minuten, Regler ab 0). */
const val MAX_REMINDER_LEAD_MINUTES = 30

/** Lädt die Linienkarte in der gewählten Region genaue Verläufe nach? */
val AppSettings.preciseShapes: Boolean get() = region in preciseShapeRegions
