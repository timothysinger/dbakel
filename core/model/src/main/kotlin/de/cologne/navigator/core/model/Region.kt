package de.cologne.navigator.core.model

/**
 * Region der Linienübersicht: ein Verkehrsverbund oder ein Kreis ohne Verbund (siehe `tools/gtfs-import/regions.json`).
 * Es ist immer genau eine Region gewählt; nur ihre Linien erscheinen unter „Linien“.
 *
 * @property land Kürzel des Bundeslands, z. B. `NW`
 * @property withoutAssociation Kreis ohne Verkehrsverbund (eigene Region)
 * @property center Mitte der Region, z. B. für Karten ohne Standort
 */
data class Region(
    val id: String,
    val name: String,
    val land: String,
    val withoutAssociation: Boolean = false,
    val lineCount: Int = 0,
    val center: GeoPoint? = null,
) {
    companion object {
        /** Bisherige Region der App (Köln). */
        const val DEFAULT_ID = "vrs"

        /** Bundesländer nach Kürzel, für die Regionsauswahl. */
        val LANDS = linkedMapOf(
            "BW" to "Baden-Württemberg", "BY" to "Bayern", "BE" to "Berlin/Brandenburg", "BB" to "Brandenburg",
            "HB" to "Bremen/Niedersachsen", "HH" to "Hamburg", "HE" to "Hessen", "MV" to "Mecklenburg-Vorpommern",
            "NI" to "Niedersachsen", "NW" to "Nordrhein-Westfalen", "RP" to "Rheinland-Pfalz", "SL" to "Saarland",
            "SN" to "Sachsen", "ST" to "Sachsen-Anhalt", "SH" to "Schleswig-Holstein", "TH" to "Thüringen",
        )
    }
}
