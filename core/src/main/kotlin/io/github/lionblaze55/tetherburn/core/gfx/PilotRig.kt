/*
 * The skeleton that moves a pilot: which piece hangs from which, how they stand, wave, cheer and drive.
 */
package io.github.lionblaze55.tetherburn.core.gfx

import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.util.V3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

enum class Piece { PELVIS, TORSO, HEAD, UPPER_ARM, FOREARM, HAND, THIGH, SHIN, FOOT, TAIL }

/** The joints, each hanging from [parent]. The ones that come in pairs have an _L and an _R. */
enum class Joint(val piece: Piece, val parent: Joint?) {
    PELVIS(Piece.PELVIS, null), SPINE(Piece.TORSO, PELVIS), HEAD(Piece.HEAD, SPINE),
    SHOULDER_L(Piece.UPPER_ARM, SPINE), ELBOW_L(Piece.FOREARM, SHOULDER_L), HAND_L(Piece.HAND, ELBOW_L), HIP_L(Piece.THIGH, PELVIS), KNEE_L(Piece.SHIN, HIP_L), ANKLE_L(Piece.FOOT, KNEE_L),
    SHOULDER_R(Piece.UPPER_ARM, SPINE), ELBOW_R(Piece.FOREARM, SHOULDER_R), HAND_R(Piece.HAND, ELBOW_R), HIP_R(Piece.THIGH, PELVIS), KNEE_R(Piece.SHIN, HIP_R), ANKLE_R(Piece.FOOT, KNEE_R),
    // the Vaskari's second pair of arms
    SHOULDER2_L(Piece.UPPER_ARM, SPINE), ELBOW2_L(Piece.FOREARM, SHOULDER2_L), HAND2_L(Piece.HAND, ELBOW2_L),
    SHOULDER2_R(Piece.UPPER_ARM, SPINE), ELBOW2_R(Piece.FOREARM, SHOULDER2_R), HAND2_R(Piece.HAND, ELBOW2_R),
    TAIL(Piece.TAIL, PELVIS);

    /** A number for the part of the body it belongs to. Ink lines are drawn between parts, not across an elbow. */
    val limb = when { name == "HEAD" -> 1; piece == Piece.UPPER_ARM || piece == Piece.FOREARM || piece == Piece.HAND -> if (name.endsWith("_L")) 2 else 3; piece == Piece.THIGH || piece == Piece.SHIN || piece == Piece.FOOT -> if (name.endsWith("_L")) 3 else 4; else -> 0 }

    companion object { val ALL = entries.toTypedArray() }
}

enum class Mood { IDLE, TALK, CHEER, SAD, SEATED }

/** How the driver of a pod is being thrown about. */
class Seated(val steer: Double = 0.0, val boost: Boolean = false, val bump: Double = 0.0, val look: Double = 0.0, val cheer: Boolean = false)

/** A pilot ready to pose. [matrices] holds where each joint ended up after [pose]. */
class PilotRig(pilot: Pilot) {
    val bones = Bones(pilot)
    val pieces = pilotPieces(pilot, bones)
    val matrices = Array(Joint.ALL.size) { Mat4() }
    /** The joints this body has. */
    val joints = Joint.ALL.filter { it.piece in pieces && (bones.body.fourArms || !it.name.contains('2')) }

    private val rest = Joint.ALL.map(::offset)
    /** From the soles to the tip of the tallest ear, horn or hair. */
    val height = bones.run { thigh + shin + foot + 0.06 + torso + neck + head * (0.22 + pieces.getValue(Piece.HEAD).filterIndexed { i, _ -> i % Mesh.STRIDE == 1 }.max()) }
    private val turn = Array(Joint.ALL.size) { DoubleArray(3) }
    private var lift = 0.0; private var sway = 0.0; private var spin = 0.0
    private val scratch = Mat4()

    /** Where a joint sits on its parent. */
    private fun offset(j: Joint): V3 {
        val d = bones; val s = if (j.name.endsWith("_L")) 1 else -1
        return when (j) {
            Joint.PELVIS -> V3(0.0, d.thigh + d.shin + d.foot, 0.0); Joint.SPINE -> V3(0.0, 0.06, 0.0); Joint.HEAD -> V3(0.0, d.torso + d.neck + d.head * 0.22, 0.0)
            Joint.SHOULDER_L, Joint.SHOULDER_R -> V3(s * d.shoulders * 0.92, d.torso * 0.9, 0.0); Joint.SHOULDER2_L, Joint.SHOULDER2_R -> V3(s * d.shoulders * 0.85, d.torso * 0.55, 0.0)
            Joint.ELBOW_L, Joint.ELBOW_R -> V3(0.0, -d.upperArm, 0.0); Joint.ELBOW2_L, Joint.ELBOW2_R -> V3(0.0, -d.upperArm * 0.9, 0.0)
            Joint.HAND_L, Joint.HAND_R -> V3(0.0, -d.forearm, 0.0); Joint.HAND2_L, Joint.HAND2_R -> V3(0.0, -d.forearm * 0.9, 0.0)
            Joint.HIP_L, Joint.HIP_R -> V3(s * d.hips * 0.85, 0.0, 0.0); Joint.KNEE_L, Joint.KNEE_R -> V3(0.0, -d.thigh, 0.0); Joint.ANKLE_L, Joint.ANKLE_R -> V3(0.0, -d.shin, 0.0)
            Joint.TAIL -> V3(0.0, 0.0, -d.hips * 0.9)
        }
    }

    private fun r(j: Joint) = turn[j.ordinal]
    private fun set(j: Joint, x: Double, y: Double = 0.0, z: Double = 0.0) { val t = r(j); t[0] = x; t[1] = y; t[2] = z }
    private inline fun pair(f: (s: Double, shoulder: Joint, elbow: Joint, hip: Joint, knee: Joint, ankle: Joint) -> Unit) {
        f(1.0, Joint.SHOULDER_L, Joint.ELBOW_L, Joint.HIP_L, Joint.KNEE_L, Joint.ANKLE_L); f(-1.0, Joint.SHOULDER_R, Joint.ELBOW_R, Joint.HIP_R, Joint.KNEE_R, Joint.ANKLE_R)
    }

    /** Poses the body at time [t]. [root] puts the feet somewhere, or the pelvis when [mood] is SEATED. */
    fun pose(mood: Mood, t: Double, root: Mat4, scale: Double = 1.0, seated: Seated = SITTING) {
        stand(t)
        when (mood) { Mood.IDLE, Mood.TALK -> { shiftWeight(t); if (mood == Mood.IDLE) fidget(t) else talk(t) }; Mood.CHEER -> cheer(t); Mood.SAD -> mope(t); Mood.SEATED -> sit(t, seated) }
        val base = scratch.set(root).scale(scale); if (spin != 0.0) base.rotate(0.0, spin, 0.0)
        for (j in joints) {
            var o = rest[j.ordinal]; if (j == Joint.PELVIS) o = V3(sway, (if (mood == Mood.SEATED) 0.0 else o.y) + lift, 0.0)
            val a = r(j); matrices[j.ordinal].set(if (j.parent == null) base else matrices[j.parent.ordinal]).translate(o.x, o.y, o.z).rotate(a[0], a[1], a[2])
        }
    }

    private fun wander(t: Double, s: Double) = sin(t * 1.7 + s) * 0.5 + sin(t * 0.63 + s * 2.1) * 0.5
    private var breath = 0.0; private var gaze = 0.0

    private fun stand(t: Double) {
        for (a in turn) a.fill(0.0)
        lift = 0.0; sway = 0.0; spin = 0.0; breath = sin(t * 1.6) * 0.025; gaze = wander(t * 0.35, 1.0) * 0.45
        pair { s, shoulder, elbow, hip, knee, ankle -> set(shoulder, 0.08, 0.0, s * 0.3); set(elbow, -0.42, 0.0, -s * 0.12); set(hip, 0.0, 0.0, s * 0.11); set(knee, 0.02); set(ankle, 0.0, s * 0.22, -s * 0.11) }
        set(Joint.SHOULDER2_L, 0.15, 0.0, 0.35); set(Joint.SHOULDER2_R, 0.15, 0.0, -0.35); set(Joint.ELBOW2_L, -0.6); set(Joint.ELBOW2_R, -0.6)
        set(Joint.SPINE, breath); set(Joint.HEAD, 0.0, gaze); set(Joint.TAIL, 0.2 + sin(t * 1.3) * 0.1, sin(t * 0.9) * 0.35)
        if (bones.body.digi) { pair { s, _, _, hip, knee, ankle -> set(hip, -0.35, 0.0, s * 0.09); set(knee, 0.5); set(ankle, -0.15) }; lift = -0.05 }
    }

    private fun shiftWeight(t: Double) {
        val w = sin(t * 0.45); sway = w * 0.03; r(Joint.PELVIS)[2] = w * 0.04; r(Joint.SPINE)[2] = -w * 0.05
        r(Joint.HIP_L)[2] -= w * 0.04; r(Joint.HIP_R)[2] -= w * 0.04; r(Joint.KNEE_L)[0] += max(0.0, w) * 0.12; r(Joint.KNEE_R)[0] += max(0.0, -w) * 0.12
        pair { s, shoulder, _, _, _, _ -> r(shoulder)[0] += sin(t * 0.9 + s) * 0.04; r(shoulder)[2] += s * max(0.0, breath) * 0.6 }
    }

    /** Every eleven seconds: wave, stretch, glance at the wrist. */
    private fun fidget(t: Double) {
        val c = t % 11; val head = r(Joint.HEAD)
        if (c < 2.2) { val k = sin(c / 2.2 * PI); set(Joint.SHOULDER_R, -k * 0.3, 0.0, -0.12 - k * 2.4); set(Joint.ELBOW_R, -k * 0.9, 0.0, sin(t * 9) * k * 0.5); head[1] = -k * 0.3 }
        else if (c > 6 && c < 8.5) { val k = sin((c - 6) / 2.5 * PI); pair { s, shoulder, elbow, _, _, _ -> r(shoulder)[0] = -k * 0.5; r(shoulder)[2] = s * (0.12 + k * 0.9); r(elbow)[0] = -k * 1.9 }; r(Joint.SPINE)[0] -= k * 0.12; head[0] = -k * 0.25 }
        else if (c > 9) { val k = sin((c - 9) / 2 * PI); r(Joint.SHOULDER_L)[0] = -k * 1.1; r(Joint.ELBOW_L)[0] = -k * 1.4; r(Joint.ELBOW_L)[1] = k * 0.6; head[0] = k * 0.35; head[1] = k * 0.3 }
    }

    private fun talk(t: Double) {
        val g = sin(t * 2.3); val h = max(0.0, sin(t * 1.7 + 1)); set(Joint.HEAD, sin(t * 3.1) * 0.08, gaze * 0.4)
        r(Joint.SHOULDER_R)[0] = -0.35 - g * 0.25; r(Joint.SHOULDER_R)[2] = -0.25; r(Joint.ELBOW_R)[0] = -1 - g * 0.3; r(Joint.SHOULDER_L)[0] = -0.2 - h * 0.4; r(Joint.ELBOW_L)[0] = -0.7 - h * 0.5; r(Joint.SPINE)[1] = g * 0.06
    }

    private fun cheer(t: Double) {
        val j = abs(sin(t * 4.2)); lift = j * 0.12
        pair { s, shoulder, elbow, hip, knee, ankle -> r(shoulder)[2] = s * (2.6 + sin(t * 8.4 + s) * 0.25); r(shoulder)[0] = -0.2; r(elbow)[0] = -0.3; r(knee)[0] = (1 - j) * 0.5; r(hip)[0] = -(1 - j) * 0.3; r(ankle)[0] = -(1 - j) * 0.2 }
        r(Joint.HEAD)[0] = -0.25; r(Joint.SPINE)[0] = -0.08; spin = sin(t * 1.1) * 0.3
    }

    private fun mope(t: Double) {
        r(Joint.SPINE)[0] = 0.28; r(Joint.HEAD)[0] = 0.45; r(Joint.HEAD)[1] = sin(t * 0.5) * 0.25; lift = -0.02
        pair { s, shoulder, elbow, _, _, _ -> r(shoulder)[0] = 0.15; r(shoulder)[2] = s * 0.05; r(elbow)[0] = -0.05 }
    }

    private fun sit(t: Double, o: Seated) {
        val steer = o.steer; val back = if (o.boost) -0.12 else 0.0
        pair { s, shoulder, elbow, hip, knee, ankle -> set(hip, -1.45, 0.0, s * 0.12); set(knee, 1.45); set(ankle, -0.1); set(shoulder, -0.85 + s * steer * 0.25, 0.0, s * 0.3); set(elbow, -1.25, 0.0, s * -0.3) }
        set(Joint.SHOULDER2_L, -0.9, 0.0, 0.4); set(Joint.SHOULDER2_R, -0.9, 0.0, -0.4); set(Joint.ELBOW2_L, -0.6); set(Joint.ELBOW2_R, -0.6)
        set(Joint.SPINE, -0.1 + back + o.bump * 0.1, steer * 0.08, -steer * 0.22); set(Joint.HEAD, back + o.bump * 0.15, steer * 0.45 + o.look, steer * 0.12)
        if (o.cheer) { set(Joint.SHOULDER_L, -0.3, 0.0, 2.5 + sin(t * 9) * 0.2); set(Joint.ELBOW_L, -0.3) }
    }

    private companion object { val SITTING = Seated() }
}
