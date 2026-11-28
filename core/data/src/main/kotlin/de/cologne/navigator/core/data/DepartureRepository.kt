package de.cologne.navigator.core.data

import de.cologne.navigator.core.model.Departure
import de.cologne.navigator.core.network.TransitousApi
import javax.inject.Inject

interface DepartureRepository {
    suspend fun departures(stopId: String): List<Departure>
}

internal class TransitousDepartureRepository @Inject constructor(
    private val api: TransitousApi,
) : DepartureRepository {
    override suspend fun departures(stopId: String) = api.departures(stopId)
}
