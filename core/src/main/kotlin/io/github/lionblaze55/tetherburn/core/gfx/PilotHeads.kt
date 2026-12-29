/*
 * The heads of the ten kinds of racer, and headgear. A head has the middle of its skull at zero and
 * looks along +z; Bones.head scales it.
 */
package io.github.lionblaze55.tetherburn.core.gfx

import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.gfx.Mat.DARK
import io.github.lionblaze55.tetherburn.core.gfx.Mat.EYE
import io.github.lionblaze55.tetherburn.core.gfx.Mat.GLASS
import io.github.lionblaze55.tetherburn.core.gfx.Mat.HAIR
import io.github.lionblaze55.tetherburn.core.gfx.Mat.HELMET
import io.github.lionblaze55.tetherburn.core.gfx.Mat.MOUTH
import io.github.lionblaze55.tetherburn.core.gfx.Mat.SKIN
import io.github.lionblaze55.tetherburn.core.gfx.Mat.STEEL
import io.github.lionblaze55.tetherburn.core.gfx.Mat.TRIM
import io.github.lionblaze55.tetherburn.core.gfx.Mat.WHITE
import io.github.lionblaze55.tetherburn.core.util.V3
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * An eye of radius [r] with an iris and pupil. [lid] is how far down the upper lid comes, from 1 (wide
 * open) to 0 (half shut), and [scowl] tips it down towards the nose. [slit] pupils stand upright.
 */
private fun Mesh.eye(x: Double, y: Double, z: Double, r: Double, iris: Double = 0.62, lid: Double = 0.5, scowl: Double = 0.35, slit: Boolean = false, skin: Int = SKIN) {
    val s = if (x < 0) -1 else 1; val i = r * iris
    ball(x, y, z, r, r, r * 0.6, WHITE, 16); ball(x - s * r * 0.06, y - r * 0.05, z + r * 0.36, i, i * (if (slit) 1.1 else 1.0), i * 0.42, EYE, 14)
    if (slit) ball(x - s * r * 0.06, y - r * 0.05, z + r * 0.58, i * 0.2, i * 0.85, i * 0.12, DARK, 8) else ball(x - s * r * 0.06, y - r * 0.05, z + r * 0.54, i * 0.52, i * 0.52, i * 0.2, DARK, 10)
    ball(x + r * 0.12, y + r * 0.16, z + r * 0.68, r * 0.15, r * 0.15, r * 0.06, WHITE, 8)
    if (lid >= 1) return
    // a slice of a slightly bigger ball, tipped by moving each corner
    val top = 1.1 * r; val n = 14; val rows = 5
    fun p(row: Int, k: Int): V3 { val a = k * 2 * Math.PI / n; val h = lid + (1 - lid) * row / rows; val w = sqrt((1 - h * h).coerceAtLeast(0.0)); val dx = cos(a) * w; return V3(x + dx * top, y + h * top + (if (row == 0) dx * s * scowl * r else 0.0), z + sin(a) * w * top * 0.72) }
    for (row in 0 until rows) for (k in 0 until n) quad(p(row, k), p(row, k + 1), p(row + 1, k + 1), p(row + 1, k), skin)
}

/** A line of a mouth [w] to each side at [y], following a face that is [z] deep in the middle. [smile] lifts the corners. */
private fun Mesh.mouth(y: Double, z: Double, w: Double, smile: Double, round: Double, r: Double = 0.009) {
    fun p(i: Int): V3 { val x = i / 5.0 * w; return V3(x, y + smile * (i / 5.0) * (i / 5.0), z - round * x * x) }
    for (i in -5 until 5) limb(p(i), p(i + 1), 0.0, r * (if (i == -5) 0.5 else 1.0), 1.0, r * (if (i == 4) 0.5 else 1.0), mat = MOUTH, n = 6)
}

/** A bend through [points], each with its thickness. */
private fun Mesh.horn(mat: Int, n: Int, vararg points: Pair<V3, Double>) { for ((a, b) in points.asList().zipWithNext()) limb(a.first, b.first, 0.0, a.second, 1.0, b.second, mat = mat, n = n) }
/** A flat feather or leaf from [a] to [b], [w] to each side and [t] thick. */
private fun Mesh.feather(a: V3, b: V3, w: Double, t: Double, mat: Int) = along(a, b, listOf(Hoop(0.0, t, w * 0.35), Hoop(0.4, t, w), Hoop(0.8, t, w * 0.75), Hoop(1.0, t * 0.4, w * 0.1)), mat, 8, capped = true)

internal fun Mesh.head(p: Pilot) {
    val f = p.feature; val covered = p.headgear != "none" && p.headgear != "goggles"
    when (p.species) {
        "vaskari" -> vaskari(f); "ollo" -> ollo(f); "krinn" -> krinn(f); "thrask" -> thrask(f); "mireling" -> mireling(f)
        "sereth" -> sereth(f); "quill" -> quill(f); "golvar" -> golvar(f); "nyx" -> nyx(f, covered); else -> human(f, covered)
    }
    headgear(p)
}

private fun Mesh.human(f: Double, covered: Boolean) {
    ball(0.0, 0.06, -0.02, 0.208, 0.215, 0.222, SKIN, 20)
    tower(listOf(Hoop(-0.215, 0.055, 0.05, cy = 0.105), Hoop(-0.2, 0.09, 0.085, cy = 0.09), Hoop(-0.14, 0.142, 0.145, cy = 0.05), Hoop(-0.05, 0.186, 0.19, cy = 0.015), Hoop(0.05, 0.202, 0.205, cy = 0.0)), SKIN, 20, front = SKIN)
    limb(V3(0.0, 0.045, 0.19), V3(0.0, -0.025, 0.245), 0.0, 0.02, 1.0, 0.033, mat = SKIN, n = 10)
    bothSides { s ->
        ball(s * 0.208, 0.005, -0.02, 0.03, 0.055, 0.042, SKIN, 10); eye(s * 0.085, 0.035, 0.158, 0.06, lid = 0.5, scowl = 0.15)
        limb(V3(s * 0.035, 0.115, 0.208), V3(s * 0.145, 0.13, 0.165), 0.0, 0.021, 1.0, 0.012, mat = HAIR, n = 8)
        tower(listOf(Hoop(-0.03, 0.01, 0.02, s * 0.2, 0.02), Hoop(0.08, 0.016, 0.05, s * 0.2, 0.02)), HAIR, 8)
    }
    mouth(-0.108, 0.196, 0.062, 0.022, 9.0)
    tower(curved(listOf(Hoop(-0.09, 0.17, 0.12, cy = -0.1), Hoop(0.0, 0.214, 0.17, cy = -0.07), Hoop(0.12, 0.224, 0.215, cy = -0.035), Hoop(0.2, 0.196, 0.205, cy = -0.02), Hoop(0.26, 0.13, 0.145, cy = -0.02), Hoop(0.285, 0.02, 0.02, cy = -0.02))), HAIR, 20, HAIR, HAIR)
    // swept-back tufts, longer with the slider
    if (!covered) for ((x, z, lean) in listOf(Triple(-0.13, 0.12, -0.6), Triple(-0.05, 0.15, -0.25), Triple(0.04, 0.155, 0.2), Triple(0.125, 0.12, 0.6), Triple(-0.09, 0.0, -0.4), Triple(0.03, 0.02, 0.05), Triple(0.11, -0.02, 0.5), Triple(0.0, -0.14, 0.0)))
        horn(HAIR, 9, V3(x, 0.19, z) to 0.07, V3(x * 1.05 + lean * 0.03, 0.27 + f * 0.09, z - 0.02) to 0.055, V3(x * 1.1 + lean * 0.1, 0.31 + f * 0.2, z - 0.13) to 0.006)
}

private fun Mesh.vaskari(f: Double) {
    ball(0.0, 0.055, -0.05, 0.19, 0.185, 0.21, SKIN, 18)
    loft(curved(listOf(Hoop(-0.02, 0.17, 0.15, cy = 0.01), Hoop(0.1, 0.155, 0.115, cy = 0.0), Hoop(0.24, 0.115, 0.075, cy = -0.02), Hoop(0.37, 0.098, 0.062, cy = -0.028), Hoop(0.44, 0.07, 0.046, cy = -0.033), Hoop(0.465, 0.02, 0.015, cy = -0.035))), SKIN, 18, back = SKIN)
    loft(curved(listOf(Hoop(-0.02, 0.15, 0.07, cy = -0.11), Hoop(0.2, 0.108, 0.045, cy = -0.12), Hoop(0.36, 0.08, 0.034, cy = -0.115), Hoop(0.42, 0.035, 0.015, cy = -0.11))), SKIN, 16, SKIN, SKIN)
    loft(listOf(Hoop(0.02, 0.158, 0.012, cy = -0.083), Hoop(0.22, 0.119, 0.011, cy = -0.088), Hoop(0.38, 0.092, 0.01, cy = -0.086), Hoop(0.435, 0.05, 0.008, cy = -0.08)), MOUTH, 14, back = MOUTH)
    bothSides { s ->
        for ((x, z) in listOf(0.118 to 0.2, 0.105 to 0.28, 0.092 to 0.35, 0.062 to 0.415)) limb(V3(s * x, -0.072, z), V3(s * x, -0.112, z + 0.006), 0.0, 0.012, 1.0, 0.002, mat = WHITE, n = 6)
        eye(s * 0.118, 0.11, 0.1, 0.068, iris = 0.82, lid = 0.4, scowl = 0.5, slit = true); ball(s * 0.034, 0.002, 0.44, 0.014, 0.012, 0.014, DARK, 8)
        limb(V3(s * 0.06, 0.135, 0.17), V3(s * 0.15, 0.2, -0.02), 0.0, 0.028, 1.0, 0.018, mat = SKIN, n = 8)
        // a frill on bony ribs
        val reach = 0.24 + f * 0.24; val root = V3(s * 0.15, 0.03, -0.08)
        fun rib(q: Int): V3 { val a = -0.7 + q * 0.48; val k = reach * (if (q == 0 || q == 4) 0.78 else 1.0); return root + V3(s * cos(a) * k, sin(a) * k, -0.1 - k * 0.25) }
        for (q in 0 until 4) { val mid = V3.mix(rib(q), rib(q + 1), 0.5) * 0.93 + root * 0.07; quad(root, rib(q), mid, rib(q + 1), HAIR); quad(root, rib(q + 1), mid, rib(q), HAIR) }
        for (q in 0..4) limb(root, root + (rib(q) - root) * 1.06, 0.0, 0.017, 1.0, 0.005, mat = SKIN, n = 6)
    }
    for (q in 0 until 5) limb(V3(0.0, 0.22 - q * 0.05, 0.0 - q * 0.055), V3(0.0, 0.3 - q * 0.05, -0.08 - q * 0.065), 0.0, 0.035, 1.0, 0.004, mat = HAIR, n = 7)
}

private fun Mesh.ollo(f: Double) {
    ball(0.0, 0.0, 0.0, 0.31, 0.2, 0.27, SKIN, 22); ball(0.0, -0.09, 0.05, 0.275, 0.13, 0.24, SKIN, 20); mouth(-0.095, 0.292, 0.2, 0.065, 2.4, 0.013)
    bothSides { s ->
        val tip = V3(s * (0.15 + f * 0.08), 0.29 + f * 0.27, 0.07); horn(SKIN, 12, V3(s * 0.11, 0.12, 0.05) to 0.062, V3(s * (0.1 + f * 0.03), 0.2 + f * 0.13, 0.03) to 0.045, tip to 0.05)
        ball(tip.x, tip.y + 0.07, tip.z - 0.02, 0.1, 0.1, 0.08, SKIN, 16); eye(tip.x, tip.y + 0.07, tip.z + 0.02, 0.095, iris = 0.6, lid = 0.38, scowl = 0.0); ball(s * 0.235, -0.045, 0.155, 0.045, 0.034, 0.03, HAIR, 12)
        ball(s * 0.2, 0.115, -0.1, 0.05, 0.03, 0.05, HAIR, 10); ball(s * 0.03, 0.0, 0.268, 0.009, 0.012, 0.01, DARK, 6)
    }
    ball(0.02, 0.17, -0.09, 0.06, 0.035, 0.055, HAIR, 10); ball(-0.07, 0.15, -0.17, 0.035, 0.03, 0.035, HAIR, 10)
}

private fun Mesh.krinn(f: Double) {
    tower(curved(listOf(Hoop(-0.25, 0.03, 0.03, cy = 0.1), Hoop(-0.2, 0.062, 0.06, cy = 0.085), Hoop(-0.09, 0.11, 0.1, cy = 0.05), Hoop(0.03, 0.165, 0.145, cy = 0.01), Hoop(0.13, 0.19, 0.155, cy = -0.02), Hoop(0.2, 0.14, 0.12, cy = -0.04), Hoop(0.225, 0.02, 0.02, cy = -0.04))), SKIN, 18, SKIN, SKIN)
    bothSides { s ->
        ball(s * 0.165, 0.1, 0.055, 0.082, 0.135, 0.12, EYE, 18); ball(s * 0.2, 0.155, 0.145, 0.018, 0.026, 0.012, WHITE, 8)
        limb(V3(s * 0.05, 0.13, 0.13), V3(s * 0.2, 0.245, 0.02), 0.0, 0.026, 1.0, 0.014, mat = HAIR, n = 8)
        horn(DARK, 8, V3(s * 0.05, -0.19, 0.12) to 0.026, V3(s * 0.105, -0.25, 0.2) to 0.022, V3(s * 0.03, -0.29, 0.25) to 0.003); limb(V3(s * 0.02, -0.21, 0.14), V3(s * 0.035, -0.31, 0.16), 0.0, 0.014, 1.0, 0.004, mat = DARK, n = 6)
        horn(HAIR, 8, V3(s * 0.06, 0.19, 0.05) to 0.018, V3(s * (0.13 + f * 0.05), 0.36 + f * 0.12, 0.02) to 0.013, V3(s * (0.24 + f * 0.1), 0.45 + f * 0.24, -0.12) to 0.01); ball(V3(s * (0.24 + f * 0.1), 0.45 + f * 0.24, -0.12), 0.026, HAIR, 10)
    }
    for (x in -1..1) ball(x * 0.035, 0.17 - 0.02 * (x * x), 0.098, 0.014, 0.014, 0.01, HAIR, 8)
}

private fun Mesh.thrask(f: Double) {
    ball(0.0, 0.04, -0.03, 0.235, 0.205, 0.235, SKIN, 20); loft(curved(listOf(Hoop(0.02, 0.19, 0.15, cy = -0.02), Hoop(0.18, 0.165, 0.115, cy = -0.04), Hoop(0.29, 0.15, 0.095, cy = -0.05), Hoop(0.335, 0.1, 0.06, cy = -0.052))), SKIN, 20, back = SKIN)
    loft(curved(listOf(Hoop(-0.05, 0.19, 0.09, cy = -0.14), Hoop(0.16, 0.18, 0.075, cy = -0.155), Hoop(0.28, 0.15, 0.06, cy = -0.15), Hoop(0.325, 0.09, 0.03, cy = -0.15))), SKIN, 20, SKIN, SKIN); mouth(-0.112, 0.318, 0.145, -0.03, 4.4, 0.012)
    bothSides { s ->
        eye(s * 0.1, 0.055, 0.185, 0.045, iris = 0.72, lid = 0.25, scowl = 0.6); limb(V3(s * 0.01, 0.095, 0.225), V3(s * 0.19, 0.15, 0.09), 0.0, 0.046, 1.0, 0.03, mat = SKIN, n = 12); ball(s * 0.06, -0.025, 0.33, 0.026, 0.02, 0.016, DARK, 10)
        horn(WHITE, 10, V3(s * 0.12, -0.13, 0.265) to 0.032, V3(s * 0.15, -0.05, 0.3) to 0.024, V3(s * 0.14, 0.02, 0.29) to 0.003)
        horn(HAIR, 14, V3(s * 0.17, 0.14, -0.04) to 0.085, V3(s * (0.33 + f * 0.09), 0.17 + f * 0.05, -0.05) to 0.07, V3(s * (0.44 + f * 0.15), 0.27 + f * 0.12, 0.01) to 0.048, V3(s * (0.43 + f * 0.17), 0.41 + f * 0.26, 0.09) to 0.004)
        horn(SKIN, 8, V3(s * 0.21, 0.05, -0.08) to 0.035, V3(s * 0.32, 0.015, -0.12) to 0.04, V3(s * 0.38, -0.02, -0.13) to 0.006)
    }
    ring(0.352, 0.036, 0.018, STEEL, 14, cy = -0.085)
}

private fun Mesh.mireling(f: Double) {
    ball(0.0, 0.01, 0.0, 0.262, 0.235, 0.24, SKIN, 22); ball(0.0, -0.085, 0.07, 0.19, 0.115, 0.155, SKIN, 18)
    bothSides { s ->
        ball(s * 0.042, -0.092, 0.212, 0.052, 0.042, 0.04, SKIN, 12); eye(s * 0.112, 0.025, 0.165, 0.088, iris = 0.7, lid = 0.62, scowl = -0.1); ball(s * 0.19, -0.07, 0.15, 0.038, 0.024, 0.02, HAIR, 10)
        // great ears that fold over at the tips
        val mid = V3(s * (0.25 + f * 0.05), 0.42 + f * 0.13, -0.05); val tip = V3(s * (0.4 + f * 0.1), 0.39 + f * 0.1, 0.03); horn(SKIN, 14, V3(s * 0.13, 0.17, -0.03) to 0.06, V3(s * 0.2, 0.3 + f * 0.06, -0.05) to 0.092, mid to 0.07, tip to 0.012)
        along(V3(s * 0.15, 0.2, 0.035), V3(mid.x, mid.y, 0.028), listOf(Hoop(0.0, 0.02, 0.01), Hoop(0.5, 0.062, 0.022), Hoop(1.0, 0.03, 0.01)), HAIR, 10, capped = true)
        limb(V3(s * 0.09, -0.09, 0.23), V3(s * 0.24, -0.07, 0.21), 0.0, 0.004, 1.0, 0.001, mat = DARK, n = 4); limb(V3(s * 0.09, -0.1, 0.23), V3(s * 0.235, -0.12, 0.2), 0.0, 0.004, 1.0, 0.001, mat = DARK, n = 4)
    }
    ball(0.0, -0.055, 0.25, 0.032, 0.022, 0.02, MOUTH, 10); box(0.0, -0.145, 0.222, 0.045, 0.045, 0.016, WHITE); box(0.0, -0.145, 0.231, 0.004, 0.045, 0.002, DARK)
    for (q in -1..1) horn(HAIR, 8, V3(q * 0.045, 0.21, 0.05) to 0.042, V3(q * 0.075, 0.29 + f * 0.03, 0.1) to 0.03, V3(q * 0.09, 0.31 + f * 0.06, 0.17) to 0.003)
}

private fun Mesh.sereth(f: Double) {
    ball(0.0, 0.055, -0.03, 0.228, 0.225, 0.24, SKIN, 20); loft(curved(listOf(Hoop(-0.12, 0.19, 0.1, cy = -0.1), Hoop(0.05, 0.245, 0.125, cy = -0.12), Hoop(0.2, 0.225, 0.1, cy = -0.12), Hoop(0.28, 0.16, 0.06, cy = -0.11), Hoop(0.3, 0.05, 0.02, cy = -0.1))), SKIN, 22, SKIN, SKIN); mouth(-0.045, 0.262, 0.2, -0.045, 3.0, 0.016)
    for (q in 0 until 7) { val x = (q - 3) * 0.055; val tall = if (q % 2 == 1) 0.075 else 0.05; limb(V3(x, -0.065, 0.268 - x * x * 3), V3(x * 1.05, -0.06 + tall, 0.277 - x * x * 3), 0.0, 0.016, 1.0, 0.002, mat = WHITE, n = 6) }
    bothSides { s ->
        eye(s * 0.135, 0.105, 0.135, 0.078, iris = 0.66, lid = 0.5, scowl = 0.3)
        val root = V3(s * 0.2, 0.0, -0.07); val reach = 0.2 + f * 0.15; fun ray(q: Int): V3 { val a = -0.35 + q * 0.42; return root + V3(s * cos(a) * reach, sin(a) * reach, -0.08) }
        for (q in 0 until 3) { val mid = V3.mix(ray(q), ray(q + 1), 0.5) * 0.85 + root * 0.15; quad(root, ray(q), mid, ray(q + 1), HAIR); quad(root, ray(q + 1), mid, ray(q), HAIR) }
        for (q in 0..3) limb(root, ray(q), 0.0, 0.015, 1.0, 0.004, mat = SKIN, n = 6)
        for (q in 0 until 3) limb(V3(s * 0.215, -0.02 - q * 0.035, 0.02), V3(s * 0.222, -0.07 - q * 0.035, -0.02), 0.0, 0.009, 1.0, 0.005, mat = MOUTH, n = 6)
    }
    plate(-0.2, 0.0, 0.08, 0.0, 0.0, 0.1, -0.1, 0.17, -0.26, 0.11, thick = 0.02, axis = V3.X, mat = HAIR) { u, v -> V3(0.0, 0.22 + v + u * 0.2, u) }
    val top = V3(0.0, 0.44 + f * 0.16, 0.2); horn(SKIN, 10, V3(0.0, 0.24, 0.08) to 0.03, V3(0.0, 0.36 + f * 0.1, 0.1) to 0.022, top to 0.017, V3(0.0, 0.4 + f * 0.14, 0.32) to 0.013); ball(V3(0.0, 0.365 + f * 0.14, 0.36), 0.058, EYE, 16); ball(0.02, 0.39 + f * 0.14, 0.405, 0.014, 0.014, 0.008, WHITE, 6)
}

private fun Mesh.quill(f: Double) {
    ball(0.0, 0.035, -0.02, 0.195, 0.21, 0.21, SKIN, 20); ball(0.0, -0.08, 0.02, 0.155, 0.13, 0.16, SKIN, 16)
    loft(curved(listOf(Hoop(0.13, 0.095, 0.08, cy = 0.0), Hoop(0.22, 0.072, 0.066, cy = -0.005), Hoop(0.31, 0.048, 0.052, cy = -0.03), Hoop(0.365, 0.026, 0.034, cy = -0.07), Hoop(0.38, 0.006, 0.01, cy = -0.12))), HAIR, 14, HAIR, HAIR)
    loft(listOf(Hoop(0.12, 0.075, 0.03, cy = -0.09), Hoop(0.24, 0.048, 0.022, cy = -0.085), Hoop(0.3, 0.015, 0.008, cy = -0.075)), HAIR, 10, back = HAIR)
    bothSides { s ->
        eye(s * 0.115, 0.06, 0.12, 0.066, iris = 0.74, lid = 0.36, scowl = 0.55); ball(s * 0.03, 0.03, 0.225, 0.01, 0.008, 0.012, DARK, 6)
        feather(V3(s * 0.07, 0.125, 0.16), V3(s * 0.22, 0.2 + f * 0.05, -0.13), 0.032, 0.014, TRIM); feather(V3(s * 0.15, -0.06, 0.05), V3(s * 0.23, -0.13, -0.16), 0.045, 0.014, HAIR)
    }
    for (q in 0 until 6) { val z = 0.09 - q * 0.05; val long = (0.24 + f * 0.24) * (1 - kotlin.math.abs(q - 2) * 0.09); feather(V3(0.0, 0.215 - q * 0.012, z), V3((q % 2 - 0.5) * 0.05, 0.215 + long * 0.85, z - 0.08 - q * 0.05 - f * 0.05), 0.05, 0.016, if (q % 2 == 1) TRIM else HAIR) }
}

private fun Mesh.golvar(f: Double) {
    loft(listOf(Hoop(-0.22, 0.14, 0.14, cy = 0.03), Hoop(-0.12, 0.235, 0.215, cy = 0.03), Hoop(0.1, 0.25, 0.22, cy = 0.03), Hoop(0.2, 0.2, 0.17, cy = 0.04)), SKIN, 9, SKIN, SKIN, cut = true)
    loft(listOf(Hoop(-0.06, 0.2, 0.1, cy = -0.15), Hoop(0.14, 0.215, 0.115, cy = -0.145), Hoop(0.25, 0.165, 0.085, cy = -0.14)), SKIN, 8, SKIN, SKIN, cut = true); mouth(-0.105, 0.236, 0.12, 0.0, 2.0, 0.012)
    along(V3(-0.21, 0.115, 0.14), V3(0.21, 0.115, 0.14), listOf(Hoop(0.0, 0.03, 0.04), Hoop(0.2, 0.05, 0.07), Hoop(0.5, 0.042, 0.075), Hoop(0.8, 0.05, 0.07), Hoop(1.0, 0.03, 0.04)), SKIN, 6, capped = true, cut = true)
    bothSides { s -> along(V3(s * 0.045, 0.02, 0.2), V3(s * 0.165, 0.045, 0.165), listOf(Hoop(0.0, 0.02), Hoop(0.5, 0.032), Hoop(1.0, 0.018)), EYE, 8, capped = true); spike(V3(s * 0.2, 0.06, -0.05), V3(s * (0.31 + f * 0.07), 0.2 + f * 0.13, -0.12), 0.05) }
    for ((q, x) in listOf(-0.12, -0.03, 0.07, 0.15).withIndex()) spike(V3(x, 0.17, -0.02 - q % 2 * 0.07), V3(x * 1.5, 0.36 + f * 0.22 + (if (q == 1) 0.07 else 0.0), -0.08 - q % 2 * 0.07), if (q == 1) 0.075 else 0.055)
}
private fun Mesh.spike(a: V3, b: V3, r: Double) = along(a, b, listOf(Hoop(0.0, r * 0.8), Hoop(0.55, r), Hoop(1.0, r * 0.05)), HAIR, 6, capped = true, cut = true)

private fun Mesh.nyx(f: Double, covered: Boolean) {
    tower(curved(listOf(Hoop(-0.255, 0.03, 0.03, cy = 0.085), Hoop(-0.225, 0.062, 0.06, cy = 0.075), Hoop(-0.14, 0.118, 0.12, cy = 0.045), Hoop(-0.02, 0.18, 0.185, cy = 0.01), Hoop(0.12, 0.215, 0.225, cy = -0.02), Hoop(0.24, 0.195, 0.205, cy = -0.035), Hoop(0.33, 0.11, 0.12, cy = -0.045), Hoop(0.355, 0.01, 0.01, cy = -0.045))), SKIN, 22, SKIN, SKIN)
    bothSides { s ->
        // long tilted eyes, all one dark colour
        along(V3(s * 0.03, -0.045, 0.172), V3(s * 0.172, 0.09, 0.115), listOf(Hoop(0.0, 0.012, 0.008), Hoop(0.25, 0.052, 0.032), Hoop(0.6, 0.066, 0.04), Hoop(0.88, 0.04, 0.026), Hoop(1.0, 0.01, 0.008)), EYE, 16, capped = true); ball(s * 0.128, 0.075, 0.18, 0.017, 0.017, 0.01, WHITE, 8); ball(s * 0.016, -0.1, 0.176, 0.005, 0.008, 0.006, MOUTH, 6)
        horn(TRIM, 6, V3(s * 0.045, 0.075, 0.198) to 0.009, V3(s * 0.1, 0.135, 0.19) to 0.009, V3(s * 0.16, 0.165, 0.15) to 0.004)
        // locks that frame the face
        horn(HAIR, 10, V3(s * 0.13, 0.27, 0.07) to 0.05, V3(s * 0.235, 0.1, 0.03) to 0.045, V3(s * 0.225, -0.12, 0.04) to 0.034, V3(s * 0.19, -0.26 - f * 0.16, 0.08) to 0.004)
    }
    mouth(-0.165, 0.168, 0.035, 0.006, 6.0, 0.007); ball(0.0, 0.17, 0.2, 0.014, 0.022, 0.01, TRIM, 8)
    tower(curved(listOf(Hoop(-0.3 - f * 0.4, 0.05, 0.03, cy = -0.3), Hoop(-0.2 - f * 0.2, 0.16, 0.085, cy = -0.26), Hoop(-0.02, 0.225, 0.13, cy = -0.15), Hoop(0.14, 0.24, 0.2, cy = -0.06), Hoop(0.27, 0.215, 0.215, cy = -0.03), Hoop(0.355, 0.125, 0.135, cy = -0.035), Hoop(0.38, 0.01, 0.01, cy = -0.035))), HAIR, 20, HAIR, HAIR)
    if (!covered) for (x in doubleArrayOf(-0.09, 0.01, 0.1)) horn(HAIR, 9, V3(x, 0.31, 0.08) to 0.06, V3(x * 1.2, 0.4 + f * 0.06, -0.05) to 0.055, V3(x * 1.5, 0.33 + f * 0.05, -0.24) to 0.006)
}

/** Where headgear sits on each kind of head: height, radius and how far forward. */
private val FIT = mapOf(
    "human" to V3(0.12, 0.245, -0.02), "vaskari" to V3(0.15, 0.205, -0.05), "ollo" to V3(0.09, 0.3, -0.02), "krinn" to V3(0.14, 0.2, -0.03), "thrask" to V3(0.15, 0.25, -0.03),
    "mireling" to V3(0.13, 0.262, -0.01), "sereth" to V3(0.17, 0.235, -0.04), "quill" to V3(0.14, 0.215, -0.02), "golvar" to V3(0.17, 0.262, -0.02), "nyx" to V3(0.21, 0.24, -0.035),
)

private fun Mesh.headgear(p: Pilot) {
    val fit = FIT.getValue(p.species); val y = fit.x; val r = fit.y; val z = fit.z
    fun around(y: Double, w: Double) = Hoop(y, r * w, r * w * 1.05, cy = z)
    fun band(y: Double, w: Double, tall: Double, mat: Int) = tower(listOf(around(y - tall / 2, w), around(y - tall / 2 + 0.004, w * 1.05), around(y + tall / 2 - 0.004, w * 1.05), around(y + tall / 2, w)), mat, 22)
    fun shell(h: Double) = tower(listOf(around(y - 0.05, 1.02), around(y + 0.02, 1.07), around(y + r * h * 0.45, 1.02), around(y + r * h * 0.8, 0.74), around(y + r * h * 0.96, 0.36), around(y + r * h, 0.02)), HELMET, 22, HELMET, HELMET)
    /** Goggles at [y], worn over the eyes or pushed up. */
    fun goggles(y: Double, out: Double) { bothSides { x -> val c = V3(x * 0.088, y, z + out); along(c, c + V3(0.0, 0.0, 0.05), listOf(Hoop(0.0, 0.082), Hoop(0.7, 0.086), Hoop(1.0, 0.076)), STEEL, 16); ball(c.x, c.y, c.z + 0.036, 0.07, 0.07, 0.026, GLASS, 16) }; box(0.0, y, z + out + 0.025, 0.05, 0.025, 0.03, DARK) }
    when (p.headgear) {
        // a leather cap with ear flaps, a peak, and goggles pushed up
        "cap" -> {
            shell(0.92); band(y - 0.02, 1.05, 0.035, TRIM); bothSides { tower(listOf(Hoop(y - 0.19, 0.012, 0.045, it * r * 1.0, z), Hoop(y - 0.15, 0.022, 0.07, it * r * 1.04, z), Hoop(y, 0.03, 0.085, it * r * 1.03, z)), HELMET, 12, HELMET) }
            tower(listOf(Hoop(y - 0.03, r * 0.74, r * 0.5, cy = z + r * 0.85), Hoop(y - 0.006, r * 0.76, r * 0.52, cy = z + r * 0.83), Hoop(y + 0.012, r * 0.7, r * 0.44, cy = z + r * 0.75)), DARK, 18, DARK, DARK)
        }
        "full" -> {
            val s = r * 1.3; val tall = max(0.0, y - 0.15); tower(curved(listOf(Hoop(-0.24, s * 0.62, s * 0.7, cy = z + 0.03), Hoop(-0.2, s * 0.82, s * 0.92, cy = z + 0.03), Hoop(-0.06, s * 1.0, s * 1.08, cy = z + 0.01), Hoop(0.1, s * 1.04, s * 1.08, cy = z), Hoop(0.22 + tall, s * 0.9, s * 0.95, cy = z), Hoop(0.31 + tall, s * 0.56, s * 0.62, cy = z), Hoop(0.345 + tall, 0.01, 0.01, cy = z))), HELMET, 24, HELMET, HELMET)
            loft(curved(listOf(Hoop(s * 0.5 + z, s * 0.98, s * 0.42, cy = 0.055, p = 2.6), Hoop(s * 0.95 + z, s * 0.82, s * 0.38, cy = 0.055, p = 2.6), Hoop(s * 1.14 + z, s * 0.5, s * 0.28, cy = 0.055, p = 2.4), Hoop(s * 1.17 + z, s * 0.1, s * 0.06, cy = 0.055))), GLASS, 20, back = GLASS)
            plate(-s * 0.95, 0.0, s * 0.8, 0.0, s * 0.55, s * 0.2, -s * 0.9, s * 0.24, thick = 0.09, axis = V3.X, mat = TRIM) { u, v -> V3(0.0, 0.29 + tall + v - u * u * 1.1, z + u) }
            box(0.0, -0.17, z + s * 0.98, 0.16, 0.05, 0.06, DARK)
        }
        "goggles" -> { band(0.055, 0.97, 0.045, DARK); goggles(0.05, r * 0.86) }
        "crest" -> {
            shell(1.0); band(y - 0.02, 1.05, 0.04, TRIM); bothSides { tower(listOf(Hoop(y - 0.2, 0.012, 0.05, it * r * 0.98, z + 0.03), Hoop(y - 0.12, 0.024, 0.085, it * r * 1.05, z + 0.01), Hoop(y, 0.03, 0.09, it * r * 1.04, z)), HELMET, 12, HELMET) }
            for (q in 0 until 7) { val base = V3(0.0, y + r * 0.82 * cos((q - 2.5) * 0.36), z - r * 0.95 * sin((q - 2.5) * 0.36)); feather(base, base + V3(0.0, 0.19 * cos((q - 2) * 0.4), -0.06 - 0.17 * sin((q - 2) * 0.4)), 0.06, 0.03, TRIM) }
        }
    }
}
