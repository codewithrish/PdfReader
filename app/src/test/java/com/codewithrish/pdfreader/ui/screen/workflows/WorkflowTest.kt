package com.codewithrish.pdfreader.ui.screen.workflows

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkflowTest {
    @Test
    fun presetsProduceValidChains() {
        val workflows = WorkflowPreset.entries.map { it.workflow(it.name) }
        assertTrue(workflows.all { it.validate() == null })
        assertEquals(listOf(WorkflowTool.SCAN, WorkflowTool.ONESEND), workflows[1].steps.map { it.tool })
    }

    @Test
    fun aZipCannotFeedPdfEditsAndAFileActionMustComeLast() {
        val zip = Workflow(name = "Exam", steps = listOf(WorkflowStep(WorkflowTool.FORM_PACK), WorkflowStep(WorkflowTool.COMPRESS)))
        assertEquals(WorkflowValidation.ZIP, zip.validate())
        val prematureShare = Workflow(name = "Scan", steps = listOf(WorkflowStep(WorkflowTool.SHARE), WorkflowStep(WorkflowTool.SCAN)))
        assertEquals(WorkflowValidation.ORDER, prematureShare.validate())
        val invalidTarget = Workflow(name = "Compress", steps = listOf(WorkflowStep(WorkflowTool.COMPRESS, targetKb = 0)))
        assertEquals(WorkflowValidation.SETTINGS, invalidTarget.validate())
    }

    @Test
    fun kajuCreateAndRunPreserveTheExplicitStepSettings() {
        val command = parseWorkflowCommand("create workflow Exam: scan then compress to 200 KB then sign then onesend")
        val workflow = (command as WorkflowCommand.Create).draft
        assertEquals("Exam", workflow.name)
        assertEquals(200, workflow.steps[1].targetKb)
        assertEquals(listOf(WorkflowTool.SCAN, WorkflowTool.COMPRESS, WorkflowTool.SIGN, WorkflowTool.ONESEND), workflow.steps.map { it.tool })
        assertEquals(workflow, Json.decodeFromString<Workflow>(Json.encodeToString(workflow)))
        assertEquals(WorkflowCommand.Run("Exam"), parseWorkflowCommand("run workflow Exam"))
        assertEquals(WorkflowCommand.Invalid, parseWorkflowCommand("create workflow Exam: scan then something unsupported"))
        assertNull(parseWorkflowCommand("search for Exam"))
    }

    @Test
    fun hindiCommandsCreateAndFindAWorkflow() {
        val command = parseWorkflowCommand("वर्कफ़्लो बनाओ रसीदें: स्कैन फिर २०० केबी कंप्रेस फिर शेयर") as WorkflowCommand.Create
        assertEquals("रसीदें", command.draft.name)
        assertEquals(200, command.draft.steps[1].targetKb)
        assertEquals(WorkflowCommand.Run("रसीदें"), parseWorkflowCommand("वर्कफ़्लो चलाओ रसीदें"))
    }
}
