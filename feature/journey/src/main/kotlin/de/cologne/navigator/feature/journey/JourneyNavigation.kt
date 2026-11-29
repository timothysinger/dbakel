package de.cologne.navigator.feature.journey

import androidx.compose.runtime.remember
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.JourneyQuery
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.feature.journey.detail.JourneyDetailScreen
import de.cologne.navigator.feature.journey.results.JourneyResultsScreen
import de.cologne.navigator.feature.journey.search.JourneySearchScreen
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Suchmaske, Einstieg in den Bereich „Verbindung“. */
@Serializable
data object JourneyRoute

/** Ergebnisliste; die Suche steckt als JSON im Argument. */
@Serializable
data class JourneyResultsRoute(val queryJson: String) {
    constructor(query: JourneyQuery) : this(RouteJson.encodeToString(JourneyQuery.serializer(), query))
}

@Serializable
data class JourneyDetailRoute(val journeyId: String)

internal val RouteJson = Json { ignoreUnknownKeys = true }

/** Liest die Suche aus den Navigationsargumenten (ohne `toRoute()`, damit ViewModels JVM-testbar bleiben). */
internal fun SavedStateHandle.journeyQuery(): JourneyQuery =
    RouteJson.decodeFromString(JourneyQuery.serializer(), checkNotNull(get<String>("queryJson")))

internal fun SavedStateHandle.journeyId(): String = checkNotNull(get<String>("journeyId"))

/** Schlüssel im `savedStateHandle` des Eintrags [JourneyRoute] für die Schnellsuche vom Startscreen. */
private const val QUICK_DESTINATION = "quickDestination"

/** Übergabe der Schnellsuche: Ziel und, falls schon bekannt, der Standort als Start. */
@Serializable
data class QuickSearchRequest(val destination: Place, val origin: GeoPoint? = null)

/**
 * Schnellsuche vom Startscreen („Wohin?“): Der Tab „Route“ übernimmt [destination] als Ziel, setzt den aktuellen
 * Standort als Start ([origin], wenn schon ermittelt) und sucht sofort. Auf dem gerade geöffneten Eintrag
 * [JourneyRoute] aufrufen.
 */
fun NavBackStackEntry.setQuickDestination(destination: Place, origin: GeoPoint? = null) {
    savedStateHandle[QUICK_DESTINATION] = RouteJson.encodeToString(QuickSearchRequest.serializer(), QuickSearchRequest(destination, origin))
}

fun NavGraphBuilder.journeyScreen(onSearch: (JourneyQuery) -> Unit) {
    composable<JourneyRoute> { entry ->
        val quick = remember {
            entry.savedStateHandle.remove<String>(QUICK_DESTINATION)
                ?.let { runCatching { RouteJson.decodeFromString(QuickSearchRequest.serializer(), it) }.getOrNull() }
        }
        JourneySearchScreen(onSearch = onSearch, quickSearch = quick)
    }
}

fun NavGraphBuilder.journeyResultsScreen(onBack: () -> Unit, onOpenJourney: (String) -> Unit) {
    composable<JourneyResultsRoute> { JourneyResultsScreen(onBack = onBack, onOpenJourney = onOpenJourney) }
}

fun NavGraphBuilder.journeyDetailScreen(onBack: () -> Unit) {
    composable<JourneyDetailRoute> { JourneyDetailScreen(onBack = onBack) }
}
