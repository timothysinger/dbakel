package de.cologne.navigator.core.network

import de.cologne.navigator.core.model.Departure
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.JourneyPage
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.core.model.location
import de.cologne.navigator.core.model.JourneyQuery
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.network.dto.MatchDto
import de.cologne.navigator.core.network.dto.ItineraryDto
import de.cologne.navigator.core.network.dto.PlanResponseDto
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

    /** Orte (Haltestellen, Adressen, Orte von Interesse) zu einem Suchtext. */
    suspend fun searchPlaces(query: String, near: GeoPoint = GeoPoint.COLOGNE_CENTER): List<Place> =
        client.get("api/v1/geocode") {
            parameter("text", query)
            parameter("place", "${near.lat},${near.lon}")
            parameter("placeBias", 5)
            parameter("language", "de")
        }.body<List<MatchDto>>()
            .mapNotNull { it.toPlace() }
            .distinctBy { listOf(it.kind, it.name, it.area) }
            .withoutForeignDuplicates()

    /**
     * Verbindungen suchen. Mit [cursor] (aus [JourneyPage.earlierCursor] bzw. [JourneyPage.laterCursor])
     * wird zur früheren bzw. späteren Seite geblättert; Zeit und Richtung stecken dann im Cursor.
     */
    suspend fun plan(query: JourneyQuery, cursor: String? = null): JourneyPage =
        client.get("api/v5/plan") {
            parameter("fromPlace", query.from.apiValue)
            parameter("toPlace", query.to.apiValue)
            query.time?.let { parameter("time", it.toString()) }
            if (query.arriveBy) parameter("arriveBy", true)
            val modes = query.options.modes.flatMap { it.apiModes() }
            if (modes.isNotEmpty()) parameter("transitModes", modes.joinToString(","))
            query.options.maxWalkMinutes?.let {
                parameter("maxPreTransitTime", it * 60)
                parameter("maxPostTransitTime", it * 60)
            }
            if (query.options.wheelchairAccessible) parameter("pedestrianProfile", "WHEELCHAIR")
            cursor?.let { parameter("pageCursor", it) }
        }.body<PlanResponseDto>().toJourneyPage()

    /** Verlauf einer Fahrt mit allen Halten, Echtzeit und Streckengeometrie; `null` wenn unbekannt. */
    suspend fun trip(tripId: String): Leg.Transit? =
        client.get("api/v5/trip") { parameter("tripId", tripId) }
            .body<ItineraryDto>()
            .legs
            .map { it.toLeg() }
            .filterIsInstance<Leg.Transit>()
            .firstOrNull()

    /**
     * Ordnet einer Haltestelle aus dem Fahrplan (Name und Lage) die Transitous-Haltestelle zu:
     * gleichnamig in der Nähe, sonst die nächste innerhalb von [maxDistanceMeters].
     */
    suspend fun resolveStop(name: String, point: GeoPoint, maxDistanceMeters: Double = 300.0): Stop? {
        val candidates = nearbyStops(point)
        return candidates.firstOrNull { it.name == name }
            ?: candidates.minByOrNull { it.location.distanceTo(point) }?.takeIf { it.location.distanceTo(point) <= maxDistanceMeters }
    }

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

/**
 * Transitous mischt Daten mehrerer Länder; Köln Ehrenfeld gibt es z. B. zusätzlich als „KOLN-EHRENFELD“
 * aus den belgischen Daten. Haltestellen ohne DELFI-ID fallen weg, wenn eine DELFI-Haltestelle in der Nähe liegt.
 */
internal fun List<Place>.withoutForeignDuplicates(radiusMeters: Double = 150.0): List<Place> {
    val german = filter { it.kind == Place.Kind.STOP && it.stopId?.startsWith("de-") == true }
    return filterNot { place ->
        place.kind == Place.Kind.STOP && place.stopId?.startsWith("de-") != true &&
            german.any { it.location.distanceTo(place.location) < radiusMeters }
    }
}
