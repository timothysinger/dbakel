package de.cologne.navigator.core.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val LightColors = lightColorScheme(
    primary = BrandColors.Violet,
    onPrimary = BrandColors.OnViolet,
    primaryContainer = Color(0xFFE9E1FF),
    onPrimaryContainer = Color(0xFF3A2380),
    inversePrimary = Color(0xFFCDBDFF),
    secondary = Color(0xFF625B78),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3DAFA),
    onSecondaryContainer = Color(0xFF2C2152),
    tertiary = Color(0xFF7A5900),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE3A3),
    onTertiaryContainer = BrandColors.OnYellow,
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFFFE1DD),
    onErrorContainer = Color(0xFF6B1710),
    background = Color(0xFFF6F3FC),
    onBackground = Color(0xFF1D1A26),
    surface = Color(0xFFF6F3FC),
    onSurface = Color(0xFF1D1A26),
    surfaceVariant = Color(0xFFE8E2F3),
    onSurfaceVariant = Color(0xFF5E5871),
    surfaceTint = BrandColors.Violet,
    inverseSurface = Color(0xFF322E3D),
    inverseOnSurface = Color(0xFFF5F0FC),
    outline = Color(0xFF8A839C),
    outlineVariant = Color(0xFFDCD5EA),
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFDDD8E8),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAF8FE),
    surfaceContainer = Color(0xFFF0EBF9),
    surfaceContainerHigh = Color(0xFFF8F5FD),
    surfaceContainerHighest = Color(0xFFE6E0F1),
)

private val DarkColors = darkColorScheme(
    // Auf dunklem Grund wäre das Violett des Icons als Schrift zu dunkel: hier aufgehellt, Flächen behalten es
    primary = Color(0xFFCDBDFF),
    onPrimary = Color(0xFF33177A),
    primaryContainer = BrandColors.Violet,
    onPrimaryContainer = Color(0xFFF3EDFF),
    inversePrimary = BrandColors.Violet,
    secondary = Color(0xFFCBC2E0),
    onSecondary = Color(0xFF332D46),
    secondaryContainer = Color(0xFF453B66),
    onSecondaryContainer = Color(0xFFECE4FF),
    tertiary = Color(0xFFFFCB55),
    onTertiary = Color(0xFF402D00),
    tertiaryContainer = Color(0xFF5C4300),
    onTertiaryContainer = Color(0xFFFFE3A3),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF5F1A17),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF131019),
    onBackground = Color(0xFFE9E4F1),
    surface = Color(0xFF131019),
    onSurface = Color(0xFFE9E4F1),
    surfaceVariant = Color(0xFF3B354A),
    onSurfaceVariant = Color(0xFFC4BCD4),
    surfaceTint = Color(0xFFCDBDFF),
    inverseSurface = Color(0xFFE9E4F1),
    inverseOnSurface = Color(0xFF322E3D),
    outline = Color(0xFF918AA3),
    outlineVariant = Color(0xFF423B52),
    surfaceBright = Color(0xFF3A3547),
    surfaceDim = Color(0xFF131019),
    surfaceContainerLowest = Color(0xFF0E0B13),
    surfaceContainerLow = Color(0xFF1A1622),
    surfaceContainer = Color(0xFF1F1B29),
    surfaceContainerHigh = Color(0xFF2A2536),
    surfaceContainerHighest = Color(0xFF363043),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun CologneNavigatorTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        shapes = AppShapes,
        typography = AppTypography,
        content = content,
    )
}

/**
 * Farbe der Symbole in Status- und Navigationsleiste passend zum Design der App (nicht zu dem des Systems).
 * [darkHeader]: Oben steht eine dunkle Fläche (violetter Kopf des Startscreens), Symbole dort also immer hell.
 */
@Composable
fun SystemBarIcons(darkHeader: Boolean) {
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
