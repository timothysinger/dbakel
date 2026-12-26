package de.cologne.navigator.core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import de.cologne.navigator.core.ui.R

/** „Plus Jakarta Sans“ (SIL Open Font License, `docs/licenses`), eine variable Schrift für alle Stärken. */
@OptIn(ExperimentalTextApi::class)
private val AppFont = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold).map {
        Font(R.font.plus_jakarta_sans, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    },
)

/** Gleich breite Ziffern, damit Uhrzeiten untereinander bündig stehen. */
private fun TextStyle.app(weight: FontWeight? = null) =
    copy(fontFamily = AppFont, fontWeight = weight ?: fontWeight, fontFeatureSettings = "tnum")

internal val AppTypography = Typography().run {
    copy(
        displayLarge = displayLarge.app(),
        displayMedium = displayMedium.app(),
        displaySmall = displaySmall.app(),
        headlineLarge = headlineLarge.app(FontWeight.ExtraBold),
        headlineMedium = headlineMedium.app(FontWeight.ExtraBold).copy(letterSpacing = (-0.5).sp),
        headlineSmall = headlineSmall.app(FontWeight.Bold).copy(letterSpacing = (-0.3).sp),
        titleLarge = titleLarge.app(FontWeight.Bold).copy(fontSize = 20.sp, letterSpacing = (-0.2).sp),
        titleMedium = titleMedium.app(FontWeight.Bold).copy(letterSpacing = 0.sp),
        titleSmall = titleSmall.app(FontWeight.SemiBold).copy(letterSpacing = 0.sp),
        bodyLarge = bodyLarge.app().copy(letterSpacing = 0.sp),
        bodyMedium = bodyMedium.app().copy(letterSpacing = 0.sp),
        bodySmall = bodySmall.app().copy(letterSpacing = 0.1.sp),
        labelLarge = labelLarge.app(FontWeight.SemiBold).copy(letterSpacing = 0.sp),
        labelMedium = labelMedium.app(FontWeight.SemiBold).copy(letterSpacing = 0.1.sp),
        labelSmall = labelSmall.app().copy(letterSpacing = 0.1.sp),
    )
}
