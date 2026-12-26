package de.cologne.navigator.core.data

import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.LineDirection
import de.cologne.navigator.core.model.LineStop
import de.cologne.navigator.core.model.Region
import de.cologne.navigator.core.model.TransitLine
import de.cologne.navigator.core.model.TransportMode
import de.cologne.navigator.core.model.decodePolyline
import de.cologne.navigator.core.model.urbanRailMode
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonPrimitive

/**
 * Format von `assets/regions/<id>.json`, erzeugt von `tools/gtfs-import/import_regions.py`.
 * Halte stehen einmal in [stops] (`[Name, lat, lon]`), die Richtungen verweisen per Index darauf.
 */
@Serializable
internal data class RegionFileDto(
    val id: String = "",
    val name: String = "",
    val generated: String = "",
    val source: String = "",
    val stops: List<JsonArray> = emptyList(),
    val lines: List<LineDto>,
)

@Serializable
internal data class LineDto(
    val name: String,
    val mode: String,
    val place: String = "",
    val color: String? = null,
    val textColor: String? = null,
    val directions: List<DirectionDto>,
)

@Serializable
internal data class DirectionDto(
    val headsign: String,
    val stops: List<Int>,
    /** Google-Polyline mit Genauigkeit 5 (z. B. die einmalig geholten Kölner Verläufe). */
    val shape: String? = null,
)

/** Format von `assets/regions/index.json`. */
@Serializable
internal data class RegionIndexDto(val generated: String = "", val regions: List<RegionDto>)

@Serializable
internal data class RegionDto(
    val id: String,
    val name: String,
    val land: String,
    val fallback: Boolean = false,
    val lines: Int = 0,
    val center: List<Double>? = null,
)

internal val regionJson = Json { ignoreUnknownKeys = true }

internal fun parseRegionIndex(text: String): List<Region> =
    regionJson.decodeFromString(RegionIndexDto.serializer(), text).regions.map {
        Region(
            id = it.id,
            name = it.name,
            land = it.land,
            withoutAssociation = it.fallback,
            lineCount = it.lines,
            center = it.center?.takeIf { c -> c.size == 2 }?.let { c -> GeoPoint(c[0], c[1]) },
        )
    }

/** Verkehrsmittel einer Linie der Datei; [location] ist ein Halt der Linie (siehe [urbanRailMode]). Fähren fehlen. */
internal fun modeOf(mode: String, name: String, location: GeoPoint?): TransportMode? = when (mode) {
    "SUBWAY", "TRAM" -> urbanRailMode(name, location)
    "FERRY" -> null
    else -> runCatching { TransportMode.valueOf(mode) }.getOrNull()
}

internal fun parseLines(text: String): List<TransitLine> {
    val file = regionJson.decodeFromString(RegionFileDto.serializer(), text)
    val stops = file.stops.map { s -> LineStop(s[0].jsonPrimitive.content, s[1].jsonPrimitive.double, s[2].jsonPrimitive.double) }
    val parsed = file.lines.mapNotNull { dto ->
        val mode = modeOf(dto.mode, dto.name, dto.directions.firstNotNullOfOrNull { d -> d.stops.firstNotNullOfOrNull(stops::getOrNull) }?.location) ?: return@mapNotNull null
        dto to TransitLine(
            line = Line(dto.name, mode, color = dto.color.toArgb(), textColor = dto.textColor.toArgb()),
            directions = dto.directions.map { d ->
                LineDirection(
                    headsign = d.headsign,
                    stops = d.stops.mapNotNull { stops.getOrNull(it) },
                    geometry = d.shape?.let { runCatching { decodePolyline(it, precision = 5) }.getOrNull() }.orEmpty(),
                )
            },
        )
    }
    // Gleichnamige Linien einer Region (z. B. Bus 1 in Essen und Wuppertal) bekommen ihren Ort in Name und ID
    val duplicates = parsed.groupingBy { it.second.id }.eachCount().filterValues { it > 1 }.keys
    return parsed.map { (dto, line) ->
        if (line.id in duplicates && dto.place.isNotEmpty()) line.copy(place = dto.place, id = "${line.id}@${dto.place}") else line
    }.distinctBy { it.id }
}

internal fun String?.toArgb(): Long? =
    this?.removePrefix("#")?.takeIf { it.length == 6 }?.toLongOrNull(16)?.let { 0xFF000000 or it }
