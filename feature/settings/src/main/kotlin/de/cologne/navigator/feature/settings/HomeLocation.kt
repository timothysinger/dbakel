package de.cologne.navigator.feature.settings

import de.cologne.navigator.core.ui.component.PrimaryButton
import de.cologne.navigator.core.ui.theme.card
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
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
import de.cologne.navigator.core.data.LocationProvider
import de.cologne.navigator.core.data.LineRepository
import de.cologne.navigator.core.data.SettingsRepository
import de.cologne.navigator.core.map.RouteMap
import de.cologne.navigator.core.model.GeoPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

/** Ort „Home“ auf der Karte festlegen. */
@Serializable
data object HomeLocationRoute

fun NavGraphBuilder.homeLocationScreen(onBack: () -> Unit, onSaved: () -> Unit) {
    composable<HomeLocationRoute> { HomeLocationScreen(onBack = onBack, onSaved = onSaved) }
}

data class HomeLocationState(
    /** Ausgangspunkt der Karte: bisheriges Home, sonst der Standort; `null` = Mitte der Region ([regionCenter]). */
    val start: GeoPoint? = null,
    val regionCenter: GeoPoint? = null,
    val ready: Boolean = false,
    /** Gerade unter dem Pin in der Mitte. */
    val center: GeoPoint? = null,
    val hadHome: Boolean = false,
)

@HiltViewModel
class HomeLocationViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val location: LocationProvider,
    private val lines: LineRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(HomeLocationState())
    val state: StateFlow<HomeLocationState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val home = settings.settings.first().home
            val start = home ?: if (location.hasPermission()) runCatching { location.currentLocation() }.getOrNull() else null
            val regionCenter = runCatching { lines.currentRegion()?.center }.getOrNull()
            _state.update { it.copy(start = start, center = start ?: regionCenter, regionCenter = regionCenter, ready = true, hadHome = home != null) }
        }
    }

    fun onCenterChanged(point: GeoPoint) = _state.update { it.copy(center = point) }

    /** Ort unter dem Pin als Home speichern. */
    fun save(onDone: () -> Unit) = viewModelScope.launch {
        settings.setHome(_state.value.center ?: _state.value.regionCenter ?: GeoPoint.COLOGNE_CENTER)
        onDone()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeLocationScreen(onBack: () -> Unit, onSaved: () -> Unit, viewModel: HomeLocationViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.hadHome) "Home ändern" else "Home festlegen") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth().testTag("homeMap"), contentAlignment = Alignment.Center) {
                if (!state.ready) {
                    CircularProgressIndicator()
                } else {
                    RouteMap(
                        segments = emptyList(),
                        markers = emptyList(),
                        modifier = Modifier.fillMaxSize(),
                        // Einmal auf den Ausgangspunkt (Zoom 15), ohne einen auf die Mitte der Region
                        fitKey = Unit,
                        fitPoints = listOfNotNull(state.start),
                        defaultCenter = state.regionCenter,
                        onCameraIdle = viewModel::onCenterChanged,
                    )
                    // Fester Pin in der Mitte; die Spitze zeigt auf den gewählten Ort
                    Icon(
                        Icons.Default.Place,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(48.dp).offset(y = (-22).dp),
                    )
                }
            }
            Surface(color = MaterialTheme.colorScheme.card) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text(
                        "Karte verschieben, bis der Pin auf deinem Zuhause steht.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PrimaryButton(
                        onClick = { viewModel.save(onSaved) },
                        enabled = state.ready,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp).testTag("saveHome"),
                    ) { Text("Als Home speichern") }
                }
            }
        }
    }
}
