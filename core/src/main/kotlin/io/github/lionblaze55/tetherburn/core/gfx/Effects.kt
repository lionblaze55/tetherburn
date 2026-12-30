/*
 * Flames, sparks, dust, tethers and glows: flat shapes gathered up each frame and drawn in one go.
 */
package io.github.lionblaze55.tetherburn.core.gfx

import io.github.lionblaze55.tetherburn.core.gfx.world.Scenery
import io.github.lionblaze55.tetherburn.core.util.V3
import io.github.lionblaze55.tetherburn.core.util.clamp
import kotlin.math.cos
import kotlin.math.sin

/** What effects.frag draws. */
enum class Shape { PUFF, FLAME, GLOW, STAR, RING, SOLID, SHADOW, /** A puff you can see the road through. */ SMOKE }

class Effects(private val r: Renderer) {
    private val program = Program(r.gl, "effects.vert", "effects.frag")
    private val data = directBytes(MOST * STRIDE)
    private val mesh = GpuMesh(r.gl, MOST, STRIDE, listOf(Attribute(0, 3, Gl.FLOAT, 0), Attribute(1, 2, Gl.FLOAT, 12), Attribute(2, 4, Gl.UNSIGNED_BYTE, 20), Attribute(3, 4, Gl.UNSIGNED_BYTE, 24)), null)
    private var count = 0
    /** Fades everything added, 1 for not at all. */
    var strength = 1.0

    fun begin() { count = 0; strength = 1.0 }

    private fun corner(p: V3, u: Float, v: Float, c: V3, alpha: Double, shape: Shape, odd: Int, inked: Boolean) {
        if (count >= MOST) return
        val at = count++ * STRIDE
        data.putFloat(at, p.x.toFloat()); data.putFloat(at + 4, p.y.toFloat()); data.putFloat(at + 8, p.z.toFloat()); data.putFloat(at + 12, u); data.putFloat(at + 16, v)
        data.put(at + 20, byte(c.x)); data.put(at + 21, byte(c.y)); data.put(at + 22, byte(c.z)); data.put(at + 23, byte(alpha * strength)); data.put(at + 24, shape.ordinal.toByte()); data.put(at + 25, odd.toByte()); data.put(at + 26, if (inked) -1 else 0)
    }
    private fun byte(v: Double) = (clamp(v, 0.0, 1.0) * 255).toInt().toByte()

    /** Corners [a] and [b] fade by [from], [c] and [d] by [to]. [low] is the v of the first two: -1 for round shapes, 0 for long ones. */
    private fun quad(a: V3, b: V3, c: V3, d: V3, low: Float, colour: V3, from: Double, to: Double, shape: Shape, odd: Int, inked: Boolean) {
        corner(a, -1f, low, colour, from, shape, odd, inked); corner(b, 1f, low, colour, from, shape, odd, inked); corner(c, 1f, 1f, colour, to, shape, odd, inked)
        corner(a, -1f, low, colour, from, shape, odd, inked); corner(c, 1f, 1f, colour, to, shape, odd, inked); corner(d, -1f, 1f, colour, to, shape, odd, inked)
    }

    /** A shape facing the camera. [odd] picks a slightly different one, [turn] spins it. */
    fun sprite(shape: Shape, p: V3, size: Double, c: V3, alpha: Double, inked: Boolean = false, turn: Double = 0.0, odd: Int = 0) {
        val cs = cos(turn) * size; val sn = sin(turn) * size; val x = r.right; val y = r.up
        fun at(a: Int, b: Int): V3 { val u = a * cs - b * sn; val v = a * sn + b * cs; return V3(p.x + x.x * u + y.x * v, p.y + x.y * u + y.y * v, p.z + x.z * u + y.z * v) }
        quad(at(-1, -1), at(1, -1), at(1, 1), at(-1, 1), -1f, c, alpha, alpha, shape, odd, inked)
    }

    /** A strip from [a] to [b], [wide] and then [end] to each side. */
    fun beam(shape: Shape, a: V3, b: V3, wide: Double, end: Double, c: V3, alpha: Double, fade: Double = alpha, odd: Int = 0) {
        val s = ((b - a) cross (r.eye - a)).norm(); quad(a.mad(s, -wide), a.mad(s, wide), b.mad(s, end), b.mad(s, -end), 0f, c, alpha, fade, shape, odd, false)
    }

    /** A shape lying flat, reaching [x] and [z] from [p]. */
    fun flat(shape: Shape, p: V3, x: V3, z: V3, c: V3, alpha: Double) = quad(p - x - z, p + x - z, p + x + z, p - x + z, -1f, c, alpha, alpha, shape, 0, false)

    /** A flat patch with these corners. */
    fun sheet(a: V3, b: V3, c: V3, d: V3, colour: V3, alpha: Double) = quad(a, b, c, d, 0f, colour, alpha, alpha, Shape.SOLID, 0, false)

    /** A trail through [points], oldest first, that grows from nothing to [wide] along the matching [across]. It gets thinner right by the camera. */
    fun ribbon(points: List<V3>, across: List<V3>, wide: Double, c: V3, alpha: Double) {
        val n = points.size - 1.0
        for (i in 0 until points.size - 1) { val p = points[i]; val q = points[i + 1]; val u = i / n; val v = (i + 1) / n; val wide = wide * clamp((p - r.eye).length / 12, 0.2, 1.0); quad(p.mad(across[i], -wide * u), p.mad(across[i], wide * u), q.mad(across[i + 1], wide * v), q.mad(across[i + 1], -wide * v), 0f, c, alpha * u, alpha * v, Shape.SOLID, 0, false) }
    }

    fun draw(s: Scenery) {
        if (count == 0) return
        val gl = r.gl; mesh.update(data, count); program.use(); program.set("uVP", r.viewProjection); program.set("uInk", s.ink); program.set("uTime", r.time)
        gl.enable(Gl.BLEND); gl.blendFunc(Gl.ONE, Gl.ONE_MINUS_SRC_ALPHA); gl.depthMask(false); mesh.draw(count); gl.disable(Gl.BLEND); gl.depthMask(true)
    }

    private companion object { const val MOST = 7000; const val STRIDE = 28 }
}
