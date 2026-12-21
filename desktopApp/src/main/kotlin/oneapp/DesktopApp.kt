package oneapp

import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.pdf.PdfToolOptions
import com.codewithrish.pdfreader.core.pdf.StampPosition
import com.codewithrish.pdfreader.multiplatform.PdfWorkspace
import com.codewithrish.pdfreader.multiplatform.PdfWorkspaceTool
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.Desktop
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GridLayout
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.util.concurrent.ExecutionException
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.DefaultListModel
import javax.swing.JButton
import javax.swing.JCheckBox
import javax.swing.JComboBox
import javax.swing.JComponent
import javax.swing.JFileChooser
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JList
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JPasswordField
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.SwingUtilities
import javax.swing.SwingWorker
import javax.swing.UIManager
import javax.swing.filechooser.FileNameExtensionFilter
import kotlin.math.min

internal enum class DesktopSection(val defaultTitle: String) {
    HOME("Home"),
    LIBRARY("Library"),
    BOOKMARKS("Bookmarks"),
    GALLERY("Gallery"),
    TOOLS("Tools"),
    NOTES("Notes"),
    REMINDERS("Reminders"),
    PRIVATE_GALLERY("Private gallery"),
    SETTINGS("Settings"),
}

private val catalog = PdfWorkspace()

/** Legacy entry point preserved for quick smoke checks. */
internal fun writePdf(tool: PdfWorkspaceTool, inputs: List<File>, selection: String, angle: Int, output: File) =
    writePdfTool(tool, inputs, PdfToolOptions(pages = selection, angle = angle), output)

fun main() = SwingUtilities.invokeLater {
    UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName())
    val window = JFrame("One App")
    var currentSection = DesktopSection.HOME
    var activeTool: PdfWorkspaceTool? = null
    var seededFiles: List<File> = emptyList()
    val backdrop = StudioBackdropPanel().apply { layout = BorderLayout() }
    val statusBanner = bodyLabel(" ")

    lateinit var host: DesktopWorkspaceHost
    lateinit var rebuildUI: () -> Unit

    fun navigate(section: DesktopSection, tool: PdfWorkspaceTool? = null, files: List<File> = emptyList()) {
        if (currentSection == DesktopSection.PRIVATE_GALLERY && section != DesktopSection.PRIVATE_GALLERY) {
            host.lockPrivateGallery()
        }
        currentSection = section
        activeTool = tool
        seededFiles = files
        rebuildUI()
    }

    host = DesktopWorkspaceHost(
        parent = window,
        onNavigate = { navigate(it) },
        onOpenTool = { tool, files ->
            catalog.tool(tool.name)?.let { navigate(DesktopSection.TOOLS, it, files) }
        },
        onThemeOrLanguageChanged = { rebuildUI() },
    )
    DesktopTheme.apply(host.state.settings().theme)

    rebuildUI = {
        val s = host.strings()
        val p = DesktopTheme.palette
        backdrop.removeAll()
        val nav = verticalPanel().apply {
            isOpaque = false
            border = BorderFactory.createEmptyBorder(16, 12, 16, 10)
            preferredSize = Dimension(196, 560)
            add(headingLabel("One App", 20f, p.ink))
            add(bodyLabel("Studio workspace", 11.5f, p.muted))
            add(Box.createVerticalStrut(14))
            val labels = mapOf(
                DesktopSection.HOME to s.home,
                DesktopSection.LIBRARY to s.library,
                DesktopSection.BOOKMARKS to s.bookmarks,
                DesktopSection.GALLERY to s.gallery,
                DesktopSection.TOOLS to s.tools,
                DesktopSection.NOTES to s.notes,
                DesktopSection.REMINDERS to s.reminders,
                DesktopSection.PRIVATE_GALLERY to s.privateGallery,
                DesktopSection.SETTINGS to s.settings,
            )
            DesktopSection.entries.forEach { section ->
                val active = section == currentSection
                add(JButton(labels[section] ?: section.defaultTitle).apply {
                    font = DesktopTheme.body(13f, if (active) Font.BOLD else Font.PLAIN)
                    background = if (active) p.violet else p.card
                    foreground = if (active) p.violetInk else p.ink
                    isOpaque = true
                    horizontalAlignment = JButton.LEFT
                    maximumSize = Dimension(Int.MAX_VALUE, 36)
                    border = BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(if (active) p.indigo else p.line, 1, true),
                        BorderFactory.createEmptyBorder(6, 12, 6, 10),
                    )
                    addActionListener { navigate(section) }
                })
                add(Box.createVerticalStrut(5))
            }
        }
        val content: Component = when (currentSection) {
            DesktopSection.HOME -> host.buildHome()
            DesktopSection.LIBRARY -> host.buildLibrary(bookmarksOnly = false)
            DesktopSection.BOOKMARKS -> host.buildLibrary(bookmarksOnly = true)
            DesktopSection.GALLERY -> host.buildGallery()
            DesktopSection.TOOLS -> activeTool?.let { tool ->
                buildToolWorkbench(window, tool, seededFiles, onBack = { navigate(DesktopSection.TOOLS) })
            } ?: buildToolsDirectory(host, onSelectTool = { tool ->
                host.commit { host.state.recordHomeAction("tool:${tool.id}") }
                navigate(DesktopSection.TOOLS, tool)
            })
            DesktopSection.NOTES -> host.buildNotes()
            DesktopSection.REMINDERS -> host.buildReminders()
            DesktopSection.PRIVATE_GALLERY -> host.buildPrivateGallery()
            DesktopSection.SETTINGS -> host.buildSettings()
        }
        backdrop.add(nav, BorderLayout.WEST)
        backdrop.add(content, BorderLayout.CENTER)
        backdrop.add(JPanel(FlowLayout(FlowLayout.LEADING, 12, 4)).apply {
            isOpaque = false
            add(statusBanner)
        }, BorderLayout.SOUTH)
        backdrop.revalidate()
        backdrop.repaint()
    }

    host.startReminderPolling { msg ->
        statusBanner.text = msg
        navigate(DesktopSection.REMINDERS)
    }
    window.addWindowListener(object : WindowAdapter() {
        override fun windowDeactivated(e: WindowEvent) = host.lockPrivateGallery()
        override fun windowIconified(e: WindowEvent) = host.lockPrivateGallery()
        override fun windowClosing(e: WindowEvent) = host.shutdown()
    })
    window.contentPane = backdrop
    window.defaultCloseOperation = JFrame.EXIT_ON_CLOSE
    window.minimumSize = Dimension(780, 560)
    window.setSize(1080, 720)
    window.setLocationRelativeTo(null)
    rebuildUI()
    window.isVisible = true
}

private fun buildToolsDirectory(host: DesktopWorkspaceHost, onSelectTool: (PdfWorkspaceTool) -> Unit): JComponent {
    val s = host.strings()
    val p = DesktopTheme.palette
    val search = JTextField(20)
    val gridContainer = verticalPanel()

    fun rebuild() {
        gridContainer.removeAll()
        val pinned = host.state.pinnedToolIds()
        val matches = catalog.searchTools(search.text)
        if (matches.isEmpty()) {
            gridContainer.add(bodyLabel("No tools match your search."))
        } else {
            val pinnedMatches = matches.filter { it.id in pinned }
            if (pinnedMatches.isNotEmpty()) {
                gridContainer.add(headingLabel(s.pinnedTools, 16f, p.amberInk))
                gridContainer.add(Box.createVerticalStrut(6))
                gridContainer.add(toolGrid(pinnedMatches, pinned = true, onOpen = onSelectTool) { id ->
                    host.commit { host.state.togglePinnedTool(id) }; rebuild()
                })
                gridContainer.add(Box.createVerticalStrut(12))
            }
            catalog.groups.forEach { groupName ->
                val items = matches.filter { it.groupLabel == groupName && it.id !in pinned }
                if (items.isNotEmpty()) {
                    gridContainer.add(headingLabel(groupName, 16f, p.indigo))
                    gridContainer.add(Box.createVerticalStrut(6))
                    gridContainer.add(toolGrid(items, pinned = false, onOpen = onSelectTool) { id ->
                        host.commit { host.state.togglePinnedTool(id) }; rebuild()
                    })
                    gridContainer.add(Box.createVerticalStrut(12))
                }
            }
        }
        gridContainer.revalidate()
        gridContainer.repaint()
    }
    search.onTextChange(::rebuild)
    rebuild()

    val top = verticalPanel(
        StudioHeroPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            add(headingLabel(s.tools, 24f, Color.WHITE))
            add(bodyLabel("${s.toolsSummary} (${catalog.tools.size} tools)", 12.5f, Color(0xE5, 0xE6, 0xFF)))
        },
        Box.createVerticalStrut(8),
        rowPanel(s.searchTools, search),
    )
    return paddedPanel(
        top = top,
        body = JScrollPane(gridContainer).apply { border = null; viewport.isOpaque = false; isOpaque = false },
    )
}

private fun toolGrid(
    tools: List<PdfWorkspaceTool>,
    pinned: Boolean,
    onOpen: (PdfWorkspaceTool) -> Unit,
    onTogglePin: (String) -> Unit,
): JPanel = JPanel(GridLayout(0, 3, 10, 10)).apply {
    isOpaque = false
    alignmentX = Component.LEFT_ALIGNMENT
    tools.forEach { tool ->
        add(StudioGlassPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            add(headingLabel(tool.label, 14f))
            add(Box.createVerticalStrut(4))
            val desc = JTextArea(tool.description).apply {
                isEditable = false; isOpaque = false; lineWrap = true; wrapStyleWord = true
                font = DesktopTheme.body(11.5f); foreground = DesktopTheme.palette.muted
                alignmentX = Component.LEFT_ALIGNMENT
            }
            add(desc)
            add(Box.createVerticalStrut(6))
            add(JPanel(FlowLayout(FlowLayout.LEADING, 4, 0)).apply {
                isOpaque = false
                alignmentX = Component.LEFT_ALIGNMENT
                add(primaryButton("Open") { onOpen(tool) })
                add(secondaryButton(if (pinned) "Unpin" else "Pin") { onTogglePin(tool.id) })
            })
        })
    }
}

private fun buildToolWorkbench(
    window: JFrame,
    tool: PdfWorkspaceTool,
    initialFiles: List<File>,
    onBack: () -> Unit,
): JComponent {
    val filesModel = DefaultListModel<File>().apply { initialFiles.forEach(::addElement) }
    val filesList = JList(filesModel).apply { visibleRowCount = 5 }
    val mergePasswords = mutableMapOf<File, String>()
    val pagesInput = JTextField()
    val angleBox = JComboBox(arrayOf(90, 180, 270))
    val textInput = if (tool.id == PdfTool.FORM.name) JTextArea(4, 24) else JTextField()
    val posBox = JComboBox(catalog.stampPositions.map { it.label }.toTypedArray())
    val marginsInput = JTextField("24, 24, 24, 24")
    val regionInput = JTextField("10, 20, 70, 35")
    val inputPass = JPasswordField()
    val outputPass = JPasswordField()
    val srcLang = JTextField("en")
    val dstLang = JTextField("es")
    val workflowChecks = catalog.workflowStepIds.map { id ->
        id to JCheckBox(catalog.tool(id)?.label ?: id)
    }
    val status = bodyLabel("Choose files to get started.")
    var lastOutput: File? = null
    var previewImage: BufferedImage? = null
    var previewPageIndex = 0
    var previewTotalPages = 0

    val previewCanvas = object : JPanel() {
        init { preferredSize = Dimension(320, 360); isOpaque = false }
        override fun paintComponent(g: Graphics) {
            super.paintComponent(g)
            val img = previewImage ?: return
            val scale = min(width.toDouble() / img.width, height.toDouble() / img.height)
            val w = (img.width * scale).toInt()
            val h = (img.height * scale).toInt()
            val x = (width - w) / 2
            val y = (height - h) / 2
            g.drawImage(img, x, y, w, h, null)
            runCatching { catalog.parsePercentRegion(regionInput.text) }.getOrNull()?.let { r ->
                val g2 = g.create() as Graphics2D
                g2.color = if (tool.id == PdfTool.REDACT.name) Color(0, 0, 0, 220) else Color(60, 56, 143, 110)
                g2.fillRect(
                    x + (w * r.left / 100.0).toInt(),
                    y + (h * r.top / 100.0).toInt(),
                    (w * (r.right - r.left) / 100.0).toInt(),
                    (h * (r.bottom - r.top) / 100.0).toInt(),
                )
                g2.dispose()
            }
        }
    }
    regionInput.onTextChange { previewCanvas.repaint() }

    val form = verticalPanel().apply {
        add(StudioHeroPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            add(headingLabel(tool.label, 22f, Color.WHITE))
            add(bodyLabel(tool.description, 12.5f, Color(0xE5, 0xE6, 0xFF)))
        })
        add(Box.createVerticalStrut(10))
        add(JScrollPane(filesList))
        add(JPanel(FlowLayout(FlowLayout.LEADING, 6, 4)).apply {
            isOpaque = false
            add(secondaryButton(if (tool.multipleFiles) "Choose files" else "Choose file") {
                val exts = tool.inputExtensions.map { it.drop(1) }.toTypedArray()
                val picker = JFileChooser().apply {
                    isMultiSelectionEnabled = tool.multipleFiles
                    fileFilter = FileNameExtensionFilter("Supported files", *exts)
                }
                if (picker.showOpenDialog(window) == JFileChooser.APPROVE_OPTION) {
                    val chosen = if (picker.isMultiSelectionEnabled) picker.selectedFiles.asList() else listOf(picker.selectedFile)
                    if (!tool.multipleFiles) filesModel.clear()
                    chosen.forEach(filesModel::addElement)
                    lastOutput = null
                    status.text = "${filesModel.size()} file(s) selected."
                }
            })
            if (tool.multipleFiles) {
                add(secondaryButton("Move up") {
                    val i = filesList.selectedIndex
                    if (i > 0) {
                        val f = filesModel.remove(i); filesModel.add(i - 1, f); filesList.selectedIndex = i - 1
                    }
                })
                add(secondaryButton("Move down") {
                    val i = filesList.selectedIndex
                    if (i >= 0 && i < filesModel.size() - 1) {
                        val f = filesModel.remove(i); filesModel.add(i + 1, f); filesList.selectedIndex = i + 1
                    }
                })
            }
            if (tool.id == PdfTool.MERGE.name) {
                add(secondaryButton("Unlock selected") {
                    val f = filesList.selectedValue ?: return@secondaryButton
                    val pf = JPasswordField()
                    if (JOptionPane.showConfirmDialog(window, pf, "Password for ${f.name}", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                        val pw = String(pf.password)
                        runCatching {
                            inspectPdf(f, pw)
                            mergePasswords[f] = pw
                            status.text = "Unlocked ${f.name}."
                        }.onFailure { status.text = it.message ?: "Incorrect password." }
                    }
                })
            }
            add(secondaryButton("Remove selected") {
                filesList.selectedIndices.reversed().forEach { filesModel.removeElementAt(it) }
            })
        })
        if (tool.id == PdfTool.FORM.name) {
            add(secondaryButton("Read form fields") {
                if (filesModel.isEmpty) return@secondaryButton
                runCatching {
                    val info = inspectPdf(filesModel.firstElement(), String(inputPass.password))
                    status.text = if (info.fields.isEmpty()) "No form fields found." else "Fields: ${info.fields.joinToString()}"
                }.onFailure { status.text = it.message ?: "Could not inspect PDF." }
            })
        }
        if (tool.isWorkflow) {
            add(bodyLabel("Select at least two steps (Protect always runs last):"))
            add(JPanel(FlowLayout(FlowLayout.LEADING, 6, 2)).apply {
                isOpaque = false
                workflowChecks.forEach { (_, box) -> add(box) }
            })
        }
        if (tool.canSelectPages || tool.isWorkflow) add(rowPanel(tool.pageHint, pagesInput))
        if (tool.needsAngle || tool.isWorkflow) add(rowPanel("Rotation (degrees)", angleBox))
        if (tool.acceptsText || tool.isWorkflow) {
            add(rowPanel(tool.textLabel + " (${tool.textHint})", if (textInput is JTextArea) JScrollPane(textInput) else textInput))
        }
        if (tool.acceptsPosition || tool.isWorkflow) add(rowPanel("Placement", posBox))
        if (tool.acceptsMargins) add(rowPanel("Margins in points (left, top, right, bottom)", marginsInput))
        if (tool.acceptsRegion) {
            add(rowPanel("Area in percent (left, top, right, bottom)", regionInput))
            add(JPanel(FlowLayout(FlowLayout.LEADING, 6, 2)).apply {
                isOpaque = false
                add(secondaryButton("Preview page") {
                    if (filesModel.isEmpty) return@secondaryButton
                    runCatching {
                        val info = inspectPdf(filesModel.firstElement(), String(inputPass.password))
                        previewTotalPages = info.pageCount
                        previewPageIndex = previewPageIndex.coerceIn(0, (info.pageCount - 1).coerceAtLeast(0))
                        previewImage = renderPdfPreview(filesModel.firstElement(), String(inputPass.password), previewPageIndex)
                        previewCanvas.repaint()
                        status.text = "Previewing page ${previewPageIndex + 1} of $previewTotalPages."
                    }.onFailure { status.text = it.message ?: "Could not render preview." }
                })
                add(secondaryButton("Prev") {
                    if (filesModel.isEmpty || previewPageIndex <= 0) return@secondaryButton
                    previewPageIndex--
                    previewImage = runCatching { renderPdfPreview(filesModel.firstElement(), String(inputPass.password), previewPageIndex) }.getOrNull()
                    previewCanvas.repaint()
                })
                add(secondaryButton("Next") {
                    if (filesModel.isEmpty || previewPageIndex >= previewTotalPages - 1) return@secondaryButton
                    previewPageIndex++
                    previewImage = runCatching { renderPdfPreview(filesModel.firstElement(), String(inputPass.password), previewPageIndex) }.getOrNull()
                    previewCanvas.repaint()
                })
            })
            add(previewCanvas)
        }
        if (tool.acceptsInputPassword) {
            add(rowPanel(if (tool.id == PdfTool.UNLOCK.name) "Owner password" else "Source password (if encrypted)", inputPass))
        }
        if (tool.acceptsOutputPassword || tool.isWorkflow) add(rowPanel("New PDF password", outputPass))
        if (tool.acceptsLanguages) {
            add(rowPanel("Source language code (e.g. en)", srcLang))
            add(rowPanel("Target language code (e.g. es, hi)", dstLang))
        }
    }

    val runBar = JPanel(FlowLayout(FlowLayout.LEADING, 8, 4)).apply {
        isOpaque = false
        add(secondaryButton("← Back to Tools", onBack))
        add(primaryButton("Create ${tool.outputExtension.uppercase()}") {
            val inputs = (0 until filesModel.size()).map(filesModel::get)
            if (inputs.size !in tool.minimumFiles..tool.maximumFiles) {
                status.text = "Select ${tool.minimumFiles}${if (tool.multipleFiles) "–${tool.maximumFiles}" else ""} file(s)."
                return@primaryButton
            }
            val picker = JFileChooser().apply {
                selectedFile = File("one-app-result.${tool.outputExtension}")
                fileFilter = FileNameExtensionFilter("${tool.outputExtension.uppercase()} output", tool.outputExtension)
            }
            if (picker.showSaveDialog(window) != JFileChooser.APPROVE_OPTION) return@primaryButton
            val ext = tool.outputExtension
            val chosen = picker.selectedFile
            val target = (if (chosen.extension.equals(ext, true)) chosen else File("${chosen.path}.$ext")).absoluteFile
            if (inputs.any { it.canonicalFile == target.canonicalFile }) {
                status.text = "Choose a new filename to preserve the original file."
                return@primaryButton
            }
            if (target.exists()) {
                status.text = "A file already exists there. Choose a new filename."
                return@primaryButton
            }
            val textValue = if (textInput is JTextArea) textInput.text else (textInput as JTextField).text
            val opts = PdfToolOptions(
                pages = pagesInput.text,
                text = textValue,
                inputPassword = String(inputPass.password),
                outputPassword = String(outputPass.password),
                angle = angleBox.selectedItem as Int,
                position = StampPosition.entries[posBox.selectedIndex.coerceAtLeast(0)],
                margins = marginsInput.text,
                region = regionInput.text,
                sourceLanguage = srcLang.text,
                targetLanguage = dstLang.text,
                workflow = workflowChecks.filter { it.second.isSelected }.map { PdfTool.valueOf(it.first) },
            )
            status.text = "Processing…"
            object : SwingWorker<Unit, Unit>() {
                override fun doInBackground() {
                    val temp = Files.createTempFile(target.parentFile.toPath(), ".oneapp-", ".$ext")
                    try {
                        writePdfTool(tool, inputs, opts, temp.toFile(), mergePasswords.toMap())
                        Files.move(temp, target.toPath())
                    } finally {
                        Files.deleteIfExists(temp)
                    }
                }

                override fun done() {
                    try {
                        get()
                        lastOutput = target
                        status.text = "Saved ${target.name}."
                    } catch (e: ExecutionException) {
                        status.text = e.cause?.message ?: "Could not create the output file."
                    }
                }
            }.execute()
        })
        add(secondaryButton("Preview output") {
            lastOutput?.let { showDocumentPreviewDialog(window, it) } ?: run { status.text = "Create an output first." }
        })
        add(secondaryButton("Open result") {
            lastOutput?.let {
                runCatching { Desktop.getDesktop().open(it) }
                    .onFailure { status.text = "Open the exported file from its folder." }
            }
        })
    }

    return paddedPanel(
        body = JScrollPane(form).apply { border = null; viewport.isOpaque = false; isOpaque = false },
        bottom = verticalPanel(runBar, status),
    )
}
