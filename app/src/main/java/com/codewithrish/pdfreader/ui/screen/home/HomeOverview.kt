package com.codewithrish.pdfreader.ui.screen.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.ui.screen.tools.ToolIcon
import com.codewithrish.pdfreader.ui.theme.StudioCardShape
import com.codewithrish.pdfreader.ui.theme.studioGlass
import com.codewithrish.pdfreader.ui.theme.studioPalette

@Composable
internal fun HomeOverview(
    usage: HomeUsage,
    documents: List<Document>,
    onOpen: (Document) -> Unit,
    onShortcut: (String) -> Unit,
) {
    val palette = studioPalette()
    val recent = remember(usage.recent, documents) {
        val files = documents.associateBy(Document::id)
        usage.recent.mapNotNull(files::get)
    }
    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (usage.actions.isEmpty()) "Quick access" else "Your shortcuts", style = MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            items(usage.shortcuts(), key = { it }) { id ->
                val shortcut = HomeShortcut.entries.firstOrNull { it.id == id }
                val tool = PdfTool.entries.firstOrNull { toolShortcut(it) == id }
                Column(
                    Modifier.width(118.dp).heightIn(min = 88.dp).studioGlass(palette, StudioCardShape)
                        .clickable(role = Role.Button) { onShortcut(id) }.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    when (shortcut) {
                        HomeShortcut.Gallery -> Icon(Icons.Outlined.PhotoLibrary, null, tint = palette.roseInk)
                        HomeShortcut.Bookmarks -> Icon(Icons.Outlined.BookmarkBorder, null, tint = palette.amberInk)
                        HomeShortcut.Tools -> Icon(Icons.Outlined.GridView, null, tint = palette.mintInk)
                        null -> if (tool != null) ToolIcon(tool)
                    }
                    Text(shortcut?.label ?: tool?.label.orEmpty(), style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (recent.isNotEmpty()) {
            Text("Recently opened", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 3.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(recent, key = Document::id) { file ->
                    Row(
                        Modifier.widthIn(min = 128.dp, max = 210.dp).studioGlass(palette, StudioCardShape)
                            .clickable(role = Role.Button) { onOpen(file) }.padding(11.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(typeIcon(file.type)), null, Modifier.size(19.dp), tint = palette.indigo)
                        Text(file.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
