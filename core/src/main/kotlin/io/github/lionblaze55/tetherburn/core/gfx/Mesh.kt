/*
 * Builds the shapes pods and pilots are made of, in code, so the game needs no model files.
 *
 * A vertex is a position, a normal and a [Part] number that says what it is made of; the shader looks
 * the colour up when it draws.
 */
package io.github.lionblaze55.tetherburn.core.gfx

import io.github.lionblaze55.tetherburn.core.util.TAU
import io.github.lionblaze55.tetherburn.core.util.V3
import io.github.lionblaze55.tetherburn.core.util.lerp
import io.github.lionblaze55.tetherburn.core.util.sgn
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** What a vertex is made of. On pilots [PAINT] is the suit and [TRIM] its trim. */
object Mat {
    const val PAINT = 0; const val SECOND = 1; const val TRIM = 2; const val DARK = 3; const val GLOW = 4; const val GLASS = 5; const val STEEL = 6; const val HELMET = 7
    const val SKIN = 8; const val EYE = 9; const val WHITE = 10; const val HAIR = 11; const val MOUTH = 12
}

/** One cross-section of a [Mesh.loft], [rx] by [ry] around ([cx], [cy]) at [z]. [p] is 2 for round, more for boxy. */
class Hoop(val z: Double, val rx: Double, val ry: Double = rx, val cx: Double = 0.0, val cy: Double = 0.0, val p: Double = 2.0)

class Mesh {
    private var data = FloatArray(4096)
    /** Numbers written so far, [STRIDE] to a vertex. */
    var size = 0; private set

    fun array() = data.copyOf(size)

    private fun put(p: V3, n: V3, mat: Int) {
        if (size + STRIDE > data.size) data = data.copyOf(data.size * 2)
        data[size++] = p.x.toFloat(); data[size++] = p.y.toFloat(); data[size++] = p.z.toFloat()
        data[size++] = n.x.toFloat(); data[size++] = n.y.toFloat(); data[size++] = n.z.toFloat(); data[size++] = mat.toFloat()
    }

    fun tri(a: V3, b: V3, c: V3, mat: Int) { val n = ((b - a) cross (c - a)).norm(); put(a, n, mat); put(b, n, mat); put(c, n, mat) }
    private fun tri(a: V3, b: V3, c: V3, mat: Int, na: V3, nb: V3, nc: V3) { put(a, na, mat); put(b, nb, mat); put(c, nc, mat) }
    fun quad(a: V3, b: V3, c: V3, d: V3, mat: Int) { tri(a, b, c, mat); tri(a, c, d, mat) }

    /** Runs a skin along z through [hoops], [n] sides round. [front] and [back] close the first and last with that material. [cut] gives it flat faces, like a gem. */
    fun loft(hoops: List<Hoop>, mat: Int, n: Int = 14, front: Int? = null, back: Int? = null, cut: Boolean = false) = loft(hoops, n, front, back, cut) { mat }

    fun loft(hoops: List<Hoop>, n: Int = 14, front: Int? = null, back: Int? = null, cut: Boolean = false, mat: (Int) -> Int) {
        val rings = hoops.map { s ->
            Array(n) { i ->
                val t = i.toDouble() / n * TAU; val c = cos(t); val k = sin(t); val e = 2 / s.p
                V3(s.cx + s.rx * sgn(c) * abs(c).pow(e), s.cy + s.ry * sgn(k) * abs(k).pow(e), s.z)
            }
        }
        fun normal(r: Int, i: Int): V3 {
            val ring = rings[r]; val p = ring[i]
            val m = ((ring[(i + 1) % n] - ring[(i + n - 1) % n]) cross (rings[min(r + 1, rings.size - 1)][i] - rings[max(r - 1, 0)][i])).norm()
            return if (m dot (p - V3(hoops[r].cx, hoops[r].cy, p.z)) < 0) m * -1.0 else m
        }
        val normals = rings.indices.map { r -> Array(n) { normal(r, it) } }
        for (r in 0 until rings.size - 1) {
            val m = mat(r)
            for (i in 0 until n) {
                val j = (i + 1) % n; val a = rings[r][i]; val b = rings[r][j]; val c = rings[r + 1][j]; val d = rings[r + 1][i]
                if (cut) { quad(a, b, c, d, m); continue }
                val na = normals[r][i]; val nc = normals[r + 1][j]
                tri(a, b, c, m, na, normals[r][j], nc); tri(a, c, d, m, na, nc, normals[r + 1][i])
            }
        }
        if (front != null) cap(rings.first(), hoops.first(), front, -1.0)
        if (back != null) cap(rings.last(), hoops.last(), back, 1.0)
    }

    private fun cap(ring: Array<V3>, s: Hoop, mat: Int, dir: Double) {
        val c = V3(s.cx, s.cy, s.z); val n = V3(0.0, 0.0, dir)
        for (i in ring.indices) tri(c, ring[i], ring[(i + 1) % ring.size], mat, n, n, n)
    }

    fun box(cx: Double, cy: Double, cz: Double, sx: Double, sy: Double, sz: Double, mat: Int) {
        fun p(a: Int, b: Int, c: Int) = V3(cx + a * sx / 2, cy + b * sy / 2, cz + c * sz / 2)
        quad(p(-1, -1, 1), p(1, -1, 1), p(1, 1, 1), p(-1, 1, 1), mat); quad(p(-1, -1, -1), p(-1, 1, -1), p(1, 1, -1), p(1, -1, -1), mat)
        quad(p(-1, 1, -1), p(-1, 1, 1), p(1, 1, 1), p(1, 1, -1), mat); quad(p(-1, -1, -1), p(1, -1, -1), p(1, -1, 1), p(-1, -1, 1), mat)
        quad(p(1, -1, -1), p(1, 1, -1), p(1, 1, 1), p(1, -1, 1), mat); quad(p(-1, -1, -1), p(-1, -1, 1), p(-1, 1, 1), p(-1, 1, -1), mat)
    }

    /** [loft] or [tower] hoops with [steps] times as many, on a curve through them all, so light falls evenly across. */
    fun curved(hoops: List<Hoop>, steps: Int = 3): List<Hoop> {
        val out = ArrayList<Hoop>(); fun at(i: Int) = hoops[i.coerceIn(0, hoops.size - 1)]
        for (i in 0 until hoops.size - 1) for (q in 0 until steps) {
            val t = q.toDouble() / steps; val z = lerp(at(i).z, at(i + 1).z, t)
            // the slope at each hoop, by distance along z, so uneven spacing doesn't bulge
            fun mix(f: (Hoop) -> Double): Double {
                val a = at(i); val b = at(i + 1); val h = b.z - a.z; fun slope(j: Int): Double { val l = at(j - 1); val r = at(j + 1); return if (r.z == l.z) 0.0 else (f(r) - f(l)) / (r.z - l.z) }
                val t2 = t * t; val t3 = t2 * t; return (2 * t3 - 3 * t2 + 1) * f(a) + (t3 - 2 * t2 + t) * h * slope(i) + (3 * t2 - 2 * t3) * f(b) + (t3 - t2) * h * slope(i + 1)
            }
            out += Hoop(z, max(0.001, mix { it.rx }), max(0.001, mix { it.ry }), mix { it.cx }, mix { it.cy }, mix { it.p })
        }
        out += hoops.last(); return out
    }

    /** A flat shape [thick] through along [axis]. [outline] is pairs of u, v that [place] puts in 3D. */
    fun plate(vararg outline: Double, thick: Double, axis: V3, mat: Int, place: (Double, Double) -> V3) {
        val n = outline.size / 2
        fun at(i: Int, side: Int) = place(outline[i * 2], outline[i * 2 + 1]).mad(axis, side * thick / 2)
        for (i in 1 until n - 1) { tri(at(0, 1), at(i, 1), at(i + 1, 1), mat); tri(at(0, -1), at(i + 1, -1), at(i, -1), mat) }
        for (i in 0 until n) { val j = (i + 1) % n; quad(at(i, 1), at(i, -1), at(j, -1), at(j, 1), mat) }
    }

    /** A band of width [w] round radius [r] at [z]. */
    fun ring(z: Double, r: Double, w: Double, mat: Int, n: Int = 14, cx: Double = 0.0, cy: Double = 0.0) =
        loft(listOf(Hoop(z - w / 2, r, r, cx, cy), Hoop(z - w / 2, r + w * 0.25, r + w * 0.25, cx, cy), Hoop(z + w / 2, r + w * 0.25, r + w * 0.25, cx, cy), Hoop(z + w / 2, r, r, cx, cy)), mat, n)

    /** An egg around ([x], [y], [z]). */
    fun ball(x: Double, y: Double, z: Double, rx: Double, ry: Double, rz: Double, mat: Int, n: Int = 12) = moved({ V3(it.x + x, it.y + y, it.z + z) }, { it }) {
        val rings = max(4, n / 2); loft(List(rings + 1) { val a = it * PI / rings; val w = max(0.001, sin(a)); Hoop(-cos(a) * rz, rx * w, ry * w) }, mat, n)
    }
    fun ball(c: V3, r: Double, mat: Int, n: Int = 12) = ball(c.x, c.y, c.z, r, r, r, mat, n)

    /** A tube from [a] to [b]. Each hoop's z runs from 0 at [a] to 1 at [b]. */
    fun along(a: V3, b: V3, hoops: List<Hoop>, mat: Int, n: Int = 12, capped: Boolean = false, p: Double = 2.0, cut: Boolean = false) {
        val len = (b - a).length.let { if (it == 0.0) 1e-4 else it }; val z = (b - a).norm(); val x = ((if (abs(z.y) > 0.9) V3.X else V3.Y) cross z).norm(); val y = z cross x
        fun turn(q: V3) = x * q.x + (y * q.y + z * q.z)
        moved({ a + turn(it) }, ::turn) { loft(hoops.map { Hoop(it.z * len, it.rx, it.ry, p = p) }, mat, n, if (capped) mat else null, if (capped) mat else null, cut) }
    }

    /** A rounded limb from [a] to [b]; [radii] is pairs of how far along (0 to 1) and how thick. */
    fun limb(a: V3, b: V3, vararg radii: Double, mat: Int, n: Int = 12, p: Double = 2.0) {
        along(a, b, List(radii.size / 2) { Hoop(radii[it * 2], radii[it * 2 + 1]) }, mat, n, p = p)
        ball(a, radii[1], mat, n); ball(b, radii[radii.size - 1], mat, n)
    }

    /** A [loft] that runs up y instead of along z. */
    fun tower(hoops: List<Hoop>, mat: Int, n: Int = 14, front: Int? = null, back: Int? = null, cut: Boolean = false) = moved({ V3(it.x, it.z, it.y) }, { V3(it.x, it.z, it.y) }) { loft(hoops, mat, n, front, back, cut) }

    /** Moves whatever [build] adds: positions through [point], normals through [normal]. */
    private fun moved(point: (V3) -> V3, normal: (V3) -> V3, build: () -> Unit) {
        val from = size; build()
        for (i in from until size step STRIDE) { set(i, point(get(i))); set(i + 3, normal(get(i + 3))) }
    }
    private fun get(i: Int) = V3(data[i].toDouble(), data[i + 1].toDouble(), data[i + 2].toDouble())
    private fun set(i: Int, p: V3) { data[i] = p.x.toFloat(); data[i + 1] = p.y.toFloat(); data[i + 2] = p.z.toFloat() }

    /** Stretches everything so far. Normals keep their direction, as the original game's did. */
    fun scaled(sx: Double, sy: Double, sz: Double): Mesh { for (i in 0 until size step STRIDE) { val p = get(i); set(i, V3(p.x * sx, p.y * sy, p.z * sz)) }; return this }

    private fun V3.norm() = norm()

    companion object { const val STRIDE = 7 }
}

/** The same shape twice, mirrored: runs [f] with -1 and then 1. */
internal inline fun bothSides(f: (Double) -> Unit) { f(-1.0); f(1.0) }
