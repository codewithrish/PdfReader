package com.codewithrish.pdfreader.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class StudioGlassTest {
    @Test
    fun panelTextRemainsReadableAtEachLightAndDarkGradientStop() {
        for (dark in listOf(false, true)) {
            val palette = studioColors(dark)
            for (fill in listOf(palette.card, palette.mint, palette.violet, palette.amber, palette.rose)) {
                for (stop in studioGlassStops(palette, fill)) {
                    assertThat(contrast(stop, palette.ink)).isAtLeast(4.5f)
                    assertThat(contrast(stop, palette.muted)).isAtLeast(4.5f)
                }
            }
        }
    }

    private fun contrast(first: Color, second: Color): Float {
        val a = first.luminance()
        val b = second.luminance()
        return (max(a, b) + .05f) / (min(a, b) + .05f)
    }
}
