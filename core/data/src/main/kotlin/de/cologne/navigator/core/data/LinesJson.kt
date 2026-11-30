package de.cologne.navigator.core.data

import de.cologne.navigator.core.model.decodePolyline
import de.cologne.navigator.core.model.Line
import de.cologne.navigator.core.model.LineDirection
import de.cologne.navigator.core.model.LineStop
import de.cologne.navigator.core.model.TransitLine
import de.cologne.navigator.core.model.TransportMode
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Format von `assets/lines.json`, erzeugt von `tools/gtfs-import/import_lines.py`. */
@Serializable
internal data class LinesFileDto(
    val source: String = "",
    val generated: String = "",
    val lines: List<LineDto>,
)

@Serializable
internal data class LineDto(
    val name: String,
    val mode: String,
    val color: String? = null,
    val textColor: String? = null,
    val directions: List<DirectionDto>,
)

@Serializable
internal data class DirectionDto(
    val headsign: String,
    val stops: List<StopDto>,
    /** Google-Polyline mit Genauigkeit 5, erzeugt von `tools/gtfs-import/fetch_shapes.py`. */
    val shape: String? = null,
)

@Serializable
internal data class StopDto(val name: String, val lat: Double, val lon: Double)

private val json = Json { ignoreUnknownKeys = true }

internal fun parseLines(text: String): List<TransitLine> =
    json.decodeFromString(LinesFileDto.serializer(), text).lines.mapNotNull { dto ->
        val mode = runCatching { TransportMode.valueOf(dto.mode) }.getOrNull() ?: return@mapNotNull null
        TransitLine(
            line = Line(dto.name, mode, color = dto.color.toArgb(), textColor = dto.textColor.toArgb()),
            directions = dto.directions.map { d ->
                LineDirection(
                    headsign = d.headsign,
                    stops = d.stops.map { LineStop(it.name, it.lat, it.lon) },
                    geometry = d.shape?.let { runCatching { decodePolyline(it, precision = 5) }.getOrNull() }.orEmpty(),
                )
            },
        )
    }

private fun String?.toArgb(): Long? =
    this?.removePrefix("#")?.takeIf { it.length == 6 }?.toLongOrNull(16)?.let { 0xFF000000 or it }
