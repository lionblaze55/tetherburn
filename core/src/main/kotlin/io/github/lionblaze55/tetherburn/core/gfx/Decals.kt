/*
 * The race number and emblem painted on the side of an engine, coloured in from the pictures in
 * resources/decals.gz (made by tools/make-decals.js).
 */
package io.github.lionblaze55.tetherburn.core.gfx

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Look
import io.github.lionblaze55.tetherburn.core.data.Paint
import io.github.lionblaze55.tetherburn.core.util.roundInt
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.util.zip.GZIPInputStream

object Decals {
    const val WIDTH = 256
    const val HEIGHT = 128
    private const val DIGIT = 112
    private const val EMBLEM = 128

    /** How wide each digit of each font is, then every picture one after another. */
    private val widths = FloatArray(40)
    private val pixels: ByteArray = DataInputStream(GZIPInputStream(Decals::class.java.getResourceAsStream("/decals.gz")!!)).use { s -> for (i in widths.indices) widths[i] = s.readFloat(); s.readBytes() }

    /** Red, green, blue and alpha, row by row. */
    fun picture(b: Build): ByteBuffer {
        val out = directBytes(WIDTH * HEIGHT * 4); val rgba = FloatArray(WIDTH * HEIGHT * 4)
        /** Lays colour [c] over what is there, as thick as the picture at [from] says. */
        fun lay(from: Int, w: Int, left: Int, c: Int) {
            for (y in 0 until HEIGHT) for (x in 0 until w) {
                val a = (pixels[from + y * w + x].toInt() and 255) / 255f; val px = left + x; if (a == 0f || px !in 0 until WIDTH) continue
                val i = (y * WIDTH + px) * 4; val old = rgba[i + 3]; val now = a + old * (1 - a)
                for (k in 0 until 3) rgba[i + k] = (((c shr (16 - 8 * k)) and 255) * a + rgba[i + k] * old * (1 - a)) / now
                rgba[i + 3] = now
            }
        }
        // the number, centred on the left half: every outline first, then the digits on top
        val font = Look.FONT.index(b[Look.FONT]) * 10; val digits = b.number.toString().map { font + (it - '0') }
        for ((picture, colour) in listOf(0 to b[Paint.TRIM], 1 to b[Paint.SECOND])) {
            var x = 64f - digits.sumOf { widths[it].toDouble() }.toFloat() / 2
            for (d in digits) { lay((d * 2 + picture) * DIGIT * HEIGHT, DIGIT, roundInt(x + widths[d] / 2.0 - DIGIT / 2), colour); x += widths[d] }
        }
        val emblem = Look.DECAL.index(b[Look.DECAL]) - 1
        if (emblem >= 0) { val at = 80 * DIGIT * HEIGHT + emblem * 2 * EMBLEM * HEIGHT; lay(at, EMBLEM, 128, b[Paint.TRIM]); lay(at + EMBLEM * HEIGHT, EMBLEM, 128, b[Paint.DECAL]) }
        for (i in rgba.indices) out.put(i, (if (i % 4 == 3) rgba[i] * 255 + 0.5f else rgba[i] + 0.5f).toInt().toByte())
        return out
    }
}
