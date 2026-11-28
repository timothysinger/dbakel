package de.cologne.navigator.feature.journey

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import de.cologne.navigator.core.model.JourneyQuery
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

fun NavGraphBuilder.journeyScreen(onSearch: (JourneyQuery) -> Unit) {
    composable<JourneyRoute> { JourneySearchScreen(onSearch = onSearch) }
}

fun NavGraphBuilder.journeyResultsScreen(onBack: () -> Unit, onOpenJourney: (String) -> Unit) {
    composable<JourneyResultsRoute> { JourneyResultsScreen(onBack = onBack, onOpenJourney = onOpenJourney) }
}

fun NavGraphBuilder.journeyDetailScreen(onBack: () -> Unit) {
    composable<JourneyDetailRoute> { JourneyDetailScreen(onBack = onBack) }
}
