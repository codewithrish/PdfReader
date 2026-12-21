package oneapp

import com.codewithrish.pdfreader.multiplatform.LibraryDocument
import com.codewithrish.pdfreader.multiplatform.WorkspaceDocumentType
import com.codewithrish.pdfreader.multiplatform.fileExtensionOf
import org.apache.pdfbox.Loader
import org.apache.pdfbox.rendering.PDFRenderer
import java.awt.BasicStroke
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Point
import java.awt.RenderingHints
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.MouseMotionAdapter
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Path
import javax.imageio.ImageIO
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import javax.sound.sampled.DataLine
import javax.sound.sampled.TargetDataLine
import javax.swing.BorderFactory
import javax.swing.ImageIcon
import javax.swing.JButton
import javax.swing.JDialog
import javax.swing.JEditorPane
import javax.swing.JLabel
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.SwingUtilities
import java.awt.Component
import java.io.ByteArrayInputStream
import kotlin.math.min

internal fun openSketchDialog(parent: Component): BufferedImage? {
    var saved: BufferedImage? = null
    val owner = SwingUtilities.getWindowAncestor(parent)
    val dialog = JDialog(owner, "Sketch", java.awt.Dialog.ModalityType.APPLICATION_MODAL)
    val strokes = mutableListOf<List<Point>>()
    var current = mutableListOf<Point>()
    val canvas = object : JPanel() {
        init {
            preferredSize = Dimension(420, 420)
            background = Color.WHITE
            border = BorderFactory.createLineBorder(DesktopTheme.palette.line)
            addMouseListener(object : MouseAdapter() {
                override fun mousePressed(e: MouseEvent) {
                    current = mutableListOf(e.point)
                }

                override fun mouseReleased(e: MouseEvent) {
                    if (current.size > 1) strokes += current
                    current = mutableListOf()
                    repaint()
                }
            })
            addMouseMotionListener(object : MouseMotionAdapter() {
                override fun mouseDragged(e: MouseEvent) {
                    current += e.point
                    repaint()
                }
            })
        }

        override fun paintComponent(g: Graphics) {
            super.paintComponent(g)
            val g2 = g.create() as Graphics2D
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g2.color = Color(33, 41, 62)
            g2.stroke = BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            (strokes + listOf(current)).filter { it.size > 1 }.forEach { pts ->
                for (i in 1 until pts.size) g2.drawLine(pts[i - 1].x, pts[i - 1].y, pts[i].x, pts[i].y)
            }
            g2.dispose()
        }
    }
    val buttons = JPanel(FlowLayout(FlowLayout.RIGHT)).apply {
        add(JButton("Cancel").apply { addActionListener { dialog.dispose() } })
        add(JButton("Undo").apply {
            addActionListener {
                if (strokes.isNotEmpty()) {
                    strokes.removeAt(strokes.lastIndex)
                    canvas.repaint()
                }
            }
        })
        add(JButton("Save sketch").apply {
            addActionListener {
                if (strokes.isNotEmpty()) {
                    val img = BufferedImage(720, 720, BufferedImage.TYPE_INT_ARGB)
                    val g2 = img.createGraphics()
                    g2.color = Color.WHITE
                    g2.fillRect(0, 0, 720, 720)
                    val sx = 720.0 / canvas.width.coerceAtLeast(1)
                    val sy = 720.0 / canvas.height.coerceAtLeast(1)
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                    g2.color = Color(33, 41, 62)
                    g2.stroke = BasicStroke(8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                    strokes.filter { it.size > 1 }.forEach { pts ->
                        for (i in 1 until pts.size) {
                            g2.drawLine(
                                (pts[i - 1].x * sx).toInt(), (pts[i - 1].y * sy).toInt(),
                                (pts[i].x * sx).toInt(), (pts[i].y * sy).toInt(),
                            )
                        }
                    }
                    g2.dispose()
                    saved = img
                }
                dialog.dispose()
            }
        })
    }
    dialog.layout = BorderLayout(8, 8)
    dialog.add(canvas, BorderLayout.CENTER)
    dialog.add(buttons, BorderLayout.SOUTH)
    dialog.pack()
    dialog.setLocationRelativeTo(owner)
    dialog.isVisible = true
    return saved
}

internal class DesktopAudioRecorder {
    private var line: TargetDataLine? = null
    private var thread: Thread? = null
    private var buffer = ByteArrayOutputStream()
    private var startedAt = 0L
    private val format = AudioFormat(16000f, 16, 1, true, false)

    val recording: Boolean get() = line != null

    fun start() {
        check(!recording) { "Already recording." }
        val info = DataLine.Info(TargetDataLine::class.java, format)
        val target = AudioSystem.getLine(info) as TargetDataLine
        target.open(format)
        target.start()
        line = target
        buffer = ByteArrayOutputStream()
        startedAt = System.currentTimeMillis()
        thread = Thread {
            val chunk = ByteArray(4096)
            while (line === target && target.isOpen) {
                val read = runCatching { target.read(chunk, 0, chunk.size) }.getOrDefault(-1)
                if (read > 0 && buffer.size() < 9 * 1024 * 1024) buffer.write(chunk, 0, read)
                else if (read < 0) break
            }
        }.apply { isDaemon = true; start() }
    }

    fun stopToFile(targetFile: File): Long {
        val active = line ?: return 0L
        line = null
        active.stop()
        active.close()
        thread?.join(500)
        thread = null
        val pcm = buffer.toByteArray()
        val duration = (System.currentTimeMillis() - startedAt).coerceAtLeast(1000L)
        if (pcm.isEmpty()) return 0L
        targetFile.parentFile?.mkdirs()
        AudioInputStream(ByteArrayInputStream(pcm), format, (pcm.size / format.frameSize).toLong()).use { stream ->
            AudioSystem.write(stream, AudioFileFormat.Type.WAVE, targetFile)
        }
        return duration
    }

    fun cancel() {
        val active = line ?: return
        line = null
        runCatching { active.stop(); active.close() }
        thread = null
    }
}

internal fun playWavClip(file: File, onError: (String) -> Unit): Clip? = runCatching {
    val clip = AudioSystem.getClip()
    AudioSystem.getAudioInputStream(file).use { stream ->
        clip.open(stream)
        clip.start()
    }
    clip
}.onFailure {
    onError("Could not play this voice recording.")
}.getOrNull()

internal fun showDocumentPreviewDialog(parent: Component, file: File, document: LibraryDocument? = null) {
    val owner = SwingUtilities.getWindowAncestor(parent)
    val type = document?.type ?: WorkspaceDocumentType.from(file.name, null)
    val dialog = JDialog(owner, file.name, java.awt.Dialog.ModalityType.APPLICATION_MODAL)
    dialog.preferredSize = Dimension(780, 620)
    dialog.layout = BorderLayout(8, 8)
    val content: Component = runCatching {
        when (type) {
            WorkspaceDocumentType.PDF -> buildPdfPreviewPanel(file)
            WorkspaceDocumentType.IMAGE -> {
                val img = requireNotNull(ImageIO.read(file)) { "Could not decode image." }
                val scale = min(1.0, min(720.0 / img.width, 540.0 / img.height))
                val icon = ImageIcon(img.getScaledInstance((img.width * scale).toInt(), (img.height * scale).toInt(), java.awt.Image.SCALE_SMOOTH))
                JScrollPane(JLabel(icon))
            }
            WorkspaceDocumentType.HTML -> {
                val pane = JEditorPane("text/html", file.readText().removePrefix("\uFEFF")).apply {
                    isEditable = false
                    putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, true)
                }
                JScrollPane(pane)
            }
            WorkspaceDocumentType.WORD -> scrollableText(readWordDocument(file))
            WorkspaceDocumentType.EXCEL, WorkspaceDocumentType.CSV -> scrollableText(readSpreadsheetDocument(file), mono = true)
            WorkspaceDocumentType.PPT -> scrollableText(readSlidesDocument(file))
            WorkspaceDocumentType.EBOOK -> scrollableText(readEpubDocument(file))
            WorkspaceDocumentType.ARCHIVE -> scrollableText(listArchiveContents(file).joinToString("\n"), mono = true)
            WorkspaceDocumentType.TXT -> scrollableText(file.readText().removePrefix("\uFEFF"), mono = fileExtensionOf(file.name) in setOf("json", "xml", "log"))
            else -> JLabel("Preview unavailable for ${type.label}. Use Open to launch your default app.").apply {
                horizontalAlignment = JLabel.CENTER
            }
        }
    }.getOrElse { error ->
        JLabel(error.message ?: "Could not preview this file.").apply {
            horizontalAlignment = JLabel.CENTER
        }
    }
    dialog.add(content, BorderLayout.CENTER)
    dialog.add(JPanel(FlowLayout(FlowLayout.RIGHT)).apply {
        add(JButton("Close").apply { addActionListener { dialog.dispose() } })
    }, BorderLayout.SOUTH)
    dialog.pack()
    dialog.setLocationRelativeTo(owner)
    dialog.isVisible = true
}

internal fun showImageListViewerDialog(parent: Component, title: String, loader: (Int) -> BufferedImage?, count: Int, startIndex: Int) {
    if (count <= 0) return
    var index = startIndex.coerceIn(0, count - 1)
    val owner = SwingUtilities.getWindowAncestor(parent)
    val dialog = JDialog(owner, title, java.awt.Dialog.ModalityType.APPLICATION_MODAL)
    dialog.preferredSize = Dimension(780, 620)
    dialog.layout = BorderLayout(8, 8)
    val view = JLabel("", JLabel.CENTER)
    val caption = JLabel()
    fun update() {
        caption.text = "${index + 1} / $count"
        val img = loader(index)
        if (img != null) {
            val scale = min(1.0, min(720.0 / img.width, 520.0 / img.height))
            view.icon = ImageIcon(img.getScaledInstance((img.width * scale).toInt().coerceAtLeast(1), (img.height * scale).toInt().coerceAtLeast(1), java.awt.Image.SCALE_SMOOTH))
            view.text = null
        } else {
            view.icon = null
            view.text = "Could not load image."
        }
    }
    dialog.add(JScrollPane(view), BorderLayout.CENTER)
    dialog.add(JPanel(FlowLayout(FlowLayout.CENTER, 12, 6)).apply {
        add(JButton("Previous").apply { addActionListener { if (index > 0) { index--; update() } } })
        add(caption)
        add(JButton("Next").apply { addActionListener { if (index < count - 1) { index++; update() } } })
        add(JButton("Close").apply { addActionListener { dialog.dispose() } })
    }, BorderLayout.SOUTH)
    update()
    dialog.pack()
    dialog.setLocationRelativeTo(owner)
    dialog.isVisible = true
}

private fun buildPdfPreviewPanel(file: File): JPanel {
    val pdf = Loader.loadPDF(file)
    val renderer = PDFRenderer(pdf)
    var index = 0
    val imageLabel = JLabel("", JLabel.CENTER)
    val pageLabel = JLabel()
    fun render() {
        pageLabel.text = "Page ${index + 1} of ${pdf.numberOfPages}"
        val img = renderPdfPage(renderer, pdf, index, maxPixels = 700f)
        imageLabel.icon = ImageIcon(img)
    }
    render()
    return JPanel(BorderLayout(6, 6)).apply {
        add(JScrollPane(imageLabel), BorderLayout.CENTER)
        add(JPanel(FlowLayout(FlowLayout.CENTER, 10, 4)).apply {
            add(JButton("Previous").apply { addActionListener { if (index > 0) { index--; render() } } })
            add(pageLabel)
            add(JButton("Next").apply { addActionListener { if (index < pdf.numberOfPages - 1) { index++; render() } } })
        }, BorderLayout.SOUTH)
        addHierarchyListener {
            if (!isDisplayable) runCatching { pdf.close() }
        }
    }
}

private fun scrollableText(text: String, mono: Boolean = false): JScrollPane =
    JScrollPane(JTextArea(text).apply {
        isEditable = false
        lineWrap = !mono
        wrapStyleWord = true
        font = if (mono) java.awt.Font("Monospaced", java.awt.Font.PLAIN, 12) else DesktopTheme.body(13f)
        border = BorderFactory.createEmptyBorder(12, 12, 12, 12)
    })

internal fun confirmDialog(parent: Component, message: String): Boolean =
    JOptionPane.showConfirmDialog(parent, message, "One App", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION

internal fun safeLocalCopyPath(base: Path, docId: String, name: String): Path =
    base.resolve("files").resolve(docId).resolve(
        name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim(' ', '.').ifBlank { "document" },
    )
