package com.codewithrish.pdfreader.ui.screen.notes

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteTest {
    @Test
    fun oldNotesLoadWithoutChecklistFields() {
        val note = Json.decodeFromString<Note>("""{"id":"legacy","title":"First","body":"Saved before the update"}""")
        assertFalse(note.checklist)
        assertTrue(note.voices.isEmpty())
        assertEquals(NoteLocation.ACTIVE, note.location)
        assertEquals(NoteColor.DEFAULT, note.color)
        assertEquals("First\n\nSaved before the update", note.plainText)
    }

    @Test
    fun checklistSearchAndExportUseTaskTextAndCompletion() {
        val first = NoteTask(text = "Pack charger")
        val second = NoteTask(text = "Pick seats", checked = true)
        val note = Note("trip", checklist = true, tasks = listOf(first, second), labels = listOf("Vacation"))
        val updated = note.changeTask(first.id) { copy(checked = true) }

        assertTrue(note.matches("CHARGER"))
        assertTrue(note.matches("vacation"))
        assertFalse(note.matches("work"))
        assertEquals("[ ] Pack charger\n[x] Pick seats", note.plainText)
        assertEquals("[x] Pack charger\n[x] Pick seats", updated.plainText)
        assertEquals(listOf(first.id, second.id), updated.tasks.map(NoteTask::id))
    }
}
