package de.cologne.navigator.core.network.dto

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
    val departure: String? = null,
    val scheduledDeparture: String? = null,
    val track: String? = null,
    val scheduledTrack: String? = null,
    val cancelled: Boolean = false,
)
