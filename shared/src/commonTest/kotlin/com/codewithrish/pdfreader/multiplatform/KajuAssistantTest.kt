package com.codewithrish.pdfreader.multiplatform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KajuAssistantTest {
    private val fixedNowMs = 1_766_260_800_000L // deterministic baseline UTC timestamp

    @Test
    fun parsesCompressHinglishWithTargetKb() {
        val plan = KajuPlanner.plan("Ye PDF 100 KB se neeche kar do", fixedNowMs)
        assertEquals(KajuActionType.OPEN_TOOL, plan.action.type)
        assertEquals("COMPRESS", plan.action.target)
        assertEquals(100, plan.action.targetKb)
        assertTrue(plan.action.useRecentPdf)
    }

    @Test
    fun parsesCompoundResizeAndSend() {
        val plan = KajuPlanner.plan("Photo resize karke bhej do", fixedNowMs)
        assertEquals(KajuActionType.OPEN_FEATURE, plan.action.type)
        assertEquals("form_resize", plan.action.target)
        assertNotNull(plan.action.secondaryAction)
        assertEquals("onesend_send", plan.action.secondaryAction.target)
    }

    @Test
    fun parsesHindiAndHinglishReminderTimes() {
        val kal = KajuPlanner.plan("Kal subah 9 baje passport verify yaad dilana", fixedNowMs, timezoneOffsetMinutes = 330)
        assertEquals(KajuActionType.CREATE_REMINDER, kal.action.type)
        assertNotNull(kal.action.dueAtMillis)
        assertTrue(kal.action.dueAtMillis > fixedNowMs)
        assertTrue(kal.action.text.contains("passport", ignoreCase = true))

        val rel = KajuPlanner.plan("Remind me in 15 minutes to submit form", fixedNowMs)
        assertEquals(KajuActionType.CREATE_REMINDER, rel.action.type)
        assertEquals(fixedNowMs + 15 * 60_000L, rel.action.dueAtMillis)

        val chip = KajuPlanner.plan("Remind me tomorrow at 9 AM", fixedNowMs)
        assertEquals("Follow up", chip.action.text)
    }

    @Test
    fun handlesSettingsNotesVaultAndCacheSafety() {
        assertEquals("DARK", KajuPlanner.plan("Dark mode on karo", fixedNowMs).action.target)
        assertEquals("HINDI", KajuPlanner.plan("Switch language to Hindi", fixedNowMs).action.target)
        assertEquals(KajuActionType.CREATE_NOTE, KajuPlanner.plan("Note banao: Buy A4 paper", fixedNowMs).action.type)
        assertTrue(KajuPlanner.plan("Clear cache", fixedNowMs).action.requiresConfirmation)
        assertTrue(KajuPlanner.plan("Open private gallery", fixedNowMs).action.requiresConfirmation)
        assertEquals("onesend_receive", KajuPlanner.plan("OneSend receive chalu karo", fixedNowMs).action.target)
        assertEquals("MERGE", KajuPlanner.plan("Pin merge pdf", fixedNowMs).action.target)
    }

    @Test
    fun parsesLocalLlmStrictJsonAndRejectsGarbage() {
        val parsed = KajuPlanner.parseLlmResponse(
            rawJson = "Sure! {\"type\":\"OPEN_TOOL\",\"target\":\"COMPRESS\",\"targetKb\":50,\"message\":\"Compressing\"}",
            sourceInput = "shrink",
            nowEpochMs = fixedNowMs,
        )
        assertNotNull(parsed)
        assertEquals("COMPRESS", parsed.action.target)
        assertEquals(50, parsed.action.targetKb)
        assertEquals("local_llm", parsed.engine)
        assertNull(KajuPlanner.parseLlmResponse("not json at all", "x", fixedNowMs))
    }

    @Test
    fun fallsBackToSearchAndHonorsFreePolicy() {
        assertTrue(KajuAccessPolicy.canUseKaju(isProEntitled = false))
        val search = KajuPlanner.plan("Find Aadhaar card", fixedNowMs)
        assertEquals(KajuActionType.SEARCH_ALL, search.action.type)
        assertTrue(search.action.query.contains("Aadhaar", ignoreCase = true))
    }
}
