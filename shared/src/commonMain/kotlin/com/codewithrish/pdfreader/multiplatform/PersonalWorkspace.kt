package com.codewithrish.pdfreader.multiplatform

import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

const val INBOX_LIST_ID: String = "inbox"

/** Files are stored independently by the host under the stable, generated document ID. */
@Serializable
data class LibraryDocument(
    val id: String,
    val name: String,
    val contentType: String,
    val importedAt: Long,
    val openedAt: Long? = null,
    val bookmarked: Boolean = false,
    val sizeBytes: Long = 0L,
    val relativePath: String = "",
    val isLocked: Boolean = false,
) {
    val type: WorkspaceDocumentType get() = WorkspaceDocumentType.from(name, contentType)
    val effectiveTimestamp: Long get() = openedAt ?: importedAt
}

@Serializable
data class WorkspaceTask(val id: String, val text: String, val done: Boolean = false)

@Serializable
data class WorkspaceVoice(val id: String, val durationMs: Long)

fun formatVoiceClock(durationMs: Long): String {
    val seconds = durationMs.coerceAtLeast(0L) / 1000L
    val minutes = seconds / 60L
    val remainder = seconds % 60L
    return "$minutes:${remainder.toString().padStart(2, '0')}"
}

@Serializable
enum class NoteColor(val label: String, val argb: Long) {
    DEFAULT("Default", 0xFFFFFFFF),
    AMBER("Amber", 0xFFFFB866),
    MINT("Mint", 0xFF62D7B4),
    VIOLET("Violet", 0xFFAD91FB),
    ROSE("Rose", 0xFFF590A9),
    BLUE("Blue", 0xFF78B6FF),
}

@Serializable
enum class NoteLocation(val label: String) {
    ACTIVE("Active"), ARCHIVE("Archive"), TRASH("Trash"),
}

@Serializable
enum class NotesSection(val title: String) {
    NOTES("All notes"), TASKS("To-dos"), CALENDAR("Calendar"), ARCHIVE("Archive"), TRASH("Trash"),
}

@Serializable
enum class NotesSort(val title: String) {
    RECENT("Most recent"), OLDEST("Oldest first"), TITLE("Title A–Z"),
}

@Serializable
data class WorkspaceNote(
    val id: String,
    val title: String,
    val body: String,
    val modifiedAt: Long,
    val pinned: Boolean = false,
    val checklist: Boolean = false,
    val tasks: List<WorkspaceTask> = emptyList(),
    val photos: List<String> = emptyList(),
    val voices: List<WorkspaceVoice> = emptyList(),
    val labels: List<String> = emptyList(),
    val color: NoteColor = NoteColor.DEFAULT,
    val location: NoteLocation = NoteLocation.ACTIVE,
    val reminderAt: Long? = null,
) {
    val displayTitle: String get() = title.trim().ifEmpty { "Untitled note" }

    val hasContent: Boolean
        get() = title.isNotBlank() || body.isNotBlank() || photos.isNotEmpty() ||
            voices.isNotEmpty() || tasks.any { it.text.isNotBlank() }

    fun matches(query: String): Boolean {
        val term = query.trim()
        if (term.isEmpty()) return true
        return displayTitle.contains(term, ignoreCase = true) ||
            body.contains(term, ignoreCase = true) ||
            labels.any { it.contains(term, ignoreCase = true) } ||
            tasks.any { it.text.contains(term, ignoreCase = true) }
    }

    fun exportText(): String = buildString {
        if (title.isNotBlank()) appendLine(title.trim())
        if (body.isNotBlank()) appendLine(body.trim())
        if (checklist) {
            tasks.filter { it.text.isNotBlank() }.forEach {
                appendLine(if (it.done) "[x] ${it.text.trim()}" else "[ ] ${it.text.trim()}")
            }
        }
        voices.forEachIndexed { index, voice ->
            appendLine("Voice recording ${index + 1} (${formatVoiceClock(voice.durationMs)})")
        }
    }.trimEnd()
}

@Serializable
enum class RepeatRule(val title: String) {
    NONE("Never"), DAILY("Daily"), WEEKLY("Weekly"), MONTHLY("Monthly"),
}

@Serializable
data class ReminderStep(
    val id: String,
    val title: String,
    val complete: Boolean = false,
)

@Serializable
data class ReminderList(val id: String, val title: String)

enum class ReminderView(val title: String) {
    TODAY("Today"),
    SCHEDULED("Scheduled"),
    ALL("All"),
    FLAGGED("Flagged"),
    COMPLETED("Completed"),
    DELETED("Recently deleted"),
}

@Serializable
data class WorkspaceReminder(
    val id: String,
    val title: String,
    val details: String,
    val dueAt: Long? = null,
    val done: Boolean = false,
    val alertedFor: Long? = null,
    val listId: String = INBOX_LIST_ID,
    val tags: List<String> = emptyList(),
    val flagged: Boolean = false,
    val repeat: RepeatRule = RepeatRule.NONE,
    val repeatDay: Int? = null,
    val repeatMinute: Int? = null,
    val steps: List<ReminderStep> = emptyList(),
    val completedAt: Long? = null,
    val deletedAt: Long? = null,
    val snoozedUntil: Long? = null,
    val notifiedAt: Long? = null,
) {
    val isCompleted: Boolean get() = done || completedAt != null
    val isDeleted: Boolean get() = deletedAt != null
    val active: Boolean get() = !isCompleted && !isDeleted
    val alertAt: Long? get() = snoozedUntil ?: dueAt
    val effectiveAlertedFor: Long? get() = notifiedAt ?: alertedFor

    fun matches(query: String): Boolean {
        val term = query.trim()
        if (term.isEmpty()) return true
        return title.contains(term, ignoreCase = true) ||
            details.contains(term, ignoreCase = true) ||
            tags.any { it.contains(term, ignoreCase = true) } ||
            steps.any { it.title.contains(term, ignoreCase = true) }
    }

    fun accepts(view: ReminderView, today: LocalDate, zone: TimeZone): Boolean = when (view) {
        ReminderView.TODAY -> active && alertAt?.let {
            Instant.fromEpochMilliseconds(it).toLocalDateTime(zone).date <= today
        } == true
        ReminderView.SCHEDULED -> active && alertAt != null
        ReminderView.ALL -> active
        ReminderView.FLAGGED -> active && flagged
        ReminderView.COMPLETED -> !isDeleted && isCompleted
        ReminderView.DELETED -> isDeleted
    }

    fun withSchedule(time: Long?, rule: RepeatRule, zone: TimeZone = TimeZone.currentSystemDefault()): WorkspaceReminder {
        val resolvedRule = if (time == null) RepeatRule.NONE else rule
        val dt = time?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(zone) }
        return copy(
            dueAt = time,
            repeat = resolvedRule,
            repeatDay = dt?.day,
            repeatMinute = dt?.let { it.hour * 60 + it.minute },
            snoozedUntil = null,
            notifiedAt = null,
            alertedFor = null,
        )
    }

    fun completeOrAdvance(now: Long, zone: TimeZone = TimeZone.currentSystemDefault()): WorkspaceReminder {
        val scheduled = dueAt
        if (repeat == RepeatRule.NONE || scheduled == null) {
            return copy(done = true, completedAt = now, snoozedUntil = null, notifiedAt = null, alertedFor = null)
        }
        val first = Instant.fromEpochMilliseconds(scheduled).toLocalDateTime(zone)
        val start = first.date
        val today = Instant.fromEpochMilliseconds(now).toLocalDateTime(zone).date
        val time = repeatMinute?.let { LocalTime(it / 60, it % 60) } ?: first.time
        val days = start.daysUntil(today).toLong()
        val elapsed = when (repeat) {
            RepeatRule.NONE, RepeatRule.DAILY -> days
            RepeatRule.WEEKLY -> days / 7L
            RepeatRule.MONTHLY -> ((today.year - start.year) * 12 + (today.month.number - start.month.number)).toLong()
        }.coerceAtLeast(1L)
        val anchorDay = repeatDay ?: start.day

        fun occurrence(offset: Long): Long {
            val date = when (repeat) {
                RepeatRule.NONE, RepeatRule.DAILY -> start.plus(offset.toInt(), DateTimeUnit.DAY)
                RepeatRule.WEEKLY -> start.plus(offset.toInt(), DateTimeUnit.WEEK)
                RepeatRule.MONTHLY -> {
                    val shifted = LocalDate(start.year, start.month.number, 1).plus(offset.toInt(), DateTimeUnit.MONTH)
                    val maxDay = daysInMonth(shifted.year, shifted.month.number)
                    LocalDate(shifted.year, shifted.month.number, anchorDay.coerceIn(1, maxDay))
                }
            }
            return LocalDateTime(date, time).toInstant(zone).toEpochMilliseconds()
        }

        val candidate = occurrence(elapsed)
        return copy(
            dueAt = if (candidate > now) candidate else occurrence(elapsed + 1L),
            done = false,
            completedAt = null,
            steps = steps.map { it.copy(complete = false) },
            snoozedUntil = null,
            notifiedAt = null,
            alertedFor = null,
        )
    }
}

private fun daysInMonth(year: Int, month: Int): Int = when (month) {
    1, 3, 5, 7, 8, 10, 12 -> 31
    4, 6, 9, 11 -> 30
    2 -> if ((year % 4 == 0 && year % 100 != 0) || year % 400 == 0) 29 else 28
    else -> 30
}

@Serializable
private data class WorkspaceSnapshot(
    val version: Int = 1,
    val documents: List<LibraryDocument> = emptyList(),
    val notes: List<WorkspaceNote> = emptyList(),
    val reminders: List<WorkspaceReminder> = emptyList(),
    val reminderLists: List<ReminderList> = emptyList(),
    val albums: List<WorkspaceAlbum> = emptyList(),
    val usage: WorkspaceHomeUsage = WorkspaceHomeUsage(),
    val settings: WorkspaceSettings = WorkspaceSettings(),
)

/** The host persists encode() after a successful mutation. */
class PersonalWorkspace {
    private var data = WorkspaceSnapshot()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(): String = json.encodeToString(WorkspaceSnapshot.serializer(), data)

    @Throws(IllegalArgumentException::class)
    fun restore(encoded: String) {
        val decoded = json.decodeFromString(WorkspaceSnapshot.serializer(), encoded)
        require(decoded.version == 1) { "This workspace was saved by a newer version of One App." }
        require(decoded.documents.all { isId(it.id) } && decoded.documents.distinctBy { it.id }.size == decoded.documents.size) {
            "This workspace contains invalid document references."
        }
        data = decoded
    }

    // ---- Settings & Home Usage ----

    fun settings(): WorkspaceSettings = data.settings

    fun updateSettings(
        theme: WorkspaceThemeConfig = data.settings.theme,
        language: WorkspaceLanguage = data.settings.language,
        notesListView: Boolean = data.settings.notesListView,
        notesSort: NotesSort = data.settings.notesSort,
    ): WorkspaceSettings {
        val updated = data.settings.copy(
            theme = theme,
            language = language,
            notesListView = notesListView,
            notesSort = notesSort,
        )
        data = data.copy(settings = updated)
        return updated
    }

    fun pinnedToolIds(): List<String> = data.settings.pinnedTools

    fun togglePinnedTool(toolId: String): List<String> {
        val updated = togglePinnedToolId(data.settings.pinnedTools, toolId)
        data = data.copy(settings = data.settings.copy(pinnedTools = updated))
        return updated
    }

    fun homeUsage(): WorkspaceHomeUsage = data.usage

    fun recordHomeAction(actionId: String) {
        data = data.copy(usage = data.usage.recordAction(actionId))
    }

    fun recentDocuments(): List<LibraryDocument> {
        val byId = data.documents.associateBy { it.id }
        return data.usage.recent.mapNotNull(byId::get)
    }

    // ---- Library ----

    fun documents(query: String, bookmarksOnly: Boolean): List<LibraryDocument> =
        documentsByCategory(query, bookmarksOnly, null)

    fun documentsByCategory(
        query: String,
        bookmarksOnly: Boolean,
        category: WorkspaceDocumentType?,
    ): List<LibraryDocument> {
        val term = query.trim()
        return data.documents.filter { file ->
            (!bookmarksOnly || file.bookmarked) &&
                (category == null || file.type == category) &&
                (term.isEmpty() || file.name.contains(term, ignoreCase = true) || file.type.label.contains(term, ignoreCase = true))
        }.sortedByDescending { it.effectiveTimestamp }
    }

    fun documentCounts(query: String, bookmarksOnly: Boolean): Map<WorkspaceDocumentType, Int> {
        val term = query.trim()
        return data.documents.filter { file ->
            (!bookmarksOnly || file.bookmarked) &&
                (term.isEmpty() || file.name.contains(term, ignoreCase = true) || file.type.label.contains(term, ignoreCase = true))
        }.groupingBy { it.type }.eachCount()
    }

    fun documentById(id: String): LibraryDocument? = data.documents.firstOrNull { it.id == id }

    fun addDocument(name: String, contentType: String, now: Long): LibraryDocument =
        addDocumentWithSize(name, contentType, 0L, now)

    fun addDocumentWithSize(
        name: String,
        contentType: String,
        sizeBytes: Long,
        now: Long,
        relativePath: String = "",
    ): LibraryDocument = LibraryDocument(
        id = newId(),
        name = name.trim().ifEmpty { "Untitled document" },
        contentType = contentType,
        importedAt = now,
        sizeBytes = sizeBytes.coerceAtLeast(0L),
        relativePath = relativePath,
    ).also { data = data.copy(documents = data.documents + it) }

    fun putDocument(document: LibraryDocument) {
        require(isId(document.id)) { "Invalid document identifier." }
        data = data.copy(documents = data.documents.filterNot { it.id == document.id } + document)
    }

    fun renameDocument(id: String, newName: String): LibraryDocument? {
        val trimmed = newName.trim().replace('/', '_').replace('\\', '_')
        require(trimmed.isNotEmpty()) { "Enter a valid file name." }
        var updated: LibraryDocument? = null
        data = data.copy(documents = data.documents.map { doc ->
            if (doc.id == id) {
                val extension = fileExtensionOf(doc.name)
                val finalName = if (extension.isNotEmpty() && !trimmed.contains('.')) "$trimmed.$extension" else trimmed
                doc.copy(name = finalName).also { updated = it }
            } else doc
        })
        return updated
    }

    fun openDocument(id: String, now: Long) {
        data = data.copy(
            documents = data.documents.map { if (it.id == id) it.copy(openedAt = now) else it },
            usage = data.usage.recordDocument(id),
        )
    }

    fun toggleBookmark(id: String) {
        data = data.copy(documents = data.documents.map { if (it.id == id) it.copy(bookmarked = !it.bookmarked) else it })
    }

    fun removeDocument(id: String) {
        data = data.copy(
            documents = data.documents.filterNot { it.id == id },
            albums = data.albums.map { album -> album.copy(documentIds = album.documentIds.filterNot { it == id }) },
            usage = data.usage.copy(recent = data.usage.recent.filterNot { it == id }),
        )
    }

    // ---- Gallery & Albums ----

    fun mediaItems(
        section: WorkspaceGallerySection,
        albumName: String?,
        query: String,
        sort: WorkspaceGallerySort,
    ): List<LibraryDocument> {
        val media = data.documents.filter { it.type == WorkspaceDocumentType.IMAGE || it.type == WorkspaceDocumentType.VIDEO }
        val byId = media.associateBy { it.id }
        val source = when (section) {
            WorkspaceGallerySection.VIDEOS -> media.filter { it.type == WorkspaceDocumentType.VIDEO }
            WorkspaceGallerySection.FAVORITES -> media.filter { it.bookmarked }
            WorkspaceGallerySection.ALBUMS -> albumName?.let { name ->
                data.albums.firstOrNull { it.name == name }?.documentIds?.mapNotNull(byId::get)
            } ?: media
            WorkspaceGallerySection.LIBRARY -> media
        }
        val term = query.trim()
        val filtered = if (term.isEmpty()) source else source.filter {
            it.name.contains(term, ignoreCase = true) || it.relativePath.contains(term, ignoreCase = true)
        }
        return when (sort) {
            WorkspaceGallerySort.RECENT -> filtered.sortedByDescending { it.effectiveTimestamp }
            WorkspaceGallerySort.OLDEST -> filtered.sortedBy { it.effectiveTimestamp }
            WorkspaceGallerySort.NAME -> filtered.sortedBy { it.name.lowercase() }
        }
    }

    fun albums(): List<WorkspaceAlbum> = data.albums.sortedBy { it.name.lowercase() }

    fun saveAlbum(name: String, documentIds: List<String>) {
        val clean = name.trim().take(80)
        require(clean.isNotEmpty()) { "Enter an album name." }
        val existing = data.albums.firstOrNull { it.name.equals(clean, ignoreCase = true) }
        val mergedIds = ((existing?.documentIds.orEmpty()) + documentIds).distinct()
        val album = WorkspaceAlbum(existing?.name ?: clean, mergedIds)
        data = data.copy(albums = data.albums.filterNot { it.name.equals(clean, ignoreCase = true) } + album)
    }

    fun removeAlbum(name: String) {
        data = data.copy(albums = data.albums.filterNot { it.name == name })
    }

    // ---- Notes ----

    fun notes(query: String): List<WorkspaceNote> =
        notesFiltered(query, NotesSection.NOTES, null, null, data.settings.notesSort)

    fun notesFiltered(
        query: String,
        section: NotesSection,
        label: String?,
        calendarDayIso: String?,
        sort: NotesSort,
        zone: TimeZone = TimeZone.currentSystemDefault(),
    ): List<WorkspaceNote> {
        val filtered = data.notes.filter { note ->
            val locationMatch = when (section) {
                NotesSection.NOTES, NotesSection.TASKS, NotesSection.CALENDAR -> note.location == NoteLocation.ACTIVE
                NotesSection.ARCHIVE -> note.location == NoteLocation.ARCHIVE
                NotesSection.TRASH -> note.location == NoteLocation.TRASH
            }
            val typeMatch = when (section) {
                NotesSection.TASKS -> note.checklist
                NotesSection.CALENDAR -> calendarDayIso == null ||
                    Instant.fromEpochMilliseconds(note.modifiedAt).toLocalDateTime(zone).date.toString() == calendarDayIso
                else -> true
            }
            val labelMatch = label == null || note.labels.any { it.equals(label, ignoreCase = true) }
            locationMatch && typeMatch && labelMatch && note.matches(query)
        }
        return when (sort) {
            NotesSort.RECENT -> filtered.sortedWith(compareByDescending<WorkspaceNote> { it.pinned }.thenByDescending { it.modifiedAt })
            NotesSort.OLDEST -> filtered.sortedWith(compareByDescending<WorkspaceNote> { it.pinned }.thenBy { it.modifiedAt })
            NotesSort.TITLE -> filtered.sortedWith(compareByDescending<WorkspaceNote> { it.pinned }.thenBy { it.displayTitle.lowercase() })
        }
    }

    fun allNotes(): List<WorkspaceNote> = data.notes

    fun allNoteLabels(): List<String> =
        data.notes.filter { it.location == NoteLocation.ACTIVE }
            .flatMap { it.labels }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }

    fun saveNote(id: String?, title: String, body: String, checklist: Boolean, taskLines: String, now: Long): WorkspaceNote {
        val old = data.notes.find { it.id == id }
        val previous = old?.tasks.orEmpty().groupBy { it.text }.mapValues { it.value.toMutableList() }
        val tasks = taskLines.lineSequence().map(String::trim).filter(String::isNotEmpty).map { line ->
            previous[line]?.removeFirstOrNull() ?: WorkspaceTask(newId(), line)
        }.toList()
        val note = WorkspaceNote(
            id = old?.id ?: newId(),
            title = title.trim(),
            body = body,
            modifiedAt = now,
            pinned = old?.pinned ?: false,
            checklist = checklist,
            tasks = tasks,
            photos = old?.photos.orEmpty(),
            voices = old?.voices.orEmpty(),
            labels = old?.labels.orEmpty(),
            color = old?.color ?: NoteColor.DEFAULT,
            location = old?.location ?: NoteLocation.ACTIVE,
            reminderAt = old?.reminderAt,
        )
        data = data.copy(notes = data.notes.filterNot { it.id == note.id } + note)
        return note
    }

    fun putNote(note: WorkspaceNote) {
        require(isId(note.id)) { "Invalid note identifier." }
        data = data.copy(notes = data.notes.filterNot { it.id == note.id } + note)
    }

    fun updateNoteOrganization(id: String, color: NoteColor, rawLabels: String, now: Long) {
        val labels = rawLabels.split(',').map(String::trim).filter(String::isNotEmpty)
            .distinctBy { it.lowercase() }.take(12)
        editNote(id) { it.copy(color = color, labels = labels, modifiedAt = now) }
    }

    fun moveNote(id: String, location: NoteLocation, now: Long) {
        editNote(id) { it.copy(location = location, modifiedAt = now, pinned = if (location == NoteLocation.ACTIVE) it.pinned else false) }
    }

    fun setNoteReminder(id: String, reminderAt: Long?, now: Long) {
        editNote(id) { it.copy(reminderAt = reminderAt, modifiedAt = now) }
    }

    fun addNotePhoto(id: String, photoId: String, now: Long) {
        require(isId(photoId)) { "Invalid attachment identifier." }
        editNote(id) { it.copy(photos = (it.photos + photoId).distinct().take(20), modifiedAt = now) }
    }

    fun removeNotePhoto(id: String, photoId: String, now: Long) {
        editNote(id) { it.copy(photos = it.photos.filterNot { existing -> existing == photoId }, modifiedAt = now) }
    }

    fun addNoteVoice(id: String, voice: WorkspaceVoice, now: Long) {
        require(isId(voice.id)) { "Invalid voice identifier." }
        editNote(id) { it.copy(voices = (it.voices + voice).take(20), modifiedAt = now) }
    }

    fun removeNoteVoice(id: String, voiceId: String, now: Long) {
        editNote(id) { it.copy(voices = it.voices.filterNot { clip -> clip.id == voiceId }, modifiedAt = now) }
    }

    fun toggleNotePin(id: String) {
        editNote(id) { it.copy(pinned = !it.pinned) }
    }

    fun toggleTask(noteId: String, taskId: String, now: Long) {
        editNote(noteId) { note ->
            note.copy(modifiedAt = now, tasks = note.tasks.map { if (it.id == taskId) it.copy(done = !it.done) else it })
        }
    }

    fun removeNote(id: String) {
        data = data.copy(notes = data.notes.filterNot { it.id == id })
    }

    fun encodeNotesBackup(): String = json.encodeToString(ListSerializer(WorkspaceNote.serializer()), data.notes)

    @Throws(IllegalArgumentException::class)
    fun decodeNotesBackup(encoded: String): List<WorkspaceNote> {
        val notes = json.decodeFromString(ListSerializer(WorkspaceNote.serializer()), encoded)
        require(notes.size <= 10_000 && notes.distinctBy { it.id }.size == notes.size) { "Invalid notes backup manifest." }
        require(notes.all { isId(it.id) }) { "The backup contains invalid note identifiers." }
        return notes
    }

    private fun editNote(id: String, change: (WorkspaceNote) -> WorkspaceNote) {
        data = data.copy(notes = data.notes.map { if (it.id == id) change(it) else it })
    }

    // ---- Reminders ----

    fun reminderLists(): List<ReminderList> = data.reminderLists

    fun reminderListName(id: String): String =
        data.reminderLists.firstOrNull { it.id == id }?.title ?: "Inbox"

    fun saveReminderList(id: String?, title: String): ReminderList {
        val clean = title.trim().take(80)
        require(clean.isNotEmpty()) { "Enter a list name." }
        val existing = id?.let { target -> data.reminderLists.firstOrNull { it.id == target } }
        val list = ReminderList(existing?.id ?: newId(), clean)
        data = data.copy(
            reminderLists = if (existing == null) data.reminderLists + list
            else data.reminderLists.map { if (it.id == list.id) list else it },
        )
        return list
    }

    fun removeReminderList(id: String) {
        data = data.copy(
            reminderLists = data.reminderLists.filterNot { it.id == id },
            reminders = data.reminders.map { if (it.listId == id) it.copy(listId = INBOX_LIST_ID) else it },
        )
    }

    fun reminders(includeCompleted: Boolean): List<WorkspaceReminder> = data.reminders
        .filter { !it.isDeleted && (includeCompleted || !it.isCompleted) }
        .sortedWith(compareBy<WorkspaceReminder> { it.isCompleted }.thenBy { it.alertAt ?: Long.MAX_VALUE })

    fun remindersByView(
        view: ReminderView,
        listId: String?,
        query: String,
        now: Long,
        zone: TimeZone = TimeZone.currentSystemDefault(),
    ): List<WorkspaceReminder> {
        val today = Instant.fromEpochMilliseconds(now).toLocalDateTime(zone).date
        return data.reminders.filter { reminder ->
            val listMatch = listId == null || (reminder.listId == listId && !reminder.isDeleted)
            val viewMatch = if (listId != null) reminder.active else reminder.accepts(view, today, zone)
            listMatch && viewMatch && reminder.matches(query)
        }.sortedWith(
            compareBy<WorkspaceReminder> { it.isCompleted }
                .thenByDescending { it.flagged }
                .thenBy { it.alertAt ?: Long.MAX_VALUE }
                .thenBy { it.title.lowercase() },
        )
    }

    fun saveReminder(id: String?, title: String, details: String, dueAt: Long): WorkspaceReminder =
        saveRichReminder(id, title, details, dueAt, INBOX_LIST_ID, "", false, RepeatRule.NONE, emptyList())

    fun saveRichReminder(
        id: String?,
        title: String,
        details: String,
        dueAt: Long?,
        listId: String,
        rawTags: String,
        flagged: Boolean,
        repeat: RepeatRule,
        steps: List<ReminderStep>,
        zone: TimeZone = TimeZone.currentSystemDefault(),
    ): WorkspaceReminder {
        val cleanTitle = title.trim().take(160)
        require(cleanTitle.isNotEmpty()) { "Enter a reminder title." }
        val old = data.reminders.find { it.id == id }
        val resolvedList = listId.takeIf { target -> target == INBOX_LIST_ID || data.reminderLists.any { it.id == target } }
            ?: INBOX_LIST_ID
        val tags = rawTags.split(',').map(String::trim).filter(String::isNotEmpty)
            .distinctBy { it.lowercase() }.take(12)
        val cleanSteps = steps.filter { it.title.isNotBlank() }.map {
            it.copy(id = if (isId(it.id)) it.id else newId(), title = it.title.trim())
        }
        val base = WorkspaceReminder(
            id = old?.id ?: newId(),
            title = cleanTitle,
            details = details.take(4000),
            dueAt = old?.dueAt,
            done = old?.done ?: false,
            alertedFor = old?.alertedFor,
            listId = resolvedList,
            tags = tags,
            flagged = flagged,
            repeat = old?.repeat ?: RepeatRule.NONE,
            repeatDay = old?.repeatDay,
            repeatMinute = old?.repeatMinute,
            steps = cleanSteps,
            completedAt = old?.completedAt,
            deletedAt = old?.deletedAt,
            snoozedUntil = old?.snoozedUntil,
            notifiedAt = old?.notifiedAt,
        )
        val reminder = if (old == null || old.dueAt != dueAt || old.repeat != repeat) {
            base.withSchedule(dueAt, repeat, zone)
        } else base
        data = data.copy(reminders = data.reminders.filterNot { it.id == reminder.id } + reminder)
        return reminder
    }

    fun setReminderDone(id: String, done: Boolean) {
        editReminder(id) {
            if (done) it.copy(done = true, completedAt = it.completedAt ?: 1L, snoozedUntil = null)
            else it.copy(done = false, completedAt = null, notifiedAt = it.alertAt, alertedFor = it.alertAt)
        }
    }

    fun toggleReminderDone(id: String, now: Long, zone: TimeZone = TimeZone.currentSystemDefault()): WorkspaceReminder? {
        var result: WorkspaceReminder? = null
        editReminder(id) { old ->
            val updated = when {
                old.isDeleted -> old
                old.isCompleted -> old.copy(done = false, completedAt = null, notifiedAt = old.alertAt, alertedFor = old.alertAt)
                else -> old.completeOrAdvance(now, zone)
            }
            updated.also { result = it }
        }
        return result
    }

    fun toggleReminderFlag(id: String) {
        editReminder(id) { it.copy(flagged = !it.flagged) }
    }

    fun snoozeReminder(id: String, dueAt: Long) {
        editReminder(id) {
            it.copy(
                snoozedUntil = dueAt,
                dueAt = it.dueAt ?: dueAt,
                done = false,
                completedAt = null,
                alertedFor = null,
                notifiedAt = null,
            )
        }
    }

    fun trashReminder(id: String, now: Long) {
        editReminder(id) { it.copy(deletedAt = now, snoozedUntil = null) }
    }

    fun recoverReminder(id: String) {
        editReminder(id) { it.copy(deletedAt = null) }
    }

    fun dueReminders(now: Long): List<WorkspaceReminder> =
        data.reminders.filter { reminder ->
            val alert = reminder.alertAt
            reminder.active && alert != null && alert <= now && reminder.effectiveAlertedFor != alert
        }.sortedBy { it.alertAt ?: Long.MAX_VALUE }

    fun markReminderAlerted(id: String, dueAt: Long) {
        editReminder(id) {
            if (it.alertAt == dueAt || it.dueAt == dueAt) it.copy(alertedFor = dueAt, notifiedAt = dueAt) else it
        }
    }

    fun removeReminder(id: String) {
        data = data.copy(reminders = data.reminders.filterNot { it.id == id })
    }

    fun reminderById(id: String): WorkspaceReminder? = data.reminders.firstOrNull { it.id == id }

    private fun editReminder(id: String, change: (WorkspaceReminder) -> WorkspaceReminder) {
        data = data.copy(reminders = data.reminders.map { if (it.id == id) change(it) else it })
    }

    @OptIn(ExperimentalUuidApi::class)
    fun generateId(): String = Uuid.random().toString()

    private fun newId(): String = generateId()

    @OptIn(ExperimentalUuidApi::class)
    private fun isId(value: String): Boolean = runCatching { Uuid.parse(value).toString() == value }.getOrDefault(false)
}
