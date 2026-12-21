package com.codewithrish.pdfreader.ui.screen.tools

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.analytics.GrowthEvent
import com.codewithrish.pdfreader.core.analytics.LocalAnalyticsHelper
import com.codewithrish.pdfreader.core.analytics.track
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.pdf.ToolGroup
import com.codewithrish.pdfreader.ui.LocalDashboardDockClearance
import com.codewithrish.pdfreader.ui.components.DocumentSearchTopBar
import com.codewithrish.pdfreader.ui.screen.home.DocumentType
import com.codewithrish.pdfreader.ui.theme.StudioCardShape
import com.codewithrish.pdfreader.ui.theme.StudioControlShape
import com.codewithrish.pdfreader.ui.theme.StudioTone
import com.codewithrish.pdfreader.ui.theme.rememberStudioHaptics
import com.codewithrish.pdfreader.ui.theme.studioGlass
import com.codewithrish.pdfreader.ui.theme.studioPalette
import java.util.Locale

private const val pdfPinsKey = "pinned"
private const val actionPinsKey = "pinned_shortcuts"

@Composable
fun ToolsList(
    onToolClick: (PdfTool) -> Unit,
    modifier: Modifier = Modifier,
    onOneSend: () -> Unit = {},
    onEditPdf: () -> Unit = {},
    onExtractZip: () -> Unit = {},
    toolPreferences: SharedPreferences? = null,
) {
    val context = LocalContext.current
    val haptics = rememberStudioHaptics()
    val analytics = LocalAnalyticsHelper.current
    val configuration = LocalConfiguration.current
    val preferences = toolPreferences ?: remember(context) {
        context.getSharedPreferences("tool_shortcuts", Context.MODE_PRIVATE)
    }
    var pdfPins by remember(preferences) { mutableStateOf(readToolPins(preferences.getString(pdfPinsKey, null))) }
    var actionPins by remember(preferences) { mutableStateOf(preferences.getStringSet(actionPinsKey, null).orEmpty()) }
    DisposableEffect(preferences) {
        val observer = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            when (key) {
                pdfPinsKey -> pdfPins = readToolPins(prefs.getString(pdfPinsKey, null))
                actionPinsKey -> actionPins = prefs.getStringSet(actionPinsKey, null).orEmpty()
            }
        }
        preferences.registerOnSharedPreferenceChangeListener(observer)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(observer) }
    }

    var query by rememberSaveable { mutableStateOf<String?>(null) }
    var formSheet by rememberSaveable { mutableStateOf<ToolShortcutAction?>(null) }
    formSheet?.let { action ->
        MobileFormSheet(resize = action == ToolShortcutAction.RESIZE, onDismiss = { formSheet = null })
    }

    val pinned = remember(pdfPins, actionPins) { pdfPins.map(PdfTool::name).toSet() + actionPins }
    val searchNames = remember(context, configuration) {
        val translations = listOf("en", "hi").map { language ->
            context.createConfigurationContext(Configuration(configuration).apply {
                setLocale(Locale.forLanguageTag(language))
            }).resources
        }
        CatalogSection.entries.flatMap { it.tools }.distinct().associateWith { tool ->
            buildList {
                val title = tool.titleResource()
                for (resources in translations) {
                    add(resources.getString(title))
                    tool.pdf?.let { add(resources.getString(toolLabelResource(it))) }
                }
                tool.pdf?.let { add(it.label) }
            }.distinct()
        }
    }
    val term = query.orEmpty().trim()
    val sections = remember(pinned, term, searchNames) {
        catalogToolsBySection(
            pinnedIds = pinned,
            matches = if (term.isBlank()) null else { tool ->
                searchNames[tool].orEmpty().any { it.contains(term, ignoreCase = true) }
            },
        )
    }
    val gridState = rememberLazyGridState()
    LaunchedEffect(term) {
        if (term.isNotEmpty()) gridState.scrollToItem(0)
    }
    val dockClearance = LocalDashboardDockClearance.current
    val minWidth = if (LocalDensity.current.fontScale > 1.22f) 142.dp else 100.dp
    val palette = studioPalette()

    Column(modifier.fillMaxSize()) {
        DocumentSearchTopBar(
            query = query,
            onQueryChange = { query = it },
            hint = stringResource(R.string.search_tools),
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minWidth),
            state = gridState,
            modifier = Modifier.weight(1f).testTag("tools_catalog"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp + dockClearance),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (sections.values.all { it.isEmpty() }) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    Text(stringResource(R.string.tools_no_matches), color = palette.muted)
                }
            }
            sections.forEach { (section, tools) ->
                if (tools.isEmpty()) return@forEach
                item(key = section.name, span = { GridItemSpan(maxLineSpan) }) {
                    CatalogHeading(section)
                }
                items(tools, key = { section.name + "/" + it.id }, contentType = { "tool" }) { tool ->
                    CatalogTile(
                        tool = tool,
                        section = section,
                        pinned = tool.id in pinned,
                        onOpen = {
                            haptics.tap()
                            val pdf = tool.pdf
                            if (pdf != null) {
                                onToolClick(pdf)
                            } else {
                                analytics.track(GrowthEvent.PDF_TOOL_OPEN, "tool" to tool.id.lowercase(Locale.ROOT))
                                when (tool.action) {
                                    ToolShortcutAction.ONE_SEND -> onOneSend()
                                    ToolShortcutAction.EDIT_PDF -> onEditPdf()
                                    ToolShortcutAction.EXTRACT_ZIP -> onExtractZip()
                                    ToolShortcutAction.RESIZE, ToolShortcutAction.FORM_PACK -> formSheet = tool.action
                                    null -> Unit
                                }
                            }
                        },
                        onPin = {
                            haptics.select()
                            val pdf = tool.pdf
                            val isPinned = tool.id in pinned
                            if (pdf != null) {
                                pdfPins = toggleToolPin(pdfPins, pdf)
                                preferences.edit().putString(pdfPinsKey, pdfPins.joinToString(",", transform = PdfTool::name)).apply()
                            } else {
                                actionPins = if (isPinned) actionPins - tool.id else actionPins + tool.id
                                preferences.edit().putStringSet(actionPinsKey, actionPins).apply()
                            }
                            analytics.track(
                                GrowthEvent.TOOL_PIN_CHANGE,
                                "tool" to tool.id.lowercase(Locale.ROOT),
                                "pinned" to (!isPinned).toString(),
                            )
                        },
                        modifier = Modifier.animateItem().testTag(section.name + "/" + tool.id),
                    )
                }
            }
        }
    }
}

private fun CatalogTool.titleResource(): Int =
    title ?: action?.title ?: toolLabelResource(requireNotNull(pdf))

@Composable
private fun CatalogHeading(section: CatalogSection) {
    val palette = studioPalette()
    val (accent, _) = section.palette()
    Row(
        Modifier.padding(top = if (section == CatalogSection.DAILY) 0.dp else 12.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(accent, CircleShape))
        Text(stringResource(section.title), style = MaterialTheme.typography.titleMedium, color = palette.ink)
    }
}

@Composable
private fun CatalogTile(
    tool: CatalogTool,
    section: CatalogSection,
    pinned: Boolean,
    onOpen: () -> Unit,
    onPin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = studioPalette()
    val (accent, background) = section.palette()
    val title = stringResource(tool.titleResource())
    val largeFont = LocalDensity.current.fontScale > 1.22f
    val heightModifier = if (largeFont) Modifier.heightIn(min = 108.dp) else Modifier.height(104.dp)
    Column(
        modifier.fillMaxWidth().then(heightModifier).studioGlass(palette, StudioCardShape)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            if (tool.action == ToolShortcutAction.ONE_SEND) {
                Icon(
                    Icons.AutoMirrored.Outlined.Send, contentDescription = null, tint = accent,
                    modifier = Modifier.background(background, StudioControlShape).padding(7.dp).size(19.dp),
                )
            } else {
                val icon = tool.action?.icon ?: toolIconResource(requireNotNull(tool.pdf))
                Icon(
                    painterResource(icon), contentDescription = null, tint = accent,
                    modifier = Modifier.background(background, StudioControlShape).padding(7.dp).size(19.dp),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (tool.isNew) {
                    Text(
                        stringResource(R.string.catalog_badge_new),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 10.sp),
                        color = palette.amberInk,
                        modifier = Modifier
                            .background(palette.amber, RoundedCornerShape(50))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
                IconButton(onClick = onPin, modifier = Modifier.size(36.dp)) {
                    Icon(
                        if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        contentDescription = stringResource(if (pinned) R.string.unpin_tool else R.string.pin_tool, title),
                        tint = if (pinned) palette.amberInk else palette.muted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = palette.ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 8.dp),
        )
    }
}

@Composable
private fun CatalogSection.palette(): Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color> {
    val palette = studioPalette()
    return when (this) {
        CatalogSection.DAILY, CatalogSection.CONVERT_FROM -> palette.amberInk to palette.amber
        CatalogSection.ORGANIZE -> palette.indigo to palette.violet
        CatalogSection.CONVERT_TO, CatalogSection.OPTIMIZE -> palette.mintInk to palette.mint
        CatalogSection.EDIT, CatalogSection.SECURITY -> palette.roseInk to palette.rose
        CatalogSection.KAJU -> palette.violetInk to palette.violet
    }
}

@Composable
internal fun toolTitle(tool: PdfTool): String = when (tool) {
    PdfTool.SCAN -> stringResource(R.string.home_action_scan)
    PdfTool.IMAGE -> stringResource(R.string.home_action_photo_pdf)
    PdfTool.MERGE -> stringResource(R.string.home_action_merge)
    PdfTool.COMPRESS -> stringResource(R.string.home_action_compress)
    else -> toolLabel(tool)
}

private fun toolIconResource(tool: PdfTool): Int = when (tool) {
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

@Composable
internal fun ToolIcon(tool: PdfTool) {
    val image = toolIconResource(tool)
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
