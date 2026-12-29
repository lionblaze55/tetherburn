/*
 * The bodies of the ten kinds of racer. Each is a set of stiff pieces (torso, upper arm, hand...) that
 * PilotRig.kt hangs on a skeleton. A pilot faces +z with y up, and limbs hang down from their joint.
 */
package io.github.lionblaze55.tetherburn.core.gfx

import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.gfx.Mat.DARK
import io.github.lionblaze55.tetherburn.core.gfx.Mat.EYE
import io.github.lionblaze55.tetherburn.core.gfx.Mat.GLASS
import io.github.lionblaze55.tetherburn.core.gfx.Mat.HAIR
import io.github.lionblaze55.tetherburn.core.gfx.Mat.HELMET
import io.github.lionblaze55.tetherburn.core.gfx.Mat.MOUTH
import io.github.lionblaze55.tetherburn.core.gfx.Mat.PAINT
import io.github.lionblaze55.tetherburn.core.gfx.Mat.SKIN
import io.github.lionblaze55.tetherburn.core.gfx.Mat.STEEL
import io.github.lionblaze55.tetherburn.core.gfx.Mat.TRIM
import io.github.lionblaze55.tetherburn.core.gfx.Mat.WHITE
import io.github.lionblaze55.tetherburn.core.util.V3
import io.github.lionblaze55.tetherburn.core.util.lerp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** How a species is built. [height] is in metres; the other sizes multiply a human's. */
class Body(
    val height: Double, val width: Double = 1.0, val leg: Double = 1.0, val arm: Double = 1.0, val head: Double, val thick: Double = 1.0,
    /** "glove", "skin", "claw" or "rock", and "boot", "claw", "flipper", "spike", "hoof", "bigfoot", "talon" or "rock". */
    val hands: String, val feet: String,
    val belly: Double = 1.0, val waist: Double = 1.0, /** Tail length, 0 for none. */ val tail: Double = 0.0,
    /** Bare arms and legs; tall boots; knees that bend backwards; stony limbs. */
    val bare: Boolean = false, val bareLegs: Boolean = false, val boots: Boolean = false, val digi: Boolean = false, val blocky: Boolean = false,
    val fourArms: Boolean = false, val abdomen: Boolean = false, val knobs: Boolean = false, val spikes: Boolean = false, val coat: Boolean = false, val plume: Boolean = false,
) {
    companion object {
        private val ALL = mapOf(
            "human" to Body(1.72, head = 0.66, hands = "glove", feet = "boot", boots = true),
            "vaskari" to Body(1.8, 1.08, 0.95, head = 0.66, thick = 1.05, hands = "claw", feet = "claw", tail = 1.1, bare = true, fourArms = true),
            "ollo" to Body(1.4, 1.35, 0.72, 0.9, 0.74, 1.15, hands = "skin", feet = "flipper", belly = 1.35, bare = true),
            "krinn" to Body(1.75, 0.8, 1.05, 1.08, 0.64, 0.86, hands = "claw", feet = "spike", waist = 0.8, bare = true, bareLegs = true, abdomen = true, knobs = true),
            "thrask" to Body(2.2, 1.6, 0.95, 1.05, 0.62, 1.25, hands = "skin", feet = "hoof", belly = 1.15, tail = 0.5, bare = true, spikes = true),
            "mireling" to Body(1.05, 1.0, 0.75, 0.95, 0.84, 1.3, hands = "glove", feet = "bigfoot", boots = true),
            "sereth" to Body(1.8, 0.92, 1.0, 1.05, 0.64, hands = "skin", feet = "boot", boots = true, coat = true),
            "quill" to Body(1.7, 0.85, 1.05, head = 0.64, hands = "glove", feet = "talon", bareLegs = true, digi = true, plume = true),
            "golvar" to Body(1.95, 1.45, 0.9, 1.05, 0.62, 1.2, hands = "rock", feet = "rock", bare = true, bareLegs = true, blocky = true),
            "nyx" to Body(1.9, 0.8, 1.12, 1.12, 0.64, 0.88, hands = "glove", feet = "boot", boots = true),
        )
        fun of(species: String) = ALL[species] ?: ALL.getValue("human")
    }
}

/** The lengths of one pilot's bones in metres, with their build slider in. */
class Bones(p: Pilot) {
    val body = Body.of(p.species)
    val k = body.height / 1.72
    val width = body.width * (0.88 + 0.24 * p.build)
    private val leg = 0.84 * k * body.leg
    private val arm = 0.64 * k * body.arm
    val thigh = leg * 0.5; val shin = leg * 0.44; val foot = leg * 0.06 + 0.04
    val torso = 0.52 * k * (if (body.coat) 1.05 else 1.0); val neck = 0.07 * k
    val shoulders = 0.2 * width * sqrt(k); val hips = 0.11 * width * sqrt(k)
    val upperArm = arm * 0.5; val forearm = arm * 0.46
    /** What the head piece is scaled by. */
    val head = body.head * k.pow(0.35) * 1.3
    /** How thick the limbs are. */
    val limb = 0.064 * k.pow(0.85) * (0.85 + 0.3 * p.build) * body.thick
}

/** Every piece of [p]'s body, by [Piece]. */
fun pilotPieces(p: Pilot, d: Bones = Bones(p)): Map<Piece, FloatArray> {
    val out = LinkedHashMap<Piece, FloatArray>(); val b = d.body
    fun piece(name: Piece, build: Mesh.() -> Unit) { out[name] = Mesh().apply(build).array() }
    piece(Piece.PELVIS) { pelvis(d) }; piece(Piece.TORSO) { torso(d) }
    val r = d.limb; val arm = if (b.bare) SKIN else PAINT; val leg = if (b.bareLegs) SKIN else PAINT; val square = if (b.blocky) 3.0 else 2.0
    piece(Piece.UPPER_ARM) {
        ball(0.0, 0.0, 0.0, r * 1.32, r * 1.28, r * 1.32, PAINT, 14); if (b.spikes) ring(-r * 0.3, r * 1.32, 0.03, TRIM)
        limb(down(r * 0.2), down(d.upperArm), 0.0, r * 1.12, 0.45, r * 1.08, 1.0, r * 0.9, mat = arm, p = square)
    }
    piece(Piece.FOREARM) {
        limb(V3.ZERO, down(d.forearm), 0.0, r * 0.92, 0.35, r, 1.0, r * 0.76, mat = arm, p = square)
        if (!b.bare) along(down(d.forearm * 0.8), down(d.forearm * 0.98), listOf(Hoop(0.0, r * 0.86), Hoop(1.0, r * 0.86)), TRIM)
    }
    piece(Piece.HAND) {
        val s = 1.42 * d.k.pow(0.6) * (if (b.blocky) 1.35 else 1.0) * b.thick; val mat = if (b.hands == "glove") DARK else SKIN
        ball(0.0, -0.06 * s, 0.004, 0.044 * s, 0.058 * s, 0.03 * s, mat, 10); ball(0.0, -0.112 * s, 0.012, 0.04 * s, 0.036 * s, 0.026 * s, mat, 10)
        limb(V3(0.0, -0.045 * s, 0.025 * s), V3(0.0, -0.085 * s, 0.058 * s), 0.0, 0.014 * s, 1.0, 0.012 * s, mat = mat, n = 8)
        if (b.hands == "claw") for (q in -1..1) limb(V3(q * 0.022 * s, -0.135 * s, 0.015), V3(q * 0.024 * s, -0.165 * s, 0.035), 0.0, 0.008 * s, 1.0, 0.002, mat = WHITE, n = 5)
    }
    piece(Piece.THIGH) {
        limb(V3.ZERO, down(d.thigh), 0.0, r * 1.6, 0.35, r * 1.55, 1.0, r * 1.12, mat = leg, n = 14, p = square)
        if (!b.bareLegs) ball(0.0, -d.thigh * 0.97, r * 0.95, r * 0.78, r * 0.88, r * 0.38, DARK, 10)
    }
    piece(Piece.SHIN) {
        if (b.digi) {
            val hock = V3(0.0, -d.shin * 0.58, -0.13 * d.k)
            limb(V3.ZERO, hock, 0.0, r * 1.1, 0.5, r * 1.15, 1.0, r * 0.8, mat = SKIN, n = 10); limb(hock, down(d.shin), 0.0, r * 0.8, 1.0, r * 0.62, mat = SKIN, n = 10)
        } else {
            limb(V3.ZERO, down(d.shin), 0.0, r * 1.12, 0.3, r * 1.22, 1.0, r * 0.9, mat = leg, n = 14, p = square)
            if (b.boots) along(down(d.shin * 0.6), down(d.shin), listOf(Hoop(0.0, r * 1.24), Hoop(0.08, r * 1.3), Hoop(1.0, r * 1.15)), DARK, 14)
        }
        if (b.knobs) { ball(V3.ZERO, r * 1.35, SKIN, 10); limb(V3(0.0, -d.shin * 0.3, -r), V3(0.0, -d.shin * 0.15, -r * 4), 0.0, r * 0.4, 1.0, 0.004, mat = DARK, n = 6) }
    }
    piece(Piece.FOOT) { foot(d) }
    if (b.tail > 0) piece(Piece.TAIL) { tail(d, p.species) }
    piece(Piece.HEAD) { head(p) }
    return out
}

private fun down(y: Double) = V3(0.0, -y, 0.0)

/** Shorts, belt and buckle, and whatever hangs behind. */
private fun Mesh.pelvis(d: Bones) {
    val w = d.hips; val b = d.body; val k = d.k
    fun hoop(y: Double, x: Double, z: Double, p: Double = 2.3) = Hoop(y, w * x, w * z, p = p)
    tower(listOf(hoop(-0.11, 1.05, 0.8), hoop(-0.08, 1.32, 0.98), hoop(-0.03, 1.45, 1.06), hoop(0.07, 1.42, 1.02)), PAINT, 18, front = PAINT)
    tower(listOf(hoop(0.035, 1.47, 1.08), hoop(0.085, 1.45, 1.06)), DARK, 18); box(0.0, 0.06, w * 1.08, 0.08, 0.05, 0.025, STEEL)
    if (b.coat) tower(listOf(hoop(-0.6 * k, 2.3, 1.8, 2.0), hoop(-0.3 * k, 1.9, 1.45, 2.0), hoop(0.06, 1.5, 1.1, 2.0)), PAINT, 18)
    if (b.abdomen) { ball(0.0, 0.0, -w * 1.6, w * 1.1, w, w * 1.5, SKIN, 14); for (q in 0 until 3) ring(-w * 1.2 - q * w * 0.6, w * (1.02 - q * 0.12), 0.012, DARK) }
    if (b.plume) for (q in 0 until 7) {
        val a = -0.35 + q * 0.2; val len = (0.42 + 0.06 * sin(q * 1.7)) * k
        along(V3((q - 3) * 0.012, 0.0, -w * 0.9), V3((q - 3) * 0.04, sin(a) * len, -w * 0.9 - cos(a) * len), listOf(Hoop(0.0, 0.008, 0.012), Hoop(0.3, 0.01, 0.05), Hoop(0.8, 0.009, 0.045), Hoop(1.0, 0.004, 0.006)), if (q % 2 == 1) TRIM else HAIR, 8, capped = true)
    }
}

private fun Mesh.torso(d: Bones) {
    val b = d.body; val t = d.torso; val s = d.shoulders; val w = d.hips; val p = if (b.blocky) 3.0 else 2.25; val r = d.limb
    val hoops = listOf(
        Hoop(0.0, w * 1.4, w * b.belly, p = p), Hoop(t * 0.3, s * 0.8 * b.waist, w * 1.12 * b.belly, p = p), Hoop(t * 0.62, s * 0.96, w * 1.28, p = p),
        Hoop(t * 0.84, s, w * 1.16, p = p), Hoop(t * 0.96, s * 0.72, w * 0.86, p = p), Hoop(t, s * 0.42, w * 0.6, p = p),
    )
    tower(hoops, PAINT, 20, back = PAINT)
    /** A band of trim hugging the chest at height [y]. */
    fun around(y: Double): Hoop {
        val i = (0 until hoops.size - 1).firstOrNull { y >= hoops[it].z && y <= hoops[it + 1].z } ?: 0; val a = hoops[i]; val c = hoops[i + 1]; val u = (y - a.z) / (c.z - a.z)
        return Hoop(y, lerp(a.rx, c.rx, u) * 1.025, lerp(a.ry, c.ry, u) * 1.025, p = 2.25)
    }
    tower(listOf(around(t * 0.5), around(t * 0.58)), TRIM, 20); tower(listOf(around(t * 0.04), around(t * 0.1)), TRIM, 20)
    tower(listOf(Hoop(t * 0.93, s * 0.5, w * 0.78), Hoop(t * 1.02, s * 0.42, w * 0.7)), TRIM, 16)
    limb(V3(0.0, t * 0.9, 0.0), V3(0.0, t + d.neck + 0.04, 0.0), 0.0, r * 1.05, 1.0, r * 0.95, mat = SKIN)
    box(s * 0.42, t * 0.72, w * 1.22, 0.05, 0.05, 0.02, TRIM)
    if (b.blocky) for (q in 0 until 4) limb(V3((q - 1.5) * 0.12, t * 0.8, -w * 0.9), V3((q - 1.5) * 0.17, t * 1.12, -w * 1.4), 0.0, 0.06, 1.0, 0.006, mat = HAIR, n = 5)
    if (b.spikes) bothSides { x -> for (q in 0 until 2) limb(V3(x * s * (0.8 + q * 0.12), t * 0.98, -0.02), V3(x * s * (0.95 + q * 0.15), t * 1.22, -0.04), 0.0, 0.035, 1.0, 0.004, mat = HAIR, n = 6) }
}

private fun Mesh.foot(d: Bones) {
    val b = d.body; val r = d.limb; val h = d.foot; val y = -h; val f = 0.172 * d.k * (when (b.feet) { "bigfoot" -> 1.6; "flipper" -> 1.5; else -> 1.0 }) * b.thick
    when (b.feet) {
        "flipper" -> loft(listOf(Hoop(-0.05, r * 1.1, h * 0.5, cy = y * 0.5), Hoop(f * 0.5, r * 1.8, h * 0.3, cy = y * 0.75), Hoop(f * 1.3, r * 2.5, h * 0.16, cy = y * 0.88), Hoop(f * 1.6, r * 1.8, h * 0.1, cy = y * 0.9)), SKIN, 12, SKIN, SKIN)
        "talon" -> {
            val toes = listOf(-0.45, 0.0, 0.45); fun toe(a: Double, k: Double, y: Double) = V3(sin(a) * f * k, y, cos(a) * f * k)
            for (a in toes) limb(V3(0.0, y * 0.4, 0.0), toe(a, 1.1, y), 0.0, r * 0.5, 1.0, r * 0.28, mat = SKIN, n = 6)
            limb(V3(0.0, y * 0.4, 0.0), V3(0.0, y, -f * 0.45), 0.0, r * 0.45, 1.0, r * 0.25, mat = SKIN, n = 6)
            for (a in toes) limb(toe(a, 1.1, y), toe(a, 1.3, y * 1.05), 0.0, r * 0.25, 1.0, 0.004, mat = WHITE, n = 5)
        }
        "hoof" -> along(V3(0.0, y * 0.1, 0.0), V3(0.0, y, 0.0), listOf(Hoop(0.0, r * 1.2), Hoop(1.0, r * 1.55)), DARK, capped = true)
        "claw" -> {
            loft(listOf(Hoop(-0.04, r * 1.1, h * 0.45, cy = y * 0.55), Hoop(f * 0.6, r * 1.3, h * 0.4, cy = y * 0.62), Hoop(f * 1.05, r * 1.1, h * 0.3, cy = y * 0.7)), SKIN, 12, SKIN, SKIN)
            for (x in -1..1) limb(V3(x * r * 0.7, y * 0.7, f), V3(x * r * 0.85, y, f * 1.3), 0.0, r * 0.3, 1.0, 0.004, mat = WHITE, n = 5)
        }
        "spike" -> limb(V3.ZERO, V3(0.0, y, f * 0.35), 0.0, r * 0.7, 1.0, r * 0.12, mat = SKIN, n = 8)
        "rock" -> loft(listOf(Hoop(-0.05, r * 1.5, h * 0.5, cy = y * 0.5, p = 3.0), Hoop(f * 0.6, r * 1.7, h * 0.5, cy = y * 0.5, p = 3.0), Hoop(f * 1.2, r * 1.4, h * 0.42, cy = y * 0.58, p = 3.0)), SKIN, 12, SKIN, SKIN)
        else -> {
            val w = r * (if (b.feet == "bigfoot") 1.75 else 1.5)
            loft(listOf(Hoop(-0.06 * d.k, w * 0.9, h * 0.5, cy = y * 0.5, p = 2.4), Hoop(f * 0.25, w, h * 0.56, cy = y * 0.48, p = 2.4), Hoop(f * 0.85, w * 1.02, h * 0.42, cy = y * 0.6, p = 2.4), Hoop(f * 1.2, w * 0.85, h * 0.3, cy = y * 0.7, p = 2.2)), DARK, 14, DARK, DARK)
            loft(listOf(Hoop(f * 0.75, w * 1.06, h * 0.46, cy = y * 0.56, p = 2.4), Hoop(f * 1.22, w * 0.9, h * 0.33, cy = y * 0.69, p = 2.2)), TRIM, 14, back = TRIM)
            box(0.0, y * 0.98, f * 0.55, w * 2.05, h * 0.12, f * 1.55, STEEL)
        }
    }
}

private fun Mesh.tail(d: Bones, species: String) {
    val len = d.body.tail; val n = 7; var last = V3.ZERO
    fun at(t: Double, up: Double = 0.0) = V3(0.0, -t * 0.3 * len + sin(t * 2) * 0.05 + up, -t * 0.6 * len)
    for (i in 1..n) {
        val t = i.toDouble() / n; val thick = 0.085 * d.k * len
        limb(last, at(t), 0.0, thick * (1 - (i - 1.0) / n * 0.85) + 0.012, 1.0, thick * (1 - t * 0.85) + 0.01, mat = SKIN, n = 10); last = at(t)
    }
    if (species == "vaskari") for (i in 1 until n) { val t = i.toDouble() / n; val q = at(t, 0.06 * (1 - t)); ball(q.x, q.y, q.z, 0.02, 0.035, 0.03, HAIR, 6) }
}

/** An eye of radius [r] with an iris and pupil. [slit] pupils stand upright. */
private fun Mesh.eye(x: Double, y: Double, z: Double, r: Double, iris: Double = 0.58, tall: Double = 0.9, slit: Boolean = false) {
    val s = if (x < 0) -1 else 1; val i = r * iris
    ball(x, y, z, r, r * tall, r * 0.5, WHITE); ball(x + s * r * 0.04, y - r * 0.02, z + r * 0.32, i, i * (if (slit) 1.1 else 1.0), i * 0.32, EYE, 10)
    if (slit) box(x + s * r * 0.04, y - r * 0.02, z + r * 0.46, i * 0.25, i * 1.6, 0.004, DARK) else ball(x + s * r * 0.05, y - r * 0.02, z + r * 0.42, i * 0.48, i * 0.48, i * 0.2, DARK, 8)
    ball(x - s * r * 0.15, y + r * 0.25, z + r * 0.47, r * 0.13, r * 0.13, r * 0.06, WHITE, 6)
}

/** A head with the middle of the skull at zero, in units [Bones.head] scales. [f] is the feature slider. */
private fun Mesh.head(p: Pilot) {
    val f = p.feature
    when (p.species) {
        "vaskari" -> {
            ball(0.0, 0.04, -0.04, 0.2, 0.2, 0.22, SKIN, 16)
            loft(listOf(Hoop(0.02, 0.16, 0.13, cy = -0.03), Hoop(0.2, 0.13, 0.1, cy = -0.06), Hoop(0.36, 0.09, 0.07, cy = -0.08), Hoop(0.42, 0.06, 0.05, cy = -0.08)), SKIN, 14, back = SKIN)
            bothSides { s ->
                eye(s * 0.13, 0.08, 0.1, 0.06, iris = 0.8, slit = true); box(s * 0.1, -0.1, 0.24, 0.012, 0.012, 0.32, MOUTH)
                ball(s * 0.11, 0.15, 0.08, 0.06, 0.03, 0.08, SKIN, 8); ball(s * 0.03, -0.06, 0.41, 0.012, 0.012, 0.01, DARK, 6)
                for (q in 0 until 3) plate(0.0, 0.0, 0.16 + f * 0.2, 0.04, 0.2 + f * 0.24, 0.14 + q * 0.04, 0.0, 0.12, thick = 0.018, axis = V3.Z, mat = HAIR) { u, v -> V3(s * (0.17 + u * 0.9), 0.02 + q * 0.06 + v * 0.7, -0.06 - u * 0.6 - q * 0.03) }
            }
            for (q in 0 until 4) ball(0.0, 0.22 - q * 0.05, -0.12 - q * 0.06, 0.025, 0.04, 0.04, HAIR, 6)
        }
        "ollo" -> {
            ball(0.0, -0.02, 0.0, 0.3, 0.19, 0.26, SKIN, 18); ball(0.0, -0.1, 0.08, 0.24, 0.1, 0.18, SKIN, 14)
            loft(listOf(Hoop(-0.002, 0.2, 0.018, cy = -0.1), Hoop(0.002, 0.2, 0.018, cy = -0.1)), MOUTH); box(0.0, -0.1, 0.235, 0.34, 0.024, 0.012, MOUTH)
            bothSides { s ->
                val tip = V3(s * (0.14 + f * 0.1), 0.25 + f * 0.32, 0.06)
                limb(V3(s * 0.1, 0.1, 0.04), tip, 0.0, 0.05, 0.6, 0.04, 1.0, 0.045, mat = SKIN, n = 10); eye(tip.x, tip.y + 0.06, tip.z + 0.02, 0.085, iris = 0.55); ball(s * 0.22, -0.07, 0.18, 0.045, 0.03, 0.02, HAIR, 8)
            }
        }
        "krinn" -> {
            ball(0.0, 0.02, -0.02, 0.16, 0.22, 0.19, SKIN, 16); ball(0.0, -0.1, 0.05, 0.1, 0.1, 0.12, SKIN, 12)
            bothSides { s ->
                ball(s * 0.13, 0.07, 0.09, 0.1, 0.12, 0.085, EYE, 14); val jaw = V3(s * 0.11, -0.24, 0.24); val tip = V3(s * (0.14 + f * 0.12), 0.42 + f * 0.25, -0.04)
                limb(V3(s * 0.05, -0.16, 0.14), jaw, 0.0, 0.025, 1.0, 0.008, mat = DARK, n = 6); limb(jaw, V3(s * 0.05, -0.28, 0.27), 0.0, 0.008, 1.0, 0.004, mat = DARK, n = 5)
                limb(V3(s * 0.06, 0.2, 0.06), tip, 0.0, 0.014, 1.0, 0.01, mat = HAIR, n = 6); ball(tip, 0.03, HAIR, 8)
            }
        }
        "thrask" -> {
            ball(0.0, 0.04, -0.02, 0.26, 0.24, 0.26, SKIN, 18); ball(0.0, -0.08, 0.17, 0.19, 0.14, 0.15, SKIN, 16); box(0.0, 0.13, 0.2, 0.4, 0.06, 0.1, SKIN); box(0.0, -0.17, 0.29, 0.22, 0.02, 0.02, MOUTH)
            bothSides { s ->
                eye(s * 0.11, 0.07, 0.22, 0.038, iris = 0.75); ball(s * 0.07, -0.02, 0.32, 0.03, 0.024, 0.02, DARK, 8)
                limb(V3(s * 0.08, -0.15, 0.26), V3(s * 0.12, -0.02, 0.3), 0.0, 0.03, 1.0, 0.008, mat = WHITE, n = 8); val bend = V3(s * (0.42 + f * 0.18), 0.22 + f * 0.12, -0.08)
                limb(V3(s * 0.24, 0.15, -0.02), bend, 0.0, 0.07, 1.0, 0.05, mat = HAIR, n = 10); limb(bend, V3(s * (0.47 + f * 0.22), 0.42 + f * 0.3, 0.05), 0.0, 0.05, 1.0, 0.01, mat = HAIR, n = 10)
            }
        }
        "mireling" -> {
            ball(0.0, 0.0, 0.0, 0.25, 0.23, 0.24, SKIN, 18); ball(0.0, -0.08, 0.08, 0.18, 0.12, 0.16, SKIN, 14); ball(0.0, -0.03, 0.24, 0.035, 0.028, 0.025, MOUTH, 8); box(0.0, -0.12, 0.215, 0.06, 0.01, 0.01, MOUTH)
            bothSides { s ->
                eye(s * 0.095, 0.03, 0.18, 0.07, iris = 0.66); val len = 0.26 + f * 0.22; val bend = V3(s * 0.32, -len * 0.5, -0.08)
                limb(V3(s * 0.2, 0.1, -0.03), bend, 0.0, 0.08, 0.5, 0.075, 1.0, 0.05, mat = SKIN); limb(bend, V3(s * 0.3, -len, -0.05), 0.0, 0.05, 1.0, 0.025, mat = SKIN, n = 10)
                along(V3(s * 0.215, 0.06, 0.0), V3(s * 0.31, -len * 0.5, -0.05), listOf(Hoop(0.0, 0.04, 0.02), Hoop(0.5, 0.05, 0.02), Hoop(1.0, 0.03, 0.015)), HAIR, 10, capped = true); ball(s * 0.16, -0.06, 0.17, 0.035, 0.02, 0.015, HAIR, 8)
            }
            for (q in -1..1) limb(V3(q * 0.04, 0.2, 0.02), V3(q * 0.07, 0.3 + f * 0.06, 0.06), 0.0, 0.03, 1.0, 0.008, mat = HAIR, n = 6)
        }
        "sereth" -> {
            ball(0.0, 0.04, -0.02, 0.24, 0.24, 0.26, SKIN, 18); ball(0.0, -0.1, 0.08, 0.21, 0.1, 0.2, SKIN, 14); box(0.0, -0.13, 0.25, 0.3, 0.018, 0.02, MOUTH)
            for (q in -3..3) plate(0.0, 0.0, 0.02, 0.0, 0.01, 0.035, thick = 0.008, axis = V3.Z, mat = WHITE) { u, v -> V3(q * 0.04 + u - 0.01, -0.122 + v, 0.258) }
            bothSides { s ->
                ball(s * 0.14, 0.06, 0.16, 0.07, 0.063, 0.035, EYE); ball(s * 0.14, 0.08, 0.21, 0.02, 0.02, 0.01, WHITE, 6)
                for (q in 0 until 3) plate(0.0, 0.0, 0.2 + f * 0.12, 0.06, 0.22 + f * 0.12, 0.16, 0.0, 0.12, thick = 0.02, axis = V3.Z, mat = HAIR) { u, v -> V3(s * (0.2 + u), -0.06 + q * 0.08 + v * 0.6 - u * 0.3, -0.04 - q * 0.04) }
            }
            val top = V3(0.0, 0.4 + f * 0.2, 0.2)
            limb(V3(0.0, 0.25, 0.04), top, 0.0, 0.03, 1.0, 0.018, mat = SKIN, n = 8); limb(top, V3(0.0, 0.33 + f * 0.2, 0.33), 0.0, 0.018, 1.0, 0.012, mat = SKIN, n = 8); ball(V3(0.0, 0.31 + f * 0.2, 0.36), 0.055, EYE)
        }
        "quill" -> {
            ball(0.0, 0.03, -0.02, 0.2, 0.22, 0.22, SKIN, 16); ball(0.0, -0.07, 0.04, 0.15, 0.12, 0.15, SKIN, 12)
            loft(listOf(Hoop(0.12, 0.08, 0.06, cy = -0.02), Hoop(0.28, 0.045, 0.035, cy = -0.05), Hoop(0.38 + f * 0.06, 0.006, 0.006, cy = -0.1)), HAIR, 10, front = HAIR); loft(listOf(Hoop(0.12, 0.07, 0.03, cy = -0.07), Hoop(0.28, 0.03, 0.015, cy = -0.08)), HAIR, 8, back = HAIR)
            bothSides { eye(it * 0.12, 0.06, 0.13, 0.055, iris = 0.7) }
            for (q in 0 until 5) { val a = (q - 2) * 0.22; plate(-0.025, 0.0, 0.025, 0.0, 0.01, 0.22 + f * 0.25, -0.01, 0.2 + f * 0.25, thick = 0.014, axis = V3.X, mat = if (q % 2 == 1) TRIM else HAIR) { u, v -> V3(sin(a) * v * 0.5 + u, 0.16 + v * 0.9, -0.06 - v * 0.55) } }
        }
        "golvar" -> {
            loft(listOf(Hoop(-0.22, 0.18, 0.18, p = 3.5), Hoop(-0.1, 0.24, 0.23, p = 3.5), Hoop(0.12, 0.24, 0.23, p = 3.5), Hoop(0.22, 0.18, 0.17, p = 3.5)), SKIN, 16, SKIN, SKIN); box(0.0, 0.1, 0.21, 0.4, 0.08, 0.1, SKIN); box(0.0, -0.08, 0.22, 0.3, 0.14, 0.08, SKIN)
            bothSides { box(it * 0.1, 0.04, 0.235, 0.09, 0.035, 0.03, EYE) }; box(0.0, -0.1, 0.265, 0.16, 0.02, 0.02, MOUTH)
            for (q in 0 until 4) { val x = (q - 1.5) * 0.1; val odd = q % 2 * 0.05; limb(V3(x, 0.2, -0.04 - odd), V3(x * 1.3, 0.38 + f * 0.25 - odd, -0.1), 0.0, 0.06, 1.0, 0.006, mat = HAIR, n = 5) }
        }
        "nyx" -> {
            ball(0.0, 0.08, -0.04, 0.22, 0.3, 0.25, SKIN, 18); ball(0.0, -0.12, 0.06, 0.12, 0.1, 0.12, SKIN, 12); box(0.0, -0.15, 0.165, 0.04, 0.008, 0.01, MOUTH)
            bothSides { s ->
                loft(listOf(Hoop(-0.02, 0.085, 0.11, s * 0.105, 0.04), Hoop(0.04, 0.08, 0.1, s * 0.105, 0.04)), DARK, 14, back = DARK); ball(s * 0.108, 0.04, 0.2, 0.042, 0.056, 0.022, EYE, 10)
                ball(s * 0.106, 0.04, 0.214, 0.012, 0.044, 0.014, DARK, 8); ball(s * 0.13, 0.08, 0.21, 0.02, 0.02, 0.01, WHITE, 6)
            }
            loft(listOf(Hoop(-0.02, 0.24, 0.26, cy = 0.12), Hoop(-0.2, 0.24, 0.28, cy = 0.04), Hoop(-0.3, 0.2, 0.26, cy = -0.12 - f * 0.2), Hoop(-0.34, 0.14, 0.2, cy = -0.3 - f * 0.3)), HAIR, 16, back = HAIR)
            tower(listOf(Hoop(0.1, 0.235, 0.16, cy = -0.08), Hoop(0.26, 0.2, 0.2, cy = -0.02), Hoop(0.36, 0.12, 0.14, cy = -0.02), Hoop(0.39, 0.02, 0.02, cy = -0.02)), HAIR, 16, HAIR, HAIR)
        }
        else -> {
            ball(0.0, 0.05, -0.01, 0.215, 0.24, 0.235, SKIN, 18); ball(0.0, -0.08, 0.05, 0.17, 0.15, 0.17, SKIN, 16); ball(0.0, -0.015, 0.225, 0.032, 0.05, 0.042, SKIN, 8)
            bothSides { s -> ball(s * 0.212, 0.0, -0.01, 0.032, 0.06, 0.045, SKIN, 8); eye(s * 0.082, 0.035, 0.168, 0.052, iris = 0.62, tall = 1.1); box(s * 0.084, 0.112, 0.198, 0.092, 0.022, 0.03, HAIR) }
            box(0.008, -0.108, 0.207, 0.088, 0.014, 0.014, MOUTH)
            tower(listOf(Hoop(-0.06, 0.226, 0.12, cy = -0.13), Hoop(0.05, 0.234, 0.2, cy = -0.06), Hoop(0.15, 0.228, 0.235, cy = -0.015), Hoop(0.24, 0.19, 0.22 + f * 0.04, cy = f * 0.03), Hoop(0.3 + f * 0.08, 0.11, 0.15, cy = -0.01 + f * 0.04), Hoop(0.32 + f * 0.1, 0.01, 0.01)), HAIR, 16, HAIR, HAIR)
        }
    }
    headgear(p)
}

/** Where headgear sits on each kind of head: height, radius and how far forward. */
private val HEADGEAR_FIT = mapOf(
    "human" to V3(0.12, 0.245, 0.0), "vaskari" to V3(0.14, 0.215, -0.04), "ollo" to V3(0.07, 0.3, 0.0), "krinn" to V3(0.15, 0.17, -0.02), "thrask" to V3(0.17, 0.27, -0.02),
    "mireling" to V3(0.13, 0.255, 0.0), "sereth" to V3(0.15, 0.25, -0.02), "quill" to V3(0.13, 0.215, -0.02), "golvar" to V3(0.16, 0.27, 0.0), "nyx" to V3(0.24, 0.235, -0.04),
)

private fun Mesh.headgear(p: Pilot) {
    val fit = HEADGEAR_FIT.getValue(p.species); val y = fit.x; val r = fit.y; val z = fit.z
    fun dome(h: Double) = tower(listOf(Hoop(y - 0.02, r * 1.04, r * 1.08, cy = z), Hoop(y + r * h * 0.4, r, r * 1.04, cy = z), Hoop(y + r * h * 0.78, r * 0.72, r * 0.76, cy = z), Hoop(y + r * h, r * 0.08, r * 0.08, cy = z)), HELMET, 18, HELMET, HELMET)
    fun band(y: Double, r: Double, w: Double, mat: Int) = tower(listOf(Hoop(y - w / 2, r, r * 1.04, cy = z), Hoop(y + w / 2, r, r * 1.04, cy = z)), mat, 18)
    when (p.headgear) {
        "cap" -> { dome(0.9); tower(listOf(-0.02, 0.0).map { Hoop(y + it, r * 0.78, r * 0.62, cy = z + r * 0.62, p = 2.2) }, HELMET, 16, HELMET, HELMET); band(y + 0.01, r * 1.06, 0.03, TRIM) }
        "full" -> {
            val s = r * 1.3; ball(0.0, 0.06, z, s * 1.02, s * 1.08, s * 1.04, HELMET, 18)
            loft(listOf(Hoop(s * 0.7 + z, s * 0.78, s * 0.36, cy = 0.05), Hoop(s * 1.06 + z, s * 0.7, s * 0.3, cy = 0.05)), GLASS, 14, back = GLASS); band(0.06 - s * 0.55, s * 0.86, 0.05, TRIM)
        }
        "goggles" -> { val s = r * 1.18; band(0.06, s * 0.92, 0.045, DARK); bothSides { x -> ball(x * 0.09, 0.06, s * 0.9, 0.068, 0.058, 0.03, GLASS); along(V3(x * 0.09, 0.06, s * 0.86), V3(x * 0.09, 0.06, s * 0.94), listOf(Hoop(0.0, 0.075), Hoop(1.0, 0.072)), STEEL, 14) } }
        "crest" -> { dome(1.0); plate(-r * 1.1, 0.0, r * 0.9, 0.0, r * 0.5, r * 0.55, -r * 1.3, r * 0.4, thick = 0.035, axis = V3.X, mat = TRIM) { u, v -> V3(0.0, y + r * 0.75 + v, z + u) }; band(y + 0.01, r * 1.06, 0.03, TRIM) }
    }
}
