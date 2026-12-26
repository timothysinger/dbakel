package de.cologne.navigator.feature.journey.results

import androidx.compose.material3.FilledTonalButton
import de.cologne.navigator.core.model.JourneyQuery
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.filled.SearchOff
import de.cologne.navigator.core.ui.component.LocalIsOnline
import de.cologne.navigator.core.ui.component.StatusMessage
import de.cologne.navigator.core.ui.component.ErrorMessage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cologne.navigator.core.ui.format.formatDayAndTime
import de.cologne.navigator.feature.journey.search.NameDialog
import kotlinx.datetime.Clock

@Composable
fun JourneyResultsScreen(
    onBack: () -> Unit,
    /** Alle Verbindungen der Liste (IDs) und die Stelle der angetippten. */
    onOpenJourney: (List<String>, Int) -> Unit,
    /** „Suche anpassen“: Suchmaske im Tab „Route“ mit dieser Suche vorausgefüllt. */
    onEditSearch: (JourneyQuery) -> Unit = {},
    viewModel: JourneyResultsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val shownJourneyId by viewModel.shownJourneyId.collectAsStateWithLifecycle()
    JourneyResultsContent(
        state = state,
        shownJourneyId = shownJourneyId,
        onShownJourneyHandled = viewModel::consumeShownJourney,
        onBack = onBack,
        onOpenJourney = onOpenJourney,
        onRefresh = { viewModel.load(userInitiated = true) },
        onEarlier = viewModel::loadEarlier,
        onLater = viewModel::loadLater,
        onSave = viewModel::save,
        onUnsave = viewModel::unsave,
        onEditSearch = { onEditSearch(state.query) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun JourneyResultsContent(
    state: JourneyResultsUiState,
    onBack: () -> Unit,
    onOpenJourney: (List<String>, Int) -> Unit,
    onRefresh: () -> Unit,
    onEarlier: () -> Unit,
    onLater: () -> Unit,
    onSave: (String) -> Unit,
    onUnsave: () -> Unit,
    onEditSearch: () -> Unit = {},
    /** Zuletzt in den Details gezeigte Verbindung: Die Liste scrollt dorthin, falls sie nicht zu sehen ist. */
    shownJourneyId: String? = null,
    onShownJourneyHandled: () -> Unit = {},
) {
    var showSaveDialog by remember { mutableStateOf(false) }
    val query = state.query
    val listState = rememberLazyListState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("${query.from.name} → ${query.to.name}", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                        val time = query.time
                        Text(
                            when {
                                time == null -> "Ab jetzt"
                                query.arriveBy -> "Ankunft " + formatDayAndTime(time, Clock.System.now())
                                else -> "Abfahrt " + formatDayAndTime(time, Clock.System.now())
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") } },
                actions = {
                    IconButton(onClick = onEditSearch, modifier = Modifier.testTag("editSearch")) {
                        Icon(Icons.Default.Tune, contentDescription = "Suche anpassen")
                    }
                    if (state.savedSearchId != null) {
                        IconButton(onClick = onUnsave) {
                            Icon(Icons.Default.Star, contentDescription = "Gespeicherte Suche entfernen", tint = MaterialTheme.colorScheme.primary)
                        }
                    } else {
                        IconButton(onClick = { showSaveDialog = true }) { Icon(Icons.Default.StarBorder, contentDescription = "Suche speichern") }
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            when {
                state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                state.journeys.isEmpty() -> LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        if (state.hasError) {
                            ErrorMessage("Die Verbindungen konnten nicht geladen werden.", onRetry = onRefresh)
                        } else {
                            StatusMessage(
                                "Keine Verbindung gefunden",
                                detail = "Vielleicht helfen andere Optionen, z. B. mehr Fußweg oder weitere Verkehrsmittel.",
                                icon = Icons.Default.SearchOff,
                            )
                        }
                    }
                }
                else -> {
                    LaunchedEffect(shownJourneyId) {
                        val id = shownJourneyId ?: return@LaunchedEffect
                        val index = state.journeys.indexOfFirst { it.id == id }
                        if (index >= 0) {
                            val item = index + if (state.earlierCursor != null) 1 else 0
                            // Erst nach dem ersten Layout lässt sich prüfen, ob die Karte schon ganz zu sehen ist
                            snapshotFlow { listState.layoutInfo }.first { it.totalItemsCount > 0 }
                            if (!listState.isFullyVisible(item)) listState.scrollToItem(item)
                        }
                        onShownJourneyHandled()
                    }
                    JourneyList(state, listState, onOpenJourney, onEarlier, onLater)
                }
            }
        }
    }

    if (showSaveDialog) {
        NameDialog(
            title = "Suche speichern",
            initial = state.suggestedName,
            onConfirm = { onSave(it); showSaveDialog = false },
            onDismiss = { showSaveDialog = false },
        )
    }
}

private fun LazyListState.isFullyVisible(index: Int): Boolean {
    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return false
    return item.offset >= info.viewportStartOffset && item.offset + item.size <= info.viewportEndOffset
}

@Composable
private fun JourneyList(
    state: JourneyResultsUiState,
    listState: LazyListState,
    onOpenJourney: (List<String>, Int) -> Unit,
    onEarlier: () -> Unit,
    onLater: () -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize().testTag("journeyList"),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (state.earlierCursor != null) {
            item { PagingButton("Früher", state.loadingEarlier, onEarlier) }
        }
        itemsIndexed(state.journeys, key = { _, it -> it.id }) { index, journey ->
            JourneyCard(journey, onClick = { onOpenJourney(state.journeys.map { it.id }, index) })
        }
        if (state.pagingError) {
            item {
                Text(
                    if (LocalIsOnline.current) "Weitere Verbindungen konnten nicht geladen werden. Bitte noch einmal tippen."
                    else "Keine Internetverbindung. Weitere Verbindungen können nicht geladen werden.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        if (state.laterCursor != null) {
            item { PagingButton("Später", state.loadingLater, onLater) }
        }
    }
}

@Composable
private fun PagingButton(label: String, loading: Boolean, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, enabled = !loading, modifier = Modifier.fillMaxWidth().testTag("paging:$label")) {
        if (loading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp) else Text(label)
    }
}
