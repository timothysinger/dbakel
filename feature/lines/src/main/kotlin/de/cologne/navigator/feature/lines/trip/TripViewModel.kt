package de.cologne.navigator.feature.lines.trip

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cologne.navigator.core.data.LineRepository
import de.cologne.navigator.core.model.Leg
import de.cologne.navigator.feature.lines.tripId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TripUiState(
    val trip: Leg.Transit? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val hasError: Boolean = false,
    /** ID der Linie in der Linienübersicht, falls vorhanden (für „Linie ansehen“). */
    val lineId: String? = null,
)

@HiltViewModel
class TripViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: LineRepository,
) : ViewModel() {

    private val tripId = savedStateHandle.tripId()
    private val _state = MutableStateFlow(TripUiState())
    val state: StateFlow<TripUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh(userInitiated: Boolean = false) {
        _state.update { it.copy(isRefreshing = userInitiated) }
        viewModelScope.launch {
            val trip = runCatching { repository.trip(tripId) }.getOrNull()
            val lineId = trip?.let { t -> runCatching { repository.lines() }.getOrNull()?.firstOrNull { it.line.name == t.line.name && it.line.mode == t.line.mode }?.id }
            _state.update {
                if (trip == null) it.copy(isLoading = false, isRefreshing = false, hasError = true)
                else it.copy(trip = trip, isLoading = false, isRefreshing = false, hasError = false, lineId = lineId ?: it.lineId)
            }
        }
    }
}
