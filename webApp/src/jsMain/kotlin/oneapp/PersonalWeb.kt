package oneapp

import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.multiplatform.INBOX_LIST_ID
import com.codewithrish.pdfreader.multiplatform.NoteColor
import com.codewithrish.pdfreader.multiplatform.NoteLocation
import com.codewithrish.pdfreader.multiplatform.NotesSection
import com.codewithrish.pdfreader.multiplatform.NotesSort
import com.codewithrish.pdfreader.multiplatform.OneAppStrings
import com.codewithrish.pdfreader.multiplatform.PersonalWorkspace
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
import com.codewithrish.pdfreader.multiplatform.WorkspaceThemeConfig
import com.codewithrish.pdfreader.multiplatform.WorkspaceVoice
import com.codewithrish.pdfreader.multiplatform.formatFileSizeBytes
import com.codewithrish.pdfreader.multiplatform.formatVoiceClock
import com.codewithrish.pdfreader.multiplatform.toolShortcutId
import com.codewithrish.pdfreader.multiplatform.workspaceHomeGuide
import kotlin.js.Date
import kotlin.js.Promise
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.await
import kotlinx.coroutines.launch

private external val indexedDB: dynamic
private external fun setInterval(handler: () -> Unit, milliseconds: Int)

internal fun element(id: String): dynamic = document.getElementById(id)
internal fun workspaceStatus(text: String) { element("workspace-status").textContent = text }
internal fun confirmPrompt(message: String): Boolean = showConfirm(message)
private fun now(): Long = Date.now().toLong()

internal fun appendButton(parent: dynamic, label: String, cssClass: String, onClick: () -> Unit) {
    val btn = document.createElement("button")
    btn.type = "button"
    btn.className = cssClass
    btn.textContent = label
    btn.onclick = onClick
    parent.appendChild(btn)
}

internal fun startPersonalWorkspace(
    onBindTools: (getPinned: () -> List<String>, togglePin: (String) -> List<String>, onOpen: (String) -> Unit) -> Unit,
    onLaunchToolWithFiles: (toolId: String, files: List<dynamic>) -> Unit,
) {
    val scope = MainScope()
    var activeView = "home"
    var bookmarksOnly = false
    val vault = VaultWeb()
    var personal: PersonalWeb? = null

    fun showView(view: String) {
        if (activeView == "vault" && view != "vault") vault.lock()
        activeView = view
        bookmarksOnly = view == "bookmarks"
        val panelId = if (view == "bookmarks") "library" else view
        listOf("home", "library", "gallery", "tools", "notes", "reminders", "vault", "settings").forEach { id ->
            element(id).hidden = id != panelId
        }
        val tabs = document.querySelectorAll("#primary-nav [data-view]")
        for (i in 0 until (tabs.length as Int)) {
            val tab = tabs.item(i)
            if (tab.getAttribute("data-view") == view) tab.setAttribute("aria-current", "page")
            else tab.removeAttribute("aria-current")
        }
        personal?.onViewChanged(view, bookmarksOnly)
    }

    val navButtons = document.querySelectorAll("#primary-nav [data-view]")
    for (i in 0 until (navButtons.length as Int)) {
        val btn = navButtons.item(i)
        val view = btn.getAttribute("data-view") as String
        btn.onclick = { showView(view) }
    }
    element("home-browse").onclick = { showView("library") }
    element("home-notes").onclick = { showView("notes") }
    element("home-reminders").onclick = { showView("reminders") }
    element("gallery-open-vault").onclick = { showView("vault") }

    scope.launch {
        try {
            val db = WorkspaceDb.open()
            val state = PersonalWorkspace()
            (db.read("workspace") as? String)?.let(state::restore)
            val controller = PersonalWeb(state, db, ::showView, onLaunchToolWithFiles)
            personal = controller
            controller.attach()
            vault.attach(controller::openImageLightbox)
            onBindTools(
                { state.pinnedToolIds() },
                { id -> controller.togglePin(id) },
                { id -> controller.recordAction("tool:$id") },
            )
            controller.applyAppearanceAndStrings()
            showView("home")
        } catch (_: Throwable) {
            workspaceStatus("Workspace storage unavailable. PDF tools still work locally.")
        }
    }
}

private class PersonalWeb(
    private val state: PersonalWorkspace,
    private val db: WorkspaceDb,
    private val navigate: (String) -> Unit,
    private val launchToolWithFiles: (String, List<dynamic>) -> Unit,
) {
    private val scope = MainScope()
    private var busy = false
    private var bookmarksOnly = false
    private var libraryCategory: WorkspaceDocumentType? = null
    private var gallerySection = WorkspaceGallerySection.LIBRARY
    private val gallerySelected = mutableSetOf<String>()
    private var noteSection = NotesSection.NOTES
    private var noteLabel: String? = null
    private var editingNoteId: String? = null
    private var reminderView = ReminderView.TODAY
    private var reminderListFilter: String? = null
    private var editingReminderId: String? = null
    private var previewUrl: String? = null
    private var lightboxUrls: List<String> = emptyList()
    private var lightboxIndex = 0
    private var mediaRecorder: dynamic = null
    private var recordingChunks: dynamic = null
    private var recordingStart = 0L

    fun attach() {
        // Library
        element("library-search").oninput = { renderLibrary() }
        element("library-files").onchange = { importFilesFromInput("library-files") { renderLibrary(); renderGallery(); renderHome() } }

        // Gallery
        val secBtns = document.querySelectorAll("#gallery-sections [data-gallery-section]")
        for (i in 0 until (secBtns.length as Int)) {
            val btn = secBtns.item(i)
            btn.onclick = {
                gallerySection = WorkspaceGallerySection.valueOf(btn.getAttribute("data-gallery-section") as String)
                for (j in 0 until (secBtns.length as Int)) secBtns.item(j).className = "chip"
                btn.className = "chip active"
                element("gallery-album-wrap").hidden = gallerySection != WorkspaceGallerySection.ALBUMS
                renderGallery()
            }
        }
        element("gallery-search").oninput = { renderGallery() }
        element("gallery-sort").onchange = { renderGallery() }
        element("gallery-album").onchange = { renderGallery() }
        element("gallery-files").onchange = { importFilesFromInput("gallery-files") { renderGallery(); renderLibrary() } }
        element("gallery-clear-selection").onclick = { gallerySelected.clear(); renderGallery() }
        element("gallery-make-pdf").onclick = {
            scope.launch {
                val files = mutableListOf<dynamic>()
                for (id in gallerySelected) {
                    val doc = state.documentById(id) ?: continue
                    if (doc.type != WorkspaceDocumentType.IMAGE) continue
                    val blob = db.read(id) ?: continue
                    files.add(blob)
                }
                if (files.isEmpty()) return@launch workspaceStatus("Select one or more images.")
                gallerySelected.clear()
                navigate("tools")
                launchToolWithFiles(PdfTool.IMAGE.name, files)
            }
        }
        element("gallery-add-album").onclick = {
            val name = showPromptSimple("Album name:")
            if (!name.isNullOrBlank()) update {
                state.saveAlbum(name, gallerySelected.toList())
                save()
                gallerySelected.clear()
                renderGallery()
                workspaceStatus("Saved to album.")
            }
        }

        // Notes
        val noteSecBtns = document.querySelectorAll("#notes-sections [data-note-section]")
        for (i in 0 until (noteSecBtns.length as Int)) {
            val btn = noteSecBtns.item(i)
            btn.onclick = {
                noteSection = NotesSection.valueOf(btn.getAttribute("data-note-section") as String)
                for (j in 0 until (noteSecBtns.length as Int)) noteSecBtns.item(j).className = "chip"
                btn.className = "chip active"
                element("notes-calendar-wrap").hidden = noteSection != NotesSection.CALENDAR
                renderNotes()
            }
        }
        element("notes-search").oninput = { renderNotes() }
        element("notes-sort").onchange = {
            val sort = NotesSort.valueOf(element("notes-sort").value as String)
            update { state.updateSettings(notesSort = sort); save(); renderNotes() }
        }
        element("notes-date").onchange = { renderNotes() }
        element("notes-layout-toggle").onclick = {
            val listView = !state.settings().notesListView
            update { state.updateSettings(notesListView = listView); save(); renderNotes() }
        }
        element("note-new").onclick = { editNote(null) }
        element("note-checklist").onchange = { element("note-task-label").hidden = !(element("note-checklist").checked as Boolean) }
        element("note-form").onsubmit = { event: dynamic ->
            event.preventDefault()
            saveNoteForm()
            false
        }
        element("note-pin-btn").onclick = {
            editingNoteId?.let { id -> update { state.toggleNotePin(id); save(); renderNotes() } }
        }
        element("note-archive-btn").onclick = {
            val id = editingNoteId
            val note = if (id != null) state.allNotes().firstOrNull { it.id == id } else null
            if (id != null && note != null) {
                val next = if (note.location == NoteLocation.ACTIVE) NoteLocation.ARCHIVE else NoteLocation.ACTIVE
                update { state.moveNote(id, next, now()); save(); renderNotes(); workspaceStatus("Note moved.") }
            }
        }
        element("note-delete-btn").onclick = {
            val id = editingNoteId
            val note = if (id != null) state.allNotes().firstOrNull { it.id == id } else null
            if (id != null && note != null) {
                if (note.location != NoteLocation.TRASH) {
                    update { state.moveNote(id, NoteLocation.TRASH, now()); save(); editNote(null); renderNotes() }
                } else if (confirmPrompt("Delete this note permanently?")) {
                    update { state.removeNote(id); save(); editNote(null); renderNotes() }
                }
            }
        }
        element("note-export-txt").onclick = {
            state.allNotes().firstOrNull { it.id == editingNoteId }?.let {
                triggerDownload(makeBlob(arrayOf(it.exportText()), "text/plain;charset=utf-8"), "one-app-note.txt")
            }
        }
        element("note-export-pdf").onclick = {
            state.allNotes().firstOrNull { it.id == editingNoteId }?.let { note ->
                scope.launch {
                    runCatching {
                        triggerDownload(outputBlob(textPdf(note.exportText()), "application/pdf"), "one-app-note.pdf")
                    }.onFailure { workspaceStatus("Could not export note PDF.") }
                }
            }
        }
        element("note-photo-input").onchange = {
            val id = editingNoteId
            if (id == null) {
                workspaceStatus("Save note first before attaching photos.")
            } else {
                val picker = element("note-photo-input")
                val files = List(picker.files.length as Int) { picker.files.item(it) }
                picker.value = ""
                if (files.isNotEmpty()) update {
                    val blobs = files.map { f ->
                        val photoId = state.generateId()
                        state.addNotePhoto(id, photoId, now())
                        "note-photo:$photoId" to f
                    }
                    db.save(state.encode(), blobs)
                    renderNoteAttachments(state.allNotes().firstOrNull { it.id == id })
                    workspaceStatus("Attached ${files.size} photo(s).")
                }
            }
        }
        element("note-sketch-btn").onclick = {
            if (editingNoteId == null) {
                workspaceStatus("Save note first before adding a sketch.")
            } else {
                openSketchModal { pngBlob ->
                    val id = editingNoteId ?: return@openSketchModal
                    update {
                        val photoId = state.generateId()
                        state.addNotePhoto(id, photoId, now())
                        db.save(state.encode(), listOf("note-photo:$photoId" to pngBlob))
                        renderNoteAttachments(state.allNotes().firstOrNull { it.id == id })
                        workspaceStatus("Sketch saved.")
                    }
                }
            }
        }
        element("note-voice-btn").onclick = { toggleVoiceRecording() }
        element("notes-backup").onclick = { backupNotesZip() }
        element("notes-restore").onchange = {
            val picker = element("notes-restore")
            val file = picker.files.item(0)
            picker.value = ""
            if (file != null) restoreNotesZip(file)
        }

        // Reminders
        val remBtns = document.querySelectorAll("#reminder-views [data-rem-view]")
        for (i in 0 until (remBtns.length as Int)) {
            val btn = remBtns.item(i)
            btn.onclick = {
                reminderView = ReminderView.valueOf(btn.getAttribute("data-rem-view") as String)
                reminderListFilter = null
                for (j in 0 until (remBtns.length as Int)) remBtns.item(j).className = "chip"
                btn.className = "chip active"
                renderReminders()
            }
        }
        element("rem-search").oninput = { renderReminders() }
        element("rem-list-filter").onchange = {
            reminderListFilter = (element("rem-list-filter").value as String).takeIf(String::isNotEmpty)
            renderReminders()
        }
        element("rem-new-list").onclick = {
            val name = showPromptSimple("New reminder list name:")
            if (!name.isNullOrBlank()) update { state.saveReminderList(null, name); save(); renderReminderLists(); renderReminders() }
        }
        element("rem-del-list").onclick = {
            val target = reminderListFilter?.takeUnless { it == INBOX_LIST_ID }
            if (target != null && confirmPrompt("Delete this list? Its reminders move to Inbox.")) update {
                state.removeReminderList(target); save(); reminderListFilter = null; renderReminderLists(); renderReminders()
            }
        }
        element("rem-notify-btn").onclick = { requestNotificationPermission() }
        element("reminder-new").onclick = { editReminder(null) }
        element("rem-preset-today").onclick = { setPresetTime(0, 18, 0) }
        element("rem-preset-tomorrow").onclick = { setPresetTime(1, 9, 0) }
        element("rem-preset-week").onclick = { setPresetTime(7, 9, 0) }
        element("rem-clear-date").onclick = { element("reminder-time").value = "" }
        element("reminder-form").onsubmit = { event: dynamic ->
            event.preventDefault()
            saveReminderForm()
            false
        }
        element("rem-recover-btn").onclick = {
            editingReminderId?.let { id ->
                update { state.recoverReminder(id); save(); editReminder(state.reminderById(id)); renderReminders() }
            }
        }
        element("rem-trash-btn").onclick = {
            val id = editingReminderId
            val r = if (id != null) state.reminderById(id) else null
            if (id != null && r != null) {
                if (!r.isDeleted) update { state.trashReminder(id, now()); save(); editReminder(null); renderReminders() }
                else if (confirmPrompt("Delete permanently?")) update { state.removeReminder(id); save(); editReminder(null); renderReminders() }
            }
        }

        // Settings
        element("settings-theme").onchange = {
            val theme = WorkspaceThemeConfig.valueOf(element("settings-theme").value as String)
            update { state.updateSettings(theme = theme); save(); applyAppearanceAndStrings() }
        }
        element("settings-language").onchange = {
            val lang = WorkspaceLanguage.valueOf(element("settings-language").value as String)
            update { state.updateSettings(language = lang); save(); applyAppearanceAndStrings(); renderHome(); renderLibrary() }
        }
        element("settings-notif-btn").onclick = { requestNotificationPermission() }

        // Lightbox
        element("lightbox-close").onclick = { element("lightbox-dialog").close() }
        element("lightbox-prev").onclick = { if (lightboxIndex > 0) { lightboxIndex--; renderLightboxImage() } }
        element("lightbox-next").onclick = { if (lightboxIndex < lightboxUrls.lastIndex) { lightboxIndex++; renderLightboxImage() } }

        renderHome()
        renderLibrary()
        renderGallery()
        renderNotes()
        renderReminderLists()
        renderReminders()
        setInterval(::checkReminders, 15_000)
        checkReminders()
    }

    fun onViewChanged(view: String, isBookmarks: Boolean) {
        bookmarksOnly = isBookmarks
        when (view) {
            "home" -> renderHome()
            "library", "bookmarks" -> { libraryCategory = null; renderLibrary() }
            "gallery" -> renderGallery()
            "notes" -> renderNotes()
            "reminders" -> { renderReminderLists(); renderReminders() }
        }
    }

    fun togglePin(toolId: String): List<String> {
        val updated = state.togglePinnedTool(toolId)
        scope.launch { runCatching { save() } }
        return updated
    }

    fun recordAction(actionId: String) {
        state.recordHomeAction(actionId)
        scope.launch { runCatching { save() } }
    }

    fun applyAppearanceAndStrings() {
        val settings = state.settings()
        val themeAttr = when (settings.theme) {
            WorkspaceThemeConfig.DARK -> "dark"
            WorkspaceThemeConfig.LIGHT -> "light"
            WorkspaceThemeConfig.FOLLOW_SYSTEM -> "system"
        }
        document.documentElement.setAttribute("data-theme", themeAttr)
        document.documentElement.lang = if (settings.language == WorkspaceLanguage.HINDI) "hi" else "en"
        element("settings-theme").value = settings.theme.name
        element("settings-language").value = settings.language.name
        val s = OneAppStrings(settings.language)
        val navMap = mapOf(
            "home" to s.home, "library" to s.library, "bookmarks" to s.bookmarks, "gallery" to s.gallery,
            "tools" to s.tools, "notes" to s.notes, "reminders" to s.reminders, "vault" to s.privateGallery, "settings" to s.settings,
        )
        navMap.forEach { (view, label) ->
            document.querySelector("#primary-nav [data-view='$view']")?.textContent = label
        }
        element("home-browse").textContent = s.browseFiles
        element("home-notes").textContent = s.notes
        element("home-reminders").textContent = s.reminders
        element("home-guide-heading").textContent = s.guideTitle
        element("tools-heading").textContent = s.tools
        element("tools-summary").textContent = s.toolsSummary
        element("gallery-heading").textContent = s.gallery
        element("notes-heading").textContent = s.notes
        element("reminders-heading").textContent = s.reminders
        element("vault-heading").textContent = s.privateGallery
        element("settings-heading").textContent = s.settings
        element("settings-summary").textContent = s.settingsSummary
        element("settings-theme-label").textContent = s.selectTheme
        element("settings-lang-label").textContent = s.languageLabel
        element("settings-notif-label").textContent = s.notifications
    }

    private fun renderHome() {
        val s = OneAppStrings(state.settings().language)
        val usage = state.homeUsage()
        val firstUse = usage.actions.isEmpty() && usage.recent.isEmpty()
        element("home-title").textContent = if (firstUse) s.welcomeTitle else s.workspaceTitle
        element("home-subtitle").textContent = s.workspaceWelcomeDetail
        element("home-shortcuts-heading").textContent = if (usage.actions.isEmpty()) "Quick access" else "Your shortcuts"
        val scWrap = element("home-shortcuts")
        scWrap.replaceChildren()
        usage.shortcuts().forEach { id ->
            val sc = WorkspaceHomeShortcut.entries.firstOrNull { it.id == id }
            val tool = PdfTool.entries.firstOrNull { toolShortcutId(it) == id }
            val card = document.createElement("article"); card.className = "card"
            val title = document.createElement("strong"); title.textContent = sc?.label ?: tool?.label.orEmpty()
            card.appendChild(title)
            appendButton(card, "Open", "secondary") {
                when (sc) {
                    WorkspaceHomeShortcut.GALLERY -> navigate("gallery")
                    WorkspaceHomeShortcut.BOOKMARKS -> navigate("bookmarks")
                    WorkspaceHomeShortcut.TOOLS -> navigate("tools")
                    null -> if (tool != null) { navigate("tools"); launchToolWithFiles(tool.name, emptyList()) }
                }
            }
            scWrap.appendChild(card)
        }
        val recents = state.recentDocuments()
        element("home-recent-section").hidden = recents.isEmpty()
        val recWrap = element("home-recents"); recWrap.replaceChildren()
        recents.take(6).forEach { doc ->
            val card = document.createElement("article"); card.className = "card"
            val title = document.createElement("strong"); title.textContent = doc.name
            val sub = document.createElement("span"); sub.className = "muted"; sub.textContent = doc.type.label
            card.appendChild(title); card.appendChild(sub)
            appendButton(card, "Open", "secondary") { navigate("library"); openDocumentPreview(doc.id) }
            recWrap.appendChild(card)
        }
        val guideWrap = element("home-guide"); guideWrap.replaceChildren()
        workspaceHomeGuide.forEach { item ->
            val row = document.createElement("div"); row.className = "row-between"
            val left = document.createElement("div")
            val t = document.createElement("strong"); t.textContent = item.title
            val d = document.createElement("p"); d.className = "muted"; d.textContent = item.detail
            left.appendChild(t); left.appendChild(d); row.appendChild(left)
            appendButton(row, "Try", "secondary") { navigate("tools"); launchToolWithFiles(item.toolId, emptyList()) }
            guideWrap.appendChild(row)
        }
    }

    private fun renderLibrary() {
        val s = OneAppStrings(state.settings().language)
        element("library-heading").textContent = if (bookmarksOnly) s.bookmarks else s.library
        val query = element("library-search").value as String
        val counts = state.documentCounts(query, bookmarksOnly)
        val total = counts.values.sum()
        element("library-count").textContent = "$total file${if (total == 1) "" else "s"}"
        val cats = element("library-categories"); cats.replaceChildren()
        fun addChip(label: String, active: Boolean, onClick: () -> Unit) {
            val btn = document.createElement("button")
            btn.type = "button"; btn.className = if (active) "chip active" else "chip"; btn.textContent = label
            btn.onclick = onClick; cats.appendChild(btn)
        }
        addChip("${s.allDocuments} $total", libraryCategory == null) { libraryCategory = null; renderLibrary() }
        WorkspaceDocumentType.entries.filter { (counts[it] ?: 0) > 0 }.forEach { type ->
            addChip("${type.label} ${counts[type]}", libraryCategory == type) { libraryCategory = type; renderLibrary() }
        }
        val list = element("library-list"); list.replaceChildren()
        val docs = state.documentsByCategory(query, bookmarksOnly, libraryCategory)
        if (docs.isEmpty()) {
            val p = document.createElement("p"); p.className = "muted"
            p.textContent = if (query.isNotBlank()) s.noMatchingDocuments else if (bookmarksOnly) s.noBookmarks else s.noDocuments
            list.appendChild(p); return
        }
        docs.forEach { doc ->
            val card = document.createElement("article"); card.className = "card"
            val head = document.createElement("div"); head.className = "doc-card-head"
            val badge = document.createElement("div"); badge.className = "doc-thumb doc-type-${doc.type.name.lowercase()}"
            badge.textContent = when (doc.type) {
                WorkspaceDocumentType.PDF -> "PDF"
                WorkspaceDocumentType.WORD -> "DOC"
                WorkspaceDocumentType.EXCEL -> "XLS"
                WorkspaceDocumentType.PPT -> "PPT"
                WorkspaceDocumentType.CSV -> "CSV"
                WorkspaceDocumentType.TXT -> "TXT"
                WorkspaceDocumentType.HTML -> "HTML"
                WorkspaceDocumentType.IMAGE -> "IMG"
                WorkspaceDocumentType.VIDEO -> "VID"
                WorkspaceDocumentType.EBOOK -> "EPUB"
                WorkspaceDocumentType.ARCHIVE -> "ZIP"
                WorkspaceDocumentType.NONE -> "FILE"
            }
            badge.setAttribute("aria-hidden", "true")
            if (doc.type == WorkspaceDocumentType.IMAGE) {
                scope.launch {
                    val blob = db.read(doc.id) ?: return@launch
                    val img = document.createElement("img")
                    img.className = "doc-thumb-img"
                    img.src = URL.createObjectURL(blob) as String
                    img.alt = ""
                    badge.replaceChildren(img)
                }
            }
            val info = document.createElement("div"); info.className = "doc-card-meta"
            val title = document.createElement("strong"); title.textContent = (if (doc.bookmarked) "★ " else "") + doc.name
            val meta = document.createElement("span"); meta.className = "muted"; meta.textContent = "${doc.type.label} · ${formatFileSizeBytes(doc.sizeBytes)}"
            info.appendChild(title); info.appendChild(meta)
            head.appendChild(badge); head.appendChild(info)
            card.appendChild(head)
            val row = document.createElement("div"); row.className = "row-actions"
            appendButton(row, "Preview", "primary") { openDocumentPreview(doc.id) }
            appendButton(row, if (doc.bookmarked) "Unbookmark" else "Bookmark", "secondary") {
                update { state.toggleBookmark(doc.id); save(); renderLibrary() }
            }
            appendButton(row, "Rename", "secondary") {
                val next = showPromptDefault("New file name:", doc.name)
                if (!next.isNullOrBlank()) update { state.renameDocument(doc.id, next); save(); renderLibrary() }
            }
            appendButton(row, "Tool", "secondary") {
                scope.launch {
                    val blob = db.read(doc.id) ?: return@launch workspaceStatus("File unavailable.")
                    val target = when (doc.type) {
                        WorkspaceDocumentType.PDF -> PdfTool.COMPRESS
                        WorkspaceDocumentType.IMAGE -> PdfTool.IMAGE
                        WorkspaceDocumentType.WORD -> PdfTool.WORD
                        WorkspaceDocumentType.EXCEL, WorkspaceDocumentType.CSV -> PdfTool.EXCEL
                        WorkspaceDocumentType.PPT -> PdfTool.SLIDES
                        else -> PdfTool.TEXT
                    }
                    navigate("tools"); launchToolWithFiles(target.name, listOf(blob))
                }
            }
            appendButton(row, "Remove", "secondary danger") {
                if (confirmPrompt("Remove this imported copy?")) update {
                    state.removeDocument(doc.id); db.delete(doc.id); save(); renderLibrary(); renderGallery()
                }
            }
            card.appendChild(row); list.appendChild(card)
        }
    }

    private fun openDocumentPreview(id: String) {
        val doc = state.documentById(id) ?: return
        update {
            val blob = db.read(doc.id) ?: return@update workspaceStatus("This file is no longer in browser storage.")
            state.openDocument(doc.id, now()); save()
            previewUrl?.let { URL.revokeObjectURL(it) }
            val url = URL.createObjectURL(blob) as String
            previewUrl = url
            val box = element("library-preview"); box.replaceChildren(); box.hidden = false
            val head = document.createElement("div"); head.className = "row-between"
            val title = document.createElement("strong"); title.textContent = doc.name
            val actions = document.createElement("div"); actions.className = "row-actions"
            val dl = document.createElement("a"); dl.href = url; dl.download = doc.name; dl.className = "secondary-link"; dl.textContent = "Download"
            actions.appendChild(dl)
            appendButton(actions, "Close", "secondary") { box.hidden = true }
            head.appendChild(title); head.appendChild(actions); box.appendChild(head)
            when (doc.type) {
                WorkspaceDocumentType.IMAGE -> {
                    val img = document.createElement("img"); img.src = url; img.alt = doc.name; box.appendChild(img)
                }
                WorkspaceDocumentType.VIDEO -> {
                    val v = document.createElement("video"); v.src = url; v.controls = true; box.appendChild(v)
                }
                WorkspaceDocumentType.PDF -> {
                    val f = document.createElement("iframe"); f.src = url; f.title = doc.name; box.appendChild(f)
                }
                else -> {
                    val bytes = (blob.arrayBuffer() as Promise<dynamic>).await()
                    val text = runCatching {
                        when (doc.type) {
                            WorkspaceDocumentType.WORD -> readWordDocument(bytes)
                            WorkspaceDocumentType.EXCEL, WorkspaceDocumentType.CSV -> readSpreadsheetDocument(bytes, doc.name)
                            WorkspaceDocumentType.PPT -> readSlidesDocument(bytes)
                            WorkspaceDocumentType.EBOOK -> readEpubDocument(bytes)
                            WorkspaceDocumentType.ARCHIVE -> listZipEntries(bytes)
                            else -> decodeUtf8(bytes).removePrefix("\uFEFF")
                        }
                    }.getOrElse { it.message ?: "Preview unavailable. Use Download to open externally." }
                    val pre = document.createElement("pre"); pre.textContent = text; box.appendChild(pre)
                }
            }
            renderLibrary()
        }
    }

    private fun renderGallery() {
        val albumSel = element("gallery-album")
        val prevAlbum = albumSel.value as String
        albumSel.replaceChildren()
        val allOpt = document.createElement("option"); allOpt.value = ""; allOpt.textContent = "All albums"; albumSel.appendChild(allOpt)
        state.albums().forEach { album ->
            val o = document.createElement("option"); o.value = album.name; o.textContent = "${album.name} (${album.documentIds.size})"
            albumSel.appendChild(o)
        }
        albumSel.value = prevAlbum
        val activeAlbum = (albumSel.value as String).takeIf(String::isNotEmpty)
        val sort = WorkspaceGallerySort.valueOf(element("gallery-sort").value as String)
        val items = state.mediaItems(gallerySection, activeAlbum, element("gallery-search").value as String, sort)
        element("gallery-selection-bar").hidden = gallerySelected.isEmpty()
        element("gallery-selection-count").textContent = "${gallerySelected.size} selected"
        val grid = element("gallery-grid"); grid.replaceChildren()
        if (items.isEmpty()) {
            val p = document.createElement("p"); p.className = "muted"; p.textContent = "No media items yet."
            grid.appendChild(p); return
        }
        scope.launch {
            val resolved = items.mapNotNull { doc ->
                val blob = db.read(doc.id) ?: return@mapNotNull null
                Triple(doc, blob, URL.createObjectURL(blob) as String)
            }
            val imageUrls = resolved.filter { it.first.type == WorkspaceDocumentType.IMAGE }.map { it.third }
            resolved.forEach { (doc, _, url) ->
                val tile = document.createElement("div")
                tile.className = if (doc.id in gallerySelected) "media-tile selected" else "media-tile"
                val el = if (doc.type == WorkspaceDocumentType.VIDEO) document.createElement("video") else document.createElement("img")
                el.src = url
                if (doc.type == WorkspaceDocumentType.VIDEO) {
                    el.onclick = { openVideoModal(doc.name, url) }
                } else {
                    el.alt = doc.name
                    el.onclick = { openImageLightbox(doc.name, imageUrls, imageUrls.indexOf(url).coerceAtLeast(0)) }
                }
                tile.appendChild(el)
                val meta = document.createElement("div"); meta.className = "media-meta"
                val name = document.createElement("span"); name.textContent = (if (doc.bookmarked) "♥ " else "") + doc.name
                meta.appendChild(name)
                val row = document.createElement("div"); row.className = "row-actions"
                appendButton(row, if (doc.id in gallerySelected) "Selected" else "Select", "secondary") {
                    if (doc.id in gallerySelected) gallerySelected.remove(doc.id) else gallerySelected.add(doc.id)
                    renderGallery()
                }
                appendButton(row, if (doc.bookmarked) "Unfav" else "Fav", "secondary") {
                    update { state.toggleBookmark(doc.id); save(); renderGallery() }
                }
                meta.appendChild(row); tile.appendChild(meta); grid.appendChild(tile)
            }
        }
    }

    private fun renderNotes() {
        val listView = state.settings().notesListView
        element("notes-layout-toggle").textContent = if (listView) "Grid view" else "List view"
        val labelsBar = element("notes-labels-bar"); labelsBar.replaceChildren()
        fun addLabelChip(text: String, active: Boolean, onClick: () -> Unit) {
            val btn = document.createElement("button"); btn.type = "button"; btn.className = if (active) "chip active" else "chip"
            btn.textContent = text; btn.onclick = onClick; labelsBar.appendChild(btn)
        }
        val labels = state.allNoteLabels()
        if (labels.isNotEmpty()) {
            addLabelChip("All labels", noteLabel == null) { noteLabel = null; renderNotes() }
            labels.forEach { lbl -> addLabelChip(lbl, noteLabel == lbl) { noteLabel = lbl; renderNotes() } }
        }
        val sort = NotesSort.valueOf(element("notes-sort").value as String)
        val day = (element("notes-date").value as String).takeIf(String::isNotBlank)
        val notes = state.notesFiltered(element("notes-search").value as String, noteSection, noteLabel, day, sort)
        val container = element("notes-list")
        container.className = if (listView) "notes-grid list" else "notes-grid"
        container.replaceChildren()
        if (notes.isEmpty()) {
            val p = document.createElement("p"); p.className = "muted"; p.textContent = "No notes here."; container.appendChild(p); return
        }
        notes.forEach { note ->
            val card = document.createElement("article")
            val colorCls = if (note.color != NoteColor.DEFAULT) " note-${note.color.name.lowercase()}" else ""
            card.className = "card$colorCls"
            val title = document.createElement("strong"); title.textContent = (if (note.pinned) "★ " else "") + note.displayTitle
            card.appendChild(title)
            if (note.body.isNotBlank()) {
                val p = document.createElement("p"); p.className = "muted"; p.textContent = note.body.take(120); card.appendChild(p)
            }
            if (note.labels.isNotEmpty()) {
                val tags = document.createElement("span"); tags.className = "muted"; tags.textContent = note.labels.joinToString(" · "); card.appendChild(tags)
            }
            appendButton(card, "Open", "secondary") { editNote(note) }
            container.appendChild(card)
        }
    }

    private fun editNote(note: WorkspaceNote?) {
        editingNoteId = note?.id
        element("note-heading").textContent = if (note == null) "New note" else "Edit note"
        element("note-title").value = note?.title.orEmpty()
        element("note-body").value = note?.body.orEmpty()
        element("note-checklist").checked = note?.checklist == true
        element("note-color").value = (note?.color ?: NoteColor.DEFAULT).name
        element("note-labels").value = note?.labels?.joinToString(", ").orEmpty()
        element("note-reminder").value = note?.reminderAt?.let { toLocalInput(it.toDouble()) }.orEmpty()
        element("note-task-lines").value = note?.tasks?.joinToString("\n") { it.text }.orEmpty()
        element("note-task-label").hidden = note?.checklist != true
        renderNoteTasks(note)
        renderNoteAttachments(note)
    }

    private fun renderNoteTasks(note: WorkspaceNote?) {
        val ul = element("note-tasks"); ul.replaceChildren()
        if (note?.checklist != true) return
        note.tasks.forEach { task ->
            val li = document.createElement("li")
            val lbl = document.createElement("label"); lbl.className = "check"
            val cb = document.createElement("input"); cb.type = "checkbox"; cb.checked = task.done
            cb.onchange = {
                update {
                    state.toggleTask(note.id, task.id, now()); save()
                    renderNoteTasks(state.allNotes().firstOrNull { it.id == note.id })
                }
            }
            lbl.appendChild(cb); lbl.appendChild(document.createTextNode(task.text)); li.appendChild(lbl); ul.appendChild(li)
        }
    }

    private fun renderNoteAttachments(note: WorkspaceNote?) {
        val photosBox = element("note-photos"); photosBox.replaceChildren()
        val voicesBox = element("note-voices"); voicesBox.replaceChildren()
        if (note == null) return
        scope.launch {
            note.photos.forEach { pId ->
                val blob = db.read("note-photo:$pId") ?: return@forEach
                val url = URL.createObjectURL(blob) as String
                val img = document.createElement("img"); img.src = url; img.alt = "Note attachment"
                img.onclick = { openImageLightbox("Attachment", listOf(url), 0) }
                photosBox.appendChild(img)
            }
            note.voices.forEach { v ->
                val blob = db.read("note-voice:${v.id}") ?: return@forEach
                val url = URL.createObjectURL(blob) as String
                val row = document.createElement("div"); row.className = "row-between"
                val audio = document.createElement("audio"); audio.controls = true; audio.src = url
                val lbl = document.createElement("span"); lbl.className = "muted"; lbl.textContent = "Voice ${formatVoiceClock(v.durationMs)}"
                row.appendChild(lbl); row.appendChild(audio); voicesBox.appendChild(row)
            }
        }
    }

    private fun saveNoteForm() {
        val title = element("note-title").value as String
        val body = element("note-body").value as String
        val tasks = element("note-task-lines").value as String
        if (listOf(title, body, tasks).all(String::isBlank)) return workspaceStatus("Enter a title, text, or a checklist item.")
        val checklist = element("note-checklist").checked as Boolean
        val color = NoteColor.valueOf(element("note-color").value as String)
        val labels = element("note-labels").value as String
        val remStr = element("note-reminder").value as String
        val remAt = if (remStr.isNotBlank()) Date.parse(remStr).takeIf { it.isFinite() }?.toLong() else null
        update {
            val timestamp = now()
            val note = state.saveNote(editingNoteId, title, body, checklist, tasks, timestamp)
            state.updateNoteOrganization(note.id, color, labels, timestamp)
            state.setNoteReminder(note.id, remAt, timestamp)
            save()
            val fresh = state.allNotes().firstOrNull { it.id == note.id }
            editNote(fresh); renderNotes(); workspaceStatus("Note saved.")
        }
    }

    private fun toggleVoiceRecording() {
        val id = editingNoteId ?: return workspaceStatus("Save note first before recording voice.")
        if (mediaRecorder != null) {
            mediaRecorder.stop()
            return
        }
        scope.launch {
            runCatching {
                val stream = (js("navigator.mediaDevices.getUserMedia({ audio: true })") as Promise<dynamic>).await()
                val chunks = js("[]")
                recordingChunks = chunks
                val recorder = makeMediaRecorder(stream)
                mediaRecorder = recorder
                recordingStart = now()
                recorder.ondataavailable = { ev: dynamic -> chunks.push(ev.data) }
                recorder.onstop = {
                    val duration = (now() - recordingStart).coerceAtLeast(1000L)
                    val blob = makeBlob(chunks, "audio/webm")
                    stopMediaTracks(stream)
                    mediaRecorder = null
                    element("note-voice-btn").textContent = "Record voice"
                    update {
                        val voiceId = state.generateId()
                        state.addNoteVoice(id, WorkspaceVoice(voiceId, duration), now())
                        db.save(state.encode(), listOf("note-voice:$voiceId" to blob))
                        renderNoteAttachments(state.allNotes().firstOrNull { it.id == id })
                        workspaceStatus("Voice memo saved.")
                    }
                }
                recorder.start()
                element("note-voice-btn").textContent = "Stop recording"
                workspaceStatus("Recording voice…")
            }.onFailure {
                workspaceStatus("Microphone permission denied or unavailable.")
            }
        }
    }

    private fun backupNotesZip() {
        scope.launch {
            runCatching {
                val parts = mutableMapOf<String, dynamic>("notes.json" to utf8U8(state.encodeNotesBackup()))
                for (note in state.allNotes()) {
                    for (pId in note.photos) {
                        val blob = db.read("note-photo:$pId") ?: continue
                        val buf = (blob.arrayBuffer() as Promise<dynamic>).await()
                        parts["photos/${note.id}/$pId"] = makeUint8Array(buf)
                    }
                    for (v in note.voices) {
                        val blob = db.read("note-voice:${v.id}") ?: continue
                        val buf = (blob.arrayBuffer() as Promise<dynamic>).await()
                        parts["voice/${note.id}/${v.id}.webm"] = makeUint8Array(buf)
                    }
                }
                triggerDownload(outputBlob(zipParts(parts), "application/zip"), "One-App-Notes.zip")
                workspaceStatus("Notes backup downloaded.")
            }.onFailure { workspaceStatus("Could not create backup.") }
        }
    }

    private fun restoreNotesZip(file: dynamic) {
        scope.launch {
            runCatching {
                val buf = (file.arrayBuffer() as Promise<dynamic>).await()
                val files = unzipAll(buf)
                val manifest = files["notes.json"] ?: throw IllegalArgumentException("No notes.json found in backup.")
                val notes = state.decodeNotesBackup(decodeUtf8(manifest))
                val blobs = mutableListOf<Pair<String, dynamic>>()
                notes.forEach { orig ->
                    val copy = orig.copy(id = state.generateId(), reminderAt = null)
                    orig.photos.forEach { pId ->
                        files["photos/${orig.id}/$pId"]?.let { raw -> blobs += "note-photo:$pId" to makeBlobPlain(arrayOf<dynamic>(raw)) }
                    }
                    orig.voices.forEach { v ->
                        files["voice/${orig.id}/${v.id}.webm"]?.let { raw -> blobs += "note-voice:${v.id}" to makeBlob(arrayOf<dynamic>(raw), "audio/webm") }
                    }
                    state.putNote(copy)
                }
                db.save(state.encode(), blobs)
                renderNotes()
                workspaceStatus("Notes restored.")
            }.onFailure { workspaceStatus(it.message ?: "Could not restore backup.") }
        }
    }

    private fun renderReminderLists() {
        val filterSel = element("rem-list-filter"); val formSel = element("rem-list")
        val prevFilter = filterSel.value as String; val prevForm = formSel.value as String
        filterSel.replaceChildren(); formSel.replaceChildren()
        val allOpt = document.createElement("option"); allOpt.value = ""; allOpt.textContent = "All lists"; filterSel.appendChild(allOpt)
        val choices = listOf(ReminderList(INBOX_LIST_ID, "Inbox")) + state.reminderLists()
        choices.forEach { list ->
            val o1 = document.createElement("option"); o1.value = list.id; o1.textContent = list.title; filterSel.appendChild(o1)
            val o2 = document.createElement("option"); o2.value = list.id; o2.textContent = list.title; formSel.appendChild(o2)
        }
        filterSel.value = prevFilter
        formSel.value = prevForm.ifEmpty { INBOX_LIST_ID }
    }

    private fun renderReminders() {
        val ul = element("reminder-list"); ul.replaceChildren()
        val items = state.remindersByView(reminderView, reminderListFilter, element("rem-search").value as String, now())
        if (items.isEmpty()) {
            val li = document.createElement("li"); li.className = "muted"; li.textContent = "No reminders in ${reminderView.title}."; ul.appendChild(li); return
        }
        items.forEach { r ->
            val li = document.createElement("li")
            val top = document.createElement("strong")
            val flag = if (r.flagged) "⚑ " else ""
            val due = r.alertAt?.let { " · ${Date(it.toDouble()).toLocaleString()}" } ?: " · No date"
            val rep = if (r.repeat != RepeatRule.NONE) " (${r.repeat.title})" else ""
            top.textContent = "$flag${r.title}$due$rep"
            li.appendChild(top)
            if (r.steps.isNotEmpty()) {
                val st = document.createElement("span"); st.className = "muted"
                st.textContent = "Subtasks: ${r.steps.count { it.complete }}/${r.steps.size}"
                li.appendChild(st)
            }
            val row = document.createElement("div"); row.className = "row-actions"
            appendButton(row, "Edit", "secondary") { editReminder(r) }
            if (!r.isDeleted) {
                appendButton(row, if (r.isCompleted) "Reopen" else "Complete", "secondary") {
                    update { state.toggleReminderDone(r.id, now()); save(); renderReminders() }
                }
                appendButton(row, if (r.flagged) "Unflag" else "Flag", "secondary") {
                    update { state.toggleReminderFlag(r.id); save(); renderReminders() }
                }
                if (r.active) appendButton(row, "Snooze 10m", "secondary") {
                    update { state.snoozeReminder(r.id, now() + 600_000L); save(); renderReminders() }
                }
            } else {
                appendButton(row, "Recover", "secondary") {
                    update { state.recoverReminder(r.id); save(); renderReminders() }
                }
            }
            li.appendChild(row); ul.appendChild(li)
        }
    }

    private fun editReminder(r: WorkspaceReminder?) {
        editingReminderId = r?.id
        element("reminder-heading").textContent = if (r == null) "New reminder" else "Edit reminder"
        element("reminder-title").value = r?.title.orEmpty()
        element("reminder-details").value = r?.details.orEmpty()
        element("reminder-time").value = r?.dueAt?.let { toLocalInput(it.toDouble()) }.orEmpty()
        element("rem-repeat").value = (r?.repeat ?: RepeatRule.NONE).name
        element("rem-list").value = r?.listId ?: INBOX_LIST_ID
        element("rem-flag").checked = r?.flagged == true
        element("rem-tags").value = r?.tags?.joinToString(", ").orEmpty()
        element("rem-steps").value = r?.steps?.joinToString("\n") { it.title }.orEmpty()
        element("rem-trash-btn").hidden = r == null
        element("rem-recover-btn").hidden = r?.isDeleted != true
    }

    private fun saveReminderForm() {
        val title = element("reminder-title").value as String
        if (title.isBlank()) return workspaceStatus("Enter a reminder title.")
        val timeStr = element("reminder-time").value as String
        val dueAt = if (timeStr.isNotBlank()) Date.parse(timeStr).takeIf { it.isFinite() }?.toLong() else null
        val details = element("reminder-details").value as String
        val repeat = RepeatRule.valueOf(element("rem-repeat").value as String)
        val listId = (element("rem-list").value as String).ifEmpty { INBOX_LIST_ID }
        val flagged = element("rem-flag").checked as Boolean
        val tags = element("rem-tags").value as String
        val existingSteps = editingReminderId?.let { state.reminderById(it)?.steps }.orEmpty().associateBy { it.title }
        val steps = (element("rem-steps").value as String).lineSequence().map(String::trim).filter(String::isNotEmpty)
            .map { existingSteps[it] ?: ReminderStep(state.generateId(), it) }.toList()
        update {
            val saved = state.saveRichReminder(editingReminderId, title, details, dueAt, listId, tags, flagged, repeat, steps)
            save(); editReminder(saved); renderReminders(); workspaceStatus("Reminder saved.")
        }
    }

    private fun setPresetTime(daysAhead: Int, hour: Int, minute: Int) {
        val d = Date()
        d.asDynamic().setDate(d.getDate() + daysAhead)
        d.asDynamic().setHours(hour, minute, 0, 0)
        element("reminder-time").value = toLocalInput(d.getTime())
    }

    private fun checkReminders() {
        val due = state.dueReminders(now())
        if (due.isEmpty()) return
        update {
            due.forEach { r ->
                state.markReminderAlerted(r.id, r.alertAt ?: return@forEach)
                notifyBrowser("One App reminder", r.title)
            }
            save()
            workspaceStatus(due.joinToString(prefix = "Due: ") { it.title })
            renderReminders()
        }
    }

    private fun requestNotificationPermission() {
        if (js("typeof Notification === 'undefined'") as Boolean) {
            workspaceStatus("Browser notifications are unavailable here. In-app alerts remain active.")
            return
        }
        scope.launch {
            runCatching {
                val res = (js("Notification.requestPermission()") as Promise<String>).await()
                workspaceStatus("Notification permission: $res")
            }
        }
    }

    private fun notifyBrowser(title: String, body: String) {
        runCatching {
            if ((js("typeof Notification !== 'undefined' && Notification.permission === 'granted'") as Boolean)) {
                makeNotification(title, body)
            }
        }
    }

    private fun importFilesFromInput(inputId: String, after: () -> Unit) {
        val picker = element(inputId)
        val assets = List(picker.files.length as Int) { picker.files.item(it) }
        picker.value = ""
        if (assets.isEmpty()) return
        update {
            val pairs = assets.map { asset ->
                val doc = state.addDocumentWithSize(asset.name as String, (asset.type as? String).orEmpty(), (asset.size as Number).toLong(), now())
                doc.id to asset
            }
            db.save(state.encode(), pairs)
            after()
            workspaceStatus("Imported ${assets.size} file(s).")
        }
    }

    fun openImageLightbox(title: String, urls: List<String>, index: Int) {
        lightboxUrls = urls; lightboxIndex = index.coerceIn(0, (urls.size - 1).coerceAtLeast(0))
        element("lightbox-title").textContent = title
        element("lightbox-nav").hidden = urls.size <= 1
        renderLightboxImage()
        element("lightbox-dialog").showModal()
    }

    private fun renderLightboxImage() {
        val stage = element("lightbox-content"); stage.replaceChildren()
        if (lightboxUrls.isEmpty()) return
        val img = document.createElement("img"); img.src = lightboxUrls[lightboxIndex]; img.alt = "Image preview"
        stage.appendChild(img)
        element("lightbox-count").textContent = "${lightboxIndex + 1} / ${lightboxUrls.size}"
    }

    private fun openVideoModal(title: String, url: String) {
        element("lightbox-title").textContent = title
        element("lightbox-nav").hidden = true
        val stage = element("lightbox-content"); stage.replaceChildren()
        val video = document.createElement("video"); video.src = url; video.controls = true; video.autoplay = true
        stage.appendChild(video)
        element("lightbox-dialog").showModal()
    }

    private fun openSketchModal(onSave: (dynamic) -> Unit) {
        val dialog = element("sketch-dialog")
        val canvas = element("sketch-canvas")
        val ctx = canvas.getContext("2d")
        ctx.fillStyle = "#ffffff"; ctx.fillRect(0, 0, canvas.width, canvas.height)
        ctx.strokeStyle = "#21293e"; ctx.lineWidth = 6; ctx.lineCap = "round"; ctx.lineJoin = "round"
        val history = mutableListOf<dynamic>()
        var drawing = false
        canvas.onpointerdown = { ev: dynamic ->
            history.add(ctx.getImageData(0, 0, canvas.width, canvas.height))
            drawing = true
            val rect = canvas.getBoundingClientRect()
            ctx.beginPath()
            ctx.moveTo(((ev.clientX as Double) - (rect.left as Double)) * (canvas.width as Double) / (rect.width as Double), ((ev.clientY as Double) - (rect.top as Double)) * (canvas.height as Double) / (rect.height as Double))
        }
        canvas.onpointermove = { ev: dynamic ->
            if (drawing) {
                val rect = canvas.getBoundingClientRect()
                ctx.lineTo(((ev.clientX as Double) - (rect.left as Double)) * (canvas.width as Double) / (rect.width as Double), ((ev.clientY as Double) - (rect.top as Double)) * (canvas.height as Double) / (rect.height as Double))
                ctx.stroke()
            }
        }
        canvas.onpointerup = { drawing = false }
        canvas.onpointercancel = { drawing = false }
        element("sketch-undo").onclick = { if (history.isNotEmpty()) ctx.putImageData(history.removeAt(history.lastIndex), 0, 0) }
        element("sketch-cancel").onclick = { dialog.close() }
        element("sketch-save").onclick = {
            canvas.toBlob({ blob: dynamic -> if (blob != null) onSave(blob); dialog.close() }, "image/png", 1.0)
        }
        dialog.showModal()
    }

    private fun update(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        val before = state.encode()
        scope.launch {
            try { block() }
            catch (e: IllegalArgumentException) { state.restore(before); workspaceStatus(e.message ?: "Invalid input.") }
            catch (_: Throwable) { state.restore(before); workspaceStatus("Could not update browser storage.") }
            finally { busy = false }
        }
    }

    private suspend fun save() = db.save(state.encode(), emptyList())
    private fun triggerDownload(blob: dynamic, filename: String) {
        val url = URL.createObjectURL(blob) as String
        val a = document.createElement("a"); a.download = filename; a.href = url; a.click()
        revokeLater(url)
    }
}

private class WorkspaceDb(private val db: dynamic) {
    suspend fun read(key: String): dynamic = Promise<dynamic> { resolve, reject ->
        val req = db.transaction("workspace", "readonly").objectStore("workspace").get(key)
        req.onsuccess = { resolve(req.result) }
        req.onerror = { reject(IllegalStateException("Read failed.")) }
    }.await()

    suspend fun save(snapshot: String, files: List<Pair<String, dynamic>>): Unit = Promise<Unit> { resolve, reject ->
        val tx = db.transaction("workspace", "readwrite")
        val store = tx.objectStore("workspace")
        tx.oncomplete = { resolve(Unit) }
        tx.onabort = { reject(IllegalStateException("Write failed.")) }
        store.put(snapshot, "workspace")
        files.forEach { (k, v) -> store.put(v, k) }
    }.await()

    suspend fun delete(key: String): Unit = Promise<Unit> { resolve, reject ->
        val tx = db.transaction("workspace", "readwrite")
        tx.oncomplete = { resolve(Unit) }
        tx.onabort = { reject(IllegalStateException("Delete failed.")) }
        tx.objectStore("workspace").delete(key)
    }.await()

    companion object {
        suspend fun open(): WorkspaceDb = Promise<WorkspaceDb> { resolve, reject ->
            val req = indexedDB.open("one-app-personal", 1)
            req.onupgradeneeded = { req.result.createObjectStore("workspace") }
            req.onsuccess = { resolve(WorkspaceDb(req.result)) }
            req.onerror = { reject(IllegalStateException("Storage unavailable.")) }
        }.await()
    }
}

private fun toLocalInput(milliseconds: Double): String = formatLocalInput(milliseconds)
