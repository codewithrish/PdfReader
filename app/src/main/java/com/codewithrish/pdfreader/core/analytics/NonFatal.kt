package com.codewithrish.pdfreader.core.analytics

import android.util.Log
import com.codewithrish.pdfreader.BuildConfig
import com.google.firebase.crashlytics.FirebaseCrashlytics
import kotlinx.coroutines.CancellationException
import timber.log.Timber

internal object NonFatal {
    fun report(operation: String, error: Throwable) {
        if (error is CancellationException) return
        val sanitized = sanitizedFailure(operation, error)
        if (BuildConfig.DEBUG) {
            Timber.tag("NonFatal").e(sanitized)
        } else {
            runCatching { FirebaseCrashlytics.getInstance().recordException(sanitized) }
        }
    }

    fun releaseTree(): Timber.Tree = object : Timber.Tree() {
        override fun isLoggable(tag: String?, priority: Int) = priority >= Log.WARN

        override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
            if (t != null) report("timber_${tag ?: "app"}", t)
            else runCatching {
                FirebaseCrashlytics.getInstance().log("Timber warning in ${safeOperation(tag ?: "app")}")
            }
        }
    }
}

internal fun sanitizedFailure(operation: String, error: Throwable): Throwable =
    RuntimeException("${safeOperation(operation)} [${error.javaClass.simpleName}]").apply {
        stackTrace = error.stackTrace
    }

private fun safeOperation(operation: String): String =
    operation.takeIf { it.length <= 80 && it.all { c -> c.isLetterOrDigit() || c == '_' } } ?: "app"
