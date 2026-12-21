package com.codewithrish.pdfreader.multiplatform

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class OneSendMode {
    NEARBY,
    QR_CODE,
    CODE,
    FAR,
}

@Serializable
enum class OneSendVisibility {
    EVERYONE,
    TRUSTED_ONLY,
    OFF,
}

@Serializable
enum class OneSendRoute {
    LIBRARY,
    GALLERY,
    TEXT,
}

@Serializable
data class OneSendDevice(
    val id: String,
    val name: String,
    val os: String,
    val host: String,
    val port: Int,
    val initials: String = defaultInitials(os),
    val trusted: Boolean = false,
) {
    val endpoint: String get() = "http://$host:$port"
}

@Serializable
data class OneSendFileMeta(
    val id: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sha256Hex: String = "",
)

@Serializable
data class OneSendOffer(
    val transferId: String,
    val senderId: String,
    val senderName: String,
    val senderOs: String,
    val files: List<OneSendFileMeta> = emptyList(),
    val textSnippet: String? = null,
    val pin: String? = null,
    val createdAtMs: Long = 0L,
) {
    val totalBytes: Long get() = files.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    val summaryTitle: String
        get() = when {
            files.size == 1 -> files.first().name
            files.isNotEmpty() -> "${files.first().name} +${files.size - 1}"
            !textSnippet.isNullOrBlank() -> "Text note"
            else -> "Transfer"
        }
}

@Serializable
data class OneSendOfferResponse(
    val accepted: Boolean,
    val trusted: Boolean = false,
    val reason: String = "",
    val resumeOffsets: Map<String, Long> = emptyMap(),
)

@Serializable
data class OneSendUploadAck(
    val fileId: String,
    val receivedBytes: Long,
    val completed: Boolean,
    val sha256Verified: Boolean,
    val route: String,
)

@Serializable
data class OneSendPairRequest(
    val id: String,
    val name: String,
    val os: String,
    val port: Int,
    val code: String? = null,
)

@Serializable
data class OneSendPairResponse(
    val accepted: Boolean,
    val peer: OneSendDevice? = null,
    val session: String = "",
    val reason: String = "",
)

data class OneSendPairAddress(val host: String, val port: Int, val code: String)

@Serializable
data class OneSendTrustState(
    val deviceIds: Set<String> = emptySet(),
    val visibility: OneSendVisibility = OneSendVisibility.EVERYONE,
)

object OneSendProtocol {
    const val SERVICE_TYPE = "_onesend._tcp."
    const val SERVICE_TYPE_APPLE = "_onesend._tcp"
    const val DEFAULT_PORT = 45455
    const val PROTOCOL_VERSION = "2"
    const val MAX_CONTROL_BYTES = 256 * 1024
    const val PAIRING_TIMEOUT_MS = 45_000L
    const val CHUNK_SIZE_BYTES = 64 * 1024

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeOffer(offer: OneSendOffer): String = json.encodeToString(offer)
    fun decodeOffer(raw: String): OneSendOffer = json.decodeFromString(raw)

    fun encodeOfferResponse(response: OneSendOfferResponse): String = json.encodeToString(response)
    fun decodeOfferResponse(raw: String): OneSendOfferResponse = json.decodeFromString(raw)

    fun encodeUploadAck(ack: OneSendUploadAck): String = json.encodeToString(ack)
    fun decodeUploadAck(raw: String): OneSendUploadAck = json.decodeFromString(raw)

    fun parseOffer(raw: String): OneSendOffer? = runCatching { decodeOffer(raw) }.getOrNull()
    fun parseOfferResponse(raw: String): OneSendOfferResponse? = runCatching { decodeOfferResponse(raw) }.getOrNull()
    fun parseUploadAck(raw: String): OneSendUploadAck? = runCatching { decodeUploadAck(raw) }.getOrNull()

    fun encodePairRequest(request: OneSendPairRequest): String = json.encodeToString(request)
    fun parsePairRequest(raw: String): OneSendPairRequest? = runCatching {
        json.decodeFromString<OneSendPairRequest>(raw)
    }.getOrNull()?.takeIf {
        isWireId(it.id) && it.name.isNotBlank() && it.name.length <= 80 &&
            it.os.length in 1..24 && it.port in 1..65535 && (it.code == null || isPairCode(it.code))
    }

    fun encodePairResponse(response: OneSendPairResponse): String = json.encodeToString(response)
    fun parsePairResponse(raw: String): OneSendPairResponse? = runCatching {
        json.decodeFromString<OneSendPairResponse>(raw)
    }.getOrNull()?.takeIf {
        !it.accepted || (it.peer?.let { peer -> isWireId(peer.id) && peer.port in 1..65535 } == true && isWireId(it.session))
    }

    fun isWireId(value: String): Boolean = value.length in 1..80 &&
        value.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' || it == '_' }

    fun isPairCode(value: String): Boolean = value.length == 6 && value.all { it in '0'..'9' }

    fun isLocalIPv4(value: String): Boolean {
        val parts = value.split('.')
        if (parts.size != 4 || parts.any { it.isEmpty() || it.length > 3 || it.any { char -> char !in '0'..'9' } }) return false
        val bytes = parts.map { it.toInt() }
        if (bytes.any { it !in 0..255 } || parts.any { it.length > 1 && it.startsWith('0') }) return false
        return bytes[0] == 10 || bytes[0] == 172 && bytes[1] in 16..31 ||
            bytes[0] == 192 && bytes[1] == 168 || bytes[0] == 169 && bytes[1] == 254
    }

    fun pairingQr(host: String, port: Int, code: String): String =
        if (isLocalIPv4(host) && port in 1..65535 && isPairCode(code)) "oneapp://onesend/$host/$port/$code" else ""

    fun parsePairingQr(raw: String): OneSendPairAddress? {
        val prefix = "oneapp://onesend/"
        val value = raw.trim()
        if (!value.startsWith(prefix) || value.length > 80) return null
        val fields = value.removePrefix(prefix).split('/')
        if (fields.size != 3) return null
        val (host, portText, code) = fields
        val port = portText.toIntOrNull() ?: return null
        return if (pairingQr(host, port, code) == value) OneSendPairAddress(host, port, code) else null
    }

    fun isValidOffer(offer: OneSendOffer): Boolean =
        isWireId(offer.transferId) && isWireId(offer.senderId) && offer.senderName.length in 1..80 &&
            offer.files.size <= 100 && offer.files.map { it.id }.toSet().size == offer.files.size &&
            offer.files.all { file ->
                isWireId(file.id) && file.sizeBytes >= 0 && file.name.length in 1..140 &&
                    file.mimeType.length in 1..120 && file.sha256Hex.length == 64 &&
                    file.sha256Hex.all { it in '0'..'9' || it in 'a'..'f' }
            } && (offer.textSnippet?.length ?: 0) <= 16_384 && (offer.files.isNotEmpty() || !offer.textSnippet.isNullOrBlank())

    fun encodeTrustState(state: OneSendTrustState): String = json.encodeToString(state)
    fun decodeTrustState(raw: String): OneSendTrustState =
        runCatching { json.decodeFromString<OneSendTrustState>(raw) }.getOrElse { OneSendTrustState() }

    fun classifyRoute(fileName: String, mimeType: String, isTextOnly: Boolean = false): OneSendRoute {
        if (isTextOnly) return OneSendRoute.TEXT
        val lowerMime = mimeType.lowercase()
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when {
            lowerMime.startsWith("image/") || lowerMime.startsWith("video/") -> OneSendRoute.GALLERY
            ext in setOf("jpg", "jpeg", "png", "webp", "heic", "gif", "mp4", "mov", "mkv", "webm") -> OneSendRoute.GALLERY
            else -> OneSendRoute.LIBRARY
        }
    }

    fun sanitizeFileName(raw: String): String {
        val base = raw.replace('\\', '/').substringAfterLast('/')
            .replace(Regex("[\\u0000-\\u001F<>:\"|?*]"), "_")
            .trim()
            .trim('.')
        return if (base.isEmpty()) "onesend-file" else base.take(140)
    }

    fun formatPin(raw: String): String {
        val digits = raw.filter(Char::isDigit).take(6)
        return if (digits.length == 6) "${digits.substring(0, 3)} ${digits.substring(3, 6)}" else digits
    }

    fun formatBytes(bytes: Long): String {
        val value = bytes.coerceAtLeast(0L).toDouble()
        return when {
            value >= 1_000_000_000.0 -> "${oneDecimal(value / 1_000_000_000.0)} GB"
            value >= 1_000_000.0 -> "${oneDecimal(value / 1_000_000.0)} MB"
            value >= 1_000.0 -> "${(value / 1_000.0).toInt()} KB"
            else -> "${bytes.coerceAtLeast(0L)} B"
        }
    }

    fun formatSpeedAndEta(transferredBytes: Long, totalBytes: Long, bytesPerSecond: Double): String {
        val ratio = "${formatBytes(transferredBytes)} / ${formatBytes(totalBytes)}"
        if (bytesPerSecond <= 1.0) return ratio
        val remaining = (totalBytes - transferredBytes).coerceAtLeast(0L)
        val etaSec = (remaining / bytesPerSecond).toLong().coerceAtLeast(0L)
        val etaText = when {
            etaSec >= 60 -> "${etaSec / 60} min left"
            else -> "$etaSec sec left"
        }
        return "$ratio · ${formatBytes(bytesPerSecond.toLong())}/s · $etaText"
    }

    fun computeResumeOffset(existingPartBytes: Long, expectedTotalBytes: Long): Long {
        if (existingPartBytes <= 0L || expectedTotalBytes <= 0L) return 0L
        return if (existingPartBytes < expectedTotalBytes) existingPartBytes else 0L
    }

    fun parseRangeStart(headerValue: String?, totalBytes: Long): Long {
        if (headerValue.isNullOrBlank() || totalBytes <= 0L) return 0L
        val match = Regex("bytes=(\\d+)-").find(headerValue.trim()) ?: return 0L
        val parsed = match.groupValues[1].toLongOrNull() ?: return 0L
        return if (parsed in 0L until totalBytes) parsed else 0L
    }

    fun browserShareUrl(host: String, port: Int, pin: String): String =
        "http://$host:$port/s/${pin.filter(Char::isDigit)}"

    fun browserShareHtml(
        deviceName: String,
        pin: String,
        files: List<OneSendFileMeta>,
        textSnippet: String? = null,
    ): String {
        val cleanPin = pin.filter(Char::isDigit)
        val safeName = escapeHtml(deviceName)
        val rows = files.mapIndexed { idx, file ->
            val safeFile = escapeHtml(file.name)
            val size = escapeHtml(formatBytes(file.sizeBytes))
            """<a class="file" href="/api/download/$cleanPin/$idx"><div><strong>$safeFile</strong><span>$size</span></div><em>Download</em></a>"""
        }.joinToString("\n")
        val textBlock = if (!textSnippet.isNullOrBlank()) {
            """<div class="card"><h3>Shared text</h3><pre>${escapeHtml(textSnippet)}</pre></div>"""
        } else ""
        val fileBlock = if (rows.isNotEmpty()) {
            """<div class="card"><h3>Files from $safeName</h3>$rows</div>"""
        } else """<div class="card"><h3>Connected to $safeName</h3><p class="muted">No files queued yet. You can send a file back below.</p></div>"""
        return """<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>OneSend · $safeName</title>
<style>
:root{color-scheme:dark;font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",sans-serif}
body{margin:0;min-height:100vh;background:linear-gradient(160deg,#0B1226,#141E3A);color:#F8FAFC;padding:20px;display:flex;justify-content:center}
main{width:100%;max-width:460px}
.brand{display:flex;align-items:center;gap:12px;margin-bottom:18px}
.orb{width:42px;height:42px;border-radius:999px;background:#FABF24;color:#14141E;font-weight:800;display:grid;place-items:center;font-size:20px;box-shadow:0 0 24px rgba(250,191,36,.35)}
.card{background:rgba(24,34,64,.82);border:1px solid rgba(148,163,184,.2);border-radius:18px;padding:16px;margin-bottom:14px;backdrop-filter:blur(12px)}
h1{font-size:22px;margin:0}h3{margin:0 0 12px;font-size:15px}
.sub,.muted{color:#94A3B8;font-size:13px;margin:2px 0 0}
.file{display:flex;justify-content:space-between;align-items:center;text-decoration:none;color:inherit;padding:12px;border-radius:12px;background:rgba(15,23,42,.55);margin-bottom:8px;border:1px solid rgba(45,212,191,.22)}
.file span{display:block;color:#94A3B8;font-size:12px;margin-top:2px}
.file em{font-style:normal;background:#2DD4BF;color:#0B1226;font-weight:700;padding:6px 12px;border-radius:999px;font-size:12px}
pre{white-space:pre-wrap;word-break:break-word;margin:0;background:rgba(15,23,42,.55);padding:12px;border-radius:12px;font-size:13px}
input[type=file]{width:100%;margin-bottom:10px;color:#CBD5E1}
button{width:100%;background:#FABF24;color:#14141E;border:0;border-radius:14px;padding:13px;font-weight:700;font-size:14px;cursor:pointer}
</style></head><body><main>
<div class="brand"><div class="orb">1</div><div><h1>OneSend</h1><p class="sub">Local Wi-Fi · No internet · Code ${formatPin(cleanPin)}</p></div></div>
$fileBlock
$textBlock
<div class="card"><h3>Send a file to $safeName</h3>
<form id="up"><input id="f" type="file" required><button type="submit">Send to OneApp</button></form>
<p id="st" class="muted"></p></div>
</main><script>
document.getElementById('up').addEventListener('submit',async(e)=>{e.preventDefault();const f=document.getElementById('f').files[0];const st=document.getElementById('st');if(!f)return;st.textContent='Sending...';try{const tid='web-'+Date.now();const offer=await fetch('/api/offer',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({transferId:tid,senderId:'browser-$cleanPin',senderName:'Browser',senderOs:'Web',pin:'$cleanPin',files:[{id:'f0',name:f.name,mimeType:f.type||'application/octet-stream',sizeBytes:f.size}]})}).then(r=>r.json());if(!offer.accepted){st.textContent='Declined on device.';return;}const up=await fetch('/api/upload/'+encodeURIComponent(tid)+'/f0?pin=$cleanPin&name='+encodeURIComponent(f.name)+'&size='+f.size+'&mime='+encodeURIComponent(f.type||'application/octet-stream'),{method:'PUT',body:f});st.textContent=up.ok?'Sent! Saved in OneApp.':'Upload failed.';}catch(err){st.textContent='Transfer error.';}});
</script></body></html>"""
    }

    private fun escapeHtml(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }

    private fun oneDecimal(value: Double): String {
        val tenths = (value * 10.0).toInt()
        return "${tenths / 10}.${tenths % 10}"
    }
}

fun defaultInitials(os: String): String {
    val lower = os.lowercase()
    return when {
        "iphone" in lower || "ipad" in lower || "ios" in lower -> "iP"
        "android" in lower -> "An"
        "mac" in lower -> "Mc"
        "win" in lower || "linux" in lower || "pc" in lower || "desk" in lower -> "PC"
        "web" in lower || "browser" in lower -> "Wb"
        else -> os.take(2).ifEmpty { "Dv" }
    }
}
