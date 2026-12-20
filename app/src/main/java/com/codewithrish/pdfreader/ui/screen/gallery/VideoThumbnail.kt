package com.codewithrish.pdfreader.ui.screen.gallery

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val videoThumbnails = Dispatchers.IO.limitedParallelism(2)
private val videoThumbnailCache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
}

@Composable
internal fun VideoThumbnail(uri: Uri?, modified: Long, name: String?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val key = "$uri:$modified"
    val bitmap by produceState<Bitmap?>(videoThumbnailCache.get(key), key) {
        value = videoThumbnailCache.get(key)
        if (uri != null && value == null) value = withContext(videoThumbnails) {
            val platformThumbnail = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content") {
                runCatching { context.contentResolver.loadThumbnail(uri, Size(320, 320), null) }.getOrNull()
            } else null
            val thumbnail = platformThumbnail ?: runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 420
                        val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 420
                        val factor = minOf(1f, 420f / maxOf(width, height).coerceAtLeast(1))
                        retriever.getScaledFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            (width * factor).roundToInt().coerceAtLeast(1), (height * factor).roundToInt().coerceAtLeast(1))

                    } else retriever.frameAtTime
                } finally {
                    retriever.release()
                }
            }.getOrNull()
            thumbnail?.also { videoThumbnailCache.put(key, it) }
        }
    }
    Box(modifier.then(if (name != null) Modifier.semantics { contentDescription = name } else Modifier)) {
        bitmap?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}
