package com.codewithrish.pdfreader.ui.screen.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.core.ui.TrackScreenViewEvent
import com.codewithrish.pdfreader.ui.LocalDashboardDockClearance
import com.codewithrish.pdfreader.ui.components.DocumentSearchTopBar
import com.codewithrish.pdfreader.ui.screen.tools.ToolIcon
import com.codewithrish.pdfreader.ui.screen.tools.readToolPins
import com.codewithrish.pdfreader.ui.screen.tools.toolTitle
import com.codewithrish.pdfreader.ui.screen.onesend.LocalOneSendLauncher
import com.codewithrish.pdfreader.ui.screen.onesend.OneSendBannerCard
import com.codewithrish.pdfreader.ui.theme.StudioCardShape
import com.codewithrish.pdfreader.ui.theme.StudioFilter
import com.codewithrish.pdfreader.ui.theme.studioGlass
import com.codewithrish.pdfreader.ui.theme.studioPalette

private val homeActions = listOf(
    PdfTool.SCAN to R.string.home_action_scan,
    PdfTool.IMAGE to R.string.home_action_photo_pdf,
    PdfTool.MERGE to R.string.home_action_merge,
    PdfTool.COMPRESS to R.string.home_action_compress,
)

@Composable
internal fun PersonalizedHome(
    usage: HomeUsage,
    recents: List<Document>,
    onBrowse: () -> Unit,
    onOpen: (Document) -> Unit,
    onShortcut: (String) -> Unit,
    searchModel: HomeRecentsViewModel? = null,
) {
    TrackScreenViewEvent("home")
    val context = LocalContext.current
    val palette = studioPalette()
    val preferences = remember(context) { context.getSharedPreferences("tool_shortcuts", 0) }
    var pins by remember(preferences) { mutableStateOf(readToolPins(preferences.getString("pinned", null))) }
    DisposableEffect(preferences) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == "pinned") pins = readToolPins(prefs.getString(key, null))
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    val term = query.orEmpty().trim()
    val settledTerm by produceState("", term) {
        value = ""
        if (term.isNotEmpty()) delay(180)
        value = term
    }
    val documentFlow = remember(searchModel, settledTerm) { searchModel?.searchDocuments(settledTerm) }
    val foundDocuments = documentFlow?.collectAsStateWithLifecycle(emptyList())?.value.orEmpty()
    val foundNotes by produceState(emptyList(), settledTerm, searchModel) {
        value = searchModel?.searchNotes(settledTerm).orEmpty()
    }
    val recent = remember(usage.recent, recents) {
        val documentsById = recents.associateBy(Document::id)
        usage.recent.mapNotNull(documentsById::get)
    }
    val pinned = pins.filterNot { tool -> homeActions.any { it.first == tool } }

    val matching = if (term.isBlank()) emptyList() else PdfTool.entries.filter { tool ->
        toolTitle(tool).contains(term, true) || tool.label.contains(term, true)
    }

    Column(Modifier.fillMaxSize()) {
        DocumentSearchTopBar(query, { query = it }, stringResource(R.string.home_search_everything), compact = true)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 20.dp + LocalDashboardDockClearance.current),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (query != null) {

                items(matching, key = { it.name }) { tool ->
                    Row(
                        Modifier.fillMaxWidth().studioGlass(palette, StudioCardShape)
                            .clickable(role = Role.Button) { onShortcut(toolShortcut(tool)) }.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ToolIcon(tool)
                        Text(toolTitle(tool))
                    }
                }
                if (term.isNotEmpty() && foundDocuments.isNotEmpty()) {
                    item { Text(stringResource(R.string.feature_library), style = MaterialTheme.typography.titleMedium) }
                    items(foundDocuments.filter { it.name.contains(term, true) }, key = Document::id) { file ->
                        HomeRecentFile(file, onOpen, Modifier.fillMaxWidth())
                    }
                }
                if (term.isNotEmpty() && foundNotes.isNotEmpty()) {
                    item { Text(stringResource(R.string.home_notes), style = MaterialTheme.typography.titleMedium) }
                    items(foundNotes.filter { it.matches(term) }, key = { "note-${it.id}" }) { note ->
                        HomePersonalShortcut(Icons.Outlined.EditNote, note.displayTitle) { onShortcut("note:${note.id}") }
                    }
                }
                item { TextButtonBrowseFiles(onBrowse) }
            } else {
                item(key = "privacy") {
                    Row(
                        Modifier.studioGlass(palette, StudioCardShape).padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Shield, null, Modifier.size(17.dp), tint = palette.mintInk)
                        Text(stringResource(R.string.home_local_privacy), style = MaterialTheme.typography.labelMedium, color = palette.muted)
                    }
                }
                item(key = "actions") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.home_quick_actions), style = MaterialTheme.typography.titleLarge)
                        homeActions.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { (tool, title) ->
                                    HomeToolCard(tool, stringResource(title), onShortcut, Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                item(key = "onesend-banner") {
                    val launchOneSend = LocalOneSendLauncher.current
                    OneSendBannerCard(
                        onSend = { launchOneSend(emptyList(), false) },
                        onReceive = { launchOneSend(emptyList(), true) },
                    )
                }
                if (recent.isNotEmpty()) item(key = "recent") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.home_recent), style = MaterialTheme.typography.titleMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(recent, key = Document::id) { file ->
                                HomeRecentFile(file, onOpen, Modifier.widthIn(min = 128.dp, max = 210.dp))
                            }
                        }
                    }
                }
                if (pinned.isNotEmpty()) item(key = "pinned") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.home_pinned), style = MaterialTheme.typography.titleMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(pinned, key = PdfTool::name) { tool ->
                                HomeToolCard(tool, toolTitle(tool), onShortcut, Modifier.width(142.dp))
                            }
                        }
                    }
                }
                item(key = "personal") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.home_personal), style = MaterialTheme.typography.titleMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item { HomePersonalShortcut(Icons.Outlined.EditNote, R.string.home_notes) { onShortcut("notes") } }
                            item { HomePersonalShortcut(Icons.Outlined.NotificationsNone, R.string.home_reminders) { onShortcut("reminders") } }
                            item { HomePersonalShortcut(Icons.Outlined.BookmarkBorder, R.string.feature_bookmark) { onShortcut(HomeShortcut.Bookmarks.id) } }
                            item { HomePersonalShortcut(Icons.Outlined.Lock, R.string.home_private) { onShortcut("private") } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TextButtonBrowseFiles(onBrowse: () -> Unit) {
    StudioFilter(false, onBrowse, stringResource(R.string.home_browse_files), studioPalette().indigo)
}

@Composable
private fun HomeToolCard(tool: PdfTool, title: String, open: (String) -> Unit, modifier: Modifier) {
    Column(
        modifier.heightIn(min = 94.dp).studioGlass(studioPalette(), StudioCardShape)
            .clickable(role = Role.Button) { open(toolShortcut(tool)) }.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ToolIcon(tool)
        Text(title, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun HomePersonalShortcut(icon: ImageVector, title: Int, onClick: () -> Unit) =
    HomePersonalShortcut(icon, stringResource(title), onClick)

@Composable
private fun HomePersonalShortcut(icon: ImageVector, title: String, onClick: () -> Unit) {
    Row(
        Modifier.studioGlass(studioPalette(), StudioCardShape)
            .clickable(role = Role.Button, onClick = onClick).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = studioPalette().indigo)
        Text(title, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun HomeRecentFile(file: Document, onOpen: (Document) -> Unit, modifier: Modifier) {
    Row(
        modifier.studioGlass(studioPalette(), StudioCardShape)
            .clickable(role = Role.Button) { onOpen(file) }.padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(typeIcon(file.type)), null, Modifier.size(19.dp), tint = studioPalette().indigo)
        Text(file.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
