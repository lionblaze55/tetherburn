/*
 * 4 by 4 matrices the way OpenGL wants them: sixteen floats, column by column.
 */
package io.github.lionblaze55.tetherburn.core.gfx

import io.github.lionblaze55.tetherburn.core.util.V3
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Every function that changes the matrix returns it, so they chain. */
class Mat4 {
    @JvmField val m = FloatArray(16).also { it[0] = 1f; it[5] = 1f; it[10] = 1f; it[15] = 1f }

    fun set(o: Mat4): Mat4 { o.m.copyInto(m); return this }

    /** Sets the three axes and the origin. */
    fun basis(x: V3, y: V3, z: V3, p: V3): Mat4 { column(0, x, 0f); column(4, y, 0f); column(8, z, 0f); column(12, p, 1f); return this }
    private fun column(i: Int, v: V3, w: Float) { m[i] = v.x.toFloat(); m[i + 1] = v.y.toFloat(); m[i + 2] = v.z.toFloat(); m[i + 3] = w }

    /** Sets this to [a] times [b]. Neither may be this one. */
    fun product(a: Mat4, b: Mat4): Mat4 {
        for (c in 0 until 4) for (r in 0 until 4) {
            m[c * 4 + r] = (a.m[r].toDouble() * b.m[c * 4] + a.m[4 + r].toDouble() * b.m[c * 4 + 1] + a.m[8 + r].toDouble() * b.m[c * 4 + 2] + a.m[12 + r].toDouble() * b.m[c * 4 + 3]).toFloat()
        }
        return this
    }

    // These apply on the inside: the change happens before what the matrix already does.
    fun translate(x: Double, y: Double, z: Double): Mat4 { for (r in 0 until 4) m[12 + r] = (m[r] * x + m[4 + r] * y + m[8 + r] * z + m[12 + r]).toFloat(); return this }
    fun scale(k: Double) = scale(k, k, k)
    fun scale(x: Double, y: Double, z: Double): Mat4 { for (r in 0 until 4) { m[r] = (m[r] * x).toFloat(); m[4 + r] = (m[4 + r] * y).toFloat(); m[8 + r] = (m[8 + r] * z).toFloat() }; return this }

    /** Turns by [rz] about z, then [rx] about x, then [ry] about y. */
    fun rotate(rx: Double, ry: Double, rz: Double): Mat4 {
        val cx = cos(rx); val sx = sin(rx); val cy = cos(ry); val sy = sin(ry); val cz = cos(rz); val sz = sin(rz)
        val x0 = cy * cz + sy * sx * sz; val x1 = cx * sz; val x2 = -sy * cz + cy * sx * sz
        val y0 = -cy * sz + sy * sx * cz; val y1 = cx * cz; val y2 = sy * sz + cy * sx * cz
        val z0 = sy * cx; val z1 = -sx; val z2 = cy * cx
        for (r in 0 until 4) {
            val a = m[r]; val b = m[4 + r]; val c = m[8 + r]
            m[r] = (a * x0 + b * x1 + c * x2).toFloat(); m[4 + r] = (a * y0 + b * y1 + c * y2).toFloat(); m[8 + r] = (a * z0 + b * z1 + c * z2).toFloat()
        }
        return this
    }

    /** A camera at [eye] looking at [at]. */
    fun look(eye: V3, at: V3, up: V3): Mat4 {
        val z = (eye - at).norm(); val x = (up cross z).norm(); val y = z cross x
        for ((i, v) in arrayOf(x, y, z).withIndex()) { m[i] = v.x.toFloat(); m[4 + i] = v.y.toFloat(); m[8 + i] = v.z.toFloat(); m[12 + i] = (-(v dot eye)).toFloat() }
        m[3] = 0f; m[7] = 0f; m[11] = 0f; m[15] = 1f; return this
    }

    /** [fov] top to bottom in radians. [shift] moves the picture sideways, in half widths. */
    fun perspective(fov: Double, aspect: Double, near: Double, far: Double, shift: Double = 0.0): Mat4 {
        val t = 1 / tan(fov / 2); m.fill(0f); m[0] = (t / aspect).toFloat(); m[5] = t.toFloat(); m[8] = shift.toFloat()
        m[10] = ((far + near) / (near - far)).toFloat(); m[11] = -1f; m[14] = (2 * far * near / (near - far)).toFloat(); return this
    }

    /** Where [p] lands, before dividing by w. */
    fun transform(p: V3, w: Double = 1.0): V3 = V3(m[0] * p.x + m[4] * p.y + m[8] * p.z + m[12] * w, m[1] * p.x + m[5] * p.y + m[9] * p.z + m[13] * w, m[2] * p.x + m[6] * p.y + m[10] * p.z + m[14] * w)
    fun depth(p: V3) = m[3] * p.x + m[7] * p.y + m[11] * p.z + m[15]

    /** The matrix that undoes this one. */
    fun inverse(): Mat4 {
        val a = DoubleArray(16) { m[it].toDouble() }; val out = Mat4()
        /** Two by two pieces of the first and last two columns. */
        fun p(i: Int, j: Int) = a[i] * a[4 + j] - a[j] * a[4 + i]
        fun q(i: Int, j: Int) = a[8 + i] * a[12 + j] - a[8 + j] * a[12 + i]
        val d = p(0, 1) * q(2, 3) - p(0, 2) * q(1, 3) + p(0, 3) * q(1, 2) + p(1, 2) * q(0, 3) - p(1, 3) * q(0, 2) + p(2, 3) * q(0, 1)
        for (c in 0 until 4) {
            // the three rows other than c
            val (i, j, k) = (0 until 4).filter { it != c }; val s = if (c % 2 == 0) 1 else -1
            out.m[c * 4] = (s * (a[4 + i] * q(j, k) - a[4 + j] * q(i, k) + a[4 + k] * q(i, j)) / d).toFloat(); out.m[c * 4 + 1] = (-s * (a[i] * q(j, k) - a[j] * q(i, k) + a[k] * q(i, j)) / d).toFloat()
            out.m[c * 4 + 2] = (s * (a[12 + i] * p(j, k) - a[12 + j] * p(i, k) + a[12 + k] * p(i, j)) / d).toFloat(); out.m[c * 4 + 3] = (-s * (a[8 + i] * p(j, k) - a[8 + j] * p(i, k) + a[8 + k] * p(i, j)) / d).toFloat()
        }
        return out
    }
}
