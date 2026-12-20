package com.codewithrish.pdfreader.ui.screen.notes

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.nio.file.Files
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotesStoreTest {
    @Test
    fun noteAndPhotoSurviveReloadAndExportInOrder() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val root = Files.createTempDirectory(context.cacheDir.toPath(), "notes-test-").toFile()
        val store = NotesStore(context)
        val draft = Note(UUID.randomUUID().toString(), "Test note", "Synthetic note body.")
        var exported: File? = null
        try {
            val image = File(root, "photo.png")
            val bitmap = Bitmap.createBitmap(24, 16, Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(Color.CYAN)
                image.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            } finally {
                bitmap.recycle()
            }
            val saved = draft.copy(photos = store.addPhotos(draft, listOf(Uri.fromFile(image))))
            store.save(saved)

            val reloaded = NotesStore(context).load().single { it.id == draft.id }
            assertEquals(saved, reloaded)
            assertTrue(store.photo(reloaded, reloaded.photos.single()).isFile)
            exported = store.createPdf(reloaded)
            PDDocument.load(exported).use { pdf ->
                assertEquals(2, pdf.numberOfPages)
                val text = PDFTextStripper().apply { startPage = 1; endPage = 1 }.getText(pdf)
                assertTrue(text.contains("Test note") && text.contains("Synthetic note body."))
                assertTrue(pdf.getPage(1).resources.xObjectNames.iterator().hasNext())
            }

            store.delete(reloaded)
            assertTrue(NotesStore(context).load().none { it.id == draft.id })
        } finally {
            store.delete(draft)
            exported?.parentFile?.deleteRecursively()
            root.deleteRecursively()
        }
    }
    @Test
    fun backupRestoresChecklistAndSketchAsSeparateCopies() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val backup = File.createTempFile("notes-test-", ".zip", context.cacheDir)
        val store = NotesStore(context)
        val draft = Note(
            id = UUID.randomUUID().toString(),
            title = "Trip checklist",
            checklist = true,
            tasks = listOf(NoteTask(text = "Pack"), NoteTask(text = "Book tickets", checked = true)),
            labels = listOf("Travel"),
            color = NoteColor.MINT,
            pinned = true,
            location = NoteLocation.ARCHIVE,
            reminderAt = 1000L,
        )
        var restored = emptyList<Note>()
        var exported: File? = null
        try {
            val sketch = store.addSketch(draft, listOf(listOf(SketchPoint(.1f, .2f), SketchPoint(.8f, .7f))))
            val original = draft.copy(photos = listOf(sketch))
            store.save(original)
            store.backup(listOf(original), Uri.fromFile(backup))
            restored = store.restore(Uri.fromFile(backup))
            val copy = restored.single()
            assertTrue(copy.id != original.id)
            assertEquals(original.copy(id = copy.id, reminderAt = null), store.read(copy.id))
            assertEquals(original, store.read(original.id))
            assertTrue(store.photo(original, sketch).readBytes().contentEquals(store.photo(copy, sketch).readBytes()))

            exported = store.createPdf(copy)
            PDDocument.load(exported).use { pdf ->
                val text = PDFTextStripper().getText(pdf)
                assertTrue(text.contains("[ ] Pack"))
                assertTrue(text.contains("[x] Book tickets"))
                assertEquals(2, pdf.numberOfPages)
            }
        } finally {
            store.delete(draft)
            restored.forEach(store::delete)
            exported?.parentFile?.deleteRecursively()
            backup.delete()
        }
    }

    @Test
    fun voiceOnlyNoteRetainsItsAudioInBackupAndListsItInPdf() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val store = NotesStore(context)
        val draft = Note(UUID.randomUUID().toString())
        val source = File.createTempFile("notes-tone-", ".m4a", context.cacheDir)
        val backup = File.createTempFile("notes-voice-test-", ".zip", context.cacheDir)
        var restored = emptyList<Note>()
        var exported: File? = null
        try {
            val bytes = instrumentation.context.assets.open("note-test-tone.m4a").use { it.readBytes() }
            source.writeBytes(bytes)
            val clip = store.addVoice(draft, source)
            assertTrue("Unexpected duration ${clip.durationMs} ms", clip.durationMs in 1900L..2250L)
            val note = draft.copy(voices = listOf(clip))
            assertTrue(note.hasContent)
            store.save(note)
            assertEquals(note, store.read(note.id))
            store.backup(listOf(note), Uri.fromFile(backup))
            restored = store.restore(Uri.fromFile(backup))
            val copy = restored.single()
            assertEquals(note.copy(id = copy.id), store.read(copy.id))
            assertTrue(store.voice(copy, clip).readBytes().contentEquals(bytes))

            exported = store.createPdf(copy)
            PDDocument.load(exported).use { pdf ->
                assertTrue(PDFTextStripper().getText(pdf).contains("Voice recording 1"))
            }

            store.save(note.copy(voices = emptyList()))
            assertTrue(!store.voice(note, clip).exists())
            assertTrue(store.voice(copy, clip).isFile)
        } finally {
            store.delete(draft)
            restored.forEach(store::delete)
            exported?.parentFile?.deleteRecursively()
            source.delete()
            backup.delete()
        }
    }

}
