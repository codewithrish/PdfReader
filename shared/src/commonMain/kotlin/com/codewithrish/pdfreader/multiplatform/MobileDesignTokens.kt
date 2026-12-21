package com.codewithrish.pdfreader.multiplatform

/** OneApp mobile redesign tokens. The desktop and browser retain their Studio palette. */
object MobileDesignTokens {
    val background = 0xFF0B1226
    val card = 0xFF182240
    val cardRaised = 0xFF1E2A4E
    val accent = 0xFFFABF24
    val onAccent = 0xFF14141E
    val secondary = 0xFF3B82F6
    val success = 0xFF4ADE80
    val error = 0xFFF87171
    val warning = 0xFFFB923C
    val textPrimary = 0xFFF5F7FF
    val textSecondary = 0xFF9EAACD

    val cardRadius = 18
    val buttonRadius = 16
    val chipRadius = 999
    val tabIconSize = 21
    val tabLabelSize = 11
    val tabMinimumHeight = 54
    val dockPadding = 5
    val dockMargin = 14

    fun colors(dark: Boolean): StudioColors {
        val base = StudioPaletteTokens.colors(dark)
        return if (dark) base.copy(
            canvas = background,
            card = card,
            ink = textPrimary,
            muted = textSecondary,
            primary = accent,
            onPrimary = onAccent,
        ) else base.copy(primary = accent, onPrimary = onAccent)
    }
}
