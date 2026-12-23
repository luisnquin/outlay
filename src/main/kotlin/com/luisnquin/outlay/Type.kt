package com.luisnquin.outlay

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val Bricolage = FontFamily(
    listOf(FontWeight.Light, FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map {
        Font(R.font.bricolage, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    },
)

private fun TextStyle.branded() = copy(fontFamily = Bricolage, fontFeatureSettings = "tnum", letterSpacing = 0.sp)

val AppTypography = Typography().run {
    Typography(
        displayLarge.branded(), displayMedium.branded(), displaySmall.branded(),
        headlineLarge.branded(), headlineMedium.branded(), headlineSmall.branded(),
        titleLarge.branded(), titleMedium.branded(), titleSmall.branded(),
        bodyLarge.branded(), bodyMedium.branded(), bodySmall.branded(),
        labelLarge.branded(), labelMedium.branded(), labelSmall.branded(),
    )
}
