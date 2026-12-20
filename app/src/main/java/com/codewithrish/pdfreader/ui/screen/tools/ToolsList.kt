package com.codewithrish.pdfreader.ui.screen.tools

import com.codewithrish.pdfreader.ui.LocalDashboardDockClearance
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.pdf.ToolGroup
import com.codewithrish.pdfreader.ui.components.DocumentSearchTopBar
import com.codewithrish.pdfreader.ui.screen.home.DocumentType
import com.codewithrish.pdfreader.ui.theme.StudioCardShape
import com.codewithrish.pdfreader.ui.theme.StudioControlShape
import com.codewithrish.pdfreader.ui.theme.StudioHero
import com.codewithrish.pdfreader.ui.theme.StudioTone
import com.codewithrish.pdfreader.ui.theme.studioPalette
import com.codewithrish.pdfreader.ui.theme.studioGlass

@Composable
fun ToolsList(onToolClick: (PdfTool) -> Unit, modifier: Modifier = Modifier) {
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("tool_shortcuts", android.content.Context.MODE_PRIVATE) }
    var pinned by remember(preferences) { mutableStateOf(readToolPins(preferences.getString("pinned", null))) }
    val dockClearance = LocalDashboardDockClearance.current
    val palette = studioPalette()
    val term = query.orEmpty().trim()
    val matching = remember(term) {
        if (term.isEmpty()) PdfTool.entries else PdfTool.entries.filter { tool ->
            tool.label.contains(term, ignoreCase = true) || tool.description.contains(term, ignoreCase = true)
        }
    }
    val shortcuts = remember(pinned, matching) { pinned.filter { it in matching } }
    val groups = remember(pinned, matching) { matching.filterNot { it in pinned }.groupBy(PdfTool::group) }
    val togglePin: (PdfTool) -> Unit = { tool ->
        pinned = toggleToolPin(pinned, tool)
        preferences.edit().putString("pinned", pinned.joinToString(",") { it.name }).apply()
    }

    Column(modifier.fillMaxSize()) {
        DocumentSearchTopBar(
            query = query,
            onQueryChange = { query = it },
            hint = stringResource(R.string.search_tools),
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(152.dp),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp + dockClearance),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (query == null) {
                item(key = "tools-hero", span = { GridItemSpan(maxLineSpan) }) {
                    StudioHero(
                        title = stringResource(R.string.feature_tools),
                        subtitle = stringResource(R.string.studio_tools_summary),
                        tone = StudioTone.Amber,
                    )
                }
            }
            if (matching.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) { Text("No tools match your search.") }
            }
            if (shortcuts.isNotEmpty()) {
                item(key = "pinned-tools", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        stringResource(R.string.pinned_tools), style = MaterialTheme.typography.titleMedium,
                        color = palette.amberInk, modifier = Modifier.padding(top = 4.dp),
                    )
                }
                items(shortcuts, key = { "tool-${it.name}" }, contentType = { "tool" }) { tool ->
                    ToolTile(tool, true, { onToolClick(tool) }, { togglePin(tool) }, Modifier.animateItem())
                }
            }
            ToolGroup.entries.forEach { group ->
                val tools = groups[group] ?: return@forEach
                item(key = "group-${group.name}", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        group.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = group.studioTone().let { tone ->
                            when (tone) {
                                StudioTone.Amber -> palette.amberInk
                                StudioTone.Mint -> palette.mintInk
                                StudioTone.Rose -> palette.roseInk
                                else -> palette.indigo
                            }
                        },
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
                items(tools, key = { "tool-${it.name}" }, contentType = { "tool" }) { tool ->
                    ToolTile(tool, false, { onToolClick(tool) }, { togglePin(tool) }, Modifier.animateItem())
                }
            }
        }
    }
}

@Composable
private fun ToolTile(
    tool: PdfTool,
    pinned: Boolean,
    onOpen: () -> Unit,
    onPin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = studioPalette()
    Column(
        modifier.fillMaxWidth().studioGlass(palette, StudioCardShape)
            .clickable(role = Role.Button, onClick = onOpen).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            ToolIcon(tool)
            IconButton(onClick = onPin) {
                Icon(
                    if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = stringResource(if (pinned) R.string.unpin_tool else R.string.pin_tool, tool.label),
                    tint = if (pinned) palette.amberInk else palette.muted,
                )
            }
        }
        Text(tool.label, style = MaterialTheme.typography.titleSmall, color = palette.ink)
        Text(tool.description, style = MaterialTheme.typography.bodySmall, color = palette.muted)
    }
}

@Composable
internal fun ToolIcon(tool: PdfTool) {
    val image = when (tool) {
        PdfTool.MERGE -> R.drawable.ic_tool_combine
        PdfTool.SPLIT -> R.drawable.ic_tool_scissors
        PdfTool.EXTRACT -> R.drawable.ic_tool_file_output
        PdfTool.DELETE -> R.drawable.ic_tool_file_minus
        PdfTool.ORGANIZE -> R.drawable.ic_tool_list_ordered
        PdfTool.IMAGE -> R.drawable.ic_tool_images
        PdfTool.SCAN -> R.drawable.ic_tool_scan_line
        PdfTool.TEXT -> R.drawable.ic_tool_file_text
        PdfTool.EXCEL -> R.drawable.ic_tool_sheet
        PdfTool.WORD -> R.drawable.ic_tool_file_type
        PdfTool.SLIDES -> R.drawable.ic_tool_presentation
        PdfTool.HTML -> R.drawable.ic_tool_globe
        PdfTool.JPG -> R.drawable.ic_tool_image
        PdfTool.TEXT_EXPORT -> R.drawable.ic_tool_file_text
        PdfTool.MARKDOWN -> R.drawable.ic_tool_file_code
        PdfTool.DOCX -> R.drawable.ic_tool_files
        PdfTool.PPTX -> R.drawable.ic_tool_panels_top_left
        PdfTool.XLSX -> R.drawable.ic_tool_table
        PdfTool.ARCHIVE -> R.drawable.ic_tool_archive
        PdfTool.ROTATE -> R.drawable.ic_tool_rotate_cw
        PdfTool.NUMBER -> R.drawable.ic_tool_list_plus
        PdfTool.WATERMARK -> R.drawable.ic_tool_stamp
        PdfTool.ADD_TEXT -> R.drawable.ic_tool_square_pen
        PdfTool.CROP -> R.drawable.ic_tool_crop
        PdfTool.FORM -> R.drawable.ic_tool_list_checks
        PdfTool.ADD_FIELD -> R.drawable.ic_tool_text_cursor_input
        PdfTool.PROTECT -> R.drawable.ic_tool_lock_keyhole
        PdfTool.UNLOCK -> R.drawable.ic_tool_key_round
        PdfTool.SIGN -> R.drawable.ic_tool_signature
        PdfTool.REDACT -> R.drawable.ic_tool_scan
        PdfTool.COMPARE -> R.drawable.ic_tool_diff
        PdfTool.VISUAL_COMPARE -> R.drawable.ic_tool_columns_2
        PdfTool.WORKFLOW -> R.drawable.ic_tool_workflow
        PdfTool.COMPRESS -> R.drawable.ic_tool_minimize_2
        PdfTool.REPAIR -> R.drawable.ic_tool_wrench
        PdfTool.OCR -> R.drawable.ic_tool_scan_text
        PdfTool.SUMMARY -> R.drawable.ic_tool_notebook_text
        PdfTool.TRANSLATE -> R.drawable.ic_tool_languages
    }
    val palette = studioPalette()
    val (background, tint) = when (tool.group) {
        ToolGroup.ORGANIZE -> palette.violet to palette.violetInk
        ToolGroup.CONVERT -> palette.mint to palette.mintInk
        ToolGroup.EDIT -> palette.amber to palette.amberInk
        ToolGroup.SECURITY -> palette.rose to palette.roseInk
        ToolGroup.OPTIMIZE, ToolGroup.TEXT -> palette.violet to palette.indigo
    }
    Icon(
        painterResource(image), contentDescription = null, tint = tint,
        modifier = Modifier.background(background, StudioControlShape).padding(9.dp).size(24.dp),
    )
}

// Used by the existing document-selection screens.
enum class ToolType(val multiSelection: Boolean, val documentType: DocumentType) {
    SPLIT_PDF(false, DocumentType.PDF),
    MERGE_PDF(true, DocumentType.PDF),
    IMAGE_TO_PDF(false, DocumentType.IMAGE),
    DEFAULT(false, DocumentType.NONE)
}

internal fun ToolGroup.studioTone(): StudioTone = when (this) {
    ToolGroup.ORGANIZE -> StudioTone.Violet
    ToolGroup.CONVERT -> StudioTone.Mint
    ToolGroup.EDIT -> StudioTone.Amber
    ToolGroup.SECURITY -> StudioTone.Rose
    ToolGroup.OPTIMIZE, ToolGroup.TEXT -> StudioTone.Blue
}
