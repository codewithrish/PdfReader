package com.codewithrish.pdfreader.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

@Immutable
internal data class StudioPalette(
    val canvas: Color,
    val card: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val indigo: Color,
    val violet: Color,
    val mint: Color,
    val violetInk: Color,
    val mintInk: Color,
    val amber: Color,
    val amberInk: Color,
    val rose: Color,
    val roseInk: Color,
)

@Composable
internal fun studioPalette(): StudioPalette = studioColors(MaterialTheme.colorScheme.surface.luminance() < 0.42f)

internal fun studioColors(dark: Boolean): StudioPalette =
    if (dark) {
        StudioPalette(
            canvas = Color(0xFF101623), card = Color(0xFF1B2435), ink = Color(0xFFF0F4FE),
            muted = Color(0xFFB4C0D6), line = Color(0xFF34435B), indigo = Color(0xFFB9B8FF),
            violet = Color(0xFF363063), mint = Color(0xFF173C36), violetInk = Color(0xFFDAD5FF), mintInk = Color(0xFF98E7CD),
            amber = Color(0xFF49301A), amberInk = Color(0xFFFFC48D), rose = Color(0xFF482937), roseInk = Color(0xFFFFB8CE),
        )
    } else {
        StudioPalette(
            canvas = Color(0xFFF4F6FC), card = Color.White, ink = Color(0xFF13213A),
            muted = Color(0xFF51617B), line = Color(0xFFDDE5F3), indigo = Color(0xFF3C388F),
            violet = Color(0xFFEDEAFE), mint = Color(0xFFDDF5EA), violetInk = Color(0xFF43328D), mintInk = Color(0xFF175545),
            amber = Color(0xFFFFEACF), amberInk = Color(0xFF793B00), rose = Color(0xFFFFE7EF), roseInk = Color(0xFF892244),
        )
    }

internal fun studioGlassFill(palette: StudioPalette, color: Color = palette.card): Brush =
    Brush.verticalGradient(studioGlassStops(palette, color))

internal fun studioGlassStops(palette: StudioPalette, color: Color = palette.card): List<Color> {
    val light = palette.canvas.luminance() >= .42f
    return listOf(
        lerp(color, Color.White, if (light) .78f else .09f),
        color,
        lerp(color, palette.violet, if (light) .38f else .20f),
    )
}

internal fun studioGlassRim(palette: StudioPalette, line: Color = palette.line): Brush =
    Brush.verticalGradient(listOf(lerp(line, palette.ink, .20f), line.copy(alpha = .70f)))

internal fun studioBackdrop(
    palette: StudioPalette,
    startY: Float = 0f,
    endY: Float = Float.POSITIVE_INFINITY,
): Brush = Brush.verticalGradient(
    listOf(lerp(palette.canvas, palette.violet, .35f), palette.canvas, lerp(palette.canvas, palette.mint, .24f)),
    startY = startY,
    endY = endY,
)

internal fun Modifier.studioGlass(palette: StudioPalette, shape: Shape, color: Color = palette.card): Modifier =
    clip(shape).background(studioGlassFill(palette, color)).border(1.dp, studioGlassRim(palette), shape)

internal val StudioCardShape = RoundedCornerShape(24.dp)
internal val StudioControlShape = RoundedCornerShape(15.dp)
internal val StudioHeroStart = Color(0xFF172B59)
internal val StudioHeroEnd = Color(0xFF42378E)
internal val StudioPrimary = Color(0xFFFFB866)
internal val StudioOnPrimary = Color(0xFF3B240E)

@Composable
internal fun StudioButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    background: Color = StudioPrimary,
    content: @Composable () -> Unit,
) {
    val palette = studioPalette()
    Box(
        modifier.heightIn(min = 48.dp).clip(StudioControlShape)
            .background(Brush.verticalGradient(listOf(
                lerp(if (enabled) background else palette.line, Color.White, .12f),
                if (enabled) background else palette.line,
            )))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

internal enum class StudioTone(val gradient: Color, val highlight: Color) {
    Violet(Color(0xFF3C2C78), Color(0xFFC1ADFF)),
    Mint(Color(0xFF12554C), Color(0xFF8AF3C8)),
    Amber(Color(0xFF63391F), Color(0xFFFFC083)),
    Rose(Color(0xFF6B2E53), Color(0xFFFFB4DA)),
    Blue(Color(0xFF203F79), Color(0xFF9BD9FF)),
}

@Composable
internal fun StudioHero(
    title: String,
    subtitle: String,
    tone: StudioTone,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    followTheme: Boolean = true,
    action: (@Composable () -> Unit)? = null,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val palette = studioPalette()
    val light = followTheme && palette.canvas.luminance() >= .42f
    val start = if (light) palette.card else StudioHeroStart
    val end = if (light) when (tone) {
        StudioTone.Violet -> palette.violet
        StudioTone.Mint -> palette.mint
        StudioTone.Amber -> palette.amber
        StudioTone.Rose -> palette.rose
        StudioTone.Blue -> Color(0xFFE2EEFF)
    } else tone.gradient
    val highlight = if (light) when (tone) {
        StudioTone.Violet -> palette.violetInk
        StudioTone.Mint -> palette.mintInk
        StudioTone.Amber -> palette.amberInk
        StudioTone.Rose -> palette.roseInk
        StudioTone.Blue -> palette.indigo
    } else tone.highlight
    Box(
        modifier.fillMaxWidth().clip(StudioCardShape)
            .background(Brush.horizontalGradient(
                if (rtl) listOf(end, start) else listOf(start, end),
            ))
            .border(1.dp, studioGlassRim(palette, if (light) palette.line else end), StudioCardShape),
    ) {
        Canvas(Modifier.matchParentSize().graphicsLayer { scaleX = if (rtl) -1f else 1f }) {
            val unit = size.height.coerceAtMost(size.width * .32f)
            val center = Offset(size.width - unit * .42f, size.height * .49f)
            for (radius in listOf(.35f, .59f, .85f)) {
                drawCircle(highlight.copy(alpha = .20f), unit * radius, center, style = Stroke(1.dp.toPx()))
            }
            val sheet = Size(unit * .46f, unit * .57f)
            val origin = center - Offset(sheet.width / 2, sheet.height / 2)
            rotate(-15f, center) {
                drawRoundRect(highlight.copy(alpha = .15f), origin + Offset(unit * .10f, unit * .07f), sheet, CornerRadius(unit * .075f))
                drawRoundRect(highlight.copy(alpha = .42f), origin, sheet, CornerRadius(unit * .075f), style = Stroke(1.dp.toPx()))
                for (line in 1..3) {
                    val start = origin + Offset(unit * .09f, unit * (.06f + line * .10f))
                    drawLine(highlight.copy(alpha = .65f), start, start + Offset(unit * if (line == 3) .15f else .25f, 0f), 1.dp.toPx())
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = if (compact) 98.dp else 120.dp)
                .padding(start = 20.dp, end = if (action == null) 74.dp else 12.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    title,
                    color = if (light) palette.ink else Color(0xFFF9F6FF),
                    style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(subtitle, color = highlight, style = MaterialTheme.typography.bodyMedium)
            }
            action?.invoke()
        }
    }
}

@Composable
internal fun StudioPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val palette = studioPalette()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = StudioCardShape,
        color = Color.Transparent,
        contentColor = palette.ink,
        border = BorderStroke(1.dp, studioGlassRim(palette)),
    ) {
        Box(Modifier.fillMaxWidth().background(studioGlassFill(palette))) { content() }
    }
}

@Composable
internal fun StudioFilter(selected: Boolean, onClick: () -> Unit, label: String, accent: Color) {
    val palette = studioPalette()
    val background by animateColorAsState(if (selected) accent else palette.card, label = "Filter fill")
    val foreground by animateColorAsState(if (selected) StudioOnPrimary else palette.ink, label = "Filter text")
    Box(
        Modifier.heightIn(min = 48.dp).clip(StudioControlShape)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(vertical = 4.dp)
            .studioGlass(palette, StudioControlShape, background)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = foreground, style = MaterialTheme.typography.labelLarge)
    }
}
