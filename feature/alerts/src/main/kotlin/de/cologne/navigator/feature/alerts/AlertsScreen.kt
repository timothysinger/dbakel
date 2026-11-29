package de.cologne.navigator.feature.alerts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
            item { DbAlertsLink() }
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

/** Meldungen der DB (S-Bahn, Regionalzüge) gibt es nicht als Daten; Link auf die NRW-Störungsauskunft. */
@Composable
private fun DbAlertsLink() {
    val uriHandler = LocalUriHandler.current
    OutlinedCard(
        onClick = { uriHandler.openUri(ZUGINFO_NRW_URL) },
        modifier = Modifier.fillMaxWidth().testTag("dbAlertsLink"),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("S-Bahn und Regionalzüge", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "Meldungen der DB auf zuginfo.nrw ansehen",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Im Browser öffnen")
        }
    }
}

internal const val ZUGINFO_NRW_URL = "https://www.zuginfo.nrw/"
