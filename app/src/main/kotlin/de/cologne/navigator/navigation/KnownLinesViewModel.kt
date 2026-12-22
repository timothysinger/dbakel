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

/**
 * IDs aller Linien der Linienübersicht (gewählte Region), damit Linienboxen wissen, ob sie antippbar sind.
 * Gleichnamige Linien der Region (ID mit Ort) fehlen: eine Linienbox weiß nicht, welche gemeint ist.
 */
@HiltViewModel
class KnownLinesViewModel @Inject constructor(repository: LineRepository) : ViewModel() {
    private val _ids = MutableStateFlow<Set<String>>(emptySet())
    val ids: StateFlow<Set<String>> = _ids.asStateFlow()

    init {
        viewModelScope.launch {
            runCatching { repository.currentLines.collect { lines -> _ids.value = lines.map { it.id }.filter { '@' !in it }.toSet() } }
        }
    }
}
