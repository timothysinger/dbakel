package de.cologne.navigator.core.model

/** Halt einer Linie laut Fahrplan (ohne Transitous-ID; die wird bei Bedarf über die Lage ermittelt). */
data class LineStop(
    val name: String,
    val lat: Double,
    val lon: Double,
) {
    val location: GeoPoint get() = GeoPoint(lat, lon)
}

data class LineDirection(
    val headsign: String,
    val stops: List<LineStop>,
    /** Streckenverlauf aus der App-Datei (einmalig von einer echten Fahrt übernommen); leer, wenn keiner bekannt ist. */
    val geometry: List<GeoPoint> = emptyList(),
)

/**
 * Eine Linie mit ihren Richtungen, z. B. Stadtbahn 18 Buchheim ↔ Bonn Hbf.
 *
 * @property place Ort, falls es in der Region mehrere Linien mit diesem Namen gibt (z. B. Bus 1 in Essen und in
 *   Wuppertal); sonst `null`.
 * @property id Eindeutig in der Region: Verkehrsmittel und Name, z. B. `TRAM:18`; bei gleichnamigen Linien mit Ort,
 *   z. B. `BUS:1@Essen`.
 */
data class TransitLine(
    val line: Line,
    val directions: List<LineDirection>,
    val place: String? = null,
    val id: String = if (place == null) "${line.mode}:${line.name}" else "${line.mode}:${line.name}@$place",
) {
    /** Endhaltestellen für die Übersicht, z. B. „Weiden West ↔ Bensberg“. */
    val terminals: Pair<String, String>?
        get() = directions.firstOrNull()?.stops?.let { s -> if (s.isEmpty()) null else s.first().name to s.last().name }
}

/** Verlauf einer konkreten Fahrt (z. B. aus der Abfahrtstafel), mit Echtzeit je Halt. */
data class TripDetails(
    val leg: Leg.Transit,
)
