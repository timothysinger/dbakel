package de.cologne.navigator.core.ui.component

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Abschnittsüberschrift in Listen; für TalkBack als Überschrift markiert (Sprung per Überschriften-Navigation). */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .semantics { heading() }
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 10.dp),
    )
}
