package com.codewithrish.pdfreader.core.common.util

import com.codewithrish.pdfreader.core.analytics.NonFatal
import com.codewithrish.pdfreader.core.common.network.DbResultState
import kotlinx.coroutines.CancellationException


const val UNKNOWN_ERROR = "UNKNOWN_ERROR"

suspend fun <T> safeDbCall(apiCall: suspend () -> T): DbResultState<T> {
    return try {
        DbResultState.Success(apiCall())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        NonFatal.report("database_operation", error)
        DbResultState.Error(error = error.message ?: UNKNOWN_ERROR)
    }
}

