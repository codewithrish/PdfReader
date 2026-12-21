package oneapp

import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.multiplatform.INBOX_LIST_ID
import com.codewithrish.pdfreader.multiplatform.LibraryDocument
import com.codewithrish.pdfreader.multiplatform.NoteColor
import com.codewithrish.pdfreader.multiplatform.NoteLocation
import com.codewithrish.pdfreader.multiplatform.NotesSection
import com.codewithrish.pdfreader.multiplatform.NotesSort
import com.codewithrish.pdfreader.multiplatform.OneAppStrings
import com.codewithrish.pdfreader.multiplatform.PersonalWorkspace
import com.codewithrish.pdfreader.multiplatform.PrivatePhotoItem
import com.codewithrish.pdfreader.multiplatform.PrivateVaultCatalog
import com.codewithrish.pdfreader.multiplatform.ReminderList
import com.codewithrish.pdfreader.multiplatform.ReminderStep
import com.codewithrish.pdfreader.multiplatform.ReminderView
import com.codewithrish.pdfreader.multiplatform.RepeatRule
import com.codewithrish.pdfreader.multiplatform.WorkspaceDocumentType
import com.codewithrish.pdfreader.multiplatform.WorkspaceGallerySection
import com.codewithrish.pdfreader.multiplatform.WorkspaceGallerySort
import com.codewithrish.pdfreader.multiplatform.WorkspaceHomeShortcut
import com.codewithrish.pdfreader.multiplatform.WorkspaceLanguage
import com.codewithrish.pdfreader.multiplatform.WorkspaceNote
import com.codewithrish.pdfreader.multiplatform.WorkspaceReminder
import com.codewithrish.pdfreader.multiplatform.WorkspaceTask
import com.codewithrish.pdfreader.multiplatform.WorkspaceThemeConfig
import com.codewithrish.pdfreader.multiplatform.WorkspaceVoice
import com.codewithrish.pdfreader.multiplatform.formatFileSizeBytes
import com.codewithrish.pdfreader.multiplatform.formatVoiceClock
import com.codewithrish.pdfreader.multiplatform.toolShortcutId
import com.codewithrish.pdfreader.multiplatform.workspaceHomeGuide
import java.awt.BorderLayout
import java.awt.Component
import java.awt.Desktop
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.GridLayout
import java.awt.Image
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO
import javax.sound.sampled.Clip
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.DefaultListCellRenderer
import javax.swing.DefaultListModel
import javax.swing.ImageIcon
import javax.swing.JButton
import javax.swing.JCheckBox
import javax.swing.JComboBox
import javax.swing.JComponent
import javax.swing.JFileChooser
import javax.swing.JLabel
import javax.swing.JList
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JPasswordField
import javax.swing.JScrollPane
import javax.swing.JSplitPane
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.ListCellRenderer
import javax.swing.ListSelectionModel
import javax.swing.SwingWorker
import javax.swing.Timer
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener
import javax.swing.filechooser.FileNameExtensionFilter

internal class DesktopWorkspaceHost(
    private val parent: Component,
    private val onNavigate: (DesktopSection) -> Unit,
    private val onOpenTool: (PdfTool, List<File>) -> Unit,
    private val onThemeOrLanguageChanged: () -> Unit,
) {
    val folder: Path = Path.of(System.getProperty("user.home"), ".one-app")
    private val metadata: Path = folder.resolve("workspace.json")
    private val noteAssetsDir: Path = folder.resolve("note-assets")
    val state = PersonalWorkspace().apply {
        if (Files.exists(metadata)) runCatching { restore(Files.readString(metadata)) }
    }
    private val vault = DesktopVault(folder.resolve("private-vault").toFile())
    private val vaultCatalog = PrivateVaultCatalog()
    private var vaultSession: DesktopVaultSession? = null
    private var vaultItems: List<PrivatePhotoItem> = emptyList()
    private var vaultLockCallback: (() -> Unit)? = null
    private var reminderTimer: Timer? = null
    private var trayIcon: TrayIcon? = null
    private val recorder = DesktopAudioRecorder()
    private var activeClip: Clip? = null

    fun strings(): OneAppStrings = OneAppStrings(state.settings().language)

    fun lockPrivateGallery() {
        vaultSession?.close()
        vaultSession = null
        vaultItems = emptyList()
        vaultLockCallback?.invoke()
    }

    fun shutdown() {
        lockPrivateGallery()
        recorder.cancel()
        activeClip?.stop()
        activeClip?.close()
        reminderTimer?.stop()
        if (trayIcon != null && SystemTray.isSupported()) {
            runCatching { SystemTray.getSystemTray().remove(trayIcon) }
        }
    }

    // ---- Home ----

    fun buildHome(): JComponent {
        val s = strings()
        val p = DesktopTheme.palette
        val usage = state.homeUsage()
        val firstUse = usage.actions.isEmpty() && usage.recent.isEmpty()
        val body = verticalPanel().apply {
            isOpaque = false
            border = BorderFactory.createEmptyBorder(18, 20, 24, 20)
        }
        val hero = StudioHeroPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            maximumSize = Dimension(Int.MAX_VALUE, 190)
            add(headingLabel(if (firstUse) s.welcomeTitle else s.workspaceTitle, 28f, java.awt.Color.WHITE))
            add(Box.createVerticalStrut(6))
            add(bodyLabel(s.workspaceWelcomeDetail, 13.5f, java.awt.Color(0xE5, 0xE6, 0xFF)))
            add(Box.createVerticalStrut(14))
            add(JPanel(FlowLayout(FlowLayout.LEADING, 8, 0)).apply {
                isOpaque = false
                alignmentX = Component.LEFT_ALIGNMENT
                add(primaryButton(s.browseFiles) { onNavigate(DesktopSection.LIBRARY) })
                add(secondaryButton(s.notes) { onNavigate(DesktopSection.NOTES) })
                add(secondaryButton(s.reminders) { onNavigate(DesktopSection.REMINDERS) })
            })
        }
        body.add(hero)
        body.add(Box.createVerticalStrut(18))

        body.add(headingLabel(if (usage.actions.isEmpty()) "Quick access" else "Your shortcuts", 17f))
        body.add(Box.createVerticalStrut(8))
        val shortcutsRow = JPanel(GridLayout(0, 3, 10, 10)).apply {
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, 160)
        }
        usage.shortcuts().forEach { id ->
            val sc = WorkspaceHomeShortcut.entries.firstOrNull { it.id == id }
            val tool = PdfTool.entries.firstOrNull { toolShortcutId(it) == id }
            val card = StudioGlassPanel().apply {
                layout = BoxLayout(this, BoxLayout.Y_AXIS)
                add(headingLabel(sc?.label ?: tool?.label.orEmpty(), 14f, p.ink))
                add(Box.createVerticalStrut(4))
                add(bodyLabel(if (sc != null) "Open section" else tool?.group?.label.orEmpty(), 12f, p.muted))
                add(Box.createVerticalStrut(8))
                add(secondaryButton("Open") {
                    when (sc) {
                        WorkspaceHomeShortcut.GALLERY -> onNavigate(DesktopSection.GALLERY)
                        WorkspaceHomeShortcut.BOOKMARKS -> onNavigate(DesktopSection.BOOKMARKS)
                        WorkspaceHomeShortcut.TOOLS -> onNavigate(DesktopSection.TOOLS)
                        null -> if (tool != null) {
                            commit { state.recordHomeAction(id) }
                            onOpenTool(tool, emptyList())
                        }
                    }
                })
            }
            shortcutsRow.add(card)
        }
        body.add(shortcutsRow)

        val recent = state.recentDocuments()
        if (recent.isNotEmpty()) {
            body.add(Box.createVerticalStrut(18))
            body.add(headingLabel("Recently opened", 17f))
            body.add(Box.createVerticalStrut(8))
            val recentCard = StudioGlassPanel().apply {
                layout = GridLayout(0, 1, 0, 6)
                alignmentX = Component.LEFT_ALIGNMENT
                maximumSize = Dimension(Int.MAX_VALUE, 320)
                recent.take(6).forEach { doc ->
                    add(JPanel(BorderLayout(8, 0)).apply {
                        isOpaque = false
                        add(bodyLabel("${doc.type.label} · ${doc.name}", 13f, p.ink), BorderLayout.CENTER)
                        add(secondaryButton("Open") { openDocument(doc, null) }, BorderLayout.EAST)
                    })
                }
            }
            body.add(recentCard)
        }

        body.add(Box.createVerticalStrut(18))
        body.add(headingLabel(s.guideTitle, 17f))
        body.add(Box.createVerticalStrut(8))
        val guideCard = StudioGlassPanel().apply {
            layout = GridLayout(0, 1, 0, 10)
            alignmentX = Component.LEFT_ALIGNMENT
            workspaceHomeGuide.forEach { item ->
                add(JPanel(BorderLayout(8, 2)).apply {
                    isOpaque = false
                    add(verticalPanel().apply {
                        isOpaque = false
                        add(headingLabel(item.title, 14f, p.ink))
                        add(bodyLabel(item.detail, 12.5f, p.muted))
                    }, BorderLayout.CENTER)
                    add(secondaryButton("Try") {
                        PdfTool.entries.firstOrNull { it.name == item.toolId }?.let { onOpenTool(it, emptyList()) }
                    }, BorderLayout.EAST)
                })
            }
        }
        body.add(guideCard)
        return JScrollPane(body).apply {
            border = null
            viewport.isOpaque = false
            isOpaque = false
        }
    }

    // ---- Library & Bookmarks ----

    fun buildLibrary(bookmarksOnly: Boolean): JComponent {
        val s = strings()
        val status = bodyLabel(if (bookmarksOnly) s.noBookmarks else "Import files to build your local library.")
        val search = JTextField(20)
        var category: WorkspaceDocumentType? = null
        val categoryBar = JPanel(FlowLayout(FlowLayout.LEADING, 6, 4)).apply { isOpaque = false }
        val listModel = DefaultListModel<LibraryDocument>()
        val list = JList(listModel).apply {
            selectionMode = ListSelectionModel.SINGLE_SELECTION
            cellRenderer = object : DefaultListCellRenderer() {
                override fun getListCellRendererComponent(
                    list: JList<*>, value: Any?, index: Int, isSelected: Boolean, cellHasFocus: Boolean,
                ): Component {
                    val doc = value as? LibraryDocument
                    val label = if (doc == null) "" else {
                        val star = if (doc.bookmarked) "★ " else ""
                        "$star${doc.name}  ·  ${doc.type.label}  ·  ${formatFileSizeBytes(doc.sizeBytes)}"
                    }
                    return super.getListCellRendererComponent(list, label, index, isSelected, cellHasFocus)
                }
            }
        }
        fun refresh() {
            val counts = state.documentCounts(search.text, bookmarksOnly)
            categoryBar.removeAll()
            fun chip(label: String, selected: Boolean, onClick: () -> Unit) = JButton(label).apply {
                font = DesktopTheme.body(12f, Font.BOLD)
                background = if (selected) DesktopTheme.palette.indigo else DesktopTheme.palette.card
                foreground = if (selected) java.awt.Color.WHITE else DesktopTheme.palette.ink
                isOpaque = true
                addActionListener { onClick() }
            }
            val total = counts.values.sum()
            categoryBar.add(chip("${s.allDocuments} $total", category == null) { category = null; refresh() })
            WorkspaceDocumentType.entries.filter { (counts[it] ?: 0) > 0 }.forEach { type ->
                categoryBar.add(chip("${type.label} ${counts[type]}", category == type) { category = type; refresh() })
            }
            categoryBar.revalidate()
            categoryBar.repaint()

            val items = state.documentsByCategory(search.text, bookmarksOnly, category)
            val prev = list.selectedValue?.id
            listModel.clear()
            listModel.addAll(items)
            if (prev != null) {
                items.indexOfFirst { it.id == prev }.takeIf { it >= 0 }?.let { list.selectedIndex = it }
            }
            status.text = when {
                items.isEmpty() && search.text.isNotBlank() -> s.noMatchingDocuments
                items.isEmpty() && bookmarksOnly -> s.noBookmarks
                items.isEmpty() -> s.noDocuments
                else -> "${items.size} file${if (items.size == 1) "" else "s"}"
            }
        }
        search.onTextChange(::refresh)

        val actions = JPanel(FlowLayout(FlowLayout.LEADING, 6, 4)).apply {
            isOpaque = false
            add(primaryButton("Import") { importDocuments(status, ::refresh) })
            add(secondaryButton("Preview") { list.selectedValue?.let { previewDocument(it, status, ::refresh) } })
            add(secondaryButton("Open") { list.selectedValue?.let { openDocument(it, status); refresh() } })
            add(secondaryButton("Bookmark") {
                list.selectedValue?.let { doc ->
                    if (commit(status) { state.toggleBookmark(doc.id) }) refresh()
                }
            })
            add(secondaryButton("Rename") {
                list.selectedValue?.let { doc ->
                    val input = JOptionPane.showInputDialog(parent, "New name:", doc.name)
                    if (!input.isNullOrBlank()) {
                        runCatching {
                            commit(status) { state.renameDocument(doc.id, input) }
                        }.onFailure { status.text = it.message ?: "Could not rename." }
                        refresh()
                    }
                }
            })
            add(secondaryButton("Save a copy") {
                list.selectedValue?.let { doc ->
                    val src = copyPath(doc).toFile()
                    if (!src.isFile) { status.text = "File copy unavailable."; return@let }
                    val picker = JFileChooser().apply { selectedFile = File(doc.name) }
                    if (picker.showSaveDialog(parent) == JFileChooser.APPROVE_OPTION) {
                        runCatching { src.copyTo(picker.selectedFile, overwrite = false); status.text = "Copy saved." }
                            .onFailure { status.text = "Could not save copy. Choose a new filename." }
                    }
                }
            })
            add(secondaryButton("Send to Tool") {
                list.selectedValue?.let { doc ->
                    val src = copyPath(doc).toFile()
                    if (!src.isFile) { status.text = "File copy unavailable."; return@let }
                    val targetTool = when (doc.type) {
                        WorkspaceDocumentType.PDF -> PdfTool.COMPRESS
                        WorkspaceDocumentType.IMAGE -> PdfTool.IMAGE
                        WorkspaceDocumentType.WORD -> PdfTool.WORD
                        WorkspaceDocumentType.EXCEL, WorkspaceDocumentType.CSV -> PdfTool.EXCEL
                        WorkspaceDocumentType.PPT -> PdfTool.SLIDES
                        else -> PdfTool.TEXT
                    }
                    onOpenTool(targetTool, listOf(src))
                }
            })
            add(secondaryButton("Remove") {
                list.selectedValue?.takeIf { confirmDialog(parent, "Remove this imported copy?") }?.let { doc ->
                    if (commit(status) { state.removeDocument(doc.id) }) {
                        runCatching { Files.deleteIfExists(copyPath(doc)); Files.deleteIfExists(copyPath(doc).parent) }
                        refresh()
                    }
                }
            })
        }
        val top = verticalPanel().apply {
            isOpaque = false
            add(StudioHeroPanel().apply {
                layout = BoxLayout(this, BoxLayout.Y_AXIS)
                add(headingLabel(if (bookmarksOnly) s.bookmarks else s.library, 24f, java.awt.Color.WHITE))
                add(bodyLabel(if (bookmarksOnly) s.searchBookmarks else s.searchDocuments, 12.5f, java.awt.Color(0xE5, 0xE6, 0xFF)))
            })
            add(Box.createVerticalStrut(8))
            add(JPanel(BorderLayout(8, 0)).apply {
                isOpaque = false
                add(JLabel("Search"), BorderLayout.WEST)
                add(search, BorderLayout.CENTER)
            })
            add(JScrollPane(categoryBar).apply { border = null; viewport.isOpaque = false; isOpaque = false })
        }
        refresh()
        return paddedPanel(top = top, body = JScrollPane(list), bottom = verticalPanel(actions, status))
    }

    // ---- Gallery ----

    fun buildGallery(): JComponent {
        val status = bodyLabel("Import photos or videos to organize them in Gallery.")
        var section = WorkspaceGallerySection.LIBRARY
        var selectedAlbum: String? = null
        val search = JTextField(16)
        val sortBox = JComboBox(WorkspaceGallerySort.entries.toTypedArray())
        val albumBox = JComboBox<String>()
        val listModel = DefaultListModel<LibraryDocument>()
        val list = JList(listModel).apply {
            selectionMode = ListSelectionModel.MULTIPLE_INTERVAL_SELECTION
            cellRenderer = object : DefaultListCellRenderer() {
                override fun getListCellRendererComponent(
                    list: JList<*>, value: Any?, index: Int, isSelected: Boolean, cellHasFocus: Boolean,
                ): Component {
                    val doc = value as? LibraryDocument
                    val text = if (doc == null) "" else {
                        val fav = if (doc.bookmarked) "♥ " else ""
                        "$fav[${doc.type.label}] ${doc.name}"
                    }
                    return super.getListCellRendererComponent(list, text, index, isSelected, cellHasFocus)
                }
            }
        }
        fun refreshAlbums() {
            val prev = selectedAlbum
            albumBox.removeAllItems()
            albumBox.addItem("All albums")
            state.albums().forEach { albumBox.addItem(it.name) }
            if (prev != null) albumBox.selectedItem = prev
        }
        fun refresh() {
            val sort = sortBox.selectedItem as? WorkspaceGallerySort ?: WorkspaceGallerySort.RECENT
            val items = state.mediaItems(section, selectedAlbum, search.text, sort)
            listModel.clear()
            listModel.addAll(items)
            status.text = if (items.isEmpty()) "No media items in ${section.label}." else "${items.size} item(s)"
        }
        val sectionRow = JPanel(FlowLayout(FlowLayout.LEADING, 6, 4)).apply {
            isOpaque = false
            WorkspaceGallerySection.entries.forEach { target ->
                add(secondaryButton(target.label) {
                    section = target
                    if (target != WorkspaceGallerySection.ALBUMS) selectedAlbum = null
                    refresh()
                })
            }
        }
        search.onTextChange(::refresh)
        sortBox.addActionListener { refresh() }
        albumBox.addActionListener {
            selectedAlbum = (albumBox.selectedItem as? String)?.takeUnless { it == "All albums" }
            if (selectedAlbum != null) section = WorkspaceGallerySection.ALBUMS
            refresh()
        }
        val actions = JPanel(FlowLayout(FlowLayout.LEADING, 6, 4)).apply {
            isOpaque = false
            add(primaryButton("Import media") { importDocuments(status) { refreshAlbums(); refresh() } })
            add(secondaryButton("View") {
                val items = (0 until listModel.size()).map(listModel::get)
                val selected = list.selectedValue ?: return@secondaryButton
                if (selected.type == WorkspaceDocumentType.VIDEO) {
                    openDocument(selected, status)
                } else {
                    val images = items.filter { it.type == WorkspaceDocumentType.IMAGE }
                    val idx = images.indexOfFirst { it.id == selected.id }.coerceAtLeast(0)
                    showImageListViewerDialog(
                        parent, "Gallery",
                        loader = { i -> runCatching { ImageIO.read(copyPath(images[i]).toFile()) }.getOrNull() },
                        count = images.size,
                        startIndex = idx,
                    )
                }
            })
            add(secondaryButton("Favorite") {
                list.selectedValuesList.forEach { commit(status) { state.toggleBookmark(it.id) } }
                refresh()
            })
            add(secondaryButton("Add to album") {
                val chosen = list.selectedValuesList
                if (chosen.isEmpty()) { status.text = "Select one or more items first."; return@secondaryButton }
                val name = JOptionPane.showInputDialog(parent, "Album name:")
                if (!name.isNullOrBlank()) {
                    commit(status) { state.saveAlbum(name, chosen.map { it.id }) }
                    refreshAlbums(); refresh()
                }
            })
            add(secondaryButton("Delete album") {
                val target = selectedAlbum ?: return@secondaryButton
                if (confirmDialog(parent, "Remove album \"$target\"? Your files remain in Library.")) {
                    commit(status) { state.removeAlbum(target) }
                    selectedAlbum = null
                    refreshAlbums(); refresh()
                }
            })
            add(secondaryButton("Create PDF") {
                val images = list.selectedValuesList.filter { it.type == WorkspaceDocumentType.IMAGE }.map { copyPath(it).toFile() }
                if (images.isEmpty()) status.text = "Select one or more images."
                else onOpenTool(PdfTool.IMAGE, images)
            })
            add(secondaryButton("Private gallery") { onNavigate(DesktopSection.PRIVATE_GALLERY) })
        }
        refreshAlbums(); refresh()
        val top = verticalPanel(
            StudioHeroPanel().apply {
                layout = BoxLayout(this, BoxLayout.Y_AXIS)
                add(headingLabel(strings().gallery, 24f, java.awt.Color.WHITE))
                add(bodyLabel("Photos, videos, albums, favorites, and Images to PDF.", 12.5f, java.awt.Color(0xE5, 0xE6, 0xFF)))
            },
            sectionRow,
            JPanel(FlowLayout(FlowLayout.LEADING, 6, 4)).apply {
                isOpaque = false
                add(JLabel("Search")); add(search)
                add(JLabel("Sort")); add(sortBox)
                add(JLabel("Album")); add(albumBox)
            },
        )
        return paddedPanel(top = top, body = JScrollPane(list), bottom = verticalPanel(actions, status))
    }

    // ---- Notes ----

    fun buildNotes(): JComponent {
        val status = bodyLabel(" ")
        var section = NotesSection.NOTES
        var activeLabel: String? = null
        var calendarDay: String? = null
        val search = JTextField(16)
        val sortBox = JComboBox(NotesSort.entries.toTypedArray()).apply { selectedItem = state.settings().notesSort }
        val labelBox = JComboBox<String>()
        val dateField = JTextField(10).apply { toolTipText = "YYYY-MM-DD" }
        val noteList = recordList<WorkspaceNote> { note ->
            val pin = if (note.pinned) "★ " else ""
            val tags = if (note.labels.isEmpty()) "" else " [${note.labels.joinToString()}]"
            val color = if (note.color == NoteColor.DEFAULT) "" else " (${note.color.label})"
            "$pin${note.displayTitle}$color$tags"
        }
        val taskList = recordList<WorkspaceTask> { (if (it.done) "✓ " else "○ ") + it.text }
        val voiceList = recordList<WorkspaceVoice> { "Voice recording · ${formatVoiceClock(it.durationMs)}" }
        val photoList = recordList<String> { "Attachment · ${it.take(8)}" }

        val title = JTextField(20)
        val body = JTextArea(5, 22).apply { lineWrap = true; wrapStyleWord = true }
        val checklist = JCheckBox("Checklist")
        val taskLines = JTextArea(3, 22)
        val labelsInput = JTextField(16)
        val colorBox = JComboBox(NoteColor.entries.toTypedArray())
        val reminderField = JTextField(16).apply { toolTipText = "YYYY-MM-DD HH:mm" }
        val editorCard = StudioGlassPanel().apply { layout = BoxLayout(this, BoxLayout.Y_AXIS) }
        var selectedId: String? = null

        fun refreshLabels() {
            val prev = activeLabel
            labelBox.removeAllItems()
            labelBox.addItem("All labels")
            state.allNoteLabels().forEach { labelBox.addItem(it) }
            if (prev != null) labelBox.selectedItem = prev
        }
        fun refreshList() {
            val sort = sortBox.selectedItem as? NotesSort ?: NotesSort.RECENT
            noteList.replaceItems(state.notesFiltered(search.text, section, activeLabel, calendarDay, sort))
        }
        fun edit(note: WorkspaceNote?) {
            selectedId = note?.id
            title.text = note?.title.orEmpty()
            body.text = note?.body.orEmpty()
            checklist.isSelected = note?.checklist == true
            taskLines.text = note?.tasks?.joinToString("\n") { it.text }.orEmpty()
            taskList.replaceItems(note?.tasks.orEmpty())
            labelsInput.text = note?.labels?.joinToString(", ").orEmpty()
            colorBox.selectedItem = note?.color ?: NoteColor.DEFAULT
            reminderField.text = note?.reminderAt?.let(::formatDateTime).orEmpty()
            photoList.replaceItems(note?.photos.orEmpty())
            voiceList.replaceItems(note?.voices.orEmpty())
        }

        val sectionsBar = JPanel(FlowLayout(FlowLayout.LEADING, 4, 2)).apply {
            isOpaque = false
            NotesSection.entries.forEach { target ->
                add(secondaryButton(target.title) {
                    section = target
                    calendarDay = if (target == NotesSection.CALENDAR) dateField.text.trim().ifBlank { null } else null
                    refreshList()
                })
            }
        }
        search.onTextChange(::refreshList)
        sortBox.addActionListener {
            val sort = sortBox.selectedItem as? NotesSort ?: NotesSort.RECENT
            commit(status) { state.updateSettings(notesSort = sort) }
            refreshList()
        }
        labelBox.addActionListener {
            activeLabel = (labelBox.selectedItem as? String)?.takeUnless { it == "All labels" }
            refreshList()
        }
        dateField.onTextChange {
            if (section == NotesSection.CALENDAR) {
                calendarDay = dateField.text.trim().ifBlank { null }
                refreshList()
            }
        }
        noteList.addListSelectionListener {
            if (!it.valueIsAdjusting) noteList.selectedValue?.let(::edit)
        }

        val left = paddedPanel(
            top = verticalPanel(
                sectionsBar,
                rowPanel("Search", search),
                JPanel(FlowLayout(FlowLayout.LEADING, 4, 2)).apply {
                    isOpaque = false
                    add(sortBox); add(labelBox); add(JLabel("Date:")); add(dateField)
                },
            ),
            body = JScrollPane(noteList),
            bottom = JPanel(FlowLayout(FlowLayout.LEADING, 4, 2)).apply {
                isOpaque = false
                add(primaryButton("New") { edit(null) })
                add(secondaryButton("Backup ZIP") { backupNotes(status) })
                add(secondaryButton("Restore ZIP") { restoreNotes(status) { refreshLabels(); refreshList() } })
            },
        )

        val recordButton = JButton("Record voice")
        recordButton.addActionListener {
            val note = state.allNotes().firstOrNull { it.id == selectedId }
            if (note == null) { status.text = "Save the note first before recording voice."; return@addActionListener }
            if (recorder.recording) {
                val clipId = UUID.randomUUID().toString()
                val file = noteAssetFile(note.id, "voice", "$clipId.wav")
                val duration = runCatching { recorder.stopToFile(file) }.getOrElse {
                    status.text = "Could not save voice recording."
                    recordButton.text = "Record voice"
                    return@addActionListener
                }
                recordButton.text = "Record voice"
                if (duration > 0L) {
                    commit(status) { state.addNoteVoice(note.id, WorkspaceVoice(clipId, duration), System.currentTimeMillis()) }
                    edit(state.allNotes().firstOrNull { it.id == note.id })
                    status.text = "Voice note saved."
                }
            } else {
                runCatching {
                    recorder.start()
                    recordButton.text = "Stop recording"
                    status.text = "Recording voice…"
                }.onFailure { status.text = "Microphone unavailable on this device." }
            }
        }

        editorCard.apply {
            add(rowPanel("Title", title))
            add(bodyLabel("Body")); add(JScrollPane(body))
            add(JPanel(FlowLayout(FlowLayout.LEADING, 6, 2)).apply {
                isOpaque = false
                add(checklist); add(JLabel("Color")); add(colorBox)
            })
            add(rowPanel("Labels (comma-separated)", labelsInput))
            add(rowPanel("Note reminder (YYYY-MM-DD HH:mm)", reminderField))
            add(bodyLabel("Checklist items (one per line)")); add(JScrollPane(taskLines))
            add(JScrollPane(taskList).apply { preferredSize = Dimension(120, 68) })
            add(bodyLabel("Attachments & Sketches"))
            add(JScrollPane(photoList).apply { preferredSize = Dimension(120, 56) })
            add(bodyLabel("Voice recordings"))
            add(JScrollPane(voiceList).apply { preferredSize = Dimension(120, 56) })
            add(JPanel(FlowLayout(FlowLayout.LEADING, 4, 4)).apply {
                isOpaque = false
                add(primaryButton("Save") {
                    if (listOf(title.text, body.text, taskLines.text).all(String::isBlank)) {
                        status.text = "Enter a title, text, or a checklist item."
                        return@primaryButton
                    }
                    val remTime = reminderField.text.trim().takeIf(String::isNotEmpty)?.let(::parseDateTime)
                    var saved: WorkspaceNote? = null
                    if (commit(status) {
                            val now = System.currentTimeMillis()
                            saved = state.saveNote(selectedId, title.text, body.text, checklist.isSelected, taskLines.text, now)
                            val id = saved!!.id
                            state.updateNoteOrganization(id, colorBox.selectedItem as NoteColor, labelsInput.text, now)
                            state.setNoteReminder(id, remTime, now)
                            saved = state.allNotes().firstOrNull { it.id == id }
                        }
                    ) {
                        edit(saved); refreshLabels(); refreshList(); status.text = "Note saved."
                    }
                })
                add(secondaryButton("Toggle task") {
                    val id = selectedId ?: return@secondaryButton
                    val task = taskList.selectedValue ?: return@secondaryButton
                    if (commit(status) { state.toggleTask(id, task.id, System.currentTimeMillis()) }) {
                        edit(state.allNotes().firstOrNull { it.id == id }); refreshList()
                    }
                })
                add(secondaryButton("Pin/Unpin") {
                    selectedId?.let { if (commit(status) { state.toggleNotePin(it) }) refreshList() }
                })
                add(secondaryButton("Attach photo") {
                    val id = selectedId ?: run { status.text = "Save note first."; return@secondaryButton }
                    val picker = JFileChooser().apply {
                        fileFilter = FileNameExtensionFilter("Images", "png", "jpg", "jpeg", "gif", "bmp")
                    }
                    if (picker.showOpenDialog(parent) == JFileChooser.APPROVE_OPTION) {
                        val photoId = UUID.randomUUID().toString()
                        val target = noteAssetFile(id, "photos", photoId)
                        runCatching {
                            target.parentFile?.mkdirs()
                            picker.selectedFile.copyTo(target, overwrite = true)
                            commit(status) { state.addNotePhoto(id, photoId, System.currentTimeMillis()) }
                            edit(state.allNotes().firstOrNull { it.id == id })
                            status.text = "Photo attached."
                        }.onFailure { status.text = "Could not attach photo." }
                    }
                })
                add(secondaryButton("Sketch") {
                    val id = selectedId ?: run { status.text = "Save note first."; return@secondaryButton }
                    openSketchDialog(parent)?.let { img ->
                        val photoId = UUID.randomUUID().toString()
                        val target = noteAssetFile(id, "photos", photoId)
                        runCatching {
                            target.parentFile?.mkdirs()
                            ImageIO.write(img, "png", target)
                            commit(status) { state.addNotePhoto(id, photoId, System.currentTimeMillis()) }
                            edit(state.allNotes().firstOrNull { it.id == id })
                            status.text = "Sketch saved."
                        }.onFailure { status.text = "Could not save sketch." }
                    }
                })
                add(secondaryButton("View photo") {
                    val id = selectedId ?: return@secondaryButton
                    val photoId = photoList.selectedValue ?: return@secondaryButton
                    showDocumentPreviewDialog(parent, noteAssetFile(id, "photos", photoId))
                })
                add(recordButton)
                add(secondaryButton("Play voice") {
                    val id = selectedId ?: return@secondaryButton
                    val clip = voiceList.selectedValue ?: return@secondaryButton
                    activeClip?.stop(); activeClip?.close()
                    activeClip = playWavClip(noteAssetFile(id, "voice", "${clip.id}.wav")) { status.text = it }
                })
                add(secondaryButton("Archive/Restore") {
                    val id = selectedId ?: return@secondaryButton
                    val note = state.allNotes().firstOrNull { it.id == id } ?: return@secondaryButton
                    val next = if (note.location == NoteLocation.ACTIVE) NoteLocation.ARCHIVE else NoteLocation.ACTIVE
                    if (commit(status) { state.moveNote(id, next, System.currentTimeMillis()) }) { refreshLabels(); refreshList() }
                })
                add(secondaryButton("Trash/Delete") {
                    val id = selectedId ?: return@secondaryButton
                    val note = state.allNotes().firstOrNull { it.id == id } ?: return@secondaryButton
                    if (note.location != NoteLocation.TRASH) {
                        if (commit(status) { state.moveNote(id, NoteLocation.TRASH, System.currentTimeMillis()) }) { refreshLabels(); refreshList() }
                    } else if (confirmDialog(parent, "Delete this note permanently?")) {
                        if (commit(status) { state.removeNote(id) }) {
                            runCatching { noteAssetsDir.resolve(id).toFile().deleteRecursively() }
                            edit(null); refreshLabels(); refreshList()
                        }
                    }
                })
                add(secondaryButton("Export TXT") {
                    state.allNotes().firstOrNull { it.id == selectedId }?.let { exportNoteText(it.exportText(), status) }
                })
                add(secondaryButton("Export PDF") {
                    state.allNotes().firstOrNull { it.id == selectedId }?.let { exportNotePdf(it.exportText(), status) }
                })
            })
        }
        refreshLabels(); refreshList()
        return paddedPanel(
            body = JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, JScrollPane(editorCard)).apply { resizeWeight = 0.40 },
            bottom = status,
        )
    }

    // ---- Reminders ----

    fun buildReminders(): JComponent {
        val status = bodyLabel("Due alerts display via system notifications and while One App is open.")
        var currentView = ReminderView.ALL
        var selectedListId: String? = null
        val search = JTextField(16)
        val listCombo = JComboBox<ReminderList>()
        val remList = recordList<WorkspaceReminder> { r ->
            val flag = if (r.flagged) "⚑ " else ""
            val done = if (r.isCompleted) "✓ " else "○ "
            val due = r.alertAt?.let { " · ${formatDateTime(it)}" } ?: " · No date"
            val rep = if (r.repeat != RepeatRule.NONE) " (${r.repeat.title})" else ""
            val steps = if (r.steps.isNotEmpty()) " [${r.steps.count { it.complete }}/${r.steps.size}]" else ""
            "$done$flag${r.title}$due$rep$steps"
        }
        val title = JTextField(20)
        val details = JTextArea(3, 20).apply { lineWrap = true; wrapStyleWord = true }
        val dueField = JTextField(16)
        val tagsField = JTextField(16)
        val flagCheck = JCheckBox("Flagged")
        val repeatBox = JComboBox(RepeatRule.entries.toTypedArray())
        val assignListBox = JComboBox<ReminderList>()
        val stepLines = JTextArea(3, 20).apply { toolTipText = "One subtask per line" }
        var editingId: String? = null

        fun refreshLists() {
            val all = listOf(ReminderList(INBOX_LIST_ID, "Inbox")) + state.reminderLists()
            listCombo.removeAllItems(); assignListBox.removeAllItems()
            listCombo.addItem(ReminderList("", "All lists"))
            all.forEach { listCombo.addItem(it); assignListBox.addItem(it) }
        }
        fun refresh() {
            remList.replaceItems(state.remindersByView(currentView, selectedListId, search.text, System.currentTimeMillis()))
        }
        fun edit(r: WorkspaceReminder?) {
            editingId = r?.id
            title.text = r?.title.orEmpty()
            details.text = r?.details.orEmpty()
            dueField.text = r?.dueAt?.let(::formatDateTime).orEmpty()
            tagsField.text = r?.tags?.joinToString(", ").orEmpty()
            flagCheck.isSelected = r?.flagged == true
            repeatBox.selectedItem = r?.repeat ?: RepeatRule.NONE
            stepLines.text = r?.steps?.joinToString("\n") { it.title }.orEmpty()
            val targetId = r?.listId ?: INBOX_LIST_ID
            for (i in 0 until assignListBox.itemCount) {
                if (assignListBox.getItemAt(i).id == targetId) { assignListBox.selectedIndex = i; break }
            }
        }
        listCombo.renderer = object : DefaultListCellRenderer() {
            override fun getListCellRendererComponent(list: JList<*>, value: Any?, index: Int, isSelected: Boolean, cellHasFocus: Boolean) =
                super.getListCellRendererComponent(list, (value as? ReminderList)?.title ?: "", index, isSelected, cellHasFocus)
        }
        assignListBox.renderer = listCombo.renderer
        listCombo.addActionListener {
            val item = listCombo.selectedItem as? ReminderList
            selectedListId = item?.id?.takeIf(String::isNotEmpty)
            refresh()
        }
        search.onTextChange(::refresh)
        remList.addListSelectionListener { if (!it.valueIsAdjusting) remList.selectedValue?.let(::edit) }

        val viewsBar = JPanel(FlowLayout(FlowLayout.LEADING, 4, 2)).apply {
            isOpaque = false
            ReminderView.entries.forEach { v ->
                add(secondaryButton(v.title) { currentView = v; selectedListId = null; refresh() })
            }
        }
        val left = paddedPanel(
            top = verticalPanel(
                viewsBar,
                rowPanel("Search", search),
                JPanel(FlowLayout(FlowLayout.LEADING, 4, 2)).apply {
                    isOpaque = false
                    add(listCombo)
                    add(secondaryButton("+ List") {
                        val name = JOptionPane.showInputDialog(parent, "List name:")
                        if (!name.isNullOrBlank()) {
                            commit(status) { state.saveReminderList(null, name) }
                            refreshLists()
                        }
                    })
                    add(secondaryButton("Delete list") {
                        val target = selectedListId?.takeUnless { it == INBOX_LIST_ID } ?: return@secondaryButton
                        if (confirmDialog(parent, "Delete this list? Its reminders move to Inbox.")) {
                            commit(status) { state.removeReminderList(target) }
                            selectedListId = null
                            refreshLists(); refresh()
                        }
                    })
                },
            ),
            body = JScrollPane(remList),
            bottom = JPanel(FlowLayout(FlowLayout.LEADING, 4, 2)).apply {
                isOpaque = false
                add(primaryButton("New") { edit(null) })
                add(secondaryButton("Complete/Reopen") {
                    remList.selectedValue?.let {
                        if (commit(status) { state.toggleReminderDone(it.id, System.currentTimeMillis()) }) refresh()
                    }
                })
                add(secondaryButton("Flag") {
                    remList.selectedValue?.let { if (commit(status) { state.toggleReminderFlag(it.id) }) refresh() }
                })
                add(secondaryButton("Snooze 10m") {
                    remList.selectedValue?.takeIf { it.active }?.let {
                        if (commit(status) { state.snoozeReminder(it.id, System.currentTimeMillis() + 600_000L) }) refresh()
                    }
                })
            },
        )
        val editor = StudioGlassPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            add(rowPanel("Title", title))
            add(rowPanel("Due (YYYY-MM-DD HH:mm, blank for unscheduled)", dueField))
            add(JPanel(FlowLayout(FlowLayout.LEADING, 4, 2)).apply {
                isOpaque = false
                add(secondaryButton("Today 6 PM") {
                    dueField.text = formatDateTime(LocalDate.now().atTime(18, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
                })
                add(secondaryButton("Tomorrow 9 AM") {
                    dueField.text = formatDateTime(LocalDate.now().plusDays(1).atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
                })
                add(secondaryButton("Clear date") { dueField.text = "" })
            })
            add(JPanel(FlowLayout(FlowLayout.LEADING, 6, 2)).apply {
                isOpaque = false
                add(JLabel("Repeat")); add(repeatBox)
                add(JLabel("List")); add(assignListBox)
                add(flagCheck)
            })
            add(rowPanel("Tags (comma-separated)", tagsField))
            add(bodyLabel("Notes")); add(JScrollPane(details))
            add(bodyLabel("Subtasks (one per line)")); add(JScrollPane(stepLines))
            add(JPanel(FlowLayout(FlowLayout.LEADING, 6, 4)).apply {
                isOpaque = false
                add(primaryButton("Save") {
                    val dueAt = dueField.text.trim().takeIf(String::isNotEmpty)?.let(::parseDateTime)
                    if (dueField.text.isNotBlank() && dueAt == null) {
                        status.text = "Use date format YYYY-MM-DD HH:mm."
                        return@primaryButton
                    }
                    if (title.text.isBlank()) {
                        status.text = "Enter a reminder title."
                        return@primaryButton
                    }
                    val existingSteps = editingId?.let { state.reminderById(it)?.steps }.orEmpty().associateBy { it.title }
                    val steps = stepLines.text.lineSequence().map(String::trim).filter(String::isNotEmpty).map { line ->
                        existingSteps[line] ?: ReminderStep(state.generateId(), line)
                    }.toList()
                    val listId = (assignListBox.selectedItem as? ReminderList)?.id ?: INBOX_LIST_ID
                    var saved: WorkspaceReminder? = null
                    if (commit(status) {
                            saved = state.saveRichReminder(
                                editingId, title.text, details.text, dueAt, listId, tagsField.text,
                                flagCheck.isSelected, repeatBox.selectedItem as RepeatRule, steps,
                            )
                        }
                    ) {
                        edit(saved); refresh(); status.text = "Reminder saved."
                    }
                })
                add(secondaryButton("Trash / Delete") {
                    val id = editingId ?: return@secondaryButton
                    val r = state.reminderById(id) ?: return@secondaryButton
                    if (!r.isDeleted) {
                        if (commit(status) { state.trashReminder(id, System.currentTimeMillis()) }) { edit(null); refresh() }
                    } else if (confirmDialog(parent, "Delete this reminder permanently?")) {
                        if (commit(status) { state.removeReminder(id) }) { edit(null); refresh() }
                    }
                })
                add(secondaryButton("Recover") {
                    val id = editingId ?: return@secondaryButton
                    if (commit(status) { state.recoverReminder(id) }) { edit(state.reminderById(id)); refresh() }
                })
            })
        }
        refreshLists(); edit(null); refresh()
        return paddedPanel(
            body = JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, JScrollPane(editor)).apply { resizeWeight = 0.45 },
            bottom = status,
        )
    }

    fun startReminderPolling(statusSink: (String) -> Unit) {
        if (SystemTray.isSupported() && trayIcon == null) {
            runCatching {
                val img = BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB).apply {
                    val g = createGraphics()
                    g.color = DesktopTheme.palette.indigo
                    g.fillOval(1, 1, 14, 14)
                    g.dispose()
                }
                val icon = TrayIcon(img, "One App")
                SystemTray.getSystemTray().add(icon)
                trayIcon = icon
            }
        }
        reminderTimer?.stop()
        reminderTimer = Timer(15_000) {
            val due = state.dueReminders(System.currentTimeMillis())
            if (due.isNotEmpty() && commit { due.forEach { state.markReminderAlerted(it.id, it.alertAt ?: return@forEach) } }) {
                val text = due.joinToString(prefix = "Due: ") { it.title }
                statusSink(text)
                trayIcon?.displayMessage("One App reminder", text, TrayIcon.MessageType.INFO)
            }
        }.apply { start() }
    }

    // ---- Private Gallery (PBKDF2 + AES-256-GCM) ----

    fun buildPrivateGallery(): JComponent {
        val root = JPanel(BorderLayout(8, 8)).apply { isOpaque = false; border = BorderFactory.createEmptyBorder(16, 16, 16, 16) }
        val status = bodyLabel("Encrypted copies, completely separate from your document library.")
        val search = JTextField(16)
        val favorites = JCheckBox("Favorites only")
        val sortBox = JComboBox(WorkspaceGallerySort.entries.toTypedArray())
        val listModel = DefaultListModel<PrivatePhotoItem>()
        val list = JList(listModel).apply {
            cellRenderer = object : DefaultListCellRenderer() {
                override fun getListCellRendererComponent(list: JList<*>, value: Any?, index: Int, isSelected: Boolean, cellHasFocus: Boolean): Component {
                    val item = value as? PrivatePhotoItem
                    val text = if (item == null) "" else "${if (item.favorite) "♥ " else ""}${item.name} · ${formatFileSizeBytes(item.bytes.toLong())}"
                    return super.getListCellRendererComponent(list, text, index, isSelected, cellHasFocus)
                }
            }
        }

        fun renderView() {
            root.removeAll()
            val session = vaultSession
            if (session == null) {
                val initialized = vault.isInitialized()
                val pass1 = JPasswordField(18)
                val pass2 = JPasswordField(18)
                val card = StudioGlassPanel().apply {
                    layout = BoxLayout(this, BoxLayout.Y_AXIS)
                    add(headingLabel(if (initialized) "Private Gallery is locked" else "Set up Private Gallery", 22f))
                    add(Box.createVerticalStrut(6))
                    add(bodyLabel("Protected with AES-256-GCM encryption and PBKDF2. Locks automatically when this window loses focus."))
                    add(Box.createVerticalStrut(12))
                    add(rowPanel("Passphrase", pass1))
                    if (!initialized) add(rowPanel("Confirm passphrase", pass2))
                    add(Box.createVerticalStrut(10))
                    add(primaryButton(if (initialized) "Unlock" else "Create vault") {
                        val p1 = pass1.password
                        val p2 = pass2.password
                        try {
                            if (!initialized && !p1.contentEquals(p2)) {
                                status.text = "Passphrases do not match."
                                return@primaryButton
                            }
                            val opened = if (initialized) vault.unlock(p1) else vault.setup(p1)
                            vaultSession = opened
                            vaultItems = vault.list(opened)
                            status.text = "Private gallery unlocked."
                            renderView()
                        } catch (error: Exception) {
                            status.text = error.message ?: "Could not unlock private gallery."
                        } finally {
                            p1.fill('\u0000')
                            p2.fill('\u0000')
                            pass1.text = ""
                            pass2.text = ""
                        }
                    })
                    add(Box.createVerticalStrut(8))
                    add(status)
                }
                root.add(card, BorderLayout.NORTH)
            } else {
                fun refreshVault() {
                    val sort = sortBox.selectedItem as? WorkspaceGallerySort ?: WorkspaceGallerySort.RECENT
                    val items = vaultCatalog.filter(vaultItems, search.text, favorites.isSelected, sort)
                    listModel.clear()
                    listModel.addAll(items)
                    status.text = "${items.size} private photo(s)"
                }
                search.onTextChange(::refreshVault)
                favorites.addActionListener { refreshVault() }
                sortBox.addActionListener { refreshVault() }
                root.add(verticalPanel(
                    JPanel(FlowLayout(FlowLayout.LEADING, 6, 4)).apply {
                        isOpaque = false
                        add(headingLabel(strings().privateGallery, 22f))
                        add(secondaryButton("Lock") { lockPrivateGallery() })
                    },
                    JPanel(FlowLayout(FlowLayout.LEADING, 6, 4)).apply {
                        isOpaque = false
                        add(JLabel("Search")); add(search); add(favorites); add(sortBox)
                    },
                ), BorderLayout.NORTH)
                root.add(JScrollPane(list), BorderLayout.CENTER)
                root.add(verticalPanel(
                    JPanel(FlowLayout(FlowLayout.LEADING, 6, 4)).apply {
                        isOpaque = false
                        add(primaryButton("Import images") {
                            val picker = JFileChooser().apply {
                                isMultiSelectionEnabled = true
                                fileFilter = FileNameExtensionFilter("Images", "png", "jpg", "jpeg", "gif", "bmp", "webp")
                            }
                            if (picker.showOpenDialog(parent) == JFileChooser.APPROVE_OPTION) {
                                var count = 0
                                picker.selectedFiles.forEach { file ->
                                    runCatching { vault.copyIn(session, file); count++ }
                                }
                                vaultItems = runCatching { vault.list(session) }.getOrDefault(vaultItems)
                                refreshVault()
                                status.text = "Imported $count of ${picker.selectedFiles.size} private copies."
                            }
                        })
                        add(secondaryButton("View") {
                            val visible = (0 until listModel.size()).map(listModel::get)
                            val sel = list.selectedValue ?: return@secondaryButton
                            val idx = visible.indexOfFirst { it.id == sel.id }.coerceAtLeast(0)
                            showImageListViewerDialog(
                                parent, "Private photo",
                                loader = { i ->
                                    runCatching {
                                        val bytes = vault.read(session, visible[i].id)
                                        try { ImageIO.read(ByteArrayInputStream(bytes)) } finally { bytes.fill(0) }
                                    }.getOrNull()
                                },
                                count = visible.size,
                                startIndex = idx,
                            )
                        })
                        add(secondaryButton("Favorite") {
                            val sel = list.selectedValue ?: return@secondaryButton
                            vaultItems = runCatching { vault.setFavorite(session, sel.id, !sel.favorite) }.getOrDefault(vaultItems)
                            refreshVault()
                        })
                        add(secondaryButton("Delete") {
                            val sel = list.selectedValue ?: return@secondaryButton
                            if (confirmDialog(parent, "Delete this private copy permanently?")) {
                                vaultItems = runCatching { vault.delete(session, sel.id) }.getOrDefault(vaultItems)
                                refreshVault()
                            }
                        })
                    },
                    status,
                ), BorderLayout.SOUTH)
                refreshVault()
            }
            root.revalidate()
            root.repaint()
        }
        vaultLockCallback = { renderView() }
        renderView()
        return root
    }

    // ---- Settings ----

    fun buildSettings(): JComponent {
        val s = strings()
        val settings = state.settings()
        val card = StudioGlassPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            add(headingLabel(s.selectTheme, 17f))
            add(Box.createVerticalStrut(6))
            val themeBox = JComboBox(WorkspaceThemeConfig.entries.toTypedArray()).apply { selectedItem = settings.theme }
            themeBox.addActionListener {
                val chosen = themeBox.selectedItem as WorkspaceThemeConfig
                commit { state.updateSettings(theme = chosen) }
                DesktopTheme.apply(chosen)
                onThemeOrLanguageChanged()
            }
            add(themeBox)
            add(Box.createVerticalStrut(14))
            add(headingLabel(s.languageLabel, 17f))
            add(Box.createVerticalStrut(6))
            val langBox = JComboBox(WorkspaceLanguage.entries.toTypedArray()).apply { selectedItem = settings.language }
            langBox.addActionListener {
                val chosen = langBox.selectedItem as WorkspaceLanguage
                commit { state.updateSettings(language = chosen) }
                onThemeOrLanguageChanged()
            }
            add(langBox)
            add(Box.createVerticalStrut(16))
            add(headingLabel(s.notifications, 16f))
            add(bodyLabel(if (SystemTray.isSupported()) "System tray reminder alerts enabled while app runs." else "In-app reminder alerts active while app runs."))
            add(Box.createVerticalStrut(16))
            add(headingLabel(s.appVersion, 16f))
            add(bodyLabel("One App 1.0.0 (JVM Desktop · ${System.getProperty("os.name")})"))
        }
        return paddedPanel(
            top = StudioHeroPanel().apply {
                layout = BoxLayout(this, BoxLayout.Y_AXIS)
                add(headingLabel(s.settings, 24f, java.awt.Color.WHITE))
                add(bodyLabel(s.settingsSummary, 12.5f, java.awt.Color(0xE5, 0xE6, 0xFF)))
            },
            body = card,
            bottom = bodyLabel("Data stored locally in $folder"),
        )
    }

    // ---- Persistence & Helpers ----

    private fun importDocuments(status: JLabel, onDone: () -> Unit) {
        val picker = JFileChooser().apply { isMultiSelectionEnabled = true }
        if (picker.showOpenDialog(parent) != JFileChooser.APPROVE_OPTION) return
        val files = picker.selectedFiles.toList()
        status.text = "Importing…"
        object : SwingWorker<List<LibraryDocument>, Unit>() {
            override fun doInBackground(): List<LibraryDocument> {
                val temp = PersonalWorkspace()
                val copied = mutableListOf<LibraryDocument>()
                try {
                    for (file in files) {
                        val mime = runCatching { Files.probeContentType(file.toPath()) }.getOrNull().orEmpty()
                        val record = temp.addDocumentWithSize(file.name, mime, file.length(), System.currentTimeMillis(), file.parentFile?.name.orEmpty())
                        val dest = copyPath(record)
                        Files.createDirectories(dest.parent)
                        Files.copy(file.toPath(), dest)
                        copied += record
                    }
                    return copied
                } catch (e: Exception) {
                    copied.forEach { runCatching { Files.deleteIfExists(copyPath(it)); Files.deleteIfExists(copyPath(it).parent) } }
                    throw e
                }
            }

            override fun done() {
                runCatching {
                    val copied = get()
                    if (commit(status) { copied.forEach { this@DesktopWorkspaceHost.state.putDocument(it) } }) {
                        status.text = "Imported ${copied.size} file(s)."
                    }
                }.onFailure { status.text = "Could not import selected files." }
                onDone()
            }
        }.execute()
    }

    private fun previewDocument(doc: LibraryDocument, status: JLabel, onDone: () -> Unit) {
        val file = copyPath(doc).toFile()
        if (!file.isFile) { status.text = "The imported copy is unavailable."; return }
        commit(status) { state.openDocument(doc.id, System.currentTimeMillis()) }
        showDocumentPreviewDialog(parent, file, doc)
        onDone()
    }

    private fun openDocument(doc: LibraryDocument, status: JLabel?) {
        val file = copyPath(doc).toFile()
        if (!file.isFile) { status?.text = "The imported copy is unavailable."; return }
        runCatching {
            require(Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN))
            Desktop.getDesktop().open(file)
            commit(status) { state.openDocument(doc.id, System.currentTimeMillis()) }
        }.onFailure { status?.text = "Could not open this file." }
    }

    private fun backupNotes(status: JLabel) {
        val picker = JFileChooser().apply { selectedFile = File("One-App-Notes.zip") }
        if (picker.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) return
        runCatching {
            ZipOutputStream(picker.selectedFile.outputStream().buffered()).use { zip ->
                zip.putNextEntry(ZipEntry("notes.json"))
                zip.write(state.encodeNotesBackup().toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                state.allNotes().forEach { note ->
                    note.photos.forEach { id ->
                        val f = noteAssetFile(note.id, "photos", id)
                        if (f.isFile) { zip.putNextEntry(ZipEntry("photos/${note.id}/$id")); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry() }
                    }
                    note.voices.forEach { clip ->
                        val f = noteAssetFile(note.id, "voice", "${clip.id}.wav")
                        if (f.isFile) { zip.putNextEntry(ZipEntry("voice/${note.id}/${clip.id}.wav")); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry() }
                    }
                }
            }
            status.text = "Notes backup saved."
        }.onFailure { status.text = "Could not create notes backup." }
    }

    private fun restoreNotes(status: JLabel, onDone: () -> Unit) {
        val picker = JFileChooser().apply { fileFilter = FileNameExtensionFilter("ZIP backups", "zip") }
        if (picker.showOpenDialog(parent) != JFileChooser.APPROVE_OPTION) return
        runCatching {
            ZipFile(picker.selectedFile).use { zip ->
                val manifestEntry = requireNotNull(zip.getEntry("notes.json")) { "No notes.json found in backup." }
                val notes = state.decodeNotesBackup(zip.getInputStream(manifestEntry).readBytes().toString(Charsets.UTF_8))
                commit(status) {
                    notes.forEach { orig ->
                        val copyId = state.generateId()
                        val copy = orig.copy(id = copyId, reminderAt = null)
                        orig.photos.forEach { pId ->
                            zip.getEntry("photos/${orig.id}/$pId")?.let { entry ->
                                val out = noteAssetFile(copyId, "photos", pId)
                                out.parentFile?.mkdirs()
                                zip.getInputStream(entry).use { it.copyTo(out.outputStream()) }
                            }
                        }
                        orig.voices.forEach { v ->
                            zip.getEntry("voice/${orig.id}/${v.id}.wav")?.let { entry ->
                                val out = noteAssetFile(copyId, "voice", "${v.id}.wav")
                                out.parentFile?.mkdirs()
                                zip.getInputStream(entry).use { it.copyTo(out.outputStream()) }
                            }
                        }
                        state.putNote(copy)
                    }
                }
            }
            status.text = "Notes restored."
            onDone()
        }.onFailure { status.text = it.message ?: "Could not restore backup." }
    }

    private fun exportNotePdf(text: String, status: JLabel) {
        val picker = JFileChooser().apply { selectedFile = File("one-app-note.pdf") }
        if (picker.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) return
        runCatching { writeTextPdf(text, picker.selectedFile); status.text = "Note PDF saved." }
            .onFailure { status.text = it.message ?: "Could not export PDF." }
    }

    private fun exportNoteText(text: String, status: JLabel) {
        val picker = JFileChooser().apply { selectedFile = File("one-app-note.txt") }
        if (picker.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) return
        runCatching {
            Files.writeString(picker.selectedFile.toPath(), text, StandardOpenOption.CREATE_NEW)
            status.text = "Note exported."
        }.onFailure { status.text = "Could not export note. Choose a new filename." }
    }

    fun commit(status: JLabel? = null, edit: () -> Unit): Boolean {
        val before = state.encode()
        return try {
            edit()
            writeSnapshot(state.encode())
            true
        } catch (e: Exception) {
            runCatching { state.restore(before) }
            status?.text = e.message ?: "Could not save your changes."
            false
        }
    }

    private fun writeSnapshot(encoded: String) {
        Files.createDirectories(folder)
        val pending = Files.createTempFile(folder, ".workspace-", ".json")
        try {
            Files.writeString(pending, encoded)
            try {
                Files.move(pending, metadata, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(pending, metadata, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(pending)
        }
    }

    private fun copyPath(doc: LibraryDocument): Path = safeLocalCopyPath(folder, doc.id, doc.name)
    private fun noteAssetFile(noteId: String, kind: String, name: String): File =
        noteAssetsDir.resolve(noteId).resolve(kind).resolve(name).toFile()
}

private val dtFormat = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(ResolverStyle.STRICT)
private fun formatDateTime(ms: Long): String = dtFormat.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
private fun parseDateTime(text: String): Long? = runCatching {
    LocalDateTime.parse(text, dtFormat).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
}.getOrNull()

internal fun paddedPanel(top: Component? = null, body: Component, bottom: Component? = null): JPanel = JPanel(BorderLayout(8, 8)).apply {
    isOpaque = false
    border = BorderFactory.createEmptyBorder(12, 14, 12, 14)
    top?.let { add(it, BorderLayout.PAGE_START) }
    add(body, BorderLayout.CENTER)
    bottom?.let { add(it, BorderLayout.PAGE_END) }
}

internal fun verticalPanel(vararg components: Component): JPanel = JPanel().apply {
    isOpaque = false
    layout = BoxLayout(this, BoxLayout.Y_AXIS)
    components.forEach(::add)
}

internal fun rowPanel(label: String, input: JComponent): JPanel = JPanel(BorderLayout(4, 2)).apply {
    isOpaque = false
    add(bodyLabel(label, 12f, DesktopTheme.palette.ink), BorderLayout.PAGE_START)
    add(input, BorderLayout.CENTER)
}

internal fun <T> recordList(label: (T) -> String): JList<T> = JList(DefaultListModel<T>()).apply {
    selectionMode = ListSelectionModel.SINGLE_SELECTION
    val renderer = DefaultListCellRenderer()
    cellRenderer = ListCellRenderer { list, value, index, selected, focus ->
        renderer.getListCellRendererComponent(list, value?.let(label), index, selected, focus)
    }
}

internal fun <T> JList<T>.replaceItems(items: List<T>) {
    val prev = selectedValue
    val model = model as DefaultListModel<T>
    model.clear()
    model.addAll(items)
    if (prev != null) setSelectedValue(prev, true)
}

internal fun JTextField.onTextChange(action: () -> Unit) {
    document.addDocumentListener(object : DocumentListener {
        override fun insertUpdate(e: DocumentEvent) = action()
        override fun removeUpdate(e: DocumentEvent) = action()
        override fun changedUpdate(e: DocumentEvent) = action()
    })
}
