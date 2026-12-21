package com.codewithrish.pdfreader.ui.theme

import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext

import com.codewithrish.pdfreader.multiplatform.MobileDesignTokens

private val lightScheme = lightColorScheme(
    primary = primaryLight,
    onPrimary = onPrimaryLight,
    primaryContainer = primaryContainerLight,
    onPrimaryContainer = onPrimaryContainerLight,
    secondary = secondaryLight,
    onSecondary = onSecondaryLight,
    secondaryContainer = secondaryContainerLight,
    onSecondaryContainer = onSecondaryContainerLight,
    tertiary = tertiaryLight,
    onTertiary = onTertiaryLight,
    tertiaryContainer = tertiaryContainerLight,
    onTertiaryContainer = onTertiaryContainerLight,
    error = errorLight,
    onError = onErrorLight,
    errorContainer = errorContainerLight,
    onErrorContainer = onErrorContainerLight,
    background = backgroundLight,
    onBackground = onBackgroundLight,
    surface = surfaceLight,
    onSurface = onSurfaceLight,
    surfaceVariant = surfaceVariantLight,
    onSurfaceVariant = onSurfaceVariantLight,
    outline = outlineLight,
    outlineVariant = outlineVariantLight,
    scrim = scrimLight,
    inverseSurface = inverseSurfaceLight,
    inverseOnSurface = inverseOnSurfaceLight,
    inversePrimary = inversePrimaryLight,
    surfaceDim = surfaceDimLight,
    surfaceBright = surfaceBrightLight,
    surfaceContainerLowest = surfaceContainerLowestLight,
    surfaceContainerLow = surfaceContainerLowLight,
    surfaceContainer = surfaceContainerLight,
    surfaceContainerHigh = surfaceContainerHighLight,
    surfaceContainerHighest = surfaceContainerHighestLight,
)

private val darkScheme = darkColorScheme(
    primary = primaryDark,
    onPrimary = onPrimaryDark,
    primaryContainer = primaryContainerDark,
    onPrimaryContainer = onPrimaryContainerDark,
    secondary = secondaryDark,
    onSecondary = onSecondaryDark,
    secondaryContainer = secondaryContainerDark,
    onSecondaryContainer = onSecondaryContainerDark,
    tertiary = tertiaryDark,
    onTertiary = onTertiaryDark,
    tertiaryContainer = tertiaryContainerDark,
    onTertiaryContainer = onTertiaryContainerDark,
    error = errorDark,
    onError = onErrorDark,
    errorContainer = errorContainerDark,
    onErrorContainer = onErrorContainerDark,
    background = backgroundDark,
    onBackground = onBackgroundDark,
    surface = surfaceDark,
    onSurface = onSurfaceDark,
    surfaceVariant = surfaceVariantDark,
    onSurfaceVariant = onSurfaceVariantDark,
    outline = outlineDark,
    outlineVariant = outlineVariantDark,
    scrim = scrimDark,
    inverseSurface = inverseSurfaceDark,
    inverseOnSurface = inverseOnSurfaceDark,
    inversePrimary = inversePrimaryDark,
    surfaceDim = surfaceDimDark,
    surfaceBright = surfaceBrightDark,
    surfaceContainerLowest = surfaceContainerLowestDark,
    surfaceContainerLow = surfaceContainerLowDark,
    surfaceContainer = surfaceContainerDark,
    surfaceContainerHigh = surfaceContainerHighDark,
    surfaceContainerHighest = surfaceContainerHighestDark,
)

@Composable
fun PdfReaderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    androidTheme: Boolean = false,
    disableDynamicTheming: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemScheme = when {
        androidTheme -> if (darkTheme) darkScheme else lightScheme
        !disableDynamicTheming && supportsDynamicTheming() -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        else -> if (darkTheme) darkScheme else lightScheme
    }

    val studio = studioColors(darkTheme)
    val accent = if (darkTheme) StudioPrimary else studio.amberInk
    val dynamic = !androidTheme && !disableDynamicTheming && supportsDynamicTheming()
    val colorScheme = systemScheme.copy(
        primary = if (dynamic) systemScheme.primary else accent,
        onPrimary = when {
            dynamic -> systemScheme.onPrimary
            darkTheme -> StudioOnPrimary
            else -> Color.White
        },
        primaryContainer = studio.amber,
        onPrimaryContainer = studio.amberInk,
        secondary = if (darkTheme && !dynamic) Color(MobileDesignTokens.secondary) else systemScheme.secondary,
        onSecondary = if (darkTheme && !dynamic) StudioOnPrimary else systemScheme.onSecondary,
        error = if (darkTheme) Color(MobileDesignTokens.error) else systemScheme.error,
        secondaryContainer = studio.violet,
        onSecondaryContainer = studio.violetInk,
        tertiary = studio.mintInk,
        tertiaryContainer = studio.mint,
        onTertiaryContainer = studio.mintInk,
        background = studio.canvas,
        onBackground = studio.ink,
        surface = studio.canvas,
        onSurface = studio.ink,
        surfaceVariant = studio.card,
        onSurfaceVariant = studio.muted,
        surfaceContainerLowest = studio.canvas,
        surfaceContainerLow = studio.card,
        surfaceContainer = lerp(studio.card, studio.line, .26f),
        surfaceContainerHigh = if (darkTheme) Color(MobileDesignTokens.cardRaised) else lerp(studio.card, studio.line, .48f),
        surfaceContainerHighest = lerp(studio.card, studio.line, .77f),
        surfaceDim = studio.canvas,
        surfaceBright = studio.card,
        surfaceTint = if (dynamic) systemScheme.primary else accent,
        outline = studio.muted,
        outlineVariant = studio.line,
    )

    MaterialTheme(
      colorScheme = colorScheme,
      typography = Typography,
      content = {
          Box(Modifier.fillMaxSize().background(studioBackdrop(studio))) {
              CompositionLocalProvider(LocalContentColor provides studio.ink, content = content)
          }
      }
    )
}

@ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
fun supportsDynamicTheming() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S