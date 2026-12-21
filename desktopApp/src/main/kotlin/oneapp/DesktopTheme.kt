package oneapp

import com.codewithrish.pdfreader.multiplatform.NoteColor
import com.codewithrish.pdfreader.multiplatform.StudioColors
import com.codewithrish.pdfreader.multiplatform.StudioPaletteTokens
import com.codewithrish.pdfreader.multiplatform.WorkspaceThemeConfig
import java.awt.Color
import java.awt.Component
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.geom.RoundRectangle2D
import javax.swing.BorderFactory
import javax.swing.JButton
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.border.EmptyBorder

internal data class DesktopPalette(
    val dark: Boolean,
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
    val heroStart: Color,
    val heroEnd: Color,
    val primary: Color,
    val onPrimary: Color,
) {
    fun noteColor(color: NoteColor): Color {
        if (color == NoteColor.DEFAULT) return card
        val tint = Color((color.argb and 0xFFFFFFL).toInt())
        return blend(card, tint, 0.19f)
    }
}

internal object DesktopTheme {
    private val headingBase: Font = loadFont("/manrope_variable.ttf") ?: Font("SansSerif", Font.BOLD, 16)
    private val bodyBase: Font = loadFont("/dm_sans_variable.ttf") ?: Font("SansSerif", Font.PLAIN, 13)

    var palette: DesktopPalette = createPalette(false)
        private set

    fun resolveDark(config: WorkspaceThemeConfig): Boolean = when (config) {
        WorkspaceThemeConfig.DARK -> true
        WorkspaceThemeConfig.LIGHT -> false
        WorkspaceThemeConfig.FOLLOW_SYSTEM -> detectSystemDarkMode()
    }

    fun apply(config: WorkspaceThemeConfig): DesktopPalette {
        palette = createPalette(resolveDark(config))
        return palette
    }

    fun heading(size: Float, style: Int = Font.BOLD): Font = headingBase.deriveFont(style, size)
    fun body(size: Float = 13f, style: Int = Font.PLAIN): Font = bodyBase.deriveFont(style, size)

    private fun createPalette(dark: Boolean): DesktopPalette {
        val t: StudioColors = StudioPaletteTokens.colors(dark)
        return DesktopPalette(
            dark = dark,
            canvas = Color((t.canvas and 0xFFFFFFL).toInt()),
            card = Color((t.card and 0xFFFFFFL).toInt()),
            ink = Color((t.ink and 0xFFFFFFL).toInt()),
            muted = Color((t.muted and 0xFFFFFFL).toInt()),
            line = Color((t.line and 0xFFFFFFL).toInt()),
            indigo = Color((t.indigo and 0xFFFFFFL).toInt()),
            violet = Color((t.violet and 0xFFFFFFL).toInt()),
            mint = Color((t.mint and 0xFFFFFFL).toInt()),
            violetInk = Color((t.violetInk and 0xFFFFFFL).toInt()),
            mintInk = Color((t.mintInk and 0xFFFFFFL).toInt()),
            amber = Color((t.amber and 0xFFFFFFL).toInt()),
            amberInk = Color((t.amberInk and 0xFFFFFFL).toInt()),
            rose = Color((t.rose and 0xFFFFFFL).toInt()),
            roseInk = Color((t.roseInk and 0xFFFFFFL).toInt()),
            heroStart = Color((t.heroStart and 0xFFFFFFL).toInt()),
            heroEnd = Color((t.heroEnd and 0xFFFFFFL).toInt()),
            primary = Color((t.primary and 0xFFFFFFL).toInt()),
            onPrimary = Color((t.onPrimary and 0xFFFFFFL).toInt()),
        )
    }

    private fun loadFont(resourcePath: String): Font? = runCatching {
        DesktopTheme::class.java.getResourceAsStream(resourcePath)?.use {
            Font.createFont(Font.TRUETYPE_FONT, it)
        }
    }.getOrNull()

    private fun detectSystemDarkMode(): Boolean {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        return if (os.contains("mac")) {
            runCatching {
                val proc = ProcessBuilder("defaults", "read", "-g", "AppleInterfaceStyle").start()
                val text = proc.inputStream.bufferedReader().readText().trim()
                proc.waitFor() == 0 && text.equals("Dark", ignoreCase = true)
            }.getOrDefault(false)
        } else {
            false
        }
    }
}

internal fun blend(base: Color, target: Color, ratio: Float): Color {
    val inv = 1f - ratio
    return Color(
        (base.red * inv + target.red * ratio).toInt().coerceIn(0, 255),
        (base.green * inv + target.green * ratio).toInt().coerceIn(0, 255),
        (base.blue * inv + target.blue * ratio).toInt().coerceIn(0, 255),
    )
}

internal class StudioGlassPanel(
    private val radius: Float = 20f,
    private val fillOverride: Color? = null,
) : JPanel() {
    init {
        isOpaque = false
        border = EmptyBorder(14, 16, 14, 16)
    }

    override fun paintComponent(g: Graphics) {
        val p = DesktopTheme.palette
        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val base = fillOverride ?: p.card
        val top = blend(base, Color.WHITE, if (p.dark) 0.08f else 0.72f)
        val bottom = blend(base, p.violet, if (p.dark) 0.18f else 0.30f)
        g2.paint = GradientPaint(0f, 0f, top, 0f, height.toFloat(), bottom)
        val shape = RoundRectangle2D.Float(0.5f, 0.5f, width - 1f, height - 1f, radius, radius)
        g2.fill(shape)
        g2.color = p.line
        g2.draw(shape)
        g2.dispose()
        super.paintComponent(g)
    }
}

internal class StudioHeroPanel(
    private val toneStart: Color? = null,
    private val toneEnd: Color? = null,
) : JPanel() {
    init {
        isOpaque = false
        border = EmptyBorder(18, 20, 18, 20)
    }

    override fun paintComponent(g: Graphics) {
        val p = DesktopTheme.palette
        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.paint = GradientPaint(
            0f, 0f, toneStart ?: p.heroStart,
            width.toFloat(), height.toFloat(), toneEnd ?: p.heroEnd,
        )
        g2.fill(RoundRectangle2D.Float(0f, 0f, width.toFloat(), height.toFloat(), 24f, 24f))
        g2.dispose()
        super.paintComponent(g)
    }
}

internal class StudioBackdropPanel : JPanel() {
    init { isOpaque = true }

    override fun paintComponent(g: Graphics) {
        val p = DesktopTheme.palette
        val g2 = g.create() as Graphics2D
        g2.paint = GradientPaint(
            0f, 0f, blend(p.canvas, p.violet, 0.32f),
            0f, height.toFloat(), blend(p.canvas, p.mint, 0.22f),
        )
        g2.fillRect(0, 0, width, height)
        g2.dispose()
    }
}

internal fun primaryButton(label: String, action: () -> Unit): JButton = JButton(label).apply {
    val p = DesktopTheme.palette
    font = DesktopTheme.body(13f, Font.BOLD)
    background = p.primary
    foreground = p.onPrimary
    isOpaque = true
    isBorderPainted = false
    border = BorderFactory.createEmptyBorder(8, 16, 8, 16)
    alignmentX = Component.LEFT_ALIGNMENT
    addActionListener { action() }
}

internal fun secondaryButton(label: String, action: () -> Unit): JButton = JButton(label).apply {
    val p = DesktopTheme.palette
    font = DesktopTheme.body(12.5f, Font.BOLD)
    background = p.card
    foreground = p.indigo
    isOpaque = true
    border = BorderFactory.createCompoundBorder(
        BorderFactory.createLineBorder(p.line, 1, true),
        BorderFactory.createEmptyBorder(6, 12, 6, 12),
    )
    alignmentX = Component.LEFT_ALIGNMENT
    addActionListener { action() }
}

internal fun headingLabel(text: String, size: Float = 22f, color: Color = DesktopTheme.palette.ink): JLabel =
    JLabel(text).apply {
        font = DesktopTheme.heading(size, Font.BOLD)
        foreground = color
        alignmentX = Component.LEFT_ALIGNMENT
    }

internal fun bodyLabel(text: String, size: Float = 13f, color: Color = DesktopTheme.palette.muted): JLabel =
    JLabel(text).apply {
        font = DesktopTheme.body(size)
        foreground = color
        alignmentX = Component.LEFT_ALIGNMENT
    }
