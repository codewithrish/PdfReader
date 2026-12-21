package com.codewithrish.pdfreader.ui.screen.workflows

import android.app.Application
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.codewithrish.pdfreader.core.analytics.NoOpAnalyticsHelper
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class WorkflowDeviceTest {
    @Test
    fun compressThenSignWaitsForTextAndDoesNotModifyTheOriginal() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        val source = File.createTempFile("workflow-test-", ".pdf", app.cacheDir)
        var output: File? = null
        try {
            PDDocument().use {
                it.addPage(PDPage())
                it.save(source)
            }
            val original = source.readBytes()
            val model = withContext(Dispatchers.Main) {
                WorkflowViewModel(app, NoOpAnalyticsHelper())
            }
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.provider", source)
            withContext(Dispatchers.Main) {
                model.start(Workflow(name = "Test", steps = listOf(
                    WorkflowStep(WorkflowTool.COMPRESS),
                    WorkflowStep(WorkflowTool.SIGN),
                    WorkflowStep(WorkflowTool.SHARE),
                )))
                model.choosePdf(uri)
            }
            val paused = withTimeout(15_000) {
                model.run.filterNotNull().first { it.step?.tool == WorkflowTool.SIGN && !it.busy }
            }
            output = paused.output
            assertTrue(requireNotNull(paused.output).length() <= 100_000)
            assertTrue(original.contentEquals(source.readBytes()))
            withContext(Dispatchers.Main) { model.advance(inputText = "Test signature") }
            val ready = withTimeout(15_000) {
                model.run.filterNotNull().first { it.step?.tool == WorkflowTool.SHARE && !it.busy }
            }
            output = ready.output
            PDDocument.load(requireNotNull(output)).use {
                assertEquals(1, it.numberOfPages)
                assertTrue(PDFTextStripper().getText(it).contains("Test signature"))
            }
            assertTrue(original.contentEquals(source.readBytes()))
        } finally {
            output?.delete()
            source.delete()
        }
    }
}
