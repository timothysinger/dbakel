package de.cologne.navigator.core.data

import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.network.TransitousApi
import javax.inject.Inject

interface StopRepository {
    suspend fun search(query: String): List<Stop>
    suspend fun nearby(point: GeoPoint): List<Stop>
}

internal class TransitousStopRepository @Inject constructor(
    private val api: TransitousApi,
) : StopRepository {
    override suspend fun search(query: String) = api.searchStops(query)
    override suspend fun nearby(point: GeoPoint) = api.nearbyStops(point)
}
