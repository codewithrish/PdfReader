package com.codewithrish.pdfreader.core.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalyticsHelperImplTest {
    private val event = AnalyticsEvent("video_ready")

    @Test
    fun debugLogsWithoutInitializingAnyProvider() {
        val log = mutableListOf<AnalyticsEvent>()
        val pipeline = AnalyticsPipeline(debug = true, log = { log.add(it) }, sinks = { error("Provider initialized in debug") })
        pipeline.logEvent(event)
        assertEquals(listOf(event), log)
    }

    @Test
    fun releaseDispatchesToEveryProviderEvenWhenOneFails() {
        val names = listOf("firebase", "mixpanel", "meta", "clevertap", "appsflyer")
        val sent = mutableListOf<String>()
        val failures = mutableListOf<String>()
        val pipeline = AnalyticsPipeline(
            debug = false,
            log = { error("Release event printed") },
            sinks = {
                names.map { name ->
                    AnalyticsSink(name) {
                        assertEquals(event, it)
                        if (name == "meta") throw IllegalStateException("Unavailable")
                        sent.add(name)
                    }
                }
            },
            onFailure = { name, _ -> failures.add(name) },
        )
        pipeline.logEvent(event)
        assertEquals(names - "meta", sent)
        assertEquals(listOf("meta"), failures)
    }

    @Test
    fun recoverableReportOmitsPrivateMessagesAndNestedCauses() {
        val error = IllegalArgumentException("private/file.pdf", Exception("password=12345"))
        val sanitized = sanitizedFailure("video_playback", error)
        assertEquals("video_playback [IllegalArgumentException]", sanitized.message)
        assertNull(sanitized.cause)
        assertTrue(error.stackTrace.contentEquals(sanitized.stackTrace))
    }
}
