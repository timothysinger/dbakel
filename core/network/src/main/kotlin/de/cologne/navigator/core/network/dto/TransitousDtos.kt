package de.cologne.navigator.core.network.dto

import de.cologne.navigator.core.model.GeoPoint
import kotlinx.serialization.Serializable

/** Treffer aus `/api/v1/geocode` und `/api/v1/reverse-geocode`. */
@Serializable
internal data class MatchDto(
    val type: String,
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val modes: List<String> = emptyList(),
    val areas: List<AreaDto> = emptyList(),
    val houseNumber: String? = null,
)

@Serializable
internal data class AreaDto(
    val name: String,
    val adminLevel: Double,
    val default: Boolean = false,
)

/** Antwort von `/api/v5/stoptimes`. */
@Serializable
internal data class StopTimesResponseDto(
    val stopTimes: List<StopTimeDto> = emptyList(),
)

@Serializable
internal data class StopTimeDto(
    val place: PlaceDto,
    val mode: String,
    val realTime: Boolean = false,
    val headsign: String = "",
    val tripId: String,
    val routeShortName: String? = null,
    val displayName: String? = null,
    val routeColor: String? = null,
    val routeTextColor: String? = null,
    val cancelled: Boolean = false,
    val tripCancelled: Boolean = false,
)

@Serializable
internal data class PlaceDto(
    val name: String,
    val lat: Double? = null,
    val lon: Double? = null,
    val departure: String? = null,
    val scheduledDeparture: String? = null,
    val track: String? = null,
    val scheduledTrack: String? = null,
    val cancelled: Boolean = false,
) {
    val location: GeoPoint? get() = if (lat != null && lon != null) GeoPoint(lat, lon) else null
}

/** Antwort von `/api/v5/plan`. */
@Serializable
internal data class PlanResponseDto(
    val itineraries: List<ItineraryDto> = emptyList(),
    val direct: List<ItineraryDto> = emptyList(),
    val previousPageCursor: String? = null,
    val nextPageCursor: String? = null,
)

@Serializable
internal data class ItineraryDto(
    val id: String? = null,
    val startTime: String,
    val endTime: String,
    val legs: List<LegDto>,
)

@Serializable
internal data class LegDto(
    val mode: String,
    val from: LegPlaceDto,
    val to: LegPlaceDto,
    val startTime: String,
    val endTime: String,
    val scheduledStartTime: String? = null,
    val scheduledEndTime: String? = null,
    val realTime: Boolean = false,
    val distance: Double? = null,
    val headsign: String? = null,
    val tripId: String? = null,
    val routeShortName: String? = null,
    val displayName: String? = null,
    val routeColor: String? = null,
    val routeTextColor: String? = null,
    val cancelled: Boolean = false,
    val legGeometry: GeometryDto? = null,
    val intermediateStops: List<LegPlaceDto> = emptyList(),
)

@Serializable
internal data class LegPlaceDto(
    val name: String,
    val stopId: String? = null,
    val lat: Double,
    val lon: Double,
    val arrival: String? = null,
    val departure: String? = null,
    val scheduledArrival: String? = null,
    val scheduledDeparture: String? = null,
    val track: String? = null,
    val scheduledTrack: String? = null,
    val cancelled: Boolean = false,
)

@Serializable
internal data class GeometryDto(
    val points: String,
    val precision: Int = 6,
)
