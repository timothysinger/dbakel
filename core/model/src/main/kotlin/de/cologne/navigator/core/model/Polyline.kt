package de.cologne.navigator.core.model

/**
 * Dekodiert eine Google-kodierte Polyline.
 * Transitous liefert Genauigkeit 6 (Koordinaten × 10⁶), der klassische Google-Standard ist 5.
 */
fun decodePolyline(encoded: String, precision: Int = 6): List<GeoPoint> {
    val factor = Math.pow(10.0, precision.toDouble())
    val points = ArrayList<GeoPoint>()
    var index = 0
    var lat = 0L
    var lon = 0L
    while (index < encoded.length) {
        lat += decodeValue(encoded, index).also { index = it.second }.first
        lon += decodeValue(encoded, index).also { index = it.second }.first
        points += GeoPoint(lat / factor, lon / factor)
    }
    return points
}

private fun decodeValue(encoded: String, start: Int): Pair<Long, Int> {
    var result = 0L
    var shift = 0
    var index = start
    var b: Int
    do {
        b = encoded[index++].code - 63
        result = result or ((b and 0x1f).toLong() shl shift)
        shift += 5
    } while (b >= 0x20 && index < encoded.length)
    val value = if (result and 1L != 0L) (result shr 1).inv() else result shr 1
    return value to index
}
