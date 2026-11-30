package de.cologne.navigator.core.data

import kotlinx.datetime.Instant
import de.cologne.navigator.core.model.Departure
import de.cologne.navigator.core.network.TransitousApi
import javax.inject.Inject

interface DepartureRepository {
    /** Abfahrten ab jetzt bzw. ab [time]. */
    suspend fun departures(stopId: String, time: Instant? = null): List<Departure>
}

internal class TransitousDepartureRepository @Inject constructor(
    private val api: TransitousApi,
) : DepartureRepository {
    override suspend fun departures(stopId: String, time: Instant?) = api.departures(stopId, time = time)
}
