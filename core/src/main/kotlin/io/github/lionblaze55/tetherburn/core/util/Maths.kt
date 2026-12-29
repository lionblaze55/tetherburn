/*
 * The maths everything else leans on: repeatable random numbers, 3D vectors, noise and colours.
 */
package io.github.lionblaze55.tetherburn.core.util

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sqrt

/** A full turn, in radians. */
const val TAU = PI * 2

fun clamp(x: Double, lo: Double, hi: Double) = if (x < lo) lo else if (x > hi) hi else x
fun lerp(a: Double, b: Double, t: Double) = a + (b - a) * t
/** 0 at [a], 1 at [b], easing in and out between. Also works with [a] above [b]. */
fun smoothstep(a: Double, b: Double, x: Double): Double { val t = clamp((x - a) / (b - a), 0.0, 1.0); return t * t * (3 - 2 * t) }
/** The nearest whole number, halves up. */
fun round(x: Double): Double = floor(x + 0.5)
fun roundInt(x: Double): Int = floor(x + 0.5).toInt()
/** The sign of [x]: -1, 0 or 1. */
fun sgn(x: Double) = if (x > 0) 1.0 else if (x < 0) -1.0 else 0.0

/**
 * Random numbers that come out the same every time for the same seed, on every device. Courses,
 * scenery, rivals and tunes are all built from these, so a room full of players sees one world.
 */
class Rng(seed: Long) {
    constructor(seed: Int) : this(seed.toLong())
    private var a = seed.toInt()

    /** The next number, from 0 up to (not including) 1. */
    fun next(): Double {
        a += 0x6D2B79F5
        var t = (a xor (a ushr 15)) * (a or 1)
        t = (t + (t xor (t ushr 7)) * (t or 61)) xor t
        return ((t xor (t ushr 14)).toLong() and 0xFFFFFFFFL).toDouble() / 4294967296.0
    }
    fun range(lo: Double, hi: Double) = lo + (hi - lo) * next()
    /** A whole number from [lo] to [hi], both included. */
    fun int(lo: Int, hi: Int) = floor(range(lo.toDouble(), hi + 1.0)).toInt()
    fun <T> pick(l: List<T>): T = l[floor(next() * l.size).toInt()]
    /** True with a chance of [p]. */
    fun chance(p: Double) = next() < p
}

/** A point or direction in 3D: x and z across the ground, y up. */
class V3(@JvmField val x: Double, @JvmField val y: Double, @JvmField val z: Double) {
    operator fun plus(o: V3) = V3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: V3) = V3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Double) = V3(x * k, y * k, z * k)
    infix fun dot(o: V3) = x * o.x + y * o.y + z * o.z
    infix fun cross(o: V3) = V3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    val length get() = sqrt(x * x + y * y + z * z)
    /** This direction at length 1 (or zero if it has no length). */
    fun norm(): V3 { val l = length; return if (l == 0.0) this else V3(x / l, y / l, z / l) }
    /** This point moved [k] along [d]. */
    fun mad(d: V3, k: Double) = V3(x + d.x * k, y + d.y * k, z + d.z * k)
    fun up(h: Double) = V3(x, y + h, z)
    override fun toString() = "($x, $y, $z)"

    companion object {
        val ZERO = V3(0.0, 0.0, 0.0)
        val X = V3(1.0, 0.0, 0.0)
        val Y = V3(0.0, 1.0, 0.0)
        val Z = V3(0.0, 0.0, 1.0)
        fun mix(a: V3, b: V3, t: Double) = V3(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t)
    }
}

/** A number from 0 to 1 that depends only on the whole numbers [x] and [y]. */
fun hash2(x: Int, y: Int): Double {
    var h = x * 374761393 + y * 668265263
    h = (h xor (h ushr 13)) * 1274126177
    return ((h xor (h ushr 16)).toLong() and 0xFFFFFFFFL).toDouble() / 4294967296.0
}

/** Smooth random hills between 0 and 1, about one unit across. */
fun valueNoise(x: Double, y: Double): Double {
    val i = floor(x).toInt(); val j = floor(y).toInt()
    val f = x - i; val g = y - j
    val u = f * f * (3 - 2 * f); val v = g * g * (3 - 2 * g)
    return lerp(lerp(hash2(i, j), hash2(i + 1, j), u), lerp(hash2(i, j + 1), hash2(i + 1, j + 1), u), v)
}

/** [octaves] layers of [valueNoise], each finer and fainter. */
fun fractalNoise(x0: Double, y0: Double, octaves: Int): Double {
    var x = x0; var y = y0; var sum = 0.0; var a = 0.5; var total = 0.0
    repeat(octaves) { sum += a * valueNoise(x, y); total += a; a *= 0.5; x = x * 2.03 + 7.1; y = y * 2.03 + 3.7 }
    return sum / total
}

/** Colours as 0xRRGGBB, the "#rrggbb" text saves use, and hue, richness and lightness. */
object Colour {
    fun parse(hex: String): Int? = if (HEX.matches(hex)) hex.substring(1).toInt(16) else null
    fun hex(rgb: Int) = "#%06x".format(rgb and 0xFFFFFF)
    fun of(r: Double, g: Double, b: Double) = (byte(r) shl 16) or (byte(g) shl 8) or byte(b)
    private fun byte(v: Double) = roundInt(clamp(v, 0.0, 1.0) * 255)
    /** Red, green and blue from 0 to 1. */
    fun rgb(c: Int) = V3(((c shr 16) and 255) / 255.0, ((c shr 8) and 255) / 255.0, (c and 255) / 255.0)

    /** [h] in degrees, [s] and [l] from 0 to 1. */
    fun fromHsl(h: Double, s: Double, l: Double): Int {
        fun f(n: Int): Double { val k = (n + h / 30) % 12; val a = s * minOf(l, 1 - l); return l - a * maxOf(-1.0, minOf(k - 3, 9 - k, 1.0)) }
        return of(f(0), f(8), f(4))
    }

    /** Hue in degrees, then richness and lightness from 0 to 1. */
    fun toHsl(c: Int): Triple<Double, Double, Double> {
        val v = rgb(c); val hi = maxOf(v.x, v.y, v.z); val lo = minOf(v.x, v.y, v.z); val d = hi - lo; val l = (hi + lo) / 2
        if (d == 0.0) return Triple(0.0, 0.0, l)
        val sixth = when (hi) {
            v.x -> ((v.y - v.z) / d + 6) % 6
            v.y -> (v.z - v.x) / d + 2
            else -> (v.x - v.y) / d + 4
        }
        return Triple(sixth * 60, d / (1 - abs(2 * l - 1)), l)
    }

    private val HEX = Regex("#[0-9a-fA-F]{6}")
}

/** A race time as minutes, seconds and hundredths, like 1:23.45. */
fun raceTime(t: Double?): String {
    if (t == null || !t.isFinite()) return "--:--.--"
    val hundredths = roundInt(t * 100)
    return "%d:%02d.%02d".format(java.util.Locale.US, hundredths / 6000, hundredths / 100 % 60, hundredths % 100)
}

/** 1st, 2nd, 3rd, 4th... */
fun ordinal(n: Int) = "$n" + ordinalEnding(n)
fun ordinalEnding(n: Int) = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
