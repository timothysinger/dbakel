package de.cologne.navigator.navigation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import de.cologne.navigator.core.ui.theme.isDarkScheme

/**
 * Farbe der Symbole in Status- und Navigationsleiste passend zum Design der App (nicht zu dem des Systems).
 * [darkHeader]: Oben steht eine dunkle Fläche (violetter Kopf des Startscreens), Symbole dort also immer hell.
 */
@Composable
internal fun SystemBarIcons(darkHeader: Boolean) {
    val view = LocalView.current
    val dark = isDarkScheme()
    SideEffect {
        val window = view.context.findActivity()?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark && !darkHeader
            isAppearanceLightNavigationBars = !dark
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
