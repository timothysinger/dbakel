package de.cologne.navigator.core.data

import de.cologne.navigator.core.model.ServiceAlert
import de.cologne.navigator.core.network.KvbAlertsClient
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

data class AlertsSnapshot(
    val alerts: List<ServiceAlert>,
    val fetchedAt: Instant,
)

interface AlertRepository {
    /** Aktuelle Meldungen; aus dem Zwischenspeicher, wenn jünger als 5 Minuten und nicht [forceRefresh]. */
    suspend fun alerts(forceRefresh: Boolean = false): AlertsSnapshot

    /** Meldungen zu einer Linie der Linienübersicht (ID wie `TRAM:18`). */
    suspend fun alertsFor(lineId: String): List<ServiceAlert>
}

@Singleton
internal class DefaultAlertRepository @Inject constructor(
    private val kvb: KvbAlertsClient,
    private val lines: LineRepository,
    private val clock: Clock,
) : AlertRepository {

    private val mutex = Mutex()
    private var cached: AlertsSnapshot? = null

    override suspend fun alerts(forceRefresh: Boolean): AlertsSnapshot = mutex.withLock {
        val now = clock.now()
        cached?.takeIf { !forceRefresh && now - it.fetchedAt < CACHE_TIME }?.let { return it }
        val colors = runCatching { lines.lines() }.getOrDefault(emptyList()).associateBy { it.id }
        val fresh = kvb.alerts().map { alert ->
            // Farben aus der Linienübersicht übernehmen, damit die Linienboxen wie überall aussehen
            alert.copy(lines = alert.lines.map { l -> colors["${l.mode}:${l.name}"]?.line ?: l })
        }
        AlertsSnapshot(fresh, now).also { cached = it }
    }

    override suspend fun alertsFor(lineId: String): List<ServiceAlert> =
        alerts().alerts.filter { a -> a.lines.any { "${it.mode}:${it.name}" == lineId } }

    private companion object {
        val CACHE_TIME = 5.minutes
    }
}
