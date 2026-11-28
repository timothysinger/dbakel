package de.cologne.navigator.core.data

import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.network.TransitousApi
import javax.inject.Inject

interface PlaceRepository {
    /** Haltestellen, Adressen und Orte zu einem Suchtext. */
    suspend fun search(query: String): List<Place>
}

internal class TransitousPlaceRepository @Inject constructor(
    private val api: TransitousApi,
) : PlaceRepository {
    override suspend fun search(query: String) = api.searchPlaces(query)
}
