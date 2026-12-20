package com.codewithrish.pdfreader.core.analytics

import android.content.Context

@Suppress("UNUSED_PARAMETER")
internal object GrowthProviders {
    val notificationsAvailable = false
    fun start(context: Context) = Unit
    fun sinks(context: Context): List<AnalyticsSink> = emptyList()
    fun enablePush(context: Context) = Unit
}
