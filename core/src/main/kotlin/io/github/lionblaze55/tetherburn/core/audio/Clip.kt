/*
 * One sound effect being made, sample by sample: layers of falling sines, ringing metal and rock,
 * chopped-up noise and debris. Nothing in the game is a recording.
 */
package io.github.lionblaze55.tetherburn.core.audio

import io.github.lionblaze55.tetherburn.core.util.Rng
import io.github.lionblaze55.tetherburn.core.util.TAU
import io.github.lionblaze55.tetherburn.core.util.round
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/** A way something rings: how high in Hz, how many seconds it takes to fade, and how loud. */
class Ring(val pitch: Double, val fade: Double, val loud: Double)

/** Which side of a filter to keep. */
enum class Keep { LOW, BAND, HIGH }

/** [seconds] of sound at [rate] samples a second. Every step returns the clip, so they chain. Times are in seconds, [g] is loudness. */
class Clip(private val rate: Int, private val seconds: Double, seed: Long) {
    private val n = ceil(rate * seconds).toInt()
    private val b = FloatArray(n)
    private val rng = Rng(seed)
    fun random() = rng.next()
    private fun white() = rng.next() * 2 - 1
    private fun add(i: Int, v: Double) { b[i] = (b[i] + v).toFloat() }

    /** The punch: a sine that falls from [high] to [low]. */
    fun thump(high: Double, low: Double, fade: Double, g: Double, at: Double = 0.0, bend: Double = 0.045): Clip {
        val s = floor(at * rate).toInt(); var turn = 0.0
        for (i in s until n) { val t = (i - s).toDouble() / rate; val e = exp(-t / fade); if (e < 0.0008) break; turn += TAU * (low + (high - low) * exp(-t / bend)) / rate; add(i, sin(turn) * e * g * min(1.0, t * 700)) }
        return this
    }

    /** Adds a separately shaped layer at a set loudness, so punch never drowns crunch. [highpass] and [lowpass] are in Hz. */
    fun layer(g: Double, highpass: Double = 0.0, lowpass: Double = 0.0, drive: Double = 0.0, crush: Int = 0, make: Clip.() -> Unit): Clip {
        val l = Clip(rate, seconds, (1 + rng.next() * 1e9).toLong()); l.make()
        if (drive > 0) l.drive(drive); if (crush > 0) l.crush(crush, 0.45); if (highpass > 0) l.highpass(highpass); if (lowpass > 0) l.lowpass(lowpass)
        // match its loudest 30 ms
        val w = floor(rate * 0.03).toInt(); var e = 0.0; var loudest = 1e-9
        for (i in 0 until n) { e += l.b[i].toDouble() * l.b[i]; if (i >= w) e -= l.b[i - w].toDouble() * l.b[i - w]; if (e > loudest) loudest = e }
        val k = g / sqrt(loudest / w); for (i in 0 until n) add(i, l.b[i] * k); return this
    }

    /** The crunch: noise chopped into sharp uneven bites that spread out and soften over [span], falling from [high] to [low]. */
    fun chew(at: Double, span: Double, high: Double, low: Double, g: Double): Clip {
        var t = at
        while (t < at + span) {
            val u = (t - at) / span; val d = 0.005 + random() * 0.012 + u * 0.01; val f = high * (low / high).pow(u) * (0.7 + random() * 0.7)
            noise(t, d * 2.2, f * 1.35, f * 0.7, 1.4, g * (0.1 + 0.9 * (1 - u).pow(2.4)) * (if (t == at) 1.25 else 0.55 + random() * 0.45), attack = 0.0006, shape = 1.3); t += 0.007 + random() * 0.013 + u * 0.03
        }
        return this
    }

    /** Something struck: a handful of rings, each a little different every time ([loose]). */
    fun ring(rings: List<Ring>, g: Double, at: Double = 0.0, loose: Double = 0.035): Clip {
        val s = floor(at * rate).toInt()
        for (r in rings) {
            val step = TAU * r.pitch * (1 + (random() - 0.5) * 2 * loose) / rate; val k = r.loud * g * (0.75 + random() * 0.5); var turn = random() * 0.6
            for (i in s until n) { val t = (i - s).toDouble() / rate; val e = exp(-t / r.fade); if (e < 0.002) break; turn += step; add(i, sin(turn) * e * k * min(1.0, t * 1500)) }
        }
        return this
    }

    /** Filtered noise that glides from [from] to [to] Hz. [q] is how narrow it is, [shape] how fast it dies away, and [flutter] scales each sample. */
    fun noise(at: Double, length: Double, from: Double, to: Double, q: Double, g: Double, keep: Keep = Keep.BAND, attack: Double = 0.002, shape: Double = 1.6, flutter: (() -> Double)? = null): Clip {
        val s = floor(at * rate).toInt(); val count = floor(length * rate).toInt(); var low = 0.0; var band = 0.0; var i = 0
        while (i < count && s + i < n) {
            val u = i.toDouble() / count; val f = 2 * sin(PI * min(0.22, from * (to / from).pow(u) / rate)); val x = white(); low += f * band; val high = x - low - band / q; band += f * high
            val y = when (keep) { Keep.LOW -> low; Keep.BAND -> band; Keep.HIGH -> high }
            add(s + i, y * g * min(1.0, i.toDouble() / rate / attack) * (1 - u).pow(shape) * (flutter?.invoke() ?: 1.0)); i++
        }
        return this
    }

    /** Debris: [count] tiny chips between [low] and [high] Hz scattered over [span], thinning out. */
    fun grit(count: Int, at: Double, span: Double, low: Double, high: Double, length: Double, g: Double): Clip {
        repeat(count) {
            val u = random().pow(1.7); val s = floor((at + u * span) * rate).toInt(); val f = low * (high / low).pow(random()); val d = length * (0.4 + random() * 1.2); val a = g * (0.12 + 0.88 * (1 - u).pow(2.0)) * (0.3 + random() * 0.6); val step = TAU * f / rate
            var turn = random() * 6; var k = 0.0
            for (i in s until n) { val t = (i - s).toDouble() / rate; val e = exp(-t / d); if (e < 0.01) break; k = k * 0.6 + white() * 0.4; turn += step; add(i, (sin(turn) * 0.6 + k * 1.1) * e * a) }
        }
        return this
    }

    /** A soft mallet note. */
    fun bell(pitch: Double, at: Double, fade: Double, g: Double): Clip {
        var turn = 0.0; var over = 0.0
        return note(at, fade, g) { t -> turn += TAU * pitch / rate; over += TAU * pitch * 4 / rate; sin(turn) + 0.28 * sin(over) * exp(-t / (fade * 0.16)) + 0.16 * sin(turn * 2) * exp(-t / (fade * 0.5)) }
    }

    /** A fat synth note whose brightness falls away. */
    fun synth(pitch: Double, at: Double, fade: Double, g: Double): Clip {
        fun saw(x: Double) = 2 * (x / TAU % 1) - 1
        var turn = 0.0; var low = 0.0
        return note(at, fade, g) { t ->
            turn += TAU * pitch / rate; val r = saw(turn) + saw(turn * 1.006 + 1) + saw(turn * 0.5) * 0.7
            low += (r - low) * min(0.5, (300 + 2600 * exp(-t / (fade * 0.6))) * TAU / rate); low * 0.6
        }
    }
    private inline fun note(at: Double, fade: Double, g: Double, wave: (Double) -> Double): Clip {
        val s = floor(at * rate).toInt(); for (i in s until n) { val t = (i - s).toDouble() / rate; val e = exp(-t / fade); if (e < 0.001) break; add(i, wave(t) * e * g * min(1.0, t * 400)) }
        return this
    }

    fun drive(k: Double): Clip { val m = tanh(k); for (i in 0 until n) b[i] = (tanh(b[i] * k) / m).toFloat(); return this }
    /** Mixes in a version held for [step] samples at a time and rounded off: dirt. */
    private fun crush(step: Int, mix: Double) { var h = 0.0; for (i in 0 until n) { if (i % step == 0) h = round(b[i] * 22.0) / 22; b[i] = (b[i] * (1 - mix) + h * mix).toFloat() } }
    fun lowpass(f: Double): Clip { val c = 1 - exp(-TAU * f / rate); repeat(2) { var y = 0.0; for (i in 0 until n) { y += (b[i] - y) * c; b[i] = y.toFloat() } }; return this }
    private fun highpass(f: Double) { val c = 1 - exp(-TAU * f / rate); repeat(2) { var y = 0.0; for (i in 0 until n) { y += (b[i] - y) * c; b[i] = (b[i] - y).toFloat() } } }

    /** Finishes the clip: no rumble too low to hear, no click at the end, and [peak] at its loudest. */
    fun done(peak: Double): FloatArray {
        var y = 0.0; var last = 0.0; val c = exp(-TAU * 28 / rate); val tail = min(n, floor(rate * 0.02).toInt()); for (i in 0 until n) { val x = b[i].toDouble(); y = c * (y + x - last); last = x; b[i] = y.toFloat() }
        for (i in 0 until tail) b[n - 1 - i] = (b[n - 1 - i] * (i.toDouble() / tail)).toFloat()
        var m = 0.0; for (v in b) m = max(m, abs(v.toDouble())); if (m > 0) for (i in 0 until n) b[i] = (b[i] * (peak / m)).toFloat(); return b
    }
}
