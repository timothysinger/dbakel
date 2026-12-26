package de.cologne.navigator.core.model

/**
 * Ordnet eine städtische Schienenlinie als U-Bahn, Stadtbahn oder Straßenbahn ein.
 *
 * Auf die Art in den Quelldaten ist kein Verlass: Die U2 und U3 in Nürnberg stehen dort als Straßenbahn, die
 * Straßenbahnen in Bochum als U-Bahn, die Kölner Stadtbahn als Straßenbahn, die in Hannover als U-Bahn. Deshalb zählen
 * nur Name und Lage:
 *
 * 1. Heißt die Linie „U“ plus Nummer, ist sie eine U-Bahn. Das gilt auch für Stadtbahnen, die sich selbst so nennen
 *    (Stuttgart, Frankfurt, Ruhrgebiet, Düsseldorf).
 * 2. Köln/Bonn, Hannover und Bielefeld nummerieren ihre Stadtbahnen ohne „U“: Dort entscheidet die Lage. Die Bonner
 *    Linien 61, 62 und 65 sind auch dort Straßenbahnen.
 * 3. Alles andere ist eine Straßenbahn.
 *
 * @param location ein Halt der Linie; `null`, wenn die Lage nicht bekannt ist
 */
fun urbanRailMode(name: String, location: GeoPoint?): TransportMode = when {
    SUBWAY_NAME.matches(name) -> TransportMode.SUBWAY
    location != null && name !in BONN_TRAMS && isStadtbahnArea(location) -> TransportMode.LIGHT_RAIL
    else -> TransportMode.TRAM
}

/** Liegt der Punkt in einem Stadtbahnnetz, dessen Linien kein „U“ im Namen tragen? */
fun isStadtbahnArea(location: GeoPoint): Boolean = STADTBAHN_AREAS.any { location in it }

private val SUBWAY_NAME = Regex("^U ?\\d+[A-Za-z]?$")

private val BONN_TRAMS = setOf("61", "62", "65")

/** Netze mit etwas Rand; in keinem der Rechtecke fährt eine Linie eines anderen Straßenbahnnetzes. */
private val STADTBAHN_AREAS = listOf(
    GeoBounds(south = 50.61, west = 6.76, north = 51.06, east = 7.25), // Köln/Bonn
    GeoBounds(south = 52.20, west = 9.56, north = 52.47, east = 9.89), // Hannover
    GeoBounds(south = 51.94, west = 8.45, north = 52.09, east = 8.66), // Bielefeld
)
