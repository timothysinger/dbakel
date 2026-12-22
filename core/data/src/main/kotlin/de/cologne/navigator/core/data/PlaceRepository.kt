package de.cologne.navigator.core.data

import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.network.TransitousApi
import javax.inject.Inject

interface PlaceRepository {
    /** Haltestellen, Adressen und Orte zu einem Suchtext, gewichtet nach Standort und schon gewählten Orten. */
    suspend fun search(query: String): List<Place>

    /** Gewählten Ort merken, damit er in späteren Suchen weiter oben steht. */
    suspend fun remember(place: Place) {}
}

internal class TransitousPlaceRepository @Inject constructor(
    private val api: TransitousApi,
    private val origin: SearchOrigin,
    private val history: SearchHistory,
) : PlaceRepository {
    override suspend fun search(query: String) =
        rankByHistory(api.searchPlaces(query, origin.point()), history.known(), { it.stopId }, { it.name }, { it.location })

    override suspend fun remember(place: Place) = history.record(place)
}
