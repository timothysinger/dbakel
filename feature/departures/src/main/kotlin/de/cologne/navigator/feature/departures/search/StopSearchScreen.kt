package de.cologne.navigator.feature.departures.search

import androidx.compose.runtime.getValue
import de.cologne.navigator.core.ui.component.StatusMessage
import de.cologne.navigator.core.ui.component.ErrorMessage
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.cologne.navigator.core.model.Stop
import de.cologne.navigator.core.model.TransportMode
import de.cologne.navigator.core.ui.component.SectionHeader
import de.cologne.navigator.core.ui.component.icon
import de.cologne.navigator.core.ui.component.label
import de.cologne.navigator.core.ui.format.formatDistance

@Composable
fun StopSearchScreen(
    onOpenStop: (Stop) -> Unit,
    /** Haltestelle auf der Karte wählen. */
    onPickOnMap: () -> Unit,
    viewModel: StopSearchViewModel = hiltViewModel(),
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val search by viewModel.search.collectAsStateWithLifecycle()
    val favorites by viewModel.favoriteStops.collectAsStateWithLifecycle()
    val nearby by viewModel.nearby.collectAsStateWithLifecycle()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { viewModel.loadNearby() }

    StopSearchContent(
        query = query,
        search = search,
        favorites = favorites,
        nearby = nearby,
        onQueryChange = viewModel::onQueryChange,
        onOpenStop = { stop ->
            viewModel.remember(stop)
            onOpenStop(stop)
        },
        onRequestLocation = {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        },
        onRefreshNearby = viewModel::loadNearby,
        onRetrySearch = viewModel::retrySearch,
        onPickOnMap = onPickOnMap,
    )
}

@Composable
internal fun StopSearchContent(
    query: String,
    search: SearchState,
    favorites: List<Stop>,
    nearby: NearbyState,
    onQueryChange: (String) -> Unit,
    onOpenStop: (Stop) -> Unit,
    onRequestLocation: () -> Unit,
    onRefreshNearby: () -> Unit,
    modifier: Modifier = Modifier,
    onRetrySearch: () -> Unit = {},
    onPickOnMap: () -> Unit = {},
) {
    Column(modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .testTag("stopSearchField"),
            placeholder = { Text("Haltestelle suchen") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                Row {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Suche löschen")
                        }
                    }
                    IconButton(onClick = onPickOnMap, modifier = Modifier.testTag("pickStopOnMap")) {
                        Icon(Icons.Default.Map, contentDescription = "Auf der Karte wählen")
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        )

        LazyColumn(Modifier.fillMaxSize()) {
            when (search) {
                SearchState.Idle -> {
                    favoritesSection(favorites, onOpenStop)
                    nearbySection(nearby, onOpenStop, onRequestLocation, onRefreshNearby)
                }
                SearchState.Loading -> item { CenteredProgress() }
                SearchState.Error -> item {
                    ErrorMessage("Die Haltestellensuche hat nicht geantwortet.", onRetry = onRetrySearch)
                }
                is SearchState.Results -> {
                    if (search.stops.isEmpty()) {
                        item { StatusMessage("Keine Haltestelle gefunden", detail = "Bitte den Namen anders schreiben, z. B. „Neumarkt“ statt „Neum.“.") }
                    }
                    items(search.stops, key = { it.id }) { stop ->
                        StopRow(stop = stop, onClick = { onOpenStop(stop) })
                    }
                }
            }
        }
    }
}

private fun LazyListScope.favoritesSection(favorites: List<Stop>, onOpenStop: (Stop) -> Unit) {
    if (favorites.isEmpty()) return
    item { SectionHeader("Favoriten") }
    items(favorites, key = { "fav-" + it.id }) { stop ->
        StopRow(
            stop = stop,
            onClick = { onOpenStop(stop) },
            leading = { Icon(Icons.Default.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        )
    }
}

private fun LazyListScope.nearbySection(
    nearby: NearbyState,
    onOpenStop: (Stop) -> Unit,
    onRequestLocation: () -> Unit,
    onRefresh: () -> Unit,
) {
    item { SectionHeader("In der Nähe") }
    when (nearby) {
        NearbyState.NoPermission -> item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Mit deinem Standort zeigt die App die nächsten Haltestellen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = onRequestLocation) {
                    Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Standort verwenden", Modifier.padding(start = 8.dp))
                }
            }
        }
        NearbyState.Loading -> item { CenteredProgress() }
        NearbyState.Unavailable -> item {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Standort oder Daten gerade nicht verfügbar.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onRefresh) { Text("Erneut") }
            }
        }
        is NearbyState.Loaded -> items(nearby.stops, key = { "near-" + it.stop.id }) { item ->
            StopRow(
                stop = item.stop,
                onClick = { onOpenStop(item.stop) },
                trailing = { Text(formatDistance(item.distanceMeters), style = MaterialTheme.typography.labelMedium) },
            )
        }
    }
}

@Composable
private fun StopRow(
    stop: Stop,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    ListItem(
        headlineContent = { Text(stop.name) },
        supportingContent = if (stop.modes.isEmpty()) null else {
            { ModeIcons(stop.modes) }
        },
        leadingContent = leading,
        trailingContent = trailing,
        modifier = Modifier.clickable(onClick = onClick).testTag("stop:${stop.name}"),
    )
    HorizontalDivider(Modifier.padding(start = 16.dp))
}

@Composable
private fun ModeIcons(modes: Set<TransportMode>) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        modes.sortedBy { it.ordinal }.forEach { mode ->
            Icon(
                mode.icon,
                contentDescription = mode.label,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun InfoText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(16.dp),
    )
}

@Composable
private fun CenteredProgress() {
    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(32.dp))
    }
}

