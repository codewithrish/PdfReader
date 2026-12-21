package com.codewithrish.pdfreader.ui.screen.workflows

import android.app.Application
import android.content.Context
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.analytics.NoOpAnalyticsHelper
import com.codewithrish.pdfreader.ui.theme.PdfReaderTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class WorkflowEditorTest {
    @get:Rule
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val prefsName = "workflows_test_${UUID.randomUUID()}"
    private val store = WorkflowStore(app, app.getSharedPreferences(prefsName, Context.MODE_PRIVATE))

    @After
    fun removeTestPreferences() {
        app.deleteSharedPreferences(prefsName)
    }

    @Test
    fun createsAndSavesACustomWorkflowFromTheBuilder() {
        compose.setContent {
            val model = remember { WorkflowViewModel(app, NoOpAnalyticsHelper(), store) }
            PdfReaderTheme { WorkflowsScreen(model, goBack = {}, oneSend = {}) }
        }
        compose.onNodeWithText(app.getString(R.string.workflow_create)).performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Test workflow")
        compose.onNodeWithText(app.getString(R.string.workflow_add_step)).performClick()
        compose.onNodeWithText(app.getString(R.string.workflow_compress)).performClick()
        compose.onNodeWithText(app.getString(R.string.workflow_save)).performClick()
        compose.waitUntil(6_000) { store.load().any { it.name == "Test workflow" } }
        compose.onNodeWithText("Test workflow").assertIsDisplayed()
        val saved = store.load().single()
        assertEquals(WorkflowStep(WorkflowTool.COMPRESS, targetKb = 100), saved.steps.single())
    }
}
