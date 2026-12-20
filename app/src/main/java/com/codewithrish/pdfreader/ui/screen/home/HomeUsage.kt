package com.codewithrish.pdfreader.ui.screen.home

import android.content.Context
import com.codewithrish.pdfreader.core.pdf.PdfTool
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal enum class HomeShortcut(val id: String, val label: String) {
    Gallery("gallery", "Gallery"),
    Bookmarks("bookmarks", "Bookmarks"),
    Tools("tools", "All tools"),
}

@Serializable
internal data class HomeAction(val id: String, val uses: Int = 1)

@Serializable
internal data class HomeUsage(
    val recent: List<Long> = emptyList(),
    val actions: List<HomeAction> = emptyList(),
) {
    fun recordDocument(id: Long): HomeUsage = copy(recent = (listOf(id) + recent.filterNot { it == id }).take(12))

    fun recordAction(id: String): HomeUsage {
        val count = (actions.firstOrNull { it.id == id }?.uses ?: 0).coerceAtMost(9999)
        return copy(actions = listOf(HomeAction(id, count + 1)) + actions.filterNot { it.id == id })
    }

    fun shortcuts(): List<String> {
        val available = HomeShortcut.entries.map { it.id } + PdfTool.entries.map(::toolShortcut)
        return (actions.sortedByDescending(HomeAction::uses).map(HomeAction::id).filter { it in available }.take(3) +
            HomeShortcut.entries.map { it.id }).distinct().take(6)
    }
}

internal fun toolShortcut(tool: PdfTool): String = "tool:${tool.name}"

internal class HomeUsageStore(context: Context) {
    private val prefs = context.getSharedPreferences("workspace_usage", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(
        runCatching { Json.decodeFromString<HomeUsage>(prefs.getString("history", null) ?: "{}") }
            .getOrDefault(HomeUsage()),
    )
    val state = mutable.asStateFlow()

    fun recordDocument(id: Long) = update { it.recordDocument(id) }
    fun recordAction(id: String) = update { it.recordAction(id) }

    private fun update(transform: (HomeUsage) -> HomeUsage) {
        val history = transform(mutable.value)
        mutable.value = history
        prefs.edit().putString("history", Json.encodeToString(history)).apply()
    }
}
