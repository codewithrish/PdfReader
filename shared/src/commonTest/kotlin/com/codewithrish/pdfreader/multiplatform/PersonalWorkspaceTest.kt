package com.codewithrish.pdfreader.multiplatform

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PersonalWorkspaceTest {
    @Test
    fun workspaceReloadsLibraryNotesAndRemindersWithoutMixingRecords() {
        val workspace = PersonalWorkspace()
        val first = workspace.addDocumentWithSize("Annual report.pdf", "application/pdf", 2048, 100)
        val second = workspace.addDocument("Draft.txt", "text/plain", 200)
        val photo = workspace.addDocument("Receipt.png", "image/png", 250)
        workspace.openDocument(first.id, 300)
        workspace.toggleBookmark(first.id)
        workspace.toggleBookmark(photo.id)
        workspace.saveAlbum("Receipts", listOf(photo.id))
        workspace.recordHomeAction("tool:MERGE")
        workspace.togglePinnedTool("COMPRESS")
        workspace.updateSettings(WorkspaceThemeConfig.DARK, WorkspaceLanguage.HINDI, notesListView = true, notesSort = NotesSort.TITLE)

        val note = workspace.saveNote(null, "Packing list", "Bring receipts", true, "Passports\nTickets", 100)
        workspace.toggleTask(note.id, note.tasks.first().id, 300)
        workspace.toggleNotePin(note.id)
        workspace.updateNoteOrganization(note.id, NoteColor.MINT, "travel, Trip, travel", 305)
        workspace.saveNote(note.id, note.title, note.body, true, "Passports\nTickets\nKeys", 310)
        workspace.moveNote(note.id, NoteLocation.ARCHIVE, 315)
        workspace.moveNote(note.id, NoteLocation.ACTIVE, 320)

        val list = workspace.saveReminderList(null, "Errands")
        val reminder = workspace.saveRichReminder(
            null, "Check in", "Gate 4", 400, list.id, "flight, travel", true, RepeatRule.NONE,
            listOf(ReminderStep("step-1", "Pack ID")),
        )
        workspace.markReminderAlerted(reminder.id, 400)

        val restored = PersonalWorkspace().apply { restore(workspace.encode()) }
        assertEquals(listOf(first.id), restored.documentsByCategory("annual", true, WorkspaceDocumentType.PDF).map { it.id })
        assertEquals(listOf(first.id), restored.recentDocuments().map { it.id })
        assertEquals(listOf(photo.id), restored.mediaItems(WorkspaceGallerySection.ALBUMS, "Receipts", "", WorkspaceGallerySort.RECENT).map { it.id })
        assertEquals(listOf("COMPRESS"), restored.pinnedToolIds())
        assertEquals(WorkspaceThemeConfig.DARK, restored.settings().theme)
        assertEquals(WorkspaceLanguage.HINDI, restored.settings().language)
        assertEquals(listOf(true, false, false), restored.notes("packing").single().tasks.map { it.done })
        assertEquals(NoteColor.MINT, restored.notes("").single().color)
        assertEquals(listOf("travel", "Trip"), restored.notes("").single().labels)
        assertEquals(emptyList(), restored.dueReminders(400))
        restored.snoozeReminder(reminder.id, 900)
        assertEquals(listOf(reminder.id), restored.dueReminders(900).map { it.id })
        restored.toggleReminderDone(reminder.id, 950)
        assertEquals(emptyList(), restored.dueReminders(950))
        assertFalse(restored.reminders(false).any())

        restored.removeReminderList(list.id)
        assertEquals(INBOX_LIST_ID, restored.reminderById(reminder.id)?.listId)
        assertEquals(listOf(first.id, photo.id, second.id).toSet(), restored.documents("", false).map { it.id }.toSet())
    }

    @Test
    fun repeatingMonthlyReminderClampsMonthLengthAndResetsSubtasks() {
        val zone = TimeZone.UTC
        val jan31 = LocalDateTime(2026, 1, 31, 9, 30).toInstant(zone).toEpochMilliseconds()
        val workspace = PersonalWorkspace()
        val reminder = workspace.saveRichReminder(
            null, "Pay bill", "", jan31, INBOX_LIST_ID, "", false, RepeatRule.MONTHLY,
            listOf(ReminderStep("s1", "Check statement", complete = true)), zone,
        )
        val updated = workspace.toggleReminderDone(reminder.id, jan31 + 1_000, zone)!!
        val next = Instant.fromEpochMilliseconds(updated.dueAt!!).toLocalDateTime(zone)
        assertEquals(2026, next.year)
        assertEquals(2, next.month.number)
        assertEquals(28, next.day)
        assertEquals(9, next.hour)
        assertEquals(30, next.minute)
        assertFalse(updated.isCompleted)
        assertFalse(updated.steps.single().complete)
    }

    @Test
    fun officeHelpersAndVaultCatalogWorkAcrossPlatforms() {
        val office = OfficeText()
        val parts = office.wordParts(listOf("First office & café\t<record>", "Second page"))
        assertEquals(listOf("[Content_Types].xml", "_rels/.rels", "word/document.xml"), parts.map { it.path })
        assertTrue(parts.last().xml.contains("office &amp; café"))
        assertTrue(parts.last().xml.contains("<w:tab/>"))
        assertTrue(parts.last().xml.contains("&lt;record&gt;"))
        assertTrue(parts.last().xml.contains("w:type=\"page\""))

        val xlsx = office.excelParts(listOf("Row 1\nRow 2"))
        assertTrue(xlsx.any { it.path == "xl/worksheets/sheet1.xml" && it.xml.contains("Row 2") })

        val pptx = office.powerPointParts(listOf(SlideImageSize(1200, 800)))
        assertTrue(pptx.any { it.path == "ppt/slides/slide1.xml" })

        assertEquals("a  |  b,c\nd", office.csvToText("a,\"b,c\"\nd"))
        assertEquals("xl/worksheets/sheet1.xml", office.resolveArchivePart("xl", "worksheets/../worksheets/sheet1.xml"))
        assertEquals("Hello world", office.stripHtmlToText("<style>x</style><p>Hello <b>world</b></p>"))

        val vault = PrivateVaultCatalog()
        val encoded = vault.encode(listOf(PrivatePhotoItem("1", "Vault.png", 12, true, 100), PrivatePhotoItem("2", "Note.jpg", 24, false, 200)))
        val decoded = vault.decode(encoded)
        assertEquals(listOf("1"), vault.filter(decoded, "", favoritesOnly = true, WorkspaceGallerySort.RECENT).map { it.id })
        assertEquals(listOf("2", "1"), vault.filter(decoded, "", favoritesOnly = false, WorkspaceGallerySort.RECENT).map { it.id })
    }
}
