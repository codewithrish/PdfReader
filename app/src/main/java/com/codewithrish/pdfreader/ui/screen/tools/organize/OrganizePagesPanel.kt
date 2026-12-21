package com.codewithrish.pdfreader.ui.screen.tools.organize

import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.analytics.NonFatal
import com.codewithrish.pdfreader.core.pdf.PdfPageEdit
import com.codewithrish.pdfreader.core.pdf.PdfPageOrganization
import com.codewithrish.pdfreader.core.pdf.PdfToolProcessor
import com.codewithrish.pdfreader.ui.theme.StudioPanel
import com.codewithrish.pdfreader.ui.theme.studioPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

@Composable
internal fun OrganizePagesPanel(
    source: Uri,
    password: String,
    pageCount: Int,
    selection: PdfPageOrganization?,
    enabled: Boolean,
    onChange: (PdfPageOrganization) -> Unit,
) {
    val initial = remember(pageCount) { PdfPageOrganization.fromPageCount(pageCount) }
    val organization = selection ?: initial
    var focusedPage by rememberSaveable(source.toString()) {
        mutableIntStateOf(organization.pages.firstOrNull()?.sourceIndex ?: -1)
    }
    val focusedIndex = organization.pages.indexOfFirst { it.sourceIndex == focusedPage }
    val thumbnails = rememberLazyListState()
    val context = LocalContext.current
    val processor = remember(context) { PdfToolProcessor(context.applicationContext) }
    val cache = remember(source, password) { LruCache<Int, Result<Bitmap>>(24) }
    val previewSlots = remember { Semaphore(2) }

    LaunchedEffect(source, pageCount, enabled) {
        if (enabled && selection == null && pageCount > 0) onChange(initial)
    }
    LaunchedEffect(focusedIndex, organization.pages.size) {
        if (!organization.extractMode && focusedIndex >= 0 &&
            thumbnails.layoutInfo.visibleItemsInfo.none { it.index == focusedIndex }
        ) {
            thumbnails.scrollToItem(focusedIndex)
        }
    }

    StudioPanel {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = !organization.extractMode,
                    enabled = enabled,
                    onClick = { onChange(organization.copy(extractMode = false)) },
                    label = { Text(stringResource(R.string.organize_keep_pages)) },
                )
                FilterChip(
                    selected = organization.extractMode,
                    enabled = enabled,
                    onClick = { onChange(organization.copy(extractMode = true)) },
                    label = { Text(stringResource(R.string.organize_extract_pages)) },
                )
                TextButton(
                    enabled = enabled && organization != initial,
                    onClick = {
                        focusedPage = initial.pages.first().sourceIndex
                        onChange(initial)
                    },
                ) { Text(stringResource(R.string.organize_reset)) }
            }
            Text(
                stringResource(if (organization.extractMode) R.string.organize_extract_hint else R.string.organize_edit_hint),
                style = MaterialTheme.typography.bodySmall,
                color = studioPalette().muted,
            )
            LazyRow(state = thumbnails, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(organization.pages, key = PdfPageEdit::sourceIndex) { page ->
                    val preview by produceState<Result<Bitmap>?>(cache.get(page.sourceIndex), cache, page.sourceIndex) {
                        value = previewSlots.withPermit {
                            cache.get(page.sourceIndex) ?: try {
                                Result.success(processor.preview(source, password, page.sourceIndex, maxSidePx = 260f))
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                NonFatal.report("organize_page_thumbnail", error)
                                Result.failure(error)
                            }.also { cache.put(page.sourceIndex, it) }
                        }
                    }
                    OrganizeThumbnail(
                        page = page,
                        preview = preview,
                        enabled = enabled,
                        focused = if (organization.extractMode) {
                            page.sourceIndex in organization.extractedIndices
                        } else {
                            page.sourceIndex == focusedPage
                        },
                        extractMode = organization.extractMode,
                        onClick = {
                            if (organization.extractMode) onChange(organization.toggleExtracted(page.sourceIndex))
                            else focusedPage = page.sourceIndex
                        },
                    )
                }
            }
            if (!organization.extractMode && focusedIndex >= 0) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    IconButton(
                        enabled = enabled && focusedIndex > 0,
                        onClick = { onChange(organization.move(focusedIndex, focusedIndex - 1)) },
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.organize_move_earlier))
                    }
                    IconButton(
                        enabled = enabled && focusedIndex < organization.pages.lastIndex,
                        onClick = { onChange(organization.move(focusedIndex, focusedIndex + 1)) },
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowForward, stringResource(R.string.organize_move_later))
                    }
                    IconButton(enabled = enabled, onClick = { onChange(organization.rotate(focusedPage)) }) {
                        Icon(Icons.Outlined.RotateRight, stringResource(R.string.organize_rotate_page))
                    }
                    IconButton(
                        enabled = enabled && organization.pages.size > 1,
                        onClick = {
                            val remaining = organization.remove(focusedPage)
                            focusedPage = remaining.pages[focusedIndex.coerceAtMost(remaining.pages.lastIndex)].sourceIndex
                            onChange(remaining)
                        },
                    ) {
                        Icon(Icons.Outlined.Delete, stringResource(R.string.organize_remove_page))
                    }
                }
            }
            Text(
                stringResource(R.string.organize_output_page_count, organization.outputPages.size, pageCount),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
private fun OrganizeThumbnail(
    page: PdfPageEdit,
    preview: Result<Bitmap>?,
    enabled: Boolean,
    focused: Boolean,
    extractMode: Boolean,
    onClick: () -> Unit,
) {
    val palette = studioPalette()
    val shape = RoundedCornerShape(12.dp)
    val selector = if (extractMode) {
        Modifier.toggleable(focused, enabled = enabled, role = Role.Checkbox, onValueChange = { onClick() })
    } else {
        Modifier.selectable(focused, enabled = enabled, role = Role.Button, onClick = onClick)
    }
    Column(
        modifier = Modifier.width(104.dp).clip(shape).then(selector)
            .background(palette.card)
            .border(if (focused) 2.dp else 1.dp, if (focused) palette.violetInk else palette.line, shape)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
            val bitmap = preview?.getOrNull()
            when {
                bitmap != null -> Image(
                    bitmap.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.size(80.dp).graphicsLayer { rotationZ = page.rotationDegrees.toFloat() },
                )
                preview == null -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                else -> Icon(Icons.Outlined.InsertDriveFile, contentDescription = null, tint = palette.muted)
            }
            if (extractMode && focused) {
                Icon(
                    Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.align(Alignment.TopEnd),
                    tint = palette.violetInk,
                )
            }
        }
        Text(stringResource(R.string.organize_source_page, page.sourceIndex + 1), style = MaterialTheme.typography.labelMedium)
    }
}
