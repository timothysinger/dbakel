package de.cologne.navigator.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = CologneRed,
    onPrimary = Color.White,
    secondary = Color(0xFF455A64),
)

private val DarkColors = darkColorScheme(
    primary = CologneRedDark,
    onPrimary = Color(0xFF3B0006),
    secondary = Color(0xFFB0BEC5),
)

@Composable
fun CologneNavigatorTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
