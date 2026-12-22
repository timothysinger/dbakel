package de.cologne.navigator.core.model

/** Haltestelle auf der Karte „Ziel wählen“ (deutschlandweit, aus Dateien der App). */
data class MapStop(
    val name: String,
    val location: GeoPoint,
    /** Linien an diesem Halt, sortiert wie in der Linienübersicht. */
    val lines: List<Line>,
) {
    /** Hier hält eine Bahn (Stadtbahn, S-Bahn, Regionalzug): auch weit herausgezoomt sichtbar. */
    val rail: Boolean get() = lines.any { it.mode != TransportMode.BUS }

    /** Eindeutig: gleiche Namen gibt es in vielen Orten. */
    val id: String get() = "$name|${location.lat}|${location.lon}"
}

/** Rechteckiger Kartenausschnitt. */
data class GeoBounds(val south: Double, val west: Double, val north: Double, val east: Double) {
    operator fun contains(p: GeoPoint) = p.lat in south..north && p.lon in west..east
    operator fun contains(b: GeoBounds) = b.south >= south && b.north <= north && b.west >= west && b.east <= east

    /** Auf jeder Seite um so viel Grad größer. */
    fun padded(degrees: Double) = GeoBounds(south - degrees, west - degrees, north + degrees, east + degrees)

    /** Auf jeder Seite um diesen Anteil größer, damit beim Verschieben schon etwas da ist. */
    fun expanded(share: Double): GeoBounds {
        val dLat = (north - south) * share
        val dLon = (east - west) * share
        return GeoBounds(south - dLat, west - dLon, north + dLat, east + dLon)
    }
}
