package com.codewithrish.pdfreader.ui.screen.tools.editor

import java.util.UUID

internal enum class PdfEditorTool { SELECT, TEXT, IMAGE, DRAW, SHAPE, LINK }

internal enum class PdfShapeKind { RECTANGLE, CIRCLE, LINE, HIGHLIGHT }

internal data class PdfPoint(val x: Float, val y: Float)

internal data class PdfTextRegion(
    val text: String,
    /** Normalized page coordinates (0f..1f), origin top-left. */
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val fontSizePt: Float,
)

internal sealed interface PdfEditElement {
    val id: String
    val pageIndex: Int

    fun movedBy(dx: Float, dy: Float): PdfEditElement

    data class TextBox(
        override val id: String = UUID.randomUUID().toString(),
        override val pageIndex: Int,
        val x: Float,
        val y: Float,
        val width: Float = 0.42f,
        val height: Float = 0.06f,
        val text: String,
        val fontSizePt: Float = 14f,
        val colorArgb: Int = 0xFF111827.toInt(),
        val coverOriginal: Boolean = false,
        val coverColorArgb: Int = 0xFFFFFFFF.toInt(),
    ) : PdfEditElement {
        override fun movedBy(dx: Float, dy: Float): TextBox = copy(
            x = (x + dx).coerceIn(0f, (1f - width).coerceAtLeast(0f)),
            y = (y + dy).coerceIn(0f, (1f - height).coerceAtLeast(0f)),
        )
    }

    data class ImageItem(
        override val id: String = UUID.randomUUID().toString(),
        override val pageIndex: Int,
        val x: Float,
        val y: Float,
        val width: Float = 0.30f,
        val height: Float = 0.22f,
        val imagePath: String,
    ) : PdfEditElement {
        override fun movedBy(dx: Float, dy: Float): ImageItem = copy(
            x = (x + dx).coerceIn(0f, (1f - width).coerceAtLeast(0f)),
            y = (y + dy).coerceIn(0f, (1f - height).coerceAtLeast(0f)),
        )
    }

    data class InkStroke(
        override val id: String = UUID.randomUUID().toString(),
        override val pageIndex: Int,
        val points: List<PdfPoint>,
        val colorArgb: Int = 0xFF1D4ED8.toInt(),
        val strokeWidthPt: Float = 3f,
    ) : PdfEditElement {
        override fun movedBy(dx: Float, dy: Float): InkStroke = copy(
            points = points.map { PdfPoint((it.x + dx).coerceIn(0f, 1f), (it.y + dy).coerceIn(0f, 1f)) },
        )
    }

    data class ShapeItem(
        override val id: String = UUID.randomUUID().toString(),
        override val pageIndex: Int,
        val kind: PdfShapeKind,
        val x: Float,
        val y: Float,
        val width: Float = 0.28f,
        val height: Float = 0.14f,
        val colorArgb: Int = 0xFFE11D48.toInt(),
        val strokeWidthPt: Float = 2.5f,
    ) : PdfEditElement {
        override fun movedBy(dx: Float, dy: Float): ShapeItem = copy(
            x = (x + dx).coerceIn(0f, (1f - width).coerceAtLeast(0f)),
            y = (y + dy).coerceIn(0f, (1f - height).coerceAtLeast(0f)),
        )
    }

    data class LinkItem(
        override val id: String = UUID.randomUUID().toString(),
        override val pageIndex: Int,
        val x: Float,
        val y: Float,
        val width: Float = 0.36f,
        val height: Float = 0.06f,
        val url: String,
    ) : PdfEditElement {
        override fun movedBy(dx: Float, dy: Float): LinkItem = copy(
            x = (x + dx).coerceIn(0f, (1f - width).coerceAtLeast(0f)),
            y = (y + dy).coerceIn(0f, (1f - height).coerceAtLeast(0f)),
        )
    }
}

internal data class PdfEditorHistory(
    val elements: List<PdfEditElement> = emptyList(),
    val undoStack: List<List<PdfEditElement>> = emptyList(),
    val redoStack: List<List<PdfEditElement>> = emptyList(),
) {
    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun add(element: PdfEditElement): PdfEditorHistory = PdfEditorHistory(
        elements = elements + element,
        undoStack = undoStack + listOf(elements),
        redoStack = emptyList(),
    )

    fun replace(id: String, updated: PdfEditElement): PdfEditorHistory {
        if (elements.none { it.id == id }) return this
        return PdfEditorHistory(
            elements = elements.map { if (it.id == id) updated else it },
            undoStack = undoStack + listOf(elements),
            redoStack = emptyList(),
        )
    }

    fun remove(id: String): PdfEditorHistory {
        if (elements.none { it.id == id }) return this
        return PdfEditorHistory(
            elements = elements.filterNot { it.id == id },
            undoStack = undoStack + listOf(elements),
            redoStack = emptyList(),
        )
    }

    fun undo(): PdfEditorHistory {
        val previous = undoStack.lastOrNull() ?: return this
        return PdfEditorHistory(
            elements = previous,
            undoStack = undoStack.dropLast(1),
            redoStack = redoStack + listOf(elements),
        )
    }

    fun redo(): PdfEditorHistory {
        val next = redoStack.lastOrNull() ?: return this
        return PdfEditorHistory(
            elements = next,
            undoStack = undoStack + listOf(elements),
            redoStack = redoStack.dropLast(1),
        )
    }
}

internal fun sanitizePdfLink(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val lower = trimmed.lowercase()
    return when {
        lower.startsWith("https://") || lower.startsWith("http://") || lower.startsWith("mailto:") -> trimmed
        trimmed.contains('.') && !trimmed.contains(' ') -> "https://$trimmed"
        else -> null
    }
}
