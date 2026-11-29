package de.cologne.navigator.core.model

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

@kotlinx.serialization.Serializable
data class GeoPoint(val lat: Double, val lon: Double) {
    /** Luftlinie in Metern (Haversine). */
    fun distanceTo(other: GeoPoint): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(other.lat - lat)
        val dLon = Math.toRadians(other.lon - lon)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat)) * cos(Math.toRadians(other.lat)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(a))
    }

    companion object {
        /** Kölner Dom, Mittelpunkt für die Gewichtung der Suche. */
        val COLOGNE_CENTER = GeoPoint(50.9413, 6.9583)
    }
}

val Stop.location get() = GeoPoint(lat, lon)
