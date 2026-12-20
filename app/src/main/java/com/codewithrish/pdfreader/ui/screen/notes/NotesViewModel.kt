package com.codewithrish.pdfreader.ui.screen.notes

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codewithrish.pdfreader.core.analytics.AnalyticsHelper
import com.codewithrish.pdfreader.core.analytics.GrowthEvent
import com.codewithrish.pdfreader.core.analytics.NonFatal
import com.codewithrish.pdfreader.core.analytics.track
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class NotesState(
    val notes: List<Note> = emptyList(),
    val draft: Note? = null,
    val loading: Boolean = true,
    val busy: Boolean = false,
    val error: String? = null,
    val export: File? = null,
    val exported: Boolean = false,
    val notice: String? = null,
)

@HiltViewModel
internal class NotesViewModel @Inject constructor(
    private val store: NotesStore,
    private val analytics: AnalyticsHelper,
    private val reminders: NoteReminders,
) : ViewModel() {
    private val mutableState = MutableStateFlow(NotesState())
    val state = mutableState.asStateFlow()
    private val writeMutex = Mutex()
    private var autosave: Job? = null

    init {
        viewModelScope.launch {
            val notes = withContext(Dispatchers.IO) { store.load() }
            mutableState.update { it.copy(notes = notes, loading = false) }
        }
    }

    fun open(note: Note? = null, checklist: Boolean = false) {
        mutableState.update { it.copy(draft = note ?: Note(UUID.randomUUID().toString(), checklist = checklist), error = null, exported = false) }
    }

    fun edit(transform: (Note) -> Note) {
        val draft = state.value.draft ?: return
        if (state.value.busy || state.value.export != null) return
        val updated = transform(draft).copy(modifiedAt = System.currentTimeMillis())
        mutableState.update { it.copy(draft = updated, exported = false) }
        autosave?.cancel()
        autosave = viewModelScope.launch {
            delay(350)
            safely("notes_save", "Couldn’t save your note.") { persist(updated) }
        }
    }

    fun close() = work("notes_save", "Couldn’t save your note.") {
        val draft = state.value.draft ?: return@work
        persist(draft)
        mutableState.update { it.copy(draft = null, exported = false) }
    }

    fun toggleTask(note: Note, taskId: String) = work("notes_task", "Couldn’t update the checklist.") {
        val latest = state.value.notes.firstOrNull { it.id == note.id } ?: return@work
        persist(latest.changeTask(taskId) { copy(checked = !checked) }.copy(modifiedAt = System.currentTimeMillis()))
    }

    fun setReminder(time: Long) = work("notes_reminder_save", "Couldn’t save the reminder.") {
        val draft = state.value.draft?.takeIf(Note::hasContent) ?: return@work
        val updated = draft.copy(reminderAt = time, modifiedAt = System.currentTimeMillis())
        persist(updated)
        mutableState.update { it.copy(draft = updated) }
    }

    fun attach(uris: List<Uri>) {
        if (uris.isNotEmpty()) appendAssets("notes_photos", "Couldn’t add these photos.") { store.addPhotos(it, uris) }
    }

    fun addSketch(strokes: List<List<SketchPoint>>) {
        appendAssets("notes_sketch", "Couldn’t save the sketch.") { listOf(store.addSketch(it, strokes)) }
    }

    private fun appendAssets(operation: String, message: String, create: suspend (Note) -> List<String>) {
        work(operation, message) {
            val draft = state.value.draft ?: return@work
            if (draft.photos.size >= MaxNotePhotos) return@work
            val before = state.value.notes.firstOrNull { it.id == draft.id }
            val updated = withContext(Dispatchers.IO) {
                writeMutex.withLock {
                    val added = create(draft)
                    val note = draft.copy(photos = draft.photos + added, modifiedAt = System.currentTimeMillis())
                    try {
                        store.save(note)
                    } catch (error: Exception) {
                        added.forEach { store.photo(draft, it).delete() }
                        throw error
                    }
                    note
                }
            }
            mutableState.update { it.copy(draft = updated, exported = false) }
            updateList(updated)
            updateReminder(before, updated)
            if (before == null) analytics.track(GrowthEvent.NOTE_CREATE)
        }
    }

    fun saveVoice(noteId: String, source: File) {
        if (state.value.busy || state.value.export != null || state.value.draft?.id != noteId) {
            source.delete()
            return
        }
        val job = work("notes_voice_save", "Couldn’t save the voice recording.") {
            val draft = state.value.draft?.takeIf { it.id == noteId && it.voices.size < MaxNoteVoices } ?: return@work
            val before = state.value.notes.firstOrNull { it.id == noteId }
            val saved = withContext(Dispatchers.IO) {
                writeMutex.withLock {
                    val clip = store.addVoice(draft, source)
                    val updated = draft.copy(voices = draft.voices + clip, modifiedAt = System.currentTimeMillis())
                    try {
                        store.save(updated)
                    } catch (error: Exception) {
                        store.voice(draft, clip).delete()
                        throw error
                    }
                    updated
                }
            }
            mutableState.update { it.copy(draft = saved, exported = false) }
            updateList(saved)
            updateReminder(before, saved)
            if (before == null) analytics.track(GrowthEvent.NOTE_CREATE)
            analytics.track(GrowthEvent.NOTE_VOICE_SAVE)
        }
        job?.invokeOnCompletion { source.delete() }
    }

    fun voice(note: Note, clip: NoteVoice): File = store.voice(note, clip)

    fun trackVoicePlayback() {
        analytics.track(GrowthEvent.NOTE_VOICE_PLAY)
    }

    fun move(destination: NoteLocation) = work("notes_move", "Couldn’t move this note.") {
        val draft = state.value.draft ?: return@work
        persist(draft.copy(
            location = destination,
            reminderAt = draft.reminderAt.takeIf { destination == NoteLocation.ACTIVE },
        ))
        mutableState.update { it.copy(draft = null) }
    }

    fun delete() = work("notes_delete", "Couldn’t delete this note.") {
        val draft = state.value.draft?.takeIf { it.location == NoteLocation.TRASH } ?: return@work
        withContext(Dispatchers.IO) { writeMutex.withLock { store.delete(draft) } }
        reminders.cancel(draft.id)
        mutableState.update { it.copy(notes = it.notes.filterNot { note -> note.id == draft.id }, draft = null) }
    }

    fun backup(destination: Uri) = work("notes_backup", "Couldn’t save the Notes backup.") {
        val notes = state.value.notes
        withContext(Dispatchers.IO) { writeMutex.withLock { store.backup(notes, destination) } }
        analytics.track(GrowthEvent.NOTE_BACKUP)
        mutableState.update { it.copy(notice = "Notes backup saved.") }
    }

    fun restore(source: Uri) = work("notes_restore", "Couldn’t restore that Notes backup.") {
        val restored = withContext(Dispatchers.IO) { writeMutex.withLock { store.restore(source) } }
        analytics.track(GrowthEvent.NOTE_RESTORE)
        mutableState.update { it.copy(
            notes = (it.notes + restored).sortedByDescending(Note::modifiedAt),
            notice = if (restored.size == 1) "Restored 1 note as a copy." else "Restored ${restored.size} notes as copies.",
        ) }
    }

    fun prepareExport() = work("notes_pdf_render", "Couldn’t create the PDF.") {
        val draft = state.value.draft?.takeIf(Note::hasContent) ?: return@work
        persist(draft)
        val file = withContext(Dispatchers.IO) { store.createPdf(draft) }
        mutableState.update { it.copy(export = file, exported = false) }
    }

    fun finishExport(destination: Uri?) = work("notes_pdf_save", "Couldn’t save the PDF.") {
        val file = state.value.export ?: return@work
        try {
            if (destination != null) {
                withContext(Dispatchers.IO) { store.writeExport(file, destination) }
                analytics.track(GrowthEvent.NOTE_PDF_EXPORT)
                mutableState.update { it.copy(exported = true) }
            }
        } finally {
            withContext(Dispatchers.IO) { file.parentFile?.deleteRecursively() }
            mutableState.update { it.copy(export = null) }
        }
    }

    fun showNotice(message: String) { mutableState.update { it.copy(notice = message) } }

    fun clearNotice(message: String) {
        mutableState.update { if (it.notice == message) it.copy(notice = null) else it }
    }

    fun photo(note: Note, id: String): File = store.photo(note, id)

    private suspend fun persist(note: Note) {
        val existing = state.value.notes.firstOrNull { it.id == note.id }
        if (existing == note || (existing == null && !note.hasContent)) return
        withContext(Dispatchers.IO) { writeMutex.withLock { store.save(note) } }
        if (existing == null) analytics.track(GrowthEvent.NOTE_CREATE)
        updateList(note)
        updateReminder(existing, note)
    }

    private fun updateReminder(before: Note?, note: Note) {
        if (before?.reminderAt != note.reminderAt || (before?.location != note.location && note.reminderAt != null)) {
            runCatching {
                reminders.update(note)
                if (note.reminderAt != null && before?.reminderAt != note.reminderAt) {
                    analytics.track(GrowthEvent.NOTE_REMINDER_SET)
                }
            }.onFailure {
                NonFatal.report("note_reminder_schedule", it)
                showNotice("Couldn’t update the scheduled notification.")
            }
        }
    }

    private fun updateList(note: Note) {
        mutableState.update { state ->
            state.copy(notes = (listOf(note) + state.notes.filterNot { it.id == note.id }).sortedByDescending(Note::modifiedAt))
        }
    }

    private fun work(operation: String, message: String, block: suspend () -> Unit): Job? {
        if (state.value.busy) return null
        mutableState.update { it.copy(busy = true, error = null, notice = null) }
        return viewModelScope.launch {
            try {
                autosave?.cancel()
                autosave?.join()
                safely(operation, message, block)
            } finally {
                mutableState.update { it.copy(busy = false) }
            }
        }
    }

    private suspend fun safely(operation: String, message: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            NonFatal.report(operation, error)
            mutableState.update { it.copy(error = message) }
        }
    }
}
