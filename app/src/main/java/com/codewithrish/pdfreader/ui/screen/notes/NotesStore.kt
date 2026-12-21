package com.codewithrish.pdfreader.ui.screen.notes

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.AtomicFile
import androidx.core.content.FileProvider
import com.codewithrish.pdfreader.core.analytics.NonFatal
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.pdf.PdfToolOptions
import com.codewithrish.pdfreader.core.pdf.PdfToolProcessor
import com.codewithrish.pdfreader.core.pdf.copyBounded
import com.codewithrish.pdfreader.core.pdf.writeTextPdf
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.nio.file.Files
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class NoteTask(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "",
    val checked: Boolean = false,
)

@Serializable
internal data class NoteVoice(val id: String, val durationMs: Long)

internal fun voiceClock(durationMs: Long): String {
    val seconds = durationMs.coerceAtLeast(0L) / 1000
    return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
}

@Serializable
internal enum class NoteColor { DEFAULT, AMBER, MINT, VIOLET, ROSE, BLUE }

@Serializable
internal enum class NoteLocation { ACTIVE, ARCHIVE, TRASH }

@Serializable
internal data class Note(
    val id: String,
    val title: String = "",
    val body: String = "",
    val photos: List<String> = emptyList(),
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault
    val modifiedAt: Long = System.currentTimeMillis(),
    val checklist: Boolean = false,
    val tasks: List<NoteTask> = emptyList(),
    val labels: List<String> = emptyList(),
    val color: NoteColor = NoteColor.DEFAULT,
    val pinned: Boolean = false,
    val location: NoteLocation = NoteLocation.ACTIVE,
    val reminderAt: Long? = null,
    val voices: List<NoteVoice> = emptyList(),
) {
    val hasContent get() = title.isNotBlank() || body.isNotBlank() || photos.isNotEmpty() ||
        voices.isNotEmpty() || tasks.any { it.text.isNotBlank() }
    val plainText: String get() = buildList {
        add(title.trim())
        add(body.trim())
        add(tasks.filter { it.text.isNotBlank() }.joinToString("\n") {
            "${if (it.checked) "[x]" else "[ ]"} ${it.text.trim()}"
        })
        add(voices.mapIndexed { index, voice ->
            "Voice recording ${index + 1} (${voiceClock(voice.durationMs)})"
        }.joinToString("\n"))
    }.filter(String::isNotEmpty).joinToString("\n\n")

    fun matches(term: String): Boolean = displayTitle.contains(term, true) || body.contains(term, true) ||
        labels.any { it.contains(term, true) } || tasks.any { it.text.contains(term, true) }
    fun changeTask(id: String, transform: NoteTask.() -> NoteTask): Note =
        copy(tasks = tasks.map { task -> if (task.id == id) task.transform() else task })

    val displayTitle get() = title.trim().ifEmpty { "Untitled note" }
}

internal const val MaxNotePhotos = 20
internal const val MaxNoteTasks = 200
internal const val MaxNoteVoices = 20
internal const val MaxVoiceDurationMs = 10 * 60 * 1000L
private const val MaxVoiceFileBytes = 10L * 1024 * 1024
private const val MaxBackupNotes = 10_000
private const val MaxBackupManifestBytes = 8L * 1024 * 1024
private const val MaxBackupAssetsBytes = 1_000L * 1024 * 1024
private const val MaxBackupZipBytes = 1_024L * 1024 * 1024
private const val MaxNoteAssetBytes = 100L * 1024 * 1024

internal class NotesStore @Inject constructor(@ApplicationContext private val context: Context) {
    private val root = File(context.filesDir, "notes")
    private val resolver = context.contentResolver

    fun load(): List<Note> = root.listFiles().orEmpty()
        .filter { it.isDirectory && isUuid(it.name) }
        .mapNotNull { directory ->
            try {
                read(directory.name)
            } catch (error: Exception) {
                NonFatal.report("notes_read", error)
                null
            }
        }.sortedByDescending(Note::modifiedAt)

    fun read(id: String): Note? {
        if (!isUuid(id)) return null
        val file = AtomicFile(File(directory(id), "note.json"))
        val bytes = try {
            file.readFully()
        } catch (_: FileNotFoundException) {
            return null
        }
        return Json.decodeFromString<Note>(bytes.decodeToString())
            .takeIf { it.id == id && it.photos.all(::isUuid) && it.validVoices() }
    }

    fun save(note: Note) {
        val directory = directory(note.id)
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Could not create the notes folder.")
        val metadata = AtomicFile(File(directory, "note.json"))
        val stream = metadata.startWrite()
        try {
            stream.write(Json.encodeToString(note).encodeToByteArray())
            metadata.finishWrite(stream)
        } catch (error: Exception) {
            metadata.failWrite(stream)
            throw error
        }
        File(directory, "photos").listFiles().orEmpty()
            .filter { it.name !in note.photos }.forEach { it.delete() }
        val voiceFiles = note.voices.mapTo(HashSet()) { "${it.id}.m4a" }
        File(directory, "voice").listFiles().orEmpty()
            .filter { it.name !in voiceFiles }.forEach { it.delete() }
    }

    fun delete(note: Note) {
        val directory = directory(note.id)
        if (directory.exists() && !directory.deleteRecursively()) throw IOException("Could not delete the note.")
    }

    fun photo(note: Note, photoId: String): File {
        require(isUuid(photoId))
        return File(File(directory(note.id), "photos"), photoId)
    }

    fun voice(note: Note, clip: NoteVoice): File {
        require(isUuid(clip.id))
        return File(File(directory(note.id), "voice"), "${clip.id}.m4a")
    }

    fun addVoice(note: Note, source: File): NoteVoice {
        require(note.voices.size < MaxNoteVoices && source.length() in 1..MaxVoiceFileBytes)
        val metadata = MediaMetadataRetriever()
        val durationMs = try {
            metadata.setDataSource(source.path)
            metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: throw IOException("Missing recording duration.")
        } finally {
            metadata.release()
        }
        require(durationMs in 1..(MaxVoiceDurationMs + 10_000))
        val clip = NoteVoice(UUID.randomUUID().toString(), durationMs)
        val target = voice(note, clip)
        try {
            target.parentFile?.mkdirs()
            Files.move(source.toPath(), target.toPath())
            return clip
        } catch (error: Exception) {
            target.delete()
            throw error
        }
    }

    private fun Note.validVoices() = voices.size <= MaxNoteVoices &&
        voices.map(NoteVoice::id).distinct().size == voices.size &&
        voices.all { isUuid(it.id) && it.durationMs in 1..(MaxVoiceDurationMs + 10_000) }

    suspend fun addPhotos(note: Note, selections: List<Uri>): List<String> {
        val added = mutableListOf<String>()
        try {
            for (selection in selections.distinct().take((MaxNotePhotos - note.photos.size).coerceAtLeast(0))) {
                currentCoroutineContext().ensureActive()
                val photoId = UUID.randomUUID().toString()
                val file = photo(note, photoId)
                val parent = checkNotNull(file.parentFile)
                if (!parent.isDirectory && !parent.mkdirs()) throw IOException("Could not create the photos folder.")
                added.add(photoId)
                val source = resolver.openInputStream(selection) ?: throw IOException("Could not open the selected photo.")
                source.use { input -> file.outputStream().use { input.copyBounded(it, MaxNoteAssetBytes) } }
            }
            return added
        } catch (error: Exception) {
            added.forEach { photo(note, it).delete() }
            throw error
        }
    }

    suspend fun createPdf(note: Note): File {
        require(note.hasContent)
        val directory = Files.createTempDirectory(context.cacheDir.toPath(), "note-export-").toFile()
        try {
            val output = File(directory, "note.pdf")
            val text = note.plainText
            val processor = PdfToolProcessor(context)
            if (note.photos.isEmpty()) {
                writeTextPdf(text, output)
            } else {
                val images = note.photos.map { uri(photo(note, it)) }
                if (text.isBlank()) {
                    processor.run(PdfTool.IMAGE, images, PdfToolOptions(), output)
                } else {
                    val textPdf = File(directory, "text.pdf")
                    val photosPdf = File(directory, "photos.pdf")
                    writeTextPdf(text, textPdf)
                    processor.run(PdfTool.IMAGE, images, PdfToolOptions(), photosPdf)
                    processor.run(PdfTool.MERGE, listOf(uri(textPdf), uri(photosPdf)), PdfToolOptions(), output)
                    textPdf.delete()
                    photosPdf.delete()
                }
            }
            return output
        } catch (error: Exception) {
            directory.deleteRecursively()
            throw error
        }
    }

    fun writeExport(file: File, destination: Uri) {
        val target = resolver.openOutputStream(destination, "wt") ?: throw IOException("Could not open the PDF destination.")
        target.use { output -> file.inputStream().use { it.copyTo(output) } }
    }

    suspend fun backup(notes: List<Note>, target: Uri) {
        val manifest = Json.encodeToString(notes).encodeToByteArray()
        require(notes.size <= MaxBackupNotes && manifest.size <= MaxBackupManifestBytes)
        val assets = notes.flatMap { note ->
            note.photos.map { id -> "photos/${note.id}/$id" to photo(note, id) } +
                note.voices.map { clip -> "voice/${note.id}/${clip.id}.m4a" to voice(note, clip) }
        }
        require(assets.all { (_, file) -> file.isFile && file.length() <= MaxNoteAssetBytes } &&
            assets.sumOf { (_, file) -> file.length() } <= MaxBackupAssetsBytes)
        val output = resolver.openOutputStream(target, "wt") ?: throw IOException("Could not open the backup destination.")
        ZipOutputStream(output.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry("notes.json"))
            zip.write(manifest)
            zip.closeEntry()
            for ((entry, file) in assets) {
                currentCoroutineContext().ensureActive()
                zip.putNextEntry(ZipEntry(entry))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    suspend fun restore(source: Uri): List<Note> {
        val staged = File.createTempFile("notes-backup-", ".zip", context.cacheDir)
        val added = mutableListOf<Note>()
        try {
            val input = resolver.openInputStream(source) ?: throw IOException("Could not open the backup.")
            input.use { stream -> staged.outputStream().use { stream.copyBounded(it, MaxBackupZipBytes) } }
            ZipFile(staged).use { zip ->
                val manifest = zip.getEntry("notes.json") ?: throw IOException("No Notes backup found.")
                val notes = zip.getInputStream(manifest).use { stream ->
                    val bytes = java.io.ByteArrayOutputStream()
                    stream.copyBounded(bytes, MaxBackupManifestBytes)
                    Json.decodeFromString<List<Note>>(bytes.toString(Charsets.UTF_8.name()))
                }
                require(notes.size <= MaxBackupNotes && notes.map(Note::id).distinct().size == notes.size)
                var totalBytes = 0L
                for (original in notes) {
                    currentCoroutineContext().ensureActive()
                    require(isUuid(original.id) && original.photos.size <= MaxNotePhotos &&
                        original.photos.distinct().size == original.photos.size && original.photos.all(::isUuid) &&
                        original.validVoices())
                    require(original.tasks.size <= MaxNoteTasks && original.tasks.all { isUuid(it.id) } &&
                        original.tasks.map(NoteTask::id).distinct().size == original.tasks.size)
                    val copy = original.copy(id = UUID.randomUUID().toString(), reminderAt = null)
                    added += copy
                    val assets = original.photos.map { id -> "photos/${original.id}/$id" to photo(copy, id) } +
                        original.voices.map { clip -> "voice/${original.id}/${clip.id}.m4a" to voice(copy, clip) }
                    for ((path, file) in assets) {
                        val asset = zip.getEntry(path) ?: throw IOException("An attachment is missing from the backup.")
                        val allowedSize = if (path.startsWith("voice/")) 1L..MaxVoiceFileBytes else 0L..MaxNoteAssetBytes
                        require(asset.size in allowedSize && totalBytes + asset.size <= MaxBackupAssetsBytes)
                        totalBytes += asset.size
                        file.parentFile?.mkdirs()
                        zip.getInputStream(asset).use { stream ->
                            file.outputStream().use { stream.copyBounded(it, asset.size) }
                        }
                        if (file.length() != asset.size) throw IOException("The attachment is incomplete.")
                    }
                    save(copy)
                }
            }
            return added
        } catch (error: Exception) {
            added.forEach { note -> runCatching { delete(note) } }
            throw error
        } finally {
            staged.delete()
        }
    }

    private fun directory(id: String): File {
        require(isUuid(id))
        return File(root, id)
    }

    private fun uri(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)

    private fun isUuid(value: String): Boolean =
        value.length == 36 && runCatching { UUID.fromString(value).toString() == value }.getOrDefault(false)
}
