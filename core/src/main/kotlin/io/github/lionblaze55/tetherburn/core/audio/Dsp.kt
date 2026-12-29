/*
 * The building blocks of the mixer. They follow the Web Audio API, which the game's sound was first
 * mixed with, so it sounds the same.
 */
package io.github.lionblaze55.tetherburn.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** A number that eases towards [target], getting most of the way in [time] seconds. */
class Eased(var value: Double, rate: Int, time: Double) {
    var target = value
    private val keep = exp(-1 / (time * rate))
    fun next(): Double { value = target + (value - target) * keep; return value }
}

enum class Wave { SINE, SAW, SQUARE, TRIANGLE }

/** An oscillator with its sharp corners rounded off, so high notes don't whistle. */
class Oscillator(private val wave: Wave, private val rate: Int) {
    private var phase = 0.0
    fun next(pitch: Double): Double {
        val step = pitch / rate; val p = phase; phase += step; if (phase >= 1) phase -= 1
        return when (wave) {
            Wave.SINE -> sin(p * 2 * PI)
            Wave.TRIANGLE -> if (p < 0.25) p * 4 else if (p < 0.75) 2 - p * 4 else p * 4 - 4
            Wave.SAW -> { val q = if (p < 0.5) p + 0.5 else p - 0.5; (2 * q - 1 - corner(q, step)) * LEVEL }
            Wave.SQUARE -> { val q = if (p < 0.5) p + 0.5 else p - 0.5; ((if (p < 0.5) 1 else -1) + corner(p, step) - corner(q, step)) * LEVEL }
        }
    }
    /** What to add near a jump at phase 0 to round it. */
    private fun corner(p: Double, step: Double) = if (p < step) { val t = p / step; t + t - t * t - 1 } else if (p > 1 - step) { val t = (p - 1) / step; t * t + t + t + 1 } else 0.0
    private companion object { /** Leaves room for the ripple a rounded jump has. */ const val LEVEL = 0.848 }
}

enum class Filter { LOWPASS, HIGHPASS, BANDPASS, HIGHSHELF }

/** A resonant filter. [q] is in decibels for the passes, as a width for the band, and the boost in decibels for the shelf. */
class Biquad(private val kind: Filter, private val q: Double, private val rate: Int) {
    private var b0 = 1.0; private var b1 = 0.0; private var b2 = 0.0; private var a1 = 0.0; private var a2 = 0.0
    private var x1 = 0.0; private var x2 = 0.0; private var y1 = 0.0; private var y2 = 0.0

    fun tune(pitch: Double): Biquad {
        val w = 2 * PI * (pitch / rate).coerceIn(1e-5, 0.4999); val c = cos(w); val s = sin(w)
        when (kind) {
            Filter.LOWPASS, Filter.HIGHPASS -> { val a = s / 2 / 10.0.pow(q / 20); val sign = if (kind == Filter.LOWPASS) 1 else -1; set((1 - sign * c) / 2, sign * (1 - sign * c), (1 - sign * c) / 2, 1 + a, -2 * c, 1 - a) }
            Filter.BANDPASS -> { val a = s / (2 * q); set(a, 0.0, -a, 1 + a, -2 * c, 1 - a) }
            Filter.HIGHSHELF -> { val g = 10.0.pow(q / 40); val a = s / 2 * sqrt(2.0) * 2 * sqrt(g); set(g * (g + 1 + (g - 1) * c + a), -2 * g * (g - 1 + (g + 1) * c), g * (g + 1 + (g - 1) * c - a), g + 1 - (g - 1) * c + a, 2 * (g - 1 - (g + 1) * c), g + 1 - (g - 1) * c - a) }
        }
        return this
    }
    private fun set(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) { this.b0 = b0 / a0; this.b1 = b1 / a0; this.b2 = b2 / a0; this.a1 = a1 / a0; this.a2 = a2 / a0 }

    fun next(x: Double): Double { val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2; x2 = x1; x1 = x; y2 = y1; y1 = if (abs(y) < 1e-20) 0.0 else y; return y }
}

/**
 * Keeps the mix from getting too loud. This is the compressor browsers have, with its look-ahead,
 * its four-stage release and the gain it adds back.
 */
class Compressor(private val rate: Int, private val threshold: Double, private val knee: Double, ratio: Double, attack: Double, release: Double) {
    private val floor = gain(threshold); private val slope = 1 / ratio; private val bend = bendFor(slope); private val kneeEnd = gain(threshold + knee); private val kneeEndDb = db(kneeCurve(kneeEnd, bend))
    private val makeup = (1 / squash(1.0)).pow(0.6)
    private val attackFrames = max(0.001, attack) * rate; private val fastRelease = 0.0025 * rate
    // the release slows down as it goes: a curve through four points
    private val curve = (release * rate).let { r ->
        val a = r * 0.09; val b = r * 0.16; val c = r * 0.42; val d = r * 0.98
        doubleArrayOf(a, -1.5788320352845888 * a + 2.3305837032074286 * b - 0.9141194204840429 * c + 0.1623677525612032 * d, 0.5334142869106424 * a - 1.272736789213631 * b + 0.9258856042207512 * c - 0.18656310191776226 * d,
            0.08783463138207234 * a - 0.1694162967925622 * b + 0.08588057951595272 * c - 0.00429891410546283 * d, -0.042416883008123074 * a + 0.1115693827987602 * b - 0.09764676325265872 * c + 0.028494263462021576 * d)
    }
    private val ahead = (0.006 * rate).toInt(); private val left = DoubleArray(ahead); private val right = DoubleArray(ahead); private var at = 0
    private var level = 1.0; private var held = 1.0; private var deepest = -1.0; private var speed = 0.0; private var target = 1.0; private var frame = 0
    var outLeft = 0.0; private set
    var outRight = 0.0; private set

    private fun kneeCurve(x: Double, k: Double) = if (x < floor) x else floor + (1 - exp(-k * (x - floor))) / k
    private fun squash(x: Double) = if (x < kneeEnd) kneeCurve(x, bend) else gain(kneeEndDb + slope * (db(x) - threshold - knee))
    private fun bendFor(want: Double): Double {
        val x = gain(threshold + knee); var lo = 0.1; var hi = 10000.0; var k = 5.0
        repeat(15) { val s = if (x < floor) 1.0 else (db(kneeCurve(x * 1.001, k)) - db(kneeCurve(x, k))) / (db(x * 1.001) - db(x)); if (s < want) hi = k else lo = k; k = sqrt(lo * hi) }
        return k
    }

    fun next(l: Double, r: Double) {
        if (frame++ % 32 == 0) plan()
        val x = max(abs(l), abs(r)); val want = if (x <= 0.0001) 1.0 else squash(x) / x
        level += (want - level) * if (want > level) gain(max(2.0, -db(want)) / fastRelease) - 1 else 1.0; level = min(1.0, level)
        held = min(1.0, if (speed < 1) held + (target - held) * speed else held * speed)
        val g = makeup * sin(PI / 2 * held); outLeft = left[at] * g; outRight = right[at] * g; left[at] = l; right[at] = r; at = (at + 1) % ahead
    }

    private fun plan() {
        target = asin(level) / (PI / 2); val apart = db(held / target).let { if (it.isFinite()) it else if (target > held) -1.0 else 1.0 }
        if (target > held) { deepest = -1.0; val x = (apart.coerceIn(-12.0, 0.0) + 12) / 4; speed = gain(5 / (curve[0] + x * (curve[1] + x * (curve[2] + x * (curve[3] + x * curve[4]))))) }
        else { if (deepest == -1.0 || deepest < apart) deepest = apart; speed = 1 - (0.25 / max(0.5, deepest)).pow(1 / attackFrames) }
    }

    private fun gain(db: Double) = 10.0.pow(db / 20)
    private fun db(x: Double) = 20 * log10(x)
}
