package de.cologne.navigator.feature.alerts

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cologne.navigator.core.model.ServiceAlert
import de.cologne.navigator.core.ui.component.AlertCard
import de.cologne.navigator.core.ui.format.toClock

@Composable
fun AlertsScreen(viewModel: AlertsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AlertsContent(state, viewModel::setFilter, viewModel::refresh)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AlertsContent(state: AlertsUiState, onFilter: (AlertFilter) -> Unit, onRefresh: () -> Unit) {
    PullToRefreshBox(state.isRefreshing, onRefresh, Modifier.fillMaxSize()) {
        if (state.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@PullToRefreshBox
        }
        LazyColumn(
            Modifier.fillMaxSize().testTag("alertList"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlertFilter.entries.forEach { f ->
                        FilterChip(
                            selected = state.filter == f,
                            onClick = { onFilter(f) },
                            label = {
                                Text(
                                    when (f) {
                                        AlertFilter.ALL -> "Alle"
                                        AlertFilter.TRAM -> "Bahn"
                                        AlertFilter.BUS -> "Bus"
                                    } + " (${state.count(f)})",
                                )
                            },
                            modifier = Modifier.testTag("alertFilter:$f"),
                        )
                    }
                }
            }
            if (state.hasError) {
                item {
                    Text(
                        "Meldungen der KVB konnten nicht geladen werden. Zum Aktualisieren nach unten ziehen.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else if (state.visible.isEmpty()) {
                item {
                    Text(
                        "Keine aktuellen Meldungen.",
                        Modifier.fillMaxWidth().padding(24.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.visible, key = { it.id }) { AlertCard(it) }
            item {
                Text(
                    "Quelle: KVB Betriebslage" + (state.fetchedAt?.let { " · Stand ${it.toClock()}" } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
