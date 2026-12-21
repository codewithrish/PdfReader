package com.codewithrish.pdfreader.ui.screen.onesend

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Pure-Kotlin ISO 18004 QR Code encoder (Byte mode, ECC Level L, Versions 1..4, max 78 bytes).
 * Zero external dependencies and deterministic output suitable for LAN URLs like http://192.168.1.5:45455/s/482913.
 */
object OneSendQrEncoder {
    private data class VersionSpec(val version: Int, val size: Int, val dataBytes: Int, val ecBytes: Int, val align: Int?)

    private val versions = listOf(
        VersionSpec(1, 21, 19, 7, null),
        VersionSpec(2, 25, 34, 10, 18),
        VersionSpec(3, 29, 55, 15, 22),
        VersionSpec(4, 33, 80, 20, 26),
    )

    // Precomputed BCH(15,5) format bits XOR 0x5412 for ECC Level L (01) and Mask 0 (000).
    private const val FORMAT_L_MASK_0 = 0x77C4

    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) gfExp[i] = gfExp[i - 255]
    }

    fun encode(text: String): Array<BooleanArray> {
        val payload = text.encodeToByteArray()
        val spec = versions.firstOrNull { payload.size <= it.dataBytes - 2 } ?: versions.last()
        val usable = payload.copyOf(minOf(payload.size, spec.dataBytes - 2))
        val dataCodewords = buildDataCodewords(usable, spec.dataBytes)
        val ecCodewords = reedSolomon(dataCodewords, spec.ecBytes)
        val allBits = buildList {
            dataCodewords.forEach { cw -> for (b in 7 downTo 0) add((cw ushr b) and 1 == 1) }
            ecCodewords.forEach { cw -> for (b in 7 downTo 0) add((cw ushr b) and 1 == 1) }
        }

        val n = spec.size
        val grid = Array(n) { BooleanArray(n) }
        val reserved = Array(n) { BooleanArray(n) }

        fun setModule(r: Int, c: Int, dark: Boolean, lock: Boolean = true) {
            if (r in 0 until n && c in 0 until n) {
                grid[r][c] = dark
                if (lock) reserved[r][c] = true
            }
        }

        fun placeFinder(top: Int, left: Int) {
            for (r in -1..7) {
                for (c in -1..7) {
                    val inside = r in 0..6 && c in 0..6
                    val dark = inside && (r == 0 || r == 6 || c == 0 || c == 6 || (r in 2..4 && c in 2..4))
                    setModule(top + r, left + c, dark)
                }
            }
        }

        placeFinder(0, 0)
        placeFinder(0, n - 7)
        placeFinder(n - 7, 0)

        // Timing patterns
        for (i in 8 until n - 8) {
            val dark = i % 2 == 0
            setModule(6, i, dark)
            setModule(i, 6, dark)
        }

        // Alignment pattern (Versions 2..4)
        spec.align?.let { center ->
            for (dr in -2..2) {
                for (dc in -2..2) {
                    val dark = maxOf(kotlin.math.abs(dr), kotlin.math.abs(dc)) != 1
                    setModule(center + dr, center + dc, dark)
                }
            }
        }

        // Dark module
        setModule(4 * spec.version + 9, 8, true)

        // Reserve format areas
        for (i in 0..8) {
            if (i != 6) {
                reserved[8][i] = true
                reserved[i][8] = true
            }
        }
        for (i in 0..7) {
            reserved[8][n - 1 - i] = true
            reserved[n - 1 - i][8] = true
        }

        // Zig-zag data placement with Mask 0 ((r + c) % 2 == 0)
        var bitIndex = 0
        var col = n - 1
        var upward = true
        while (col > 0) {
            if (col == 6) col--
            for (step in 0 until n) {
                val r = if (upward) n - 1 - step else step
                for (dx in 0..1) {
                    val c = col - dx
                    if (!reserved[r][c]) {
                        val raw = if (bitIndex < allBits.size) allBits[bitIndex++] else false
                        grid[r][c] = if ((r + c) % 2 == 0) !raw else raw
                    }
                }
            }
            col -= 2
            upward = !upward
        }

        // Write format information bits (ECC L + Mask 0)
        for (i in 0..14) {
            val dark = ((FORMAT_L_MASK_0 ushr i) and 1) == 1
            // First copy around top-left finder
            when {
                i < 6 -> grid[i][8] = dark
                i < 8 -> grid[i + 1][8] = dark
                i == 8 -> grid[8][7] = dark
                else -> grid[8][14 - i] = dark
            }
            // Second copy split across bottom-left and top-right
            if (i < 8) grid[8][n - 1 - i] = dark
            else grid[n - 15 + i][8] = dark
        }

        return grid
    }

    private fun buildDataCodewords(bytes: ByteArray, capacity: Int): IntArray {
        val bits = ArrayList<Boolean>(capacity * 8)
        fun push(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits.add(((value ushr i) and 1) == 1)
        }
        push(0b0100, 4) // Byte mode indicator
        push(bytes.size, 8) // Byte count (Version 1..9)
        for (b in bytes) push(b.toInt() and 0xFF, 8)
        repeat(minOf(4, capacity * 8 - bits.size)) { bits.add(false) }
        while (bits.size % 8 != 0) bits.add(false)

        val out = IntArray(capacity)
        var idx = 0
        for (i in 0 until bits.size step 8) {
            var v = 0
            for (j in 0..7) v = (v shl 1) or if (bits[i + j]) 1 else 0
            out[idx++] = v
        }
        var pad = 0
        while (idx < capacity) {
            out[idx++] = if (pad % 2 == 0) 0xEC else 0x11
            pad++
        }
        return out
    }

    private fun gfMul(a: Int, b: Int): Int =
        if (a == 0 || b == 0) 0 else gfExp[gfLog[a] + gfLog[b]]

    private fun rsGenerator(degree: Int): IntArray {
        var gen = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(gen.size + 1)
            for (j in gen.indices) {
                next[j] = next[j] xor gen[j]
                next[j + 1] = next[j + 1] xor gfMul(gen[j], gfExp[i])
            }
            gen = next
        }
        return gen
    }

    private fun reedSolomon(data: IntArray, ecLen: Int): IntArray {
        val gen = rsGenerator(ecLen)
        val rem = IntArray(ecLen)
        for (b in data) {
            val factor = b xor rem[0]
            System.arraycopy(rem, 1, rem, 0, ecLen - 1)
            rem[ecLen - 1] = 0
            for (j in 0 until ecLen) {
                rem[j] = rem[j] xor gfMul(gen[j + 1], factor)
            }
        }
        return rem
    }
}

@Composable
internal fun OneSendQrCode(
    content: String,
    size: Dp = 118.dp,
    modifier: Modifier = Modifier,
) {
    val matrix = remember(content) { OneSendQrEncoder.encode(content) }
    Canvas(
        modifier = modifier
            .background(Color.White, RoundedCornerShape(12.dp))
            .padding(8.dp)
            .size(size),
    ) {
        val count = matrix.size
        val cell = this.size.width / count
        for (r in 0 until count) {
            for (c in 0 until count) {
                if (matrix[r][c]) {
                    drawRect(
                        color = Color(0xFF0B1226),
                        topLeft = Offset(c * cell, r * cell),
                        size = Size(cell + 0.5f, cell + 0.5f),
                    )
                }
            }
        }
    }
}
