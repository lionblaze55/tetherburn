/*
 * The bodies of the ten kinds of racer. Each is a set of pieces (torso, upper arm, hand...) that
 * PilotRig.kt hangs on a skeleton. A pilot faces +z with y up, and limbs hang down from their joint.
 * Heads are in PilotHeads.kt.
 */
package io.github.lionblaze55.tetherburn.core.gfx

import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.gfx.Mat.DARK
import io.github.lionblaze55.tetherburn.core.gfx.Mat.HAIR
import io.github.lionblaze55.tetherburn.core.gfx.Mat.PAINT
import io.github.lionblaze55.tetherburn.core.gfx.Mat.SKIN
import io.github.lionblaze55.tetherburn.core.gfx.Mat.STEEL
import io.github.lionblaze55.tetherburn.core.gfx.Mat.TRIM
import io.github.lionblaze55.tetherburn.core.gfx.Mat.WHITE
import io.github.lionblaze55.tetherburn.core.util.V3
import io.github.lionblaze55.tetherburn.core.util.lerp
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** How a species is built. [height] is in metres; the other sizes multiply a human's. */
class Body(
    val height: Double, val width: Double = 1.0, val leg: Double = 1.0, val arm: Double = 1.0, val head: Double, val thick: Double = 1.0,
    val feet: Feet = Feet.BOOT, val hand: Double = 1.0, /** Forearms and calves this much fatter than the rest. */ val brawn: Double = 1.0,
    val belly: Double = 1.0, val waist: Double = 1.0, /** Tail length, 0 for none. */ val tail: Double = 0.0,
    /** No sleeves; no trouser legs; bare hands with claws. */
    val bareArms: Boolean = false, val bareLegs: Boolean = false, val claws: Boolean = false, val gloves: Boolean = !bareArms,
    /** Stony; knees that bend backwards; a second pair of arms. */
    val stone: Boolean = false, val digi: Boolean = false, val fourArms: Boolean = false,
    /** A long coat, an insect's back, a bird's ruff and tail, or a spiked hump. */
    val coat: Boolean = false, val insect: Boolean = false, val feathers: Boolean = false, val hump: Boolean = false,
) {
    enum class Feet { BOOT, CLAW, FLIPPER, POINT, HOOF, TALON, ROCK }

    companion object {
        private val ALL = mapOf(
            "human" to Body(1.74, head = 0.8),
            "vaskari" to Body(1.84, 1.1, 0.95, 1.02, 0.8, 1.08, Feet.CLAW, 1.1, 1.15, tail = 1.15, bareArms = true, claws = true, fourArms = true),
            "ollo" to Body(1.42, 1.32, 0.7, 0.92, 0.86, 1.2, Feet.FLIPPER, 1.15, belly = 1.45, bareArms = true),
            "krinn" to Body(1.8, 0.86, 1.06, 1.1, 0.82, 0.9, Feet.POINT, 0.95, 1.3, waist = 0.72, bareArms = true, bareLegs = true, claws = true, insect = true),
            "thrask" to Body(2.15, 1.72, 0.85, 1.12, 0.84, 1.3, Feet.HOOF, 1.2, 1.35, belly = 1.2, tail = 0.55, bareArms = true, hump = true),
            "mireling" to Body(1.1, 1.05, 0.72, 0.92, 1.08, 1.32, hand = 1.1),
            "sereth" to Body(1.82, 0.98, 1.0, 1.06, 0.82, coat = true),
            "quill" to Body(1.72, 0.9, 1.04, head = 0.82, thick = 0.95, feet = Feet.TALON, bareLegs = true, digi = true, feathers = true),
            "golvar" to Body(1.95, 1.55, 0.85, 1.1, 0.78, 1.25, Feet.ROCK, 1.3, 1.35, bareArms = true, bareLegs = true, stone = true),
            "nyx" to Body(1.9, 0.84, 1.12, 1.1, 0.8, 0.86, waist = 0.86),
        )
        fun of(species: String) = ALL[species] ?: ALL.getValue("human")
    }
}

/** The lengths of one pilot's bones in metres, with their build slider in. */
class Bones(p: Pilot) {
    val body = Body.of(p.species)
    val k = body.height / 1.72
    private val width = body.width * (0.88 + 0.24 * p.build)
    private val leg = 0.82 * k * body.leg
    private val arm = 0.62 * k * body.arm
    val thigh = leg * 0.48; val shin = leg * 0.44; val foot = leg * 0.08 + 0.04
    val torso = 0.52 * k * (if (body.coat) 1.05 else 1.0); val neck = 0.045 * k
    val shoulders = 0.2 * width * sqrt(k); val hips = 0.11 * width * sqrt(k)
    val upperArm = arm * 0.5; val forearm = arm * 0.46
    /** What the head piece is scaled by. */
    val head = body.head * k.pow(0.35) * 1.22
    /** How thick the limbs are. */
    val limb = 0.066 * k.pow(0.85) * (0.85 + 0.3 * p.build) * body.thick
}

/** Every piece of [p]'s body. */
fun pilotPieces(p: Pilot, d: Bones = Bones(p)): Map<Piece, FloatArray> {
    val out = LinkedHashMap<Piece, FloatArray>()
    fun piece(name: Piece, build: Mesh.() -> Unit) { out[name] = Mesh().apply(build).array() }
    piece(Piece.PELVIS) { pelvis(d) }; piece(Piece.TORSO) { torso(d) }; piece(Piece.UPPER_ARM) { upperArm(d) }; piece(Piece.FOREARM) { forearm(d) }; piece(Piece.HAND) { hand(d) }
    piece(Piece.THIGH) { thigh(d) }; piece(Piece.SHIN) { shin(d) }; piece(Piece.FOOT) { foot(d) }; piece(Piece.HEAD) { head(p) }
    if (d.body.tail > 0) piece(Piece.TAIL) { tail(d) }
    return out
}

private fun down(y: Double) = V3(0.0, -y, 0.0)

/** A lump of rock from [a] to [b], [r] thick in the middle. */
private fun Mesh.boulder(a: V3, b: V3, r: Double, mat: Int = SKIN) = along(a, b, listOf(Hoop(-0.06, r * 0.55), Hoop(0.14, r * 0.95), Hoop(0.6, r * 1.05), Hoop(0.95, r * 0.75), Hoop(1.04, r * 0.45)), mat, 7, capped = true, cut = true)

/** Trousers, belt with a buckle and pouches, and whatever hangs behind. */
private fun Mesh.pelvis(d: Bones) {
    val w = d.hips; val b = d.body; val k = d.k; val belly = 1 + (b.belly - 1) * 0.6
    fun hoop(y: Double, x: Double, z: Double, p: Double = 2.4) = Hoop(y, w * x, w * z, p = p)
    tower(listOf(hoop(-0.13 * k, 0.9, 0.75), hoop(-0.09 * k, 1.35, 1.02), hoop(-0.02, 1.5, 1.12 * belly), hoop(0.08, 1.45, 1.06 * belly)), if (b.bareLegs && !b.feathers) SKIN else PAINT, 20, front = if (b.bareLegs && !b.feathers) SKIN else PAINT)
    val front = w * 1.17 * belly
    tower(listOf(hoop(0.02, 1.56, 1.16 * belly), hoop(0.03, 1.6, 1.2 * belly), hoop(0.075, 1.58, 1.18 * belly), hoop(0.085, 1.52, 1.12 * belly)), DARK, 20); box(0.0, 0.052, front, 0.085, 0.06, 0.035, STEEL)
    bothSides { box(it * w * 1.28, 0.03, w * 0.72 * belly, 0.055, 0.085, 0.075, DARK); box(it * w * 1.28, 0.055, w * 0.72 * belly, 0.063, 0.03, 0.083, TRIM) }
    if (b.coat) { // open at the front, with a trimmed hem
        fun hem(a: Double, t: Double, out: Double = 1.0) = V3(sin(a) * w * (1.52 + t * 0.95) * out, 0.07 - t * 0.68 * k, cos(a) * w * (1.14 + t * 0.95) * out)
        for (q in 0 until 24) { val a = 0.42 + q * 5.44 / 24; val c = a + 5.44 / 24; for (t in 0 until 3) quad(hem(a, t / 3.0), hem(c, t / 3.0), hem(c, (t + 1) / 3.0), hem(a, (t + 1) / 3.0), PAINT); quad(hem(a, 0.9, 1.02), hem(c, 0.9, 1.02), hem(c, 1.01, 1.02), hem(a, 1.01, 1.02), TRIM) }
    }
    if (b.bareLegs && !b.feathers) for (z in intArrayOf(1, -1)) { // a cloth front and back
        plate(-0.8, 0.03, 0.8, 0.03, 0.72, -0.3 * k, 0.0, -0.37 * k, -0.72, -0.3 * k, thick = 0.02, axis = V3.Z, mat = PAINT) { u, v -> V3(u * w, v, z * (w * 1.25 - v * 0.1)) }
        plate(-0.74, -0.25 * k, 0.74, -0.25 * k, 0.74, -0.3 * k, 0.0, -0.38 * k, -0.74, -0.3 * k, thick = 0.03, axis = V3.Z, mat = TRIM) { u, v -> V3(u * w, v, z * (w * 1.25 - v * 0.1)) }
    }
    if (b.insect) for (q in 0 until 5) ball(0.0, -q * 0.035, -w * (1.2 + q * 0.75), w * (1.15 - q * 0.17), w * (1.1 - q * 0.17), w * 0.62, if (q % 2 == 1) DARK else SKIN, 14)
    if (b.feathers) for (q in 0 until 7) {
        val a = -0.5 + q * 0.17; val x = q - 3
        along(V3(x * 0.014, 0.0, -w * 0.9), V3(x * 0.07, sin(a) * 0.45 * k, -w * 0.9 - cos(a) * 0.45 * k), listOf(Hoop(0.0, 0.012, 0.012), Hoop(0.35, 0.05, 0.012), Hoop(0.85, 0.055, 0.012), Hoop(1.0, 0.012, 0.005)), if (q % 2 == 1) TRIM else HAIR, 8, capped = true)
    }
}

/** A race jacket: a coloured yoke over the shoulders, a zip, a badge and a stand-up collar. */
private fun Mesh.torso(d: Bones) {
    val b = d.body; val t = d.torso; val s = d.shoulders; val w = d.hips; val p = if (b.stone) 3.0 else 2.35; val r = d.limb
    val hoops = curved(listOf(
        Hoop(-0.01, w * 1.5, w * 1.14 * b.belly, p = p), Hoop(t * 0.12, w * 1.5 * b.waist, w * 1.14 * b.belly, cy = w * 0.1 * (b.belly - 1), p = p), Hoop(t * 0.34, s * 0.88 * b.waist, w * 1.24 * b.belly, cy = w * 0.35 * (b.belly - 1), p = p),
        Hoop(t * 0.6, s * 1.06, w * 1.46, cy = 0.006, p = p), Hoop(t * 0.8, s * 1.1, w * 1.34, p = p), Hoop(t * 0.93, s * 0.88, w * 1.02, cy = -0.006, p = p), Hoop(t, s * 0.5, w * 0.72, cy = -0.01, p = p),
    ))
    tower(hoops, PAINT, 24, back = PAINT)
    /** The chest at height [y], [grow] times as big. */
    fun around(y: Double, grow: Double): Hoop {
        val i = (0 until hoops.size - 2).firstOrNull { y <= hoops[it + 1].z } ?: (hoops.size - 2); val a = hoops[i]; val c = hoops[i + 1]; val u = (y - a.z) / (c.z - a.z)
        return Hoop(y, lerp(a.rx, c.rx, u) * grow, lerp(a.ry, c.ry, u) * grow, cy = lerp(a.cy, c.cy, u), p = p)
    }
    tower(listOf(around(t * 0.7, 1.0)) + List(9) { around(t * (0.703 + it * 0.034), 1.04) }, TRIM, 24)
    val zip = List(9) { 0.03 + it * 0.085 }; for (i in 0 until 8) { val a = around(t * zip[i], 1.0); val c = around(t * zip[i + 1], 1.0); along(V3(0.0, a.z, a.cy + a.ry), V3(0.0, c.z, c.cy + c.ry), listOf(Hoop(0.0, 0.013, 0.01), Hoop(1.0, 0.013, 0.01)), DARK, 6) }
    val badge = around(t * 0.55, 1.0); box(s * 0.5, badge.z, badge.cy + badge.ry * 0.93, 0.065, 0.065, 0.02, TRIM); box(s * 0.5, badge.z, badge.cy + badge.ry * 0.93 + 0.008, 0.035, 0.035, 0.02, WHITE)
    // collar and neck
    tower(listOf(Hoop(t * 0.95, s * 0.46, w * 0.72, cy = -0.01), Hoop(t * 1.0, s * 0.5, w * 0.78, cy = -0.012), Hoop(t * 1.07 + 0.01, s * 0.52, w * 0.82, cy = -0.02), Hoop(t * 1.06, s * 0.45, w * 0.7, cy = -0.02), Hoop(t * 0.98, s * 0.4, w * 0.6, cy = -0.01)), if (b.stone) DARK else TRIM, 18)
    limb(V3(0.0, t * 0.9, -0.01), V3(0.0, t + d.neck + 0.05, 0.0), 0.0, r * 1.3, 1.0, r * 1.15, mat = SKIN)
    if (b.stone) for (q in 0 until 5) crystal(V3((q - 2) * 0.11, t * 0.85, -w), V3((q - 2) * 0.17, t * (1.12 + 0.1 * (q % 2)), -w * 1.75), 0.06)
    if (b.hump) { ball(0.0, t * 0.88, -w * 0.7, s * 0.8, t * 0.24, w * 0.95, PAINT, 18); for (q in 0 until 4) limb(V3(0.0, t * (1.1 - q * 0.16), -w * (0.9 + q * 0.23)), V3(0.0, t * (1.3 - q * 0.2), -w * (1.35 + q * 0.3)), 0.0, 0.05, 1.0, 0.005, mat = HAIR, n = 8) }
    if (b.insect) bothSides { along(V3(it * 0.05, t * 0.95, -w * 1.05), V3(it * 0.11, -t * 0.35, -w * 1.9), listOf(Hoop(0.0, 0.02), Hoop(0.15, 0.09, 0.05), Hoop(0.6, 0.11, 0.055), Hoop(1.0, 0.02)), HAIR, 12, capped = true) }
    if (b.feathers) for (q in 0 until 12) { // a ruff
        val a = q / 12.0 * 2 * Math.PI; val out = V3(cos(a) * s * 0.55, 0.0, sin(a) * w * 0.85); along(V3(out.x * 0.7, t * 1.08, out.z * 0.7), V3(out.x * 1.45, t * 0.9, out.z * 1.5), listOf(Hoop(0.0, 0.02), Hoop(0.5, 0.045, 0.02), Hoop(1.0, 0.006)), if (q % 2 == 1) HAIR else SKIN, 7, capped = true)
    }
}

private fun Mesh.crystal(a: V3, b: V3, r: Double, mat: Int = HAIR) = along(a, b, listOf(Hoop(0.0, r * 0.75), Hoop(0.6, r), Hoop(1.0, r * 0.06)), mat, 6, capped = true, cut = true)

private fun Mesh.upperArm(d: Bones) {
    val b = d.body; val r = d.limb; val a = d.upperArm; val sleeve = if (b.bareArms) SKIN else PAINT
    if (b.stone) { boulder(down(-r * 0.6), down(a * 0.95), r * 1.45); crystal(V3(0.0, r * 0.7, 0.0), V3(0.0, r * 2.3, -r * 0.6), r * 0.6); return }
    limb(down(r * 0.1), down(a), 0.0, r * 1.2, 0.4, r * 1.22, 1.0, r * 0.98, mat = sleeve, n = 14)
    // a shoulder pad, or the end of a cut-off sleeve
    if (b.bareArms) tower(listOf(Hoop(-r * 0.95, r * 1.42, r * 1.42), Hoop(-r * 0.75, r * 1.5, r * 1.5), Hoop(r * 0.3, r * 1.42, r * 1.42), Hoop(r * 1.1, r * 0.8, r * 0.8), Hoop(r * 1.25, r * 0.1, r * 0.1)), PAINT, 14)
    else tower(listOf(Hoop(-r * 0.75, r * 1.5, r * 1.5), Hoop(-r * 0.55, r * 1.62, r * 1.62), Hoop(r * 0.35, r * 1.5, r * 1.5), Hoop(r * 1.1, r * 0.85, r * 0.85), Hoop(r * 1.3, r * 0.1, r * 0.1)), TRIM, 14)
}

private fun Mesh.forearm(d: Bones) {
    val b = d.body; val r = d.limb; val f = d.forearm; val fat = b.brawn
    if (b.stone) { boulder(down(-r * 0.2), down(f), r * 1.75); crystal(V3(0.0, -f * 0.3, -r * 1.2), V3(0.0, -f * 0.05, -r * 2.6), r * 0.55); return }
    limb(V3.ZERO, down(f), 0.0, r * 0.98, 0.3, r * 1.1 * fat, 1.0, r * 0.82, mat = if (b.bareArms) SKIN else PAINT, n = 14)
    // the flared cuff of a gauntlet, or a wrist guard
    if (b.gloves) { tower(listOf(Hoop(-f, r * 0.95), Hoop(-f * 0.62, r * 1.42), Hoop(-f * 0.56, r * 1.45), Hoop(-f * 0.56, r * 0.9)), DARK, 14); tower(listOf(Hoop(-f * 0.66, r * 1.42), Hoop(-f * 0.64, r * 1.52), Hoop(-f * 0.57, r * 1.56), Hoop(-f * 0.55, r * 1.44)), TRIM, 14) }
    else { tower(listOf(Hoop(-f * 0.9, r * 1.02), Hoop(-f * 0.88, r * 1.12), Hoop(-f * 0.5, r * 1.24 * fat), Hoop(-f * 0.48, r * 1.12 * fat)), DARK, 14); ring2(-f * 0.69, r * 1.2 * (1 + (fat - 1) * 0.6), TRIM) }
    if (b.insect) for (q in 0 until 3) limb(V3(0.0, -f * (0.2 + q * 0.12), -r), V3(0.0, -f * (0.1 + q * 0.12), -r * 2.6), 0.0, r * 0.32, 1.0, 0.003, mat = HAIR, n = 6)
    if (b.feathers) for (q in 0 until 4) along(V3(0.0, -f * (0.15 + q * 0.17), -r * 0.6), V3(0.0, -f * (0.45 + q * 0.17), -r * 3.2), listOf(Hoop(0.0, 0.012), Hoop(0.5, 0.012, 0.045), Hoop(1.0, 0.004)), if (q % 2 == 1) TRIM else HAIR, 7, capped = true)
}
/** A narrow band round a limb at height [y]. */
private fun Mesh.ring2(y: Double, r: Double, mat: Int) = tower(listOf(Hoop(y - r * 0.16, r * 0.98), Hoop(y - r * 0.13, r * 1.07), Hoop(y + r * 0.13, r * 1.07), Hoop(y + r * 0.16, r * 0.98)), mat, 14)

/** A loose fist: palm, three fingers curling in and a thumb. */
private fun Mesh.hand(d: Bones) {
    val b = d.body; val s = 1.62 * d.k.pow(0.6) * b.thick.pow(0.5) * b.hand; val mat = if (b.gloves) DARK else SKIN
    if (b.stone) { boulder(down(0.0), down(0.13 * s), 0.062 * s); for (q in -1..1) boulder(V3(q * 0.038 * s, -0.1 * s, 0.01), V3(q * 0.036 * s, -0.16 * s, 0.03 * s), 0.024 * s); return }
    limb(down(0.01), V3(0.0, -0.075 * s, 0.004), 0.0, 0.03 * s, 0.5, 0.043 * s, 1.0, 0.042 * s, mat = mat)
    for (q in -1..1) {
        val x = q * 0.027 * s; val knuckle = V3(x, -0.095 * s, 0.008 * s); val tip = V3(x * 0.9, -0.135 * s, 0.03 * s)
        limb(knuckle, tip, 0.0, 0.0165 * s, 1.0, 0.0145 * s, mat = mat, n = 8); if (b.claws) limb(tip, V3(x * 0.8, -0.16 * s, 0.055 * s), 0.0, 0.011 * s, 1.0, 0.002, mat = WHITE, n = 6)
    }
    limb(V3(0.0, -0.045 * s, 0.03 * s), V3(0.0, -0.09 * s, 0.062 * s), 0.0, 0.017 * s, 1.0, 0.014 * s, mat = mat, n = 8)
}

private fun Mesh.thigh(d: Bones) {
    val b = d.body; val r = d.limb; val t = d.thigh
    if (b.stone) { boulder(down(-r * 0.4), down(t), r * 1.85); return }
    if (b.feathers) { along(down(-r * 0.3), down(t), listOf(Hoop(0.0, r * 1.5), Hoop(0.35, r * 2.0), Hoop(0.75, r * 1.7), Hoop(0.92, r * 1.3), Hoop(1.0, r * 0.7)), PAINT, 14, capped = true); limb(down(t * 0.7), down(t), 0.0, r, 1.0, r * 0.95, mat = SKIN); return }
    limb(V3.ZERO, down(t), 0.0, r * 1.65, 0.35, r * 1.72, 1.0, r * 1.22, mat = if (b.bareLegs) SKIN else PAINT, n = 16)
    if (!b.bareLegs) { tower(listOf(Hoop(-t * 0.62, r * 1.42), Hoop(-t * 0.6, r * 1.58), Hoop(-t * 0.5, r * 1.66), Hoop(-t * 0.48, r * 1.5)), DARK, 14); loft(curved(listOf(Hoop(r * 0.6, r * 0.98, r * 1.15, cy = -t, p = 3.0), Hoop(r * 1.25, r * 0.92, r * 1.08, cy = -t, p = 3.0), Hoop(r * 1.55, r * 0.5, r * 0.62, cy = -t, p = 2.4), Hoop(r * 1.62, r * 0.1, r * 0.1, cy = -t))), TRIM, 18, back = TRIM) }
}

private fun Mesh.shin(d: Bones) {
    val b = d.body; val r = d.limb; val s = d.shin
    if (b.stone) { boulder(down(-r * 0.2), down(s), r * 1.7); return }
    if (b.digi) { val hock = V3(0.0, -s * 0.56, -0.13 * d.k); limb(V3.ZERO, hock, 0.0, r, 0.5, r * 0.95, 1.0, r * 0.62, mat = SKIN, n = 10); limb(hock, down(s), 0.0, r * 0.62, 1.0, r * 0.55, mat = HAIR, n = 10); return }
    limb(V3.ZERO, down(s), 0.0, r * 1.2, 0.3, r * 1.3 * (1 + (b.brawn - 1) * 0.5), 1.0, r * 0.95, mat = if (b.bareLegs) SKIN else PAINT, n = 14)
    // tall boots with a turned-over top
    if (b.feet == Body.Feet.BOOT) { tower(listOf(Hoop(-s * 1.02, r * 1.25), Hoop(-s * 0.7, r * 1.42), Hoop(-s * 0.38, r * 1.58), Hoop(-s * 0.36, r * 1.3)), DARK, 16); tower(listOf(Hoop(-s * 0.5, r * 1.5), Hoop(-s * 0.48, r * 1.68), Hoop(-s * 0.35, r * 1.74), Hoop(-s * 0.33, r * 1.45)), TRIM, 16) }
    else if (!b.bareLegs) ring2(-s * 0.72, r * 1.16, DARK)
    if (b.insect) { ball(V3(0.0, 0.0, r * 0.3), r * 1.4, HAIR, 14); ring2(-s * 0.75, r * 1.15, HAIR); for (q in 0 until 3) limb(V3(0.0, -s * (0.2 + q * 0.18), -r), V3(0.0, -s * (0.08 + q * 0.18), -r * 3), 0.0, r * 0.34, 1.0, 0.003, mat = HAIR, n = 6) }
}

private fun Mesh.foot(d: Bones) {
    val b = d.body; val r = d.limb; val h = d.foot; val y = -h; val f = 0.19 * d.k * b.thick
    when (b.feet) {
        Body.Feet.BOOT -> { // a thick sole and a round toecap
            val w = r * 1.62
            loft(listOf(Hoop(-r * 1.35, w * 0.62, h * 0.4, cy = y * 0.45, p = 2.5), Hoop(-r * 0.9, w * 0.9, h * 0.6, cy = y * 0.35, p = 2.5), Hoop(f * 0.2, w, h * 0.62, cy = y * 0.35, p = 2.5), Hoop(f * 0.75, w * 1.06, h * 0.44, cy = y * 0.5, p = 2.5), Hoop(f * 0.95, w * 1.04, h * 0.4, cy = y * 0.52, p = 2.4)), DARK, 16, DARK, DARK)
            loft(listOf(Hoop(f * 0.78, w * 1.1, h * 0.47, cy = y * 0.49, p = 2.4), Hoop(f * 1.0, w * 1.08, h * 0.42, cy = y * 0.52, p = 2.4), Hoop(f * 1.18, w * 0.85, h * 0.3, cy = y * 0.6, p = 2.2), Hoop(f * 1.27, w * 0.4, h * 0.14, cy = y * 0.7)), TRIM, 16, back = TRIM)
            loft(listOf(Hoop(-r * 1.4, w * 0.7, h * 0.13, cy = y * 0.9, p = 3.0), Hoop(0.0, w * 1.06, h * 0.13, cy = y * 0.9, p = 3.0), Hoop(f * 0.9, w * 1.14, h * 0.13, cy = y * 0.9, p = 3.0), Hoop(f * 1.3, w * 0.6, h * 0.13, cy = y * 0.9, p = 3.0)), WHITE, 16, WHITE, WHITE)
        }
        Body.Feet.FLIPPER -> { loft(listOf(Hoop(-r, r * 0.9, h * 0.4, cy = y * 0.5), Hoop(f * 0.3, r * 1.6, h * 0.5, cy = y * 0.55), Hoop(f * 1.0, r * 2.4, h * 0.28, cy = y * 0.78), Hoop(f * 1.3, r * 2.3, h * 0.18, cy = y * 0.86)), SKIN, 16, SKIN, SKIN); for (q in -1..1) ball(q * r * 1.45, y * 0.74, f * 1.38, r * 0.72, h * 0.26, r * 0.85, SKIN, 10) }
        Body.Feet.TALON -> {
            fun toe(a: Double, k: Double, y: Double) = V3(sin(a) * f * k, y, cos(a) * f * k)
            for (a in doubleArrayOf(-0.5, 0.0, 0.5)) { limb(V3(0.0, y * 0.3, 0.0), toe(a, 0.9, y * 0.8), 0.0, r * 0.55, 1.0, r * 0.38, mat = HAIR, n = 8); limb(toe(a, 0.9, y * 0.8), toe(a, 1.25, y * 1.02), 0.0, r * 0.34, 1.0, 0.004, mat = DARK, n = 7) }
            limb(V3(0.0, y * 0.3, 0.0), V3(0.0, y * 0.95, -f * 0.55), 0.0, r * 0.45, 1.0, 0.006, mat = HAIR, n = 8)
        }
        Body.Feet.HOOF -> { along(V3(0.0, y * -0.1, 0.0), V3(0.0, y * 0.45, 0.0), listOf(Hoop(0.0, r * 1.05), Hoop(0.5, r * 1.6), Hoop(1.0, r * 1.45)), HAIR, 14); bothSides { along(V3(it * r * 0.55, y * 0.3, r * 0.15), V3(it * r * 0.75, y, r * 0.5), listOf(Hoop(0.0, r * 0.75), Hoop(1.0, r * 0.98)), DARK, 12, capped = true) } }
        Body.Feet.CLAW -> {
            loft(listOf(Hoop(-r * 1.1, r * 0.8, h * 0.38, cy = y * 0.55), Hoop(f * 0.3, r * 1.35, h * 0.5, cy = y * 0.55), Hoop(f * 0.8, r * 1.6, h * 0.36, cy = y * 0.68), Hoop(f * 0.95, r * 1.3, h * 0.28, cy = y * 0.72)), SKIN, 14, SKIN, SKIN)
            for (x in -1..1) { val toe = V3(x * r * 1.05, y * 0.72, f * 1.12); limb(V3(x * r * 0.9, y * 0.7, f * 0.85), toe, 0.0, r * 0.5, 1.0, r * 0.42, mat = SKIN, n = 8); limb(toe, V3(x * r * 1.15, y, f * 1.42), 0.0, r * 0.3, 1.0, 0.003, mat = WHITE, n = 6) }
        }
        Body.Feet.POINT -> { limb(V3.ZERO, V3(0.0, y * 0.7, f * 0.45), 0.0, r * 0.95, 1.0, r * 0.55, mat = SKIN, n = 10); bothSides { limb(V3(0.0, y * 0.7, f * 0.45), V3(it * r * 1.1, y, f * 1.05), 0.0, r * 0.5, 1.0, 0.005, mat = DARK, n = 8) } }
        Body.Feet.ROCK -> { along(V3(0.0, y * 0.45, -r * 1.4), V3(0.0, y * 0.55, f * 0.95), listOf(Hoop(0.0, r * 1.2, h * 0.45), Hoop(0.4, r * 1.75, h * 0.55), Hoop(1.0, r * 1.5, h * 0.44)), SKIN, 8, capped = true, p = 3.0, cut = true); for (x in -1..1) boulder(V3(x * r, y * 0.6, f * 0.85), V3(x * r * 1.1, y * 0.68, f * 1.3), r * 0.55) }
    }
}

private fun Mesh.tail(d: Bones) {
    val len = d.body.tail; val n = 8; var last = V3.ZERO
    fun at(t: Double, up: Double = 0.0) = V3(0.0, -t * 0.32 * len + sin(t * 2) * 0.06 + up, -t * 0.62 * len)
    fun thick(t: Double) = 0.1 * d.k * len.pow(0.6) * (1 - t * 0.88) + 0.008
    for (i in 1..n) { val t = i.toDouble() / n; limb(last, at(t), 0.0, thick(t - 1.0 / n), 1.0, thick(t), mat = SKIN, n = 12); last = at(t) }
    if (d.body.hump) ball(last.x, last.y, last.z, 0.05, 0.08, 0.08, HAIR, 10) // a tuft
    else for (i in 1 until n) { val t = i.toDouble() / n; val q = at(t, thick(t) * 0.7); limb(q, q + V3(0.0, 0.055 * (1.2 - t), -0.05), 0.0, 0.03 * (1.2 - t), 1.0, 0.003, mat = HAIR, n = 6) }
}
