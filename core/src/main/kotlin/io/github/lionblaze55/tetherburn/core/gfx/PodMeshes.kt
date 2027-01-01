/*
 * The shapes of a pod: its engines with everything bolted to them, the cockpit, and the moving parts.
 */
package io.github.lionblaze55.tetherburn.core.gfx

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Dial
import io.github.lionblaze55.tetherburn.core.data.Look
import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.gfx.Mat.DARK
import io.github.lionblaze55.tetherburn.core.gfx.Mat.GLASS
import io.github.lionblaze55.tetherburn.core.gfx.Mat.GLOW
import io.github.lionblaze55.tetherburn.core.gfx.Mat.HELMET
import io.github.lionblaze55.tetherburn.core.gfx.Mat.PAINT
import io.github.lionblaze55.tetherburn.core.gfx.Mat.SECOND
import io.github.lionblaze55.tetherburn.core.gfx.Mat.STEEL
import io.github.lionblaze55.tetherburn.core.gfx.Mat.TRIM
import io.github.lionblaze55.tetherburn.core.util.TAU
import io.github.lionblaze55.tetherburn.core.util.V3
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Pods are drawn chunkier than their profiles: this much fatter and longer. */
const val GIRTH = 1.75
const val LONG = 1.2

/**
 * An engine's outline from nose to tail, as pairs of z and radius, squashed by [xk] and [yk]. [p] is
 * how boxy it is, [bands] where the hoops go.
 */
class EngineShape(
    vararg val outline: Pair<Double, Double>, val p: Double = 2.0, val xk: Double = 1.0, val yk: Double = 1.0, val bands: List<Double> = emptyList(),
    /** Two bodies side by side, this far from the middle. */
    val twin: Double = 0.0, val hollow: Boolean = false, val spines: Boolean = false, /** An upright blade along the top and a shorter one below. */ val keel: Boolean = false, val rusty: Boolean = false,
) {
    val tail get() = outline.last()

    companion object {
        private val ALL = mapOf(
            "scrapjet" to EngineShape(2.1 to 0.2, 1.9 to 0.46, 1.1 to 0.56, -0.9 to 0.56, -1.3 to 0.42, -1.8 to 0.36, bands = listOf(0.7, -0.2), rusty = true),
            "longbore" to EngineShape(3.0 to 0.14, 2.7 to 0.34, 1.2 to 0.42, -1.2 to 0.42, -1.9 to 0.36, -2.4 to 0.42, bands = listOf(1.6, 0.5, -0.8)),
            "stack" to EngineShape(1.7 to 0.16, 1.45 to 0.34, 0.5 to 0.38, -1.2 to 0.38, -1.7 to 0.3, twin = 0.42, bands = listOf(0.2)),
            "ramscoop" to EngineShape(1.9 to 0.62, 1.5 to 0.5, 0.6 to 0.5, -1.0 to 0.56, -1.6 to 0.42, -2.0 to 0.42, hollow = true, bands = listOf(-0.3)),
            "blade" to EngineShape(3.1 to 0.05, 2.3 to 0.25, 1.1 to 0.44, -0.5 to 0.5, -1.5 to 0.42, -2.1 to 0.4, xk = 1.08, bands = listOf(0.6), keel = true),
            "hammer" to EngineShape(1.7 to 0.5, 1.5 to 0.92, 0.6 to 0.98, -1.1 to 0.9, -1.8 to 0.62, p = 3.6, yk = 0.72, xk = 1.05, bands = listOf(0.3, -0.5)),
            "vanguard" to EngineShape(2.5 to 0.12, 2.2 to 0.46, 1.2 to 0.6, -0.5 to 0.6, -1.3 to 0.5, -2.2 to 0.34, -2.5 to 0.38, bands = listOf(1.0, 0.1, -0.9)),
            "sunspear" to EngineShape(3.5 to 0.04, 2.6 to 0.3, 1.0 to 0.5, -0.6 to 0.56, -1.7 to 0.44, -2.5 to 0.3, -2.8 to 0.34, bands = listOf(0.4, -1.1), spines = true),
        )
        fun of(b: Build) = ALL.getValue(b[Slot.ENGINE])
    }
}

/** [out] is 1 for an engine on the right, -1 on the left: which side its fins and rams point. */
fun engineMesh(b: Build, out: Double): FloatArray {
    val m = Mesh(); val e = EngineShape.of(b)
    if (e.twin > 0) {
        engineBody(m, e, -e.twin); engineBody(m, e, e.twin)
        m.box(0.0, 0.0, 0.1, e.twin * 2, 0.2, 1.5, PAINT); m.box(0.0, 0.3, 0.1, e.twin * 1.4, 0.08, 2.1, SECOND)
    } else engineBody(m, e, 0.0)
    val mid = e.outline[e.outline.size / 2].second; val rx = mid * e.xk; val ry = mid * e.yk; val r = max(rx, ry)
    if (e.twin == 0.0) for (z in e.bands) m.ring(z, r * 0.98, 0.13, if (e.rusty) STEEL else TRIM, 16)
    if (e.hollow) { m.loft(listOf(Hoop(1.4, 0.46), Hoop(1.86, 0.58)), GLOW, 16); m.loft(listOf(Hoop(1.3, 0.3), Hoop(1.9, 0.03)), STEEL, 10) }
    if (e.spines) for (a in listOf(0.8, -0.8)) {
        m.plate(-1.0, 0.0, 1.8, 0.0, -0.4, 0.5, thick = 0.06, axis = V3(cos(a), -sin(a), 0.0), mat = TRIM) { u, v -> V3(sin(a) * (0.5 + v), cos(a) * (0.5 + v), u) }
    }
    if (e.keel) for ((up, k) in listOf(1.0 to 1.0, -1.0 to 0.5)) { // painted, with a steel edge in front
        fun on(u: Double, v: Double) = V3(0.0, up * (ry * 0.8 + v * k), u)
        m.plate(1.9, 0.0, -0.7, 0.66, -2.3, 0.82, -1.7, 0.0, thick = 0.11, axis = V3.X, mat = SECOND, place = ::on); m.plate(2.25, -0.03, 1.8, -0.05, -0.74, 0.59, -2.2, 0.74, -2.4, 0.94, -0.72, 0.77, thick = 0.07, axis = V3.X, mat = STEEL, place = ::on)
    }
    intake(m, b, e.outline[1].first - 0.1, r)
    m.box(0.0, ry * 0.98 + 0.08, -0.2, 0.14, 0.16, 1.1, STEEL); m.box(0.0, ry * 0.98 + 0.17, -0.75, 0.22, 0.06, 0.22, DARK)
    stabilisers(m, b, e, out, rx, ry)
    nose(m, b, e, rx, ry)
    addOns(m, b, out, rx, ry)
    nozzle(m, b, e)
    plating(m, b, e, rx, ry)
    ram(m, b, out, rx, ry)
    val size = b[Dial.ENGINE_SIZE]
    return m.scaled(size * GIRTH, size * GIRTH, size * b[Dial.ENGINE_LENGTH] * LONG).array()
}

private fun engineBody(m: Mesh, e: EngineShape, cx: Double) {
    val hoops = e.outline.map { (z, r) -> Hoop(z, r * e.xk, r * e.yk, cx, p = e.p) }; val n = 22; val last = hoops.size - 2
    m.loft(hoops, n) { k -> if (k == 0) (if (e.hollow) DARK else TRIM) else if (k >= last) DARK else PAINT }
    // panel seams
    for (q in 1 until last) {
        val z = (hoops[q].z + hoops[q + 1].z) / 2; val r = max(hoops[q].rx, hoops[q + 1].rx) * 1.012
        m.loft(listOf(Hoop(z - 0.012, r, r * (e.yk / e.xk), cx, p = e.p), Hoop(z + 0.012, r, r * (e.yk / e.xk), cx, p = e.p)), DARK, n)
    }
    // the tail: a glowing pipe inside a ring of petals
    val (z, r) = e.tail; val rx = r * e.xk; val ry = r * e.yk
    m.loft(listOf(Hoop(z, rx, ry, cx, p = e.p), Hoop(z + 0.32, rx * 0.74, ry * 0.74, cx, p = e.p)), DARK, n, back = GLOW)
    fun petal(a: Double, k: Double, z: Double) = V3(cx + cos(a) * rx * k, sin(a) * ry * k, z)
    for (q in 0 until 10) {
        val a = (q + 0.06) / 10 * TAU; val c = (q + 0.94) / 10 * TAU; val mat = if (q % 2 == 1) STEEL else TRIM
        m.quad(petal(a, 1.1, z + 0.42), petal(c, 1.1, z + 0.42), petal(c, 1.02, z - 0.16), petal(a, 1.02, z - 0.16), mat)
        m.quad(petal(a, 0.93, z + 0.2), petal(c, 0.93, z + 0.2), petal(c, 0.98, z - 0.16), petal(a, 0.98, z - 0.16), DARK)
        m.quad(petal(a, 1.02, z - 0.16), petal(c, 1.02, z - 0.16), petal(c, 0.94, z - 0.16), petal(a, 0.94, z - 0.16), mat)
    }
    m.loft(listOf(Hoop(z + 0.16, rx * 0.36, ry * 0.36, cx), Hoop(z - 0.1, 0.02, 0.02, cx)), DARK, 10)
    // a collar of bolts, and the side panels
    val a = hoops[max(1, hoops.size - 3)]; val z0 = a.z - 0.18
    m.loft(listOf(-0.1 to 1.05, -0.02 to 1.1, 0.16 to 1.1, 0.24 to 1.02).map { (dz, k) -> Hoop(z0 + dz, a.rx * k, a.ry * k, cx, p = e.p) }, SECOND, n)
    for (q in 0 until 8) { val t = q / 8.0 * TAU + 0.39; m.box(cx + cos(t) * a.rx * 1.09, sin(t) * a.ry * 1.09, z0 + 0.07, 0.07, 0.07, 0.1, DARK) }
    if (e.twin == 0.0) {
        val zf = (hoops[1].z + hoops[2].z) / 2
        bothSides { m.box(it * a.rx * 0.99, 0.0, (z0 + zf) / 2, 0.09, a.ry * 0.34, abs(zf - z0) * 0.62, DARK) }
        for (q in 0 until 4) bothSides { m.box(it * a.rx * 1.03, 0.0, z0 + 0.45 + q * 0.24, 0.07, a.ry * 0.42, 0.07, TRIM) }
    }
    if (!e.hollow) { val (zn, rn) = e.outline[0]; m.loft(listOf(Hoop(zn + 0.01, rn * 0.8, cx = cx), Hoop(zn + 0.12, 0.01, cx = cx)), STEEL, 10) }
}

private fun intake(m: Mesh, b: Build, z: Double, r: Double) {
    when (b[Slot.INTAKE]) {
        "ring" -> m.ring(z, r * 0.86, 0.24, TRIM, 16)
        "scoop" -> m.loft(listOf(Hoop(z - 0.9, 0.2, 0.12, cy = r * 0.95, p = 3.0), Hoop(z, 0.28, 0.22, cy = r + 0.14, p = 3.0), Hoop(z + 0.05, 0.28, 0.22, cy = r + 0.14, p = 3.0)), TRIM, 8, back = DARK)
        "twin" -> bothSides { m.loft(listOf(Hoop(z - 0.8, 0.1, 0.2, it * r * 0.96, p = 3.0), Hoop(z, 0.17, 0.26, it * (r + 0.1), p = 3.0)), TRIM, 8, back = DARK) }
        "cryo" -> { m.ring(z, r * 0.9, 0.3, GLOW, 16); m.ring(z - 0.5, r * 0.96, 0.12, GLOW, 16) }
        else -> { m.ring(z, r * 0.84, 0.08, STEEL, 12); for (q in 0 until 6) { val a = q / 6.0 * TAU; m.box(cos(a) * r * 0.6, sin(a) * r * 0.6, z, 0.025, 0.025, 0.1, STEEL) } }
    }
}

private fun stabilisers(m: Mesh, b: Build, e: EngineShape, out: Double, rx: Double, ry: Double) {
    val size = b[Dial.FINS]; val z = e.tail.first
    fun fin(angle: Double, vararg outline: Double, mat: Int = SECOND) {
        val c = cos(angle); val s = sin(angle)
        m.plate(*outline, thick = 0.06, axis = V3(c, -s, 0.0), mat = mat) { u, v -> V3(s * (rx * 0.85 + v * size), c * (ry * 0.85 + v * size), z + u * size) }
    }
    when (b[Slot.STAB]) {
        "swept" -> { fin(out * 1.57, 0.1, 0.0, 1.0, 0.0, -0.3, 0.75, -0.6, 0.75); fin(0.0, 0.1, 0.0, 0.9, 0.0, -0.2, 0.55, -0.45, 0.55) }
        "twinfin" -> for (a in listOf(0.55, -0.55)) fin(a, 0.1, 0.0, 0.9, 0.0, 0.1, 0.95, -0.25, 0.95)
        "xwing" -> for (a in listOf(0.785, -0.785, 2.356, -2.356)) fin(a, 0.1, 0.0, 1.0, 0.0, -0.1, 0.6, -0.4, 0.6)
        "blades" -> for (a in listOf(out * 1.2, out * -0.2)) fin(a, 0.6, 0.0, 1.4, 0.0, -0.8, 1.15, -1.0, 1.1, mat = TRIM)
        "ring" -> { for (a in listOf(0.0, 2.09, -2.09)) fin(a, 0.1, 0.0, 0.5, 0.0, 0.1, 0.55, -0.1, 0.55); m.ring(z - 0.05, rx + 0.55 * size, 0.4, SECOND, 18) }
        else -> fin(out * 1.57, 0.05, 0.0, 0.45, 0.0, 0.05, 0.3, -0.1, 0.3)
    }
}

private fun nose(m: Mesh, b: Build, e: EngineShape, rx: Double, ry: Double) {
    val (z, r) = e.outline[0]
    when (b[Look.NOSE]) {
        "spike" -> m.loft(listOf(Hoop(z - 0.1, 0.12), Hoop(z + 1.4, 0.015)), STEEL, 8)
        "ram" -> { m.box(0.0, 0.0, z + 0.05, rx * 2.1, ry * 1.3, 0.22, TRIM); m.box(0.0, -ry * 0.4, z + 0.2, rx * 1.6, 0.14, 0.3, DARK) }
        "fork" -> bothSides { m.loft(listOf(Hoop(z - 0.3, 0.07, cx = it * rx * 0.55), Hoop(z + 1.1, 0.012, cx = it * rx * 0.7)), STEEL, 6) }
        "bull" -> { for (y in listOf(-0.22, 0.22)) m.box(0.0, y, z + 0.2, rx * 2.3, 0.09, 0.12, STEEL); bothSides { m.box(it * rx * 0.9, 0.0, z + 0.05, 0.1, 0.6, 0.4, STEEL) } }
        "cone" -> m.loft(listOf(Hoop(z - 0.1, max(0.16, r)), Hoop(z + 1.1, 0.05)), TRIM, 12)
        "teeth" -> for (i in -2..2) m.plate(0.0, -0.1, 0.42, -0.1, 0.03, 0.22, thick = 0.1, axis = V3.X, mat = HELMET) { u, v -> V3(i * 0.16, -ry * 0.45 - v * 0.9, z - 0.1 + u) }
        "drill" -> for (q in 0 until 5) m.loft(listOf(Hoop(z - 0.1 + q * 0.24, max(0.05, 0.3 - q * 0.06)), Hoop(z + 0.12 + q * 0.24, max(0.03, 0.26 - q * 0.06))), STEEL, 6)
        "visor" -> m.loft(listOf(Hoop(z - 0.6, rx * 1.02, ry * 0.3, cy = ry * 0.35), Hoop(z + 0.1, rx * 0.9, ry * 0.22, cy = ry * 0.3)), GLASS, 10, back = GLASS)
    }
}

private fun addOns(m: Mesh, b: Build, out: Double, rx: Double, ry: Double) {
    when (b[Look.GREEBLE]) {
        "pipes" -> for (z in listOf(-0.4, 0.2, 0.8)) m.loft(listOf(Hoop(z - 0.5, 0.06, cx = out * (rx + 0.08), cy = z * 0.05), Hoop(z + 0.4, 0.07, cx = out * (rx + 0.08), cy = z * 0.05)), STEEL, 6, back = DARK)
        "antenna" -> { for (s in listOf(-0.1, 0.15)) m.box(s * rx, ry + 0.5, s * 2 - 0.5, 0.025, 1.0, 0.025, DARK); m.box(-0.1 * rx, ry + 1, -0.7, 0.07, 0.07, 0.07, GLOW) }
        "tanks" -> bothSides { s -> m.loft(listOf(-0.8 to 0.04, -0.7 to 0.17, 0.6 to 0.17, 0.7 to 0.04).map { (z, r) -> Hoop(z, r, cx = s * (rx + 0.14), cy = -0.15) }, TRIM, 8) }
        "strakes" -> bothSides { m.box(it * (rx + 0.03), 0.0, 0.2, 0.05, 0.1, 2.4, TRIM) }
        "vents" -> for (i in 0 until 5) m.box(0.0, ry, 0.7 - i * 0.3, rx, 0.05, 0.12, DARK)
        "rivets" -> for (z in listOf(0.8, -0.6)) for (i in 0 until 8) { val a = i / 8.0 * TAU; m.box(cos(a) * rx, sin(a) * ry, z, 0.08, 0.08, 0.08, STEEL) }
        "lights" -> for (i in 0 until 6) m.box(out * (rx + 0.02), -ry * 0.2, 1 - i * 0.4, 0.05, 0.08, 0.18, GLOW)
        "cables" -> for (i in 0 until 3) {
            val y = -0.2 + i * 0.18
            m.loft(listOf(Hoop(1.0, 0.04, cx = out * (rx + 0.06), cy = y), Hoop(0.0, 0.04, cx = out * (rx + 0.18), cy = y - 0.15), Hoop(-1.0, 0.04, cx = out * (rx + 0.06), cy = y)), DARK, 5)
        }
    }
}

private fun nozzle(m: Mesh, b: Build, e: EngineShape) {
    val z = e.tail.first; val rx = e.tail.second * e.xk; val ry = e.tail.second * e.yk
    when (b[Slot.NOZZLE]) {
        "flare" -> m.loft(listOf(Hoop(z + 0.05, rx * 0.95, ry * 0.95, p = e.p), Hoop(z - 0.45, rx * 1.35, ry * 1.35, p = e.p)), STEEL, 16)
        "vector" -> for (i in 0 until 4) {
            val a = i / 4.0 * TAU + 0.785
            m.plate(0.0, 0.0, 0.5, 0.0, 0.5, 0.08, 0.0, 0.12, thick = 0.05, axis = V3(-sin(a), cos(a), 0.0), mat = STEEL) { u, v -> V3(cos(a) * (rx * 0.8 + v), sin(a) * (ry * 0.8 + v), z - u) }
        }
        "twinport" -> for (x in listOf(-0.5, 0.5)) m.loft(listOf(Hoop(z + 0.1, rx * 0.42, cx = x * rx), Hoop(z - 0.35, rx * 0.42, cx = x * rx)), DARK, 10, back = GLOW)
        "burner" -> { m.ring(z - 0.15, rx * 1.02, 0.3, GLOW, 16); m.ring(z - 0.5, rx * 0.9, 0.14, STEEL, 16) }
    }
}

private fun plating(m: Mesh, b: Build, e: EngineShape, rx: Double, ry: Double) {
    val kind = b[Slot.PLATING]; if (kind == "bare") return
    val bands = when (kind) { "sheet" -> 2; "riveted" -> 3; else -> 4 }; val mat = when (kind) { "ablative" -> DARK; "reactive" -> TRIM; else -> STEEL }
    for (q in 0 until bands) { val z = 1.1 - q * (2.2 / (bands - 1)); m.loft(listOf(Hoop(z - 0.28, rx * 1.06, ry * 1.06, p = e.p), Hoop(z + 0.28, rx * 1.06, ry * 1.06, p = e.p)), mat, 16) }
    if (kind == "reactive") for (i in 0 until 6) { val a = i / 6.0 * TAU; m.box(cos(a) * rx * 1.12, sin(a) * ry * 1.12, 0.2, 0.22, 0.22, 0.5, DARK) }
}

private fun ram(m: Mesh, b: Build, out: Double, rx: Double, ry: Double) {
    when (b[Slot.RAM]) {
        "bumper" -> for (y in listOf(-0.15, 0.2)) m.box(out * (rx + 0.18), y * ry, 0.2, 0.1, 0.1, 2.6, STEEL)
        "blades" -> m.plate(1.4, 0.0, -1.2, 0.0, -1.6, 0.5, 0.9, 0.32, thick = 0.06, axis = V3.Y, mat = STEEL) { u, v -> V3(out * (rx + 0.05 + v), 0.0, u) }
        "spikes" -> for (z in listOf(0.9, -0.4)) for (i in 0 until 8) {
            val a = i / 8.0 * TAU; m.loft(listOf(Hoop(z, 0.07, cx = cos(a) * rx, cy = sin(a) * ry), Hoop(z + 0.01, 0.01, cx = cos(a) * (rx + 0.42), cy = sin(a) * (ry + 0.42))), STEEL, 5)
        }
        "shock" -> { m.box(out * (rx + 0.12), 0.0, 0.3, 0.14, 0.3, 2.2, STEEL); for (i in 0 until 4) m.box(out * (rx + 0.2), 0.0, 1.1 - i * 0.55, 0.06, 0.36, 0.08, GLOW) }
    }
}

/** Where a pilot sits and how big they are drawn there. */
class Seat(val y: Double, val z: Double, val size: Double)

/** A cockpit's outline from nose to tail, like [EngineShape]. [canopy] is "screen", "port", "slit" or "bubble". */
private class CockpitShape(vararg val outline: Pair<Double, Double>, val p: Double, val yk: Double, val canopy: String = "bubble", val halo: Boolean = false, val seat: (Double) -> Seat) {
    val mid = outline[outline.size / 2].second
    val top = mid * yk
}

private val COCKPITS = mapOf(
    "tub" to CockpitShape(1.5 to 0.1, 1.2 to 0.5, 0.2 to 0.72, -0.9 to 0.72, -1.3 to 0.5, p = 2.6, yk = 0.75, canopy = "screen") { Seat(it + 0.24, -0.15, 0.8) },
    "dart" to CockpitShape(2.2 to 0.04, 1.3 to 0.3, 0.1 to 0.5, -1.0 to 0.48, -1.5 to 0.26, p = 2.0, yk = 0.72) { Seat(it * 0.92, -0.05, 0.62) },
    "bathy" to CockpitShape(1.05 to 0.08, 0.85 to 0.6, 0.3 to 0.98, -0.3 to 0.98, -0.85 to 0.6, -1.05 to 0.08, p = 2.0, yk = 0.95, canopy = "port") { Seat(it * 0.48, 0.3, 0.8) },
    "wedge" to CockpitShape(2.0 to 0.06, 1.0 to 0.5, -0.3 to 0.9, -1.3 to 0.88, -1.5 to 0.5, p = 3.0, yk = 0.42, canopy = "slit") { Seat(it * 0.9, 0.15, 0.62) },
    "needle" to CockpitShape(3.0 to 0.02, 1.7 to 0.24, 0.2 to 0.42, -1.0 to 0.4, -1.6 to 0.2, p = 2.0, yk = 0.85) { Seat(it * 0.88, -0.05, 0.55) },
    "manta" to CockpitShape(1.9 to 0.1, 0.9 to 0.7, -0.2 to 1.3, -1.1 to 1.25, -1.4 to 0.6, p = 2.4, yk = 0.32) { Seat(it * 0.95, -0.15, 0.6) },
    "bulwark" to CockpitShape(1.7 to 0.5, 1.1 to 0.92, -0.2 to 1.05, -1.3 to 1.0, -1.6 to 0.7, p = 5.0, yk = 0.72, canopy = "slit") { Seat(it * 0.85, 0.2, 0.62) },
    "halo" to CockpitShape(2.4 to 0.04, 1.4 to 0.4, 0.1 to 0.68, -1.1 to 0.62, -1.7 to 0.28, p = 2.2, yk = 0.6, halo = true) { Seat(it * 0.88, -0.1, 0.64) },
)

/** How far forward and back the cockpit of [b] reaches, before its size slider. */
internal fun cockpitEnds(b: Build) = COCKPITS.getValue(b[Slot.COCKPIT]).outline.let { it.first().first to it.last().first }

/** The glass is apart from the [body] so it can be drawn see-through, last. */
class CockpitMesh(val body: FloatArray, val glass: FloatArray, val seat: Seat)

fun cockpitMesh(b: Build): CockpitMesh {
    val m = Mesh(); val c = COCKPITS.getValue(b[Slot.COCKPIT]); val o = c.outline; val yk = c.yk; val mid = c.mid; val top = c.top; val (zTail, rTail) = o.last()
    m.loft(o.map { (z, r) -> Hoop(z, r, r * yk, p = c.p) }, 24, front = DARK) { if (it == 0) TRIM else PAINT }
    // headlights, tail pipe and dashboard
    bothSides { m.box(it * o[1].second * 0.55, o[1].second * yk * 0.1, o[1].first + 0.02, 0.12, 0.07, 0.06, GLOW) }
    m.loft(listOf(Hoop(zTail + 0.05, rTail * 0.35, cy = -rTail * yk * 0.1), Hoop(zTail - 0.18, rTail * 0.42, cy = -rTail * yk * 0.1)), DARK, 12, back = GLOW)
    m.box(0.0, top * 0.25, 0.35, mid * 0.9, 0.06, 0.25, DARK); m.box(0.0, top * 0.25 + 0.05, 0.36, mid * 0.7, 0.04, 0.18, GLOW)
    m.box(0.0, top * 0.2, 0.15, 0.05, 0.05, 0.35, STEEL); m.box(0.0, top * 0.2, 0.0, 0.42, 0.05, 0.05, STEEL)
    bothSides {
        m.box(it * 0.21, top * 0.2, 0.0, 0.05, 0.14, 0.05, DARK)
        m.loft(listOf(Hoop(o[1].first * 0.6, 0.04, 0.07, it * mid * 0.98, p = 3.0), Hoop(o[1].first * 0.2, 0.09, 0.12, it * mid * 1.02, p = 3.0)), TRIM, 8, back = DARK)
    }
    when (c.canopy) {
        "screen" -> {
            m.plate(0.0, 0.0, 0.9, 0.0, 0.75, 0.46, 0.15, 0.46, thick = 0.03, axis = V3(0.0, 0.5, 0.86), mat = GLASS) { u, v -> V3(u - 0.45, top - 0.05 + v, 0.72 - v * 0.5) }
            m.ring(-0.1, mid * 0.7, 0.08, DARK, 12, cy = top * 0.72)
        }
        "port" -> {
            m.loft(listOf(Hoop(0.25, 0.02, 0.02, cy = top * 0.28), Hoop(0.55, 0.5, 0.44, cy = top * 0.28), Hoop(0.92, 0.52, 0.46, cy = top * 0.28), Hoop(1.02, 0.02, 0.02, cy = top * 0.28)), GLASS, 14)
            m.ring(0.72, 0.52, 0.1, STEEL, 14, cy = top * 0.28)
        }
        "slit" -> { m.box(0.0, top * 0.82, 0.4, mid * 1.3, 0.2, 0.9, GLASS); m.box(0.0, top * 0.9, -0.3, mid * 1.4, 0.14, 0.7, DARK) }
        else -> { val y = top * 0.76; m.loft(listOf(Hoop(1.1, 0.03, 0.02, cy = y), Hoop(0.6, 0.34, 0.3, cy = y), Hoop(-0.1, 0.42, 0.4, cy = y), Hoop(-0.8, 0.3, 0.25, cy = y), Hoop(-1.1, 0.03, 0.02, cy = y)), GLASS, 12) }
    }
    if (c.halo) for (i in 0 until 14) { val a = i / 14.0 * TAU; m.box(cos(a) * 0.72 * 1.1, top * 0.75 + sin(a) * 0.72, -0.1, 0.13, 0.13, 0.13, GLOW) }
    cockpitExtras(m, b, zTail, o[o.size - 2].second * yk, mid, top, o[0].first)
    m.box(0.0, 0.0, o[0].first + 0.03, 0.1, 0.1, 0.2, DARK)
    bothSides { m.box(it * mid * 0.85, -top * 0.5, -0.2, 0.18, 0.2, 1.2, DARK) }
    m.box(0.0, top * 0.2, zTail + 0.05, mid * 0.8, top * 0.6, 0.1, GLOW)

    val size = b[Dial.COCKPIT_SIZE]; val all = m.scaled(size, size, size).array(); val face = Mesh.STRIDE * 3
    val glass = (all.indices step face).filter { all[it + 6] == GLASS.toFloat() }.toSet()
    fun pick(want: Boolean): FloatArray { val from = (all.indices step face).filter { (it in glass) == want }; return FloatArray(from.size * face) { all[from[it / face] + it % face] } }
    val seat = c.seat(top); return CockpitMesh(pick(false), pick(true), Seat(seat.y * size, seat.z * size, seat.size * size))
}

private fun cockpitExtras(m: Mesh, b: Build, z: Double, back: Double, mid: Double, top: Double, zNose: Double) {
    when (b[Look.SPOILER]) {
        "lip" -> m.box(0.0, back * 0.9, z + 0.15, mid * 1.3, 0.07, 0.5, SECOND)
        "wing" -> { m.box(0.0, back + 0.45, z + 0.1, mid * 2.4, 0.05, 0.55, SECOND); for (s in listOf(-0.5, 0.5)) m.box(s * mid, back + 0.2, z + 0.15, 0.05, 0.5, 0.3, DARK) }
        "tall" -> { m.box(0.0, back + 0.95, z - 0.05, mid * 2.2, 0.06, 0.6, TRIM); for (s in listOf(-0.6, 0.6)) m.box(s * mid, back + 0.45, z + 0.1, 0.06, 1.0, 0.34, DARK) }
        "twin" -> for (s in listOf(-0.6, 0.6)) m.plate(0.0, 0.0, 0.8, 0.0, 0.1, 0.8, -0.3, 0.8, thick = 0.05, axis = V3.X, mat = SECOND) { u, v -> V3(s * mid + s * v * 0.3, back * 0.7 + v, z + u) }
        "dorsal" -> m.plate(0.0, 0.0, 1.1, 0.0, -0.2, 0.95, -0.45, 0.9, thick = 0.07, axis = V3.X, mat = SECOND) { u, v -> V3(0.0, back * 0.85 + v, z + u - 0.1) }
        "roll" -> { m.box(0.0, back + 0.42, z + 0.6, mid * 1.3, 0.08, 0.08, STEEL); bothSides { m.box(it * mid * 0.62, back + 0.1, z + 0.6, 0.08, 0.7, 0.08, STEEL) } }
        "canard" -> bothSides { m.plate(0.0, 0.0, 0.6, 0.0, 0.2, 0.7, thick = 0.05, axis = V3.Y, mat = SECOND) { u, v -> V3(it * (mid * 0.9 + v), -top * 0.1, zNose * 0.55 - u) } }
    }
}

/** The plate between the engines of a Winged Twin. */
fun wingMesh(): FloatArray {
    val m = Mesh(); m.plate(-1.0, -0.9, 1.0, -0.9, 1.0, 0.5, 0.6, 0.9, -0.6, 0.9, -1.0, 0.5, thick = 0.14, axis = V3.Y, mat = SECOND) { u, v -> V3(u, 0.0, v) }
    m.box(0.0, 0.08, -0.7, 1.6, 0.06, 0.25, TRIM); m.box(0.0, 0.08, 0.65, 1.1, 0.06, 0.12, GLOW); return m.array()
}

/** An air brake, hinged at the middle and reaching back. */
fun flapMesh(): FloatArray {
    val m = Mesh(); m.plate(-0.5, 0.0, 0.5, 0.0, 0.42, -1.0, -0.42, -1.0, thick = 0.035, axis = V3.Y, mat = SECOND) { u, v -> V3(u, 0.0, v) }
    m.box(0.0, -0.03, -0.5, 0.08, 0.04, 0.9, DARK); for (s in listOf(-0.3, 0.3)) m.box(s, 0.03, -0.02, 0.08, 0.06, 0.08, STEEL); return m.array()
}
