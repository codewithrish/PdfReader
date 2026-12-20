package com.codewithrish.pdfreader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.codewithrish.pdfreader.R

@OptIn(ExperimentalTextApi::class)
private fun variableFamily(id: Int, vararg weights: FontWeight) = FontFamily(
    weights.map { weight ->
        Font(id, weight = weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
    }
)

private val manrope = variableFamily(R.font.manrope_variable, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold)
private val dmSans = variableFamily(R.font.dm_sans_variable, FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold)
private val baseline = Typography()

val Typography = Typography(
    displayLarge = baseline.displayLarge.copy(fontFamily = manrope, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.5).sp),
    displayMedium = baseline.displayMedium.copy(fontFamily = manrope, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp),
    displaySmall = baseline.displaySmall.copy(fontFamily = manrope, fontWeight = FontWeight.Bold, letterSpacing = (-0.9).sp),
    headlineLarge = baseline.headlineLarge.copy(fontFamily = manrope, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp),
    headlineMedium = baseline.headlineMedium.copy(fontFamily = manrope, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp),
    headlineSmall = baseline.headlineSmall.copy(fontFamily = manrope, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
    titleLarge = baseline.titleLarge.copy(fontFamily = manrope, fontWeight = FontWeight.Bold),
    titleMedium = baseline.titleMedium.copy(fontFamily = manrope, fontWeight = FontWeight.Bold),
    titleSmall = baseline.titleSmall.copy(fontFamily = manrope, fontWeight = FontWeight.SemiBold),
    bodyLarge = baseline.bodyLarge.copy(fontFamily = dmSans),
    bodyMedium = baseline.bodyMedium.copy(fontFamily = dmSans),
    bodySmall = baseline.bodySmall.copy(fontFamily = dmSans),
    labelLarge = baseline.labelLarge.copy(fontFamily = dmSans, fontWeight = FontWeight.SemiBold),
    labelMedium = baseline.labelMedium.copy(fontFamily = dmSans),
    labelSmall = baseline.labelSmall.copy(fontFamily = dmSans),
)

@Composable
fun materialTextStyle() = MaterialTheme.typography
