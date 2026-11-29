package de.cologne.navigator.core.data

import de.cologne.navigator.core.model.Journey
import de.cologne.navigator.core.model.JourneyPage
import de.cologne.navigator.core.model.JourneyQuery
import de.cologne.navigator.core.network.TransitousApi
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

interface JourneyRepository {
    suspend fun search(query: JourneyQuery, cursor: String? = null): JourneyPage

    /** Zuletzt geladene Verbindung, z. B. für den Detail-Screen. */
    fun cached(journeyId: String): Journey?
}

@Singleton
internal class TransitousJourneyRepository @Inject constructor(
    private val api: TransitousApi,
) : JourneyRepository {

    private val cache = ConcurrentHashMap<String, Journey>()

    override suspend fun search(query: JourneyQuery, cursor: String?): JourneyPage =
        api.plan(query, cursor).also { page -> page.journeys.forEach { cache[it.id] = it } }

    override fun cached(journeyId: String): Journey? = cache[journeyId]
}
