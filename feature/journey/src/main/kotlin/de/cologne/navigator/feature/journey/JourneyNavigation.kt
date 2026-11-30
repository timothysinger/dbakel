package de.cologne.navigator.feature.journey

import androidx.navigation.NavBackStackEntry
import androidx.compose.runtime.remember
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

/** Schlüssel im `savedStateHandle` von [JourneyRoute]: Suche, mit der das Formular gefüllt wird (JSON). */
private const val PREFILL_QUERY = "prefillQuery"

/** Auf dem gerade geöffneten Eintrag [JourneyRoute] aufrufen: Das Formular übernimmt Start, Ziel, Zeit und Optionen. */
fun NavBackStackEntry.setJourneyPrefill(query: JourneyQuery) {
    savedStateHandle[PREFILL_QUERY] = RouteJson.encodeToString(JourneyQuery.serializer(), query)
}

fun NavGraphBuilder.journeyScreen(onSearch: (JourneyQuery) -> Unit) {
    composable<JourneyRoute> { entry ->
        val prefill = remember {
            entry.savedStateHandle.remove<String>(PREFILL_QUERY)
                ?.let { runCatching { RouteJson.decodeFromString(JourneyQuery.serializer(), it) }.getOrNull() }
        }
        JourneySearchScreen(onSearch = onSearch, prefill = prefill)
    }
}

fun NavGraphBuilder.journeyResultsScreen(
    onBack: () -> Unit,
    onOpenJourney: (String) -> Unit,
    onEditSearch: (JourneyQuery) -> Unit,
) {
    composable<JourneyResultsRoute> {
        JourneyResultsScreen(onBack = onBack, onOpenJourney = onOpenJourney, onEditSearch = onEditSearch)
    }
}

fun NavGraphBuilder.journeyDetailScreen(onBack: () -> Unit) {
    composable<JourneyDetailRoute> { JourneyDetailScreen(onBack = onBack) }
}
