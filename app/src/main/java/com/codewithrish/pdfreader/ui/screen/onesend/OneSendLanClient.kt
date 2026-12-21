package com.codewithrish.pdfreader.ui.screen.onesend

import com.codewithrish.pdfreader.multiplatform.OneSendProtocol
import java.io.BufferedInputStream
import java.io.EOFException
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

private const val headerLimit = 16 * 1024

internal data class OneSendLanResponse(val status: Int, val body: String)

/** OneSend's local HTTP transport. The client only opens private-address LAN connections. */
internal fun requestOneSend(
    host: String,
    port: Int,
    method: String,
    path: String,
    body: ByteArray,
    length: Int = body.size,
    session: String? = null,
    timeoutMs: Int = 30_000,
): OneSendLanResponse {
    require(OneSendProtocol.isLocalIPv4(host) && port in 1..65535)
    require(length in 0..body.size)
    Socket().use { socket ->
        socket.connect(InetSocketAddress(host, port), 8_000)
        socket.soTimeout = timeoutMs
        val output = socket.getOutputStream()
        val header = buildString {
            append("$method $path HTTP/1.1\r\nHost: $host:$port\r\nConnection: close\r\n")
            append("Content-Length: $length\r\n")
            if (session != null) append("X-OneSend-Session: $session\r\n")
            append("\r\n")
        }
        output.write(header.encodeToByteArray())
        output.write(body, 0, length)
        output.flush()
        val input = BufferedInputStream(socket.getInputStream())
        val lines = input.readOneSendHeaders()
        val status = lines.firstOrNull()?.split(' ')?.getOrNull(1)?.toIntOrNull()
            ?: throw IOException("The nearby device returned an invalid response.")
        val contentLength = lines.firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
            ?.substringAfter(':')?.trim()?.toIntOrNull()
            ?.takeIf { it in 0..OneSendProtocol.MAX_CONTROL_BYTES }
            ?: throw IOException("The nearby device returned an invalid response size.")
        return OneSendLanResponse(status, input.readOneSendBody(contentLength).decodeToString())
    }
}

internal fun BufferedInputStream.readOneSendHeaders(): List<String> {
    val bytes = java.io.ByteArrayOutputStream()
    val end = "\r\n\r\n".encodeToByteArray()
    var matched = 0
    while (bytes.size() < headerLimit) {
        val value = read()
        if (value < 0) throw EOFException()
        bytes.write(value)
        matched = if (value.toByte() == end[matched]) matched + 1 else if (value.toByte() == end[0]) 1 else 0
        if (matched == end.size) return bytes.toString(Charsets.UTF_8.name()).dropLast(4).split("\r\n")
    }
    throw IOException("The nearby device returned an invalid message.")
}

internal fun BufferedInputStream.readOneSendBody(length: Int): ByteArray {
    val bytes = ByteArray(length)
    var position = 0
    while (position < length) {
        val read = read(bytes, position, length - position)
        if (read < 0) throw EOFException()
        position += read
    }
    return bytes
}
