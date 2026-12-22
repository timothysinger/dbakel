package de.cologne.navigator.core.data

import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.location
import de.cologne.navigator.core.network.TransitousApi
import javax.inject.Inject

interface StopRepository {
    /** Haltestellen zum Suchtext, gewichtet nach Standort und schon gewählten Haltestellen. */
    suspend fun search(query: String): List<Stop>
    suspend fun nearby(point: GeoPoint): List<Stop>

    /** Gewählte Haltestelle merken, damit sie in späteren Suchen weiter oben steht. */
    suspend fun remember(stop: Stop) {}
}

internal class TransitousStopRepository @Inject constructor(
    private val api: TransitousApi,
    private val origin: SearchOrigin,
    private val history: SearchHistory,
) : StopRepository {
    override suspend fun search(query: String) =
        rankByHistory(api.searchStops(query, origin.point()), history.known(), { it.id }, { it.name }, { it.location })

    override suspend fun nearby(point: GeoPoint) = api.nearbyStops(point)

    override suspend fun remember(stop: Stop) =
        history.record(Place(name = stop.name, lat = stop.lat, lon = stop.lon, stopId = stop.id))
}
