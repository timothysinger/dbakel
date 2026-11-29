package de.cologne.navigator.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cologne.navigator.core.data.LineRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** IDs aller Linien der Linienübersicht, damit Linienboxen wissen, ob sie antippbar sind. */
@HiltViewModel
class KnownLinesViewModel @Inject constructor(repository: LineRepository) : ViewModel() {
    private val _ids = MutableStateFlow<Set<String>>(emptySet())
    val ids: StateFlow<Set<String>> = _ids.asStateFlow()

    init {
        viewModelScope.launch {
            _ids.value = runCatching { repository.lines().map { it.id }.toSet() }.getOrDefault(emptySet())
        }
    }
}
