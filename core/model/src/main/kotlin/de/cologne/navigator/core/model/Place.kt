package de.cologne.navigator.core.model

import kotlinx.serialization.Serializable

/** Start oder Ziel einer Verbindungssuche. */
@Serializable
data class Place(
    val name: String,
    val lat: Double,
    val lon: Double,
    /** Transitous-ID bei Haltestellen, sonst `null`. */
    val stopId: String? = null,
    val kind: Kind = if (stopId != null) Kind.STOP else Kind.ADDRESS,
    /** Zusatz zur Unterscheidung, z. B. Stadtteil oder Ort. */
    val area: String? = null,
) {
    enum class Kind { STOP, ADDRESS, POI, CURRENT_LOCATION }

    /** Wert für `fromPlace`/`toPlace` im Transitous-API. */
    val apiValue: String get() = stopId ?: "$lat,$lon"

    val location: GeoPoint get() = GeoPoint(lat, lon)

    companion object {
        fun currentLocation(point: GeoPoint) =
            Place(name = "Aktueller Standort", lat = point.lat, lon = point.lon, kind = Kind.CURRENT_LOCATION)
    }
}

fun Stop.toPlace() = Place(name = name, lat = lat, lon = lon, stopId = id, kind = Place.Kind.STOP)
