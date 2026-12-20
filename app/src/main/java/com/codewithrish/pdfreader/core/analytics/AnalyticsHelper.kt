package com.codewithrish.pdfreader.core.analytics

import android.content.Context
import com.codewithrish.pdfreader.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject

interface AnalyticsHelper {
    fun logEvent(event: AnalyticsEvent)
}

internal class AnalyticsHelperImpl @Inject constructor(
    @ApplicationContext context: Context,
) : AnalyticsHelper {
    private val pipeline = AnalyticsPipeline(
        debug = BuildConfig.DEBUG,
        log = { Timber.tag("Analytics").d("%s", it) },
        sinks = { GrowthProviders.sinks(context) },
    )

    override fun logEvent(event: AnalyticsEvent) = pipeline.logEvent(event)
}

internal data class AnalyticsSink(val name: String, val send: (AnalyticsEvent) -> Unit)

internal class AnalyticsPipeline(
    private val debug: Boolean,
    private val log: (AnalyticsEvent) -> Unit,
    private val sinks: () -> List<AnalyticsSink>,
    private val onFailure: (String, Exception) -> Unit = { name, error ->
        NonFatal.report("analytics_$name", error)
    },
) : AnalyticsHelper {
    override fun logEvent(event: AnalyticsEvent) {
        if (debug) {
            log(event)
            return
        }
        sinks().forEach { sink ->
            try {
                sink.send(event)
            } catch (error: Exception) {
                onFailure(sink.name, error)
            }
        }
    }
}
