/*
 * Builds the solid parts of a course: flat colours with a [Surface] number that tells the shader what
 * to draw on them.
 */
package io.github.lionblaze55.tetherburn.core.gfx.world

import io.github.lionblaze55.tetherburn.core.util.Rng
import io.github.lionblaze55.tetherburn.core.util.TAU
import io.github.lionblaze55.tetherburn.core.util.V3
import io.github.lionblaze55.tetherburn.core.util.clamp
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** What the world shader draws on a surface: rock bands, rippled ground, leaves, lit windows, panels, facets... */
object Surface {
    const val PLAIN = 0; const val ROCK = 1; const val GROUND = 2; const val LEAF = 3; const val WINDOWS = 4; const val METAL = 5
    const val CRYSTAL = 6; const val LAVA = 8; const val PULSE = 10; const val CLOTH = 11; /** A stain on the road with an edge like spilt water, or with shade 1 a stream. */ const val SOAK = 12
}

/**
 * A mesh that grows as things are added in the current [paint]. A vertex is 24 bytes: a position in
 * three floats, then bytes for the normal, for the colour and glow, and for the surface, object
 * number and shade. Ink lines are drawn where the object number changes.
 */
class WorldMesh {
    private var buf = room(1536)
    var count = 0; private set
    /** The corners of the box around everything. */
    val lo = doubleArrayOf(1e9, 1e9, 1e9); val hi = doubleArrayOf(-1e9, -1e9, -1e9)

    private var colour = V3(1.0, 1.0, 1.0); private var surface = 0; private var glow = 0.0; private var shade = 0.0
    /** The number of the object being drawn. */
    var id = 1

    val data: ByteBuffer get() = buf.duplicate().order(ByteOrder.nativeOrder()).apply { position(0); limit(count * STRIDE) }

    /** Sets how everything after this looks. */
    fun paint(colour: V3, surface: Int = Surface.PLAIN, id: Int = this.id, glow: Double = 0.0, shade: Double = 0.0) { this.colour = colour; this.surface = surface; this.id = id; this.glow = glow; this.shade = shade }
    /** [paint], as a new object. */
    fun part(colour: V3, surface: Int = Surface.PLAIN, glow: Double = 0.0, shade: Double = 0.0) = paint(colour, surface, id + 1, glow, shade)
    /** The current paint in another colour. */
    fun recolour(c: V3) { colour = c }

    fun vertex(p: V3, n: V3) {
        val at = count++ * STRIDE
        if (at + STRIDE > buf.capacity()) { val old = buf; old.position(0); buf = room(old.capacity() / STRIDE * 2); buf.put(old) }
        buf.putFloat(at, p.x.toFloat()); buf.putFloat(at + 4, p.y.toFloat()); buf.putFloat(at + 8, p.z.toFloat())
        buf.put(at + 12, (n.x * 127).toInt().toByte()); buf.put(at + 13, (n.y * 127).toInt().toByte()); buf.put(at + 14, (n.z * 127).toInt().toByte())
        buf.put(at + 16, byte(colour.x)); buf.put(at + 17, byte(colour.y)); buf.put(at + 18, byte(colour.z)); buf.put(at + 19, byte(glow))
        buf.put(at + 20, surface.toByte()); buf.put(at + 21, id.toByte()); buf.put(at + 22, byte(shade))
        lo[0] = min(lo[0], p.x); lo[1] = min(lo[1], p.y); lo[2] = min(lo[2], p.z); hi[0] = max(hi[0], p.x); hi[1] = max(hi[1], p.y); hi[2] = max(hi[2], p.z)
    }
    private fun byte(v: Double) = (clamp(v, 0.0, 1.0) * 255).toInt().toByte()

    /** Adds what [draw] draws, or nothing at all unless every corner of it is [ok]. */
    fun attempt(ok: (V3) -> Boolean, draw: () -> Unit): Boolean {
        val from = count; val low = lo.copyOf(); val high = hi.copyOf(); draw()
        for (i in from until count) { val at = i * STRIDE; if (!ok(V3(buf.getFloat(at).toDouble(), buf.getFloat(at + 4).toDouble(), buf.getFloat(at + 8).toDouble()))) { count = from; low.copyInto(lo); high.copyInto(hi); return false } }
        return true
    }

    fun tri(a: V3, b: V3, c: V3) { val n = ((b - a) cross (c - a)).norm(); vertex(a, n); vertex(b, n); vertex(c, n) }
    fun quad(a: V3, b: V3, c: V3, d: V3) { tri(a, b, c); tri(a, c, d) }
    /** A flat quad for [Surface.SOAK]: [deep] is how far in from the edge each corner is, 0 to 1. */
    fun soak(p: List<V3>, deep: List<Double>) { for (q in intArrayOf(0, 1, 2, 0, 2, 3)) { glow = deep[q]; vertex(p[q], V3.Y) } }
    /** Joins two rows of points, one quad to each step. */
    fun strip(a: List<V3>, b: List<V3>) { for (q in 0 until a.size - 1) quad(a[q], b[q], b[q + 1], a[q + 1]) }

    /** A box around [c], tilted about its own z and then turned by [yaw]. */
    fun box(c: V3, sx: Double, sy: Double, sz: Double, yaw: Double = 0.0, tilt: Double = 0.0) {
        val cy = cos(yaw); val sn = sin(yaw); val ct = cos(tilt); val st = sin(tilt)
        fun p(a: Int, b: Int, d: Int): V3 { val x = a * sx / 2; val y = b * sy / 2; val z = d * sz / 2; val x2 = x * ct - y * st; return V3(c.x + x2 * cy + z * sn, c.y + x * st + y * ct, c.z - x2 * sn + z * cy) }
        quad(p(-1, -1, 1), p(1, -1, 1), p(1, 1, 1), p(-1, 1, 1)); quad(p(1, -1, -1), p(-1, -1, -1), p(-1, 1, -1), p(1, 1, -1)); quad(p(-1, 1, 1), p(1, 1, 1), p(1, 1, -1), p(-1, 1, -1))
        quad(p(1, -1, 1), p(1, -1, -1), p(1, 1, -1), p(1, 1, 1)); quad(p(-1, -1, -1), p(-1, -1, 1), p(-1, 1, 1), p(-1, 1, -1)); quad(p(-1, -1, -1), p(1, -1, -1), p(1, -1, 1), p(-1, -1, 1))
    }

    /** An [n]-sided column on [c] through [rings], pairs of height and radius. [jag] roughens the corners and [leanX], [leanZ] tip it. */
    fun column(c: V3, vararg rings: Pair<Double, Double>, n: Int, rng: Rng? = null, jag: Double = 0.0, yaw: Double = 0.0, leanX: Double = 0.0, leanZ: Double = 0.0) {
        val rows = rings.map { (y, r) -> List(n) { i -> val a = yaw + i.toDouble() / n * TAU; val k = r * (1 + (if (rng != null) rng.next() - 0.5 else 0.0) * jag); V3(c.x + cos(a) * k + leanX * y, c.y + y, c.z + sin(a) * k + leanZ * y) } }
        for (q in 0 until rows.size - 1) for (i in 0 until n) { val j = (i + 1) % n; quad(rows[q][i], rows[q][j], rows[q + 1][j], rows[q + 1][i]) }
        val top = rows.last(); var m = V3.ZERO; for (p in top) m = m.mad(p, 1.0 / n)
        for (i in 0 until n) tri(m, top[i], top[(i + 1) % n])
    }

    /** A smooth egg, for leaves, puffs and lamps. */
    fun blob(c: V3, rx: Double, ry: Double, rz: Double, around: Int = 9, rings: Int = 5) {
        fun p(i: Int, j: Int): V3 { val a = j.toDouble() / around * TAU; val b = i.toDouble() / rings * PI; return V3(sin(b) * cos(a), cos(b), sin(b) * sin(a)) }
        fun put(u: V3) = vertex(V3(c.x + u.x * rx, c.y + u.y * ry, c.z + u.z * rz), V3(u.x / rx, u.y / ry, u.z / rz).norm())
        for (i in 0 until rings) for (j in 0 until around) { val a = p(i, j); val b = p(i, j + 1); val d = p(i + 1, j + 1); val e = p(i + 1, j); put(a); put(b); put(d); put(a); put(d); put(e) }
    }

    /** A lumpy boulder. */
    fun rock(c: V3, r: Double, rng: Rng, squash: Double) {
        val corners = arrayListOf(V3(0.0, 1.0, 0.0), V3(1.0, 0.0, 0.0), V3(0.0, 0.0, 1.0), V3(-1.0, 0.0, 0.0), V3(0.0, 0.0, -1.0), V3(0.0, -1.0, 0.0))
        val faces = listOf(intArrayOf(0, 1, 2), intArrayOf(0, 2, 3), intArrayOf(0, 3, 4), intArrayOf(0, 4, 1), intArrayOf(5, 2, 1), intArrayOf(5, 3, 2), intArrayOf(5, 4, 3), intArrayOf(5, 1, 4))
        val middles = HashMap<Int, Int>()
        fun middle(a: Int, b: Int) = middles.getOrPut(min(a, b) * 1000 + max(a, b)) { corners += (corners[a] + corners[b]).norm(); corners.size - 1 }
        val fine = faces.flatMap { (a, b, e) -> val x = middle(a, b); val y = middle(b, e); val z = middle(e, a); listOf(intArrayOf(a, x, z), intArrayOf(b, y, x), intArrayOf(e, z, y), intArrayOf(x, y, z)) }
        val moved = corners.map { val k = 1 + (rng.next() - 0.5) * 0.5; V3(c.x + it.x * r * k, c.y + it.y * r * k * squash, c.z + it.z * r * k) }
        for ((a, b, e) in fine) tri(moved[a], moved[b], moved[e])
    }

    fun tube(a: V3, b: V3, ra: Double, rb: Double, n: Int = 6) {
        val d = (b - a).norm(); val u = (d cross (if (abs(d.y) > 0.9) V3.X else V3.Y)).norm(); val w = d cross u
        fun p(c: V3, r: Double, i: Int): V3 { val t = i.toDouble() / n * TAU; return c + (u * (cos(t) * r) + w * (sin(t) * r)) }
        for (i in 0 until n) quad(p(a, ra, i), p(a, ra, i + 1), p(b, rb, i + 1), p(b, rb, i))
    }

    companion object {
        const val STRIDE = 24
        private fun room(vertices: Int): ByteBuffer = ByteBuffer.allocateDirect(vertices * STRIDE).order(ByteOrder.nativeOrder())
    }
}
