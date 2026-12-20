package com.codewithrish.pdfreader.ui.screen.home

import android.content.ContentUris
import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.codewithrish.pdfreader.core.data.repository.DocumentsRepositoryImpl
import com.codewithrish.pdfreader.core.data.room.db.AppDatabase
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.model.home.toDocumentEntity
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DocumentFileActionsTest {
    @Test
    fun renameUpdatesTheMediaFileAndPreservesTheLibraryBookmark() = runBlocking {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = context.contentResolver
        val base = "pdfreader-rename-${UUID.randomUUID()}"
        val uri = requireNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$base.pdf")
            put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }))
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            PDDocument().use { pdf ->
                pdf.addPage(PDPage())
                requireNotNull(resolver.openOutputStream(uri)).use { pdf.save(it) }
            }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            val id = ContentUris.parseId(uri)
            val libraryUri = ContentUris.withAppendedId(MediaStore.Files.getContentUri("external"), id)
            val document = Document(id, "", libraryUri.toString(), "$base.pdf", 0, "PDF", 0, true, false)
            val repository = DocumentsRepositoryImpl(database.documentDao())
            repository.insertDocument(document.toDocumentEntity())

            val actions = DocumentActionsViewModel(context, repository)
            actions.rename(document, "$base-renamed")
            val result = withTimeout(5_000) {
                actions.state.first { it is FileActionState.Complete || it is FileActionState.Error || it is FileActionState.Permission }
            }
            assertTrue(result.toString(), result is FileActionState.Complete)
            assertEquals("$base-renamed.pdf", repository.getDocumentById(id)?.name)
            assertEquals(true, repository.getDocumentById(id)?.bookmarked)
            requireNotNull(resolver.openInputStream(uri)).use { input ->
                PDDocument.load(input).use { assertEquals(1, it.numberOfPages) }
            }
        } finally {
            database.close()
            resolver.delete(uri, null, null)
        }
        Unit
    }
}
