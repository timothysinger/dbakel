package de.cologne.navigator.core.ui.component

import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** `false`, solange das Gerät kein Internet hat. Die App setzt den Wert aus dem `NetworkMonitor`. */
val LocalIsOnline = compositionLocalOf { true }

/**
 * Hinweis, wenn Daten nicht geladen werden konnten: ohne Internet „Keine Internetverbindung“,
 * sonst „[service] ist gerade nicht erreichbar“. [detail] erklärt, was fehlt; [onRetry] zeigt den Knopf „Erneut versuchen“.
 */
@Composable
fun ErrorMessage(
    detail: String,
    modifier: Modifier = Modifier,
    service: String = "Transitous",
    onRetry: (() -> Unit)? = null,
) {
    val online = LocalIsOnline.current
    StatusMessage(
        title = if (online) "$service ist gerade nicht erreichbar" else "Keine Internetverbindung",
        detail = detail,
        icon = if (online) Icons.Default.CloudOff else Icons.Default.WifiOff,
        modifier = modifier.testTag("errorMessage"),
        actionLabel = onRetry?.let { "Erneut versuchen" },
        onAction = onRetry,
    )
}

/** Zentrierter Hinweis für leere oder fehlerhafte Zustände, optional mit Knopf. */
@Composable
fun StatusMessage(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 24.dp)
            // TalkBack liest den Hinweis vor, sobald er erscheint
            .semantics(mergeDescendants = false) { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) {
            Box(
                Modifier.size(72.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (detail != null) {
            Text(
                detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (actionLabel != null && onAction != null) {
            FilledTonalButton(onClick = onAction, modifier = Modifier.padding(top = 4.dp)) { Text(actionLabel) }
        }
    }
}
