package de.cologne.navigator.core.network

import de.cologne.navigator.core.model.Departure
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.network.dto.MatchDto
import de.cologne.navigator.core.network.dto.StopTimesResponseDto
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.datetime.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Zugriff auf das Transitous-API (MOTIS 2). */
@Singleton
class TransitousApi @Inject constructor(private val client: HttpClient) {

    /** Haltestellen zu einem Suchtext, gewichtet zugunsten von [near]. */
    suspend fun searchStops(query: String, near: GeoPoint = GeoPoint.COLOGNE_CENTER): List<Stop> =
        client.get("api/v1/geocode") {
            parameter("text", query)
            parameter("type", "STOP")
            parameter("place", "${near.lat},${near.lon}")
            parameter("placeBias", 5)
            parameter("language", "de")
        }.body<List<MatchDto>>()
            .filter { it.type == "STOP" }
            .map { it.toStop() }
            .distinctByName()

    /** Haltestellen in der Nähe eines Punkts, nächstgelegene zuerst. */
    suspend fun nearbyStops(point: GeoPoint): List<Stop> =
        client.get("api/v1/reverse-geocode") {
            parameter("place", "${point.lat},${point.lon}")
            parameter("type", "STOP")
        }.body<List<MatchDto>>()
            .map { it.toStop() }
            .distinctByName()

    /** Nächste Abfahrten an einer Haltestelle ab [time] (Standard: jetzt). */
    suspend fun departures(stopId: String, count: Int = 40, time: Instant? = null): List<Departure> =
        client.get("api/v5/stoptimes") {
            parameter("stopId", stopId)
            parameter("n", count)
            time?.let { parameter("time", it.toString()) }
        }.body<StopTimesResponseDto>()
            .stopTimes
            .mapNotNull { it.toDepartureOrNull() }
            .sortedBy { it.estimatedTime }
}

/**
 * Transitous liefert eine Haltestelle teils mehrfach (pro Steig oder aus mehreren Datenquellen).
 * Behalten wird pro Name der erste Treffer, bevorzugt mit DELFI-ID.
 */
internal fun List<Stop>.distinctByName(): List<Stop> =
    groupBy { it.name }
        .map { (_, stops) ->
            val best = stops.firstOrNull { it.id.startsWith("de-DELFI") } ?: stops.first()
            best.copy(modes = stops.flatMap { it.modes }.toSet())
        }
        .sortedBy { stop -> indexOfFirst { it.name == stop.name } }
