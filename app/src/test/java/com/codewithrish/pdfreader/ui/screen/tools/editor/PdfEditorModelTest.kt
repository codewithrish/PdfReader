package com.codewithrish.pdfreader.ui.screen.tools.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfEditorModelTest {
    @Test
    fun undoRedoAndDeleteRestoreExactStates() {
        val first = PdfEditElement.TextBox(id = "t1", pageIndex = 0, x = 0.1f, y = 0.1f, text = "Hello")
        val second = PdfEditElement.ShapeItem(id = "s1", pageIndex = 0, kind = PdfShapeKind.RECTANGLE, x = 0.2f, y = 0.3f)

        var history = PdfEditorHistory()
        assertFalse(history.canUndo)
        history = history.add(first).add(second)
        assertEquals(2, history.elements.size)

        history = history.replace("t1", first.copy(text = "Updated"))
        assertEquals("Updated", (history.elements.first() as PdfEditElement.TextBox).text)

        history = history.undo()
        assertEquals("Hello", (history.elements.first() as PdfEditElement.TextBox).text)
        assertTrue(history.canRedo)

        history = history.redo()
        assertEquals("Updated", (history.elements.first() as PdfEditElement.TextBox).text)

        history = history.remove("s1")
        assertEquals(1, history.elements.size)
        history = history.undo()
        assertEquals(2, history.elements.size)
    }

    @Test
    fun movedByClampsInsidePageBounds() {
        val box = PdfEditElement.TextBox(pageIndex = 0, x = 0.5f, y = 0.5f, width = 0.4f, height = 0.1f, text = "Hi")
        val moved = box.movedBy(1.0f, -1.0f)
        assertEquals(0.6f, moved.x, 0.001f)
        assertEquals(0f, moved.y, 0.001f)
    }

    @Test
    fun linkSanitizerAllowsSafeSchemesOnly() {
        assertEquals("https://example.com", sanitizePdfLink("example.com"))
        assertEquals("mailto:test@example.com", sanitizePdfLink("mailto:test@example.com"))
        assertEquals("http://localhost:8080/doc", sanitizePdfLink("http://localhost:8080/doc"))
        assertNull(sanitizePdfLink("javascript:alert(1)"))
        assertNull(sanitizePdfLink("not a link"))
    }
}
