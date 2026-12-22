package de.cologne.navigator.feature.settings

import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.PaddingValues
import de.cologne.navigator.core.ui.component.groupedItem
import de.cologne.navigator.core.ui.component.SectionHeader
import de.cologne.navigator.core.ui.component.SearchField
import de.cologne.navigator.core.ui.component.groupedListColors
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cologne.navigator.core.data.LineRepository
import de.cologne.navigator.core.data.SettingsRepository
import de.cologne.navigator.core.model.Region
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

/** Region der Linienübersicht wählen (Verbund oder Kreis ohne Verbund), nach Bundesland gruppiert. */
@Serializable
data object RegionPickerRoute

fun NavGraphBuilder.regionPickerScreen(onBack: () -> Unit, onPicked: () -> Unit) {
    composable<RegionPickerRoute> { RegionPickerScreen(onBack = onBack, onPicked = onPicked) }
}

data class RegionPickerState(
    val query: String = "",
    val selected: String = Region.DEFAULT_ID,
    /** Bundesland (Name) -> Regionen, gefiltert nach [query]. */
    val groups: List<Pair<String, List<Region>>> = emptyList(),
    val isLoading: Boolean = true,
)

@HiltViewModel
class RegionPickerViewModel @Inject constructor(
    private val lines: LineRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val regions = MutableStateFlow<List<Region>?>(null)

    val state: StateFlow<RegionPickerState> = combine(query, regions, settings.settings) { q, all, s ->
        if (all == null) return@combine RegionPickerState(q, s.region)
        RegionPickerState(q, s.region, groupRegions(all.filter { it.matches(q) }), isLoading = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RegionPickerState())

    init {
        viewModelScope.launch { regions.value = runCatching { lines.regions() }.getOrDefault(emptyList()) }
    }

    fun onQueryChange(text: String) {
        query.value = text
    }

    fun select(region: Region) = viewModelScope.launch { settings.setRegion(region.id) }
}

/** Nach Bundesland (alphabetisch), darin erst die Verbünde, dann Kreise ohne Verbund, jeweils nach Name. */
internal fun groupRegions(regions: List<Region>): List<Pair<String, List<Region>>> =
    regions.groupBy { Region.LANDS[it.land] ?: it.land }
        .toSortedMap()
        .map { (land, list) -> land to list.sortedWith(compareBy<Region>({ it.withoutAssociation }, { it.name })) }

private fun Region.matches(query: String): Boolean {
    val q = query.trim()
    return q.isEmpty() || name.contains(q, ignoreCase = true) || (Region.LANDS[land] ?: land).contains(q, ignoreCase = true)
}

@Composable
fun RegionPickerScreen(onBack: () -> Unit, onPicked: () -> Unit, viewModel: RegionPickerViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RegionPickerContent(state, viewModel::onQueryChange, onBack) { region ->
        viewModel.select(region)
        onPicked()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RegionPickerContent(
    state: RegionPickerState,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    onSelect: (Region) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Region") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Text(
                "Die Linienübersicht zeigt die Linien einer Region: eines Verkehrsverbunds oder eines Kreises ohne Verbund. " +
                    "Verbindungssuche und Abfahrten gelten überall.",
                Modifier.padding(horizontal = 20.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SearchField(
                value = state.query,
                onValueChange = onQueryChange,
                placeholder = "Verbund, Kreis oder Bundesland",
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp).testTag("regionSearch"),
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Default.Clear, contentDescription = "Suche löschen") }
                    }
                },
            )
            LazyColumn(Modifier.fillMaxSize().testTag("regionList"), contentPadding = PaddingValues(bottom = 24.dp)) {
                if (!state.isLoading && state.groups.isEmpty()) {
                    item { Text("Keine Region gefunden.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                state.groups.forEach { (land, regions) ->
                    item(key = "land-$land") {
                        SectionHeader(land)
                    }
                    itemsIndexed(regions, key = { _, it -> it.id }) { index, region ->
                        ListItem(
                            colors = groupedListColors(),
                            modifier = Modifier.groupedItem(index, regions.size).clickable { onSelect(region) }.testTag("region:${region.id}"),
                            headlineContent = { Text(region.name) },
                            supportingContent = {
                                Text((if (region.withoutAssociation) "ohne Verbund · " else "") + "${region.lineCount} Linien")
                            },
                            trailingContent = if (region.id == state.selected) {
                                { Icon(Icons.Default.Check, contentDescription = "gewählt", tint = MaterialTheme.colorScheme.primary) }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        }
    }
}
