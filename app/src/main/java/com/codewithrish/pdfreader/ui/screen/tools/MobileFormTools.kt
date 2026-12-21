package com.codewithrish.pdfreader.ui.screen.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.analytics.NonFatal
import com.codewithrish.pdfreader.core.ui.TrackScreenViewEvent
import com.codewithrish.pdfreader.ui.theme.StudioPanel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private val formSlots = mapOf(
    "photo" to R.string.form_photo,
    "signature" to R.string.form_signature,
    "documents" to R.string.form_documents,
    "completed" to R.string.form_filled,
)
private val formPresets = listOf("SSC", "UPSC", "Bank", "Railway")
private const val maximumFormFileBytes = 50L * 1024 * 1024

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MobileFormSheet(resize: Boolean, onDismiss: () -> Unit, onPackReady: ((File) -> Unit)? = null) {
    TrackScreenViewEvent(if (resize) "photo_signature_resize" else "form_pack")
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { FormDraft(context) }
    val errorText = stringResource(R.string.form_error)
    val invalid = stringResource(R.string.form_invalid)
    var source by remember { mutableStateOf<Uri?>(null) }
    var resized by remember { mutableStateOf<ByteArray?>(null) }
    var signature by rememberSaveable { mutableStateOf(false) }
    var cleanInk by rememberSaveable { mutableStateOf(false) }
    var width by rememberSaveable { mutableStateOf("300") }
    var height by rememberSaveable { mutableStateOf("400") }
    var kb by rememberSaveable { mutableStateOf("50") }
    var slot by rememberSaveable { mutableStateOf("photo") }
    var files by remember { mutableStateOf(emptyMap<String, File>()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun runWork(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IllegalArgumentException) {
                message = invalid
            } catch (error: Exception) {
                NonFatal.report("mobile_form_file", error)
                message = errorText
            } finally {
                busy = false
            }
        }
    }
    LaunchedEffect(store) { files = withContext(Dispatchers.IO) { store.files() } }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) { source = it; resized = null }
    }
    val packPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = slot
        if (uri != null) runWork {
            files = withContext(Dispatchers.IO) {
                val extension = when (context.contentResolver.getType(uri)) {
                    "image/jpeg" -> "jpg"
                    "image/png" -> "png"
                    "application/pdf" -> "pdf"
                    else -> throw IllegalArgumentException()
                }
                requireNotNull(context.contentResolver.openInputStream(uri)).use { store.store(target, extension, it) }
                store.files()
            }
        }
    }
    val saveJpg = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { uri ->
        val content = resized
        if (uri != null && content != null) runWork {
            withContext(Dispatchers.IO) {
                requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(content) }
            }
        }
    }
    val saveZip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) runWork {
            withContext(Dispatchers.IO) {
                requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use(store::writeZip)
            }
        }
    }

    fun applyPreset(index: Int) {
        val size = if (signature) listOf(300 to 100, 350 to 150, 280 to 110, 280 to 120)
            else listOf(300 to 400, 350 to 350, 200 to 230, 320 to 400)
        width = size[index].first.toString()
        height = size[index].second.toString()
        kb = if (signature) listOf(20, 50, 20, 30)[index].toString()
            else listOf(50, 100, 50, 50)[index].toString()
        resized = null
    }

    ModalBottomSheet(onDismissRequest = { if (!busy) onDismiss() }) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding()
                .padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(if (resize) R.string.form_resize else R.string.form_pack), style = MaterialTheme.typography.headlineSmall)
            if (resize) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(!signature, { signature = false; applyPreset(0) }, { Text(stringResource(R.string.form_photo)) })
                    FilterChip(signature, { signature = true; applyPreset(0) }, { Text(stringResource(R.string.form_signature)) })
                }
                Text(stringResource(R.string.form_presets), style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    formPresets.forEachIndexed { index, name ->
                        OutlinedButton(onClick = { applyPreset(index) }, enabled = !busy) { Text(name) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FormNumber(width, R.string.form_width, Modifier.weight(1f), !busy) { width = it; resized = null }
                    FormNumber(height, R.string.form_height, Modifier.weight(1f), !busy) { height = it; resized = null }
                    FormNumber(kb, R.string.tools_custom_kb, Modifier.weight(1f), !busy) { kb = it; resized = null }
                }
                if (signature) {
                    Row {
                        Checkbox(cleanInk, onCheckedChange = { cleanInk = it; resized = null }, enabled = !busy)
                        Text(stringResource(R.string.form_ink), Modifier.padding(top = 12.dp))
                    }
                }
                OutlinedButton(onClick = { imagePicker.launch(arrayOf("image/*")) }, enabled = !busy) {
                    Text(stringResource(R.string.form_pick))
                }
                Button(enabled = source != null && !busy, onClick = {
                    val uri = source ?: return@Button
                    val dimensions = Triple(width.toIntOrNull() ?: 0, height.toIntOrNull() ?: 0, kb.toIntOrNull() ?: 0)
                    runWork {
                        resized = withContext(Dispatchers.IO) {
                            resizeFormImage(context, uri, dimensions.first, dimensions.second, dimensions.third, signature && cleanInk)
                        }
                    }
                }) { Text(stringResource(R.string.form_resize_action)) }
                resized?.let { output ->
                    val preview = remember(output) { BitmapFactory.decodeByteArray(output, 0, output.size)?.asImageBitmap() }
                    preview?.let { Image(it, null, Modifier.fillMaxWidth().heightIn(max = 130.dp)) }
                    Text("${width} × ${height} px · ${output.size} B · JPEG")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = { saveJpg.launch("one-app-resized.jpg") }, enabled = !busy) { Text(stringResource(R.string.form_save)) }
                        OutlinedButton(onClick = {
                            val id = if (signature) "signature" else "photo"
                            runWork {
                                files = withContext(Dispatchers.IO) {
                                    output.inputStream().use { store.store(id, "jpg", it) }
                                    store.files()
                                }
                                onDismiss()
                            }
                        }, enabled = !busy) { Text(stringResource(R.string.form_add_to_pack)) }
                    }
                }
            } else {
                Text(stringResource(R.string.form_pack_hint))
                LinearProgressIndicator(progress = { files.size / 4f }, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.form_pack_progress, files.size), style = MaterialTheme.typography.labelLarge)
                formSlots.forEach { (id, title) ->
                    StudioPanel {
                        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(title))
                                files[id]?.let { Text("${stringResource(R.string.form_ready)} · ${it.length()} B", style = MaterialTheme.typography.bodySmall) }
                            }
                            TextButton(enabled = !busy, onClick = {
                                slot = id
                                packPicker.launch(if (id == "photo" || id == "signature") arrayOf("image/jpeg", "image/png") else arrayOf("application/pdf"))
                            }) { Text(stringResource(R.string.form_pick)) }
                        }
                    }
                }
                Button(onClick = {
                    if (onPackReady == null) {
                        saveZip.launch("one-app-form-pack.zip")
                    } else runWork {
                        val output = withContext(Dispatchers.IO) {
                            val file = File.createTempFile("workflow-form-pack-", ".zip", context.cacheDir)
                            try {
                                file.outputStream().use(store::writeZip)
                                file
                            } catch (error: Exception) {
                                file.delete()
                                throw error
                            }
                        }
                        onPackReady(output)
                    }
                }, enabled = !busy && files.isNotEmpty()) {
                    Text(stringResource(R.string.form_pack_zip))
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun FormNumber(value: String, label: Int, modifier: Modifier, enabled: Boolean, onEdit: (String) -> Unit) {
    OutlinedTextField(
        value, { onEdit(it.filter { c -> c in '0'..'9' }.take(4)) }, modifier,
        enabled = enabled, label = { Text(stringResource(label)) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

internal fun resizeFormImage(context: Context, uri: Uri, width: Int, height: Int, kb: Int, cleanInk: Boolean): ByteArray {
    require(width in 32..2400 && height in 32..2400 && kb in 1..5000)
    val resolver = context.contentResolver
    val bitmap = if (android.os.Build.VERSION.SDK_INT >= 28) {
        android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            val longest = maxOf(info.size.width, info.size.height)
            decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            if (longest > 3000) decoder.setTargetSampleSize((longest + 2999) / 3000)
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        val sample = Integer.highestOneBit(maxOf(1, (longest + 2999) / 3000))
        requireNotNull(resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) })
    }
    val resized = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    try {
        val canvas = Canvas(resized)
        canvas.drawColor(android.graphics.Color.WHITE)
        val ratio = maxOf(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height)
        val x = (width - bitmap.width * ratio) / 2
        val y = (height - bitmap.height * ratio) / 2
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            if (cleanInk) colorFilter = ColorMatrixColorFilter(ColorMatrix().apply {
                setSaturation(0f)
                postConcat(ColorMatrix(floatArrayOf(
                    1.7f, 0f, 0f, 0f, -75f, 0f, 1.7f, 0f, 0f, -75f,
                    0f, 0f, 1.7f, 0f, -75f, 0f, 0f, 0f, 1f, 0f,
                )))
            })
        }
        canvas.drawBitmap(bitmap, null, RectF(x, y, x + bitmap.width * ratio, y + bitmap.height * ratio), paint)
        var low = 5
        var high = 96
        var best: ByteArray? = null
        repeat(7) {
            if (low > high) return@repeat
            val quality = (low + high) / 2
            val bytes = ByteArrayOutputStream().use {
                check(resized.compress(Bitmap.CompressFormat.JPEG, quality, it))
                it.toByteArray()
            }
            if (bytes.size <= kb * 1000) { best = bytes; low = quality + 1 }
            else high = quality - 1
        }
        return requireNotNull(best)
    } finally {
        bitmap.recycle()
        resized.recycle()
    }
}

private class FormDraft(context: Context) {
    private val folder = File(context.filesDir, "form-draft")
    fun files(): Map<String, File> = folder.listFiles().orEmpty().asSequence()
        .filter { file -> file.isFile && file.extension in setOf("jpg", "png", "pdf") && file.nameWithoutExtension in formSlots }
        .associateBy(File::nameWithoutExtension)

    fun store(slot: String, extension: String, input: InputStream) {
        require(slot in formSlots && extension in setOf("jpg", "png", "pdf"))
        check(folder.isDirectory || folder.mkdirs())
        val temporary = File.createTempFile("pending-", ".tmp", folder)
        try {
            temporary.outputStream().use { output ->
                val buffer = ByteArray(8192)
                var total = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= maximumFormFileBytes)
                    output.write(buffer, 0, count)
                }
                require(total > 0)
            }
            val old = files()[slot]
            val target = File(folder, "$slot.$extension")
            java.nio.file.Files.move(temporary.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
            if (old != null && old != target) old.delete()
        } finally {
            temporary.delete()
        }
    }

    fun writeZip(output: java.io.OutputStream) {
        ZipOutputStream(output).use { zip ->
            files().values.forEach { file ->
                zip.putNextEntry(ZipEntry(file.name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }
}
