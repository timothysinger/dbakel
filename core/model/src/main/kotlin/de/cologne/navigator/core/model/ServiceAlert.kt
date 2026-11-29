package de.cologne.navigator.core.model

/** Herkunft einer Meldung. */
enum class AlertSource { KVB, DB }

/** Störungs- oder Baustellenmeldung zu einer oder mehreren Linien. */
data class ServiceAlert(
    /** Stabil für dieselbe Meldung, z. B. zum Aufklappen in der Liste. */
    val id: String,
    val source: AlertSource,
    /** Betroffene Linien (Name und Verkehrsmittel; Farben ergänzt die App aus der Linienübersicht). */
    val lines: List<Line>,
    val title: String,
    val description: String,
)
