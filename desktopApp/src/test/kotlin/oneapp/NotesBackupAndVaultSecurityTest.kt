package oneapp

import com.codewithrish.pdfreader.multiplatform.NoteColor
import com.codewithrish.pdfreader.multiplatform.PersonalWorkspace
import com.codewithrish.pdfreader.multiplatform.PrivatePhotoItem
import com.codewithrish.pdfreader.multiplatform.PrivateVaultCatalog
import com.codewithrish.pdfreader.multiplatform.PrivateVaultEnvelope
import com.codewithrish.pdfreader.multiplatform.WorkspaceGallerySort
import com.codewithrish.pdfreader.multiplatform.WorkspaceVoice
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class NotesBackupAndVaultSecurityTest {

    @Test
    fun notesBackupZipPreservesManifestPhotosAndVoiceBytes() {
        val dir = Files.createTempDirectory("oneapp-notes-backup-").toFile()
        try {
            val state = PersonalWorkspace()
            val note = state.saveNote(
                id = null,
                title = "Field recording",
                body = "Checked backup round-trip",
                checklist = true,
                taskLines = "Pack photo\nPack audio",
                now = 1_700_000_000_000L,
            )
            state.updateNoteOrganization(note.id, NoteColor.MINT, "work, audio", 1_700_000_000_100L)
            val photoId = state.generateId()
            val voiceId = state.generateId()
            state.addNotePhoto(note.id, photoId, 1_700_000_000_200L)
            state.addNoteVoice(note.id, WorkspaceVoice(voiceId, 4_200L), 1_700_000_000_300L)

            val photoBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3)
            val voiceBytes = byteArrayOf(0x52, 0x49, 0x46, 0x46, 9, 8, 7, 6)
            val zipFile = File(dir, "One-App-Notes.zip")
            ZipOutputStream(zipFile.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("notes.json"))
                zos.write(state.encodeNotesBackup().encodeToByteArray())
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("photos/${note.id}/$photoId"))
                zos.write(photoBytes)
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("voice/${note.id}/$voiceId.wav"))
                zos.write(voiceBytes)
                zos.closeEntry()
            }

            ZipFile(zipFile).use { zip ->
                val manifest = zip.getInputStream(zip.getEntry("notes.json")).readBytes().decodeToString()
                val restored = PersonalWorkspace().decodeNotesBackup(manifest)
                assertEquals(1, restored.size)
                val item = restored.single()
                assertEquals("Field recording", item.title)
                assertEquals(NoteColor.MINT, item.color)
                assertEquals(listOf("work", "audio"), item.labels)
                assertEquals(listOf(photoId), item.photos)
                assertEquals(listOf(WorkspaceVoice(voiceId, 4_200L)), item.voices)
                assertTrue(zip.getInputStream(zip.getEntry("photos/${item.id}/$photoId")).readBytes().contentEquals(photoBytes))
                assertTrue(zip.getInputStream(zip.getEntry("voice/${item.id}/$voiceId.wav")).readBytes().contentEquals(voiceBytes))
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun vaultEnvelopeRejectsTamperedCiphertextAndValidatesHeader() {
        val dir = Files.createTempDirectory("oneapp-vault-tamper-").toFile()
        try {
            val vaultDir = File(dir, "vault")
            val vault = DesktopVault(vaultDir)
            val sample = File(dir, "img.bin").apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)) }
            val session = vault.setup("strong-pass".toCharArray())
            val saved = vault.copyIn(session, sample)

            val encryptedFile = vaultDir.resolve("photos/${saved.id}.vault")
            val envelope = encryptedFile.readBytes()
            assertEquals(PrivateVaultEnvelope.VERSION, envelope[0])
            assertTrue(envelope.size >= 1 + PrivateVaultEnvelope.NONCE_BYTES + PrivateVaultEnvelope.TAG_BYTES + 8)

            // Flip a byte inside the ciphertext/tag region — AES-GCM MUST reject decryption.
            val tampered = envelope.copyOf()
            tampered[tampered.lastIndex] = (tampered[tampered.lastIndex].toInt() xor 0xFF).toByte()
            encryptedFile.writeBytes(tampered)
            assertFailsWith<Exception> { vault.read(session, saved.id) }
            session.close()
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun privateVaultCatalogFiltersAndSortsConsistently() {
        val catalog = PrivateVaultCatalog()
        val items = listOf(
            PrivatePhotoItem("1", "b_receipt.png", 200, favorite = false, addedAt = 100L),
            PrivatePhotoItem("2", "a_passport.jpg", 400, favorite = true, addedAt = 300L),
            PrivatePhotoItem("3", "c_notes.png", 300, favorite = true, addedAt = 200L),
        )
        assertEquals(listOf("2", "3", "1"), catalog.filter(items, "", false, WorkspaceGallerySort.RECENT).map { it.id })
        assertEquals(listOf("1", "3", "2"), catalog.filter(items, "", false, WorkspaceGallerySort.OLDEST).map { it.id })
        assertEquals(listOf("2", "1", "3"), catalog.filter(items, "", false, WorkspaceGallerySort.NAME).map { it.id })
        assertEquals(listOf("2"), catalog.filter(items, "pass", true, WorkspaceGallerySort.RECENT).map { it.id })
        assertEquals(items, catalog.decode(catalog.encode(items)))
    }
}
