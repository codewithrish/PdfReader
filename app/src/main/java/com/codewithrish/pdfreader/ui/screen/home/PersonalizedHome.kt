package com.codewithrish.pdfreader.ui.screen.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.ui.screen.tools.ToolIcon
import com.codewithrish.pdfreader.core.ui.TrackScreenViewEvent
import com.codewithrish.pdfreader.ui.LocalDashboardDockClearance
import com.codewithrish.pdfreader.ui.theme.StudioPanel
import com.codewithrish.pdfreader.ui.theme.studioPalette

@Composable
internal fun PersonalizedHome(
    usage: HomeUsage,
    recents: List<Document>,
    onBrowse: () -> Unit,
    onOpen: (Document) -> Unit,
    onShortcut: (String) -> Unit,
) {
    TrackScreenViewEvent("home")
    val firstUse = usage.actions.isEmpty() && usage.recent.isEmpty()
    val palette = studioPalette()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 20.dp + LocalDashboardDockClearance.current),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "workspace") {
            StudioPanel(modifier = Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (firstUse) {
                        Image(
                            painterResource(R.drawable.illustration_workspace), null,
                            Modifier.fillMaxWidth().height(152.dp).align(Alignment.CenterHorizontally),
                        )
                    }
                    Text(
                        stringResource(if (firstUse) R.string.welcome_one_app else R.string.home_workspace),
                        style = MaterialTheme.typography.headlineMedium, color = palette.ink,
                    )
                    Text(
                        stringResource(if (firstUse) R.string.home_welcome_details else R.string.home_library_details),
                        color = palette.muted, style = MaterialTheme.typography.bodyMedium,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onBrowse) {
                            Text(stringResource(R.string.home_browse_files))
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(18.dp))
                        }
                        OutlinedButton(onClick = { onShortcut("notes") }) {
                            Icon(Icons.Outlined.EditNote, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.home_notes))
                        }
                        OutlinedButton(onClick = { onShortcut("reminders") }) {
                            Icon(Icons.Outlined.NotificationsNone, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.home_reminders))
                        }
                    }
                }
            }
        }
        item(key = "shortcuts") { HomeOverview(usage, recents, onOpen, onShortcut) }
        item(key = "guide") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.home_guide), style = MaterialTheme.typography.titleMedium)
                StudioPanel {
                    Column {
                        HomeGuideRow(PdfTool.JPG, R.string.home_guide_images_title, R.string.home_guide_images_detail, onShortcut)
                        HorizontalDivider(color = palette.line, modifier = Modifier.padding(horizontal = 14.dp))
                        HomeGuideRow(PdfTool.IMAGE, R.string.home_guide_photos_title, R.string.home_guide_photos_detail, onShortcut)
                        HorizontalDivider(color = palette.line, modifier = Modifier.padding(horizontal = 14.dp))
                        HomeGuideRow(PdfTool.COMPRESS, R.string.home_guide_compress_title, R.string.home_guide_compress_detail, onShortcut)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeGuideRow(tool: PdfTool, title: Int, detail: Int, onShortcut: (String) -> Unit) {
    val palette = studioPalette()
    Row(
        Modifier.fillMaxWidth()
            .clickable(role = Role.Button) { onShortcut(toolShortcut(tool)) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToolIcon(tool)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(detail), style = MaterialTheme.typography.bodySmall, color = palette.muted)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = palette.muted)
    }
}
