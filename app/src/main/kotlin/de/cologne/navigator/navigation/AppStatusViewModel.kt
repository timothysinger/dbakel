package de.cologne.navigator.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cologne.navigator.core.data.NetworkMonitor
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Zustand für die ganze App, z. B. ob Internet da ist. */
@HiltViewModel
class AppStatusViewModel @Inject constructor(network: NetworkMonitor) : ViewModel() {
    val isOnline: StateFlow<Boolean> = network.isOnline
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
}
