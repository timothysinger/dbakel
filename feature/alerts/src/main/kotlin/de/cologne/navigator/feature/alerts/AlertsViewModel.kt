package de.cologne.navigator.feature.alerts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cologne.navigator.core.data.AlertRepository
import de.cologne.navigator.core.model.ServiceAlert
import de.cologne.navigator.core.model.TransportMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Instant
import javax.inject.Inject

enum class AlertFilter { ALL, TRAM, BUS }

data class AlertsUiState(
    val alerts: List<ServiceAlert> = emptyList(),
    val filter: AlertFilter = AlertFilter.ALL,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val hasError: Boolean = false,
    val fetchedAt: Instant? = null,
) {
    val visible: List<ServiceAlert>
        get() = when (filter) {
            AlertFilter.ALL -> alerts
            AlertFilter.TRAM -> alerts.filter { a -> a.lines.any { it.mode == TransportMode.TRAM } }
            AlertFilter.BUS -> alerts.filter { a -> a.lines.any { it.mode == TransportMode.BUS } }
        }

    fun count(filter: AlertFilter) = copy(filter = filter).visible.size
}

@HiltViewModel
class AlertsViewModel @Inject constructor(
    private val repository: AlertRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(AlertsUiState())
    val state: StateFlow<AlertsUiState> = _state.asStateFlow()

    init {
        load(force = false)
    }

    fun refresh() = load(force = true)

    fun setFilter(filter: AlertFilter) = _state.update { it.copy(filter = filter) }

    private fun load(force: Boolean) {
        _state.update { it.copy(isRefreshing = force) }
        viewModelScope.launch {
            val result = runCatching { repository.alerts(forceRefresh = force) }
            _state.update { s ->
                result.fold(
                    onSuccess = { snap ->
                        s.copy(
                            // Bahnen vor Bussen, jeweils nach Liniennummer
                            alerts = snap.alerts.sortedWith(compareBy({ a -> a.lines.minOf { it.mode.ordinal } }, { a -> a.lines.first().name.padStart(4, '0') })),
                            fetchedAt = snap.fetchedAt,
                            isLoading = false,
                            isRefreshing = false,
                            hasError = false,
                        )
                    },
                    onFailure = { s.copy(isLoading = false, isRefreshing = false, hasError = true) },
                )
            }
        }
    }
}
