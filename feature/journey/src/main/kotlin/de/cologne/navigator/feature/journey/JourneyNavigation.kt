package de.cologne.navigator.feature.journey

import androidx.navigation.NavBackStackEntry
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import de.cologne.navigator.core.model.JourneyQuery
import de.cologne.navigator.core.model.Place
import de.cologne.navigator.feature.journey.detail.JourneyDetailScreen
import de.cologne.navigator.feature.journey.results.JourneyResultsScreen
import de.cologne.navigator.feature.journey.search.JourneySearchScreen
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** Suchmaske, Einstieg in den Bereich „Verbindung“. */
@Serializable
data object JourneyRoute

/** Ergebnisliste; die Suche steckt als JSON im Argument. */
@Serializable
data class JourneyResultsRoute(val queryJson: String) {
    constructor(query: JourneyQuery) : this(RouteJson.encodeToString(JourneyQuery.serializer(), query))
}

/**
 * Detailseite einer Verbindung. Enthält alle Verbindungen der Ergebnisliste (IDs als JSON, in Listenreihenfolge),
 * damit man mit Wischen zwischen ihnen wechseln kann; [index] ist die angetippte.
 */
@Serializable
data class JourneyDetailRoute(val journeyIdsJson: String, val index: Int) {
    constructor(journeyIds: List<String>, index: Int) :
        this(RouteJson.encodeToString(ListSerializer(String.serializer()), journeyIds), index)
}

internal val RouteJson = Json { ignoreUnknownKeys = true }

/** Liest die Suche aus den Navigationsargumenten (ohne `toRoute()`, damit ViewModels JVM-testbar bleiben). */
internal fun SavedStateHandle.journeyQuery(): JourneyQuery =
    RouteJson.decodeFromString(JourneyQuery.serializer(), checkNotNull(get<String>("queryJson")))

internal fun SavedStateHandle.journeyIds(): List<String> =
    RouteJson.decodeFromString(ListSerializer(String.serializer()), checkNotNull(get<String>("journeyIdsJson")))

internal fun SavedStateHandle.journeyIndex(): Int = get<Int>("index") ?: 0

/** Schlüssel im `savedStateHandle` der Ergebnisliste: zuletzt in den Details gezeigte Verbindung (ID). */
internal const val SHOWN_JOURNEY = "shownJourneyId"

/**
 * Auf dem Eintrag der Ergebnisliste aufrufen, wenn die Detailseite eine andere Verbindung zeigt:
 * Zurück in der Liste wird zu dieser Verbindung gescrollt.
 */
fun NavBackStackEntry.setShownJourney(journeyId: String) {
    savedStateHandle[SHOWN_JOURNEY] = journeyId
}

/** Schlüssel im `savedStateHandle` von [JourneyRoute]: Suche, mit der das Formular gefüllt wird (JSON). */
private const val PREFILL_QUERY = "prefillQuery"

/** Auf dem gerade geöffneten Eintrag [JourneyRoute] aufrufen: Das Formular übernimmt Start, Ziel, Zeit und Optionen. */
fun NavBackStackEntry.setJourneyPrefill(query: JourneyQuery) {
    savedStateHandle[PREFILL_QUERY] = RouteJson.encodeToString(JourneyQuery.serializer(), query)
}

/** Schlüssel im `savedStateHandle` von [JourneyRoute]: auf der Karte gewählter Ort (JSON). */
private const val PICKED_PLACE = "pickedPlace"

/** Auf dem Eintrag [JourneyRoute] aufrufen: Das Feld, dessen Ortsauswahl offen ist, übernimmt [place]. */
fun NavBackStackEntry.setPickedPlace(place: Place) {
    savedStateHandle[PICKED_PLACE] = RouteJson.encodeToString(Place.serializer(), place)
}

fun NavGraphBuilder.journeyScreen(
    onSearch: (JourneyQuery) -> Unit,
    onConfigureHome: () -> Unit = {},
    /** Karte zur Ortsauswahl öffnen; `true` = Start, `false` = Ziel. */
    onPickOnMap: (Boolean) -> Unit = {},
) {
    composable<JourneyRoute> { entry ->
        val prefill = remember {
            entry.savedStateHandle.remove<String>(PREFILL_QUERY)
                ?.let { runCatching { RouteJson.decodeFromString(JourneyQuery.serializer(), it) }.getOrNull() }
        }
        val pickedJson by entry.savedStateHandle.getStateFlow<String?>(PICKED_PLACE, null).collectAsStateWithLifecycle()
        JourneySearchScreen(
            onSearch = onSearch,
            prefill = prefill,
            onConfigureHome = onConfigureHome,
            onPickOnMap = onPickOnMap,
            pickedPlace = pickedJson?.let { runCatching { RouteJson.decodeFromString(Place.serializer(), it) }.getOrNull() },
            onPickedConsumed = { entry.savedStateHandle[PICKED_PLACE] = null },
        )
    }
}

fun NavGraphBuilder.journeyResultsScreen(
    onBack: () -> Unit,
    /** Alle Verbindungen der Liste (IDs) und die Stelle der angetippten. */
    onOpenJourney: (List<String>, Int) -> Unit,
    onEditSearch: (JourneyQuery) -> Unit,
) {
    composable<JourneyResultsRoute> {
        JourneyResultsScreen(onBack = onBack, onOpenJourney = onOpenJourney, onEditSearch = onEditSearch)
    }
}

fun NavGraphBuilder.journeyDetailScreen(
    onBack: () -> Unit,
    /** Die Detailseite zeigt (nach Wischen) diese Verbindung. */
    onShowJourney: (String) -> Unit = {},
) {
    composable<JourneyDetailRoute> { JourneyDetailScreen(onBack = onBack, onShowJourney = onShowJourney) }
}
