/*
 * Draws pods and the people in them, and keeps their meshes and decals on the GPU between frames.
 */
package io.github.lionblaze55.tetherburn.core.gfx

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Dial
import io.github.lionblaze55.tetherburn.core.data.Look
import io.github.lionblaze55.tetherburn.core.data.Paint
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.gfx.world.Scenery
import io.github.lionblaze55.tetherburn.core.util.Colour
import io.github.lionblaze55.tetherburn.core.util.V3
import io.github.lionblaze55.tetherburn.core.util.roundInt
import kotlin.math.PI

/** Where one engine is and how wrecked it looks, from 0 to 1. */
class EnginePose(val at: Mat4, val side: Int, val damage: Double, val position: V3)

/** Where every part of a pod is this frame. [brakes] opens the air brakes from 0 to 1. [far] leaves out what can't be seen from there. */
class PodPose(val engines: List<EnginePose>, val cockpit: Mat4, val wing: Mat4?, val brakes: Double, val far: Boolean, val driver: Seated)

class PodRenderer(private val r: Renderer) {
    private val gl = r.gl
    private val program = Program(gl, "pod.vert", "pod.frag")

    private class PodMeshes(val left: GpuMesh, val right: GpuMesh, val body: GpuMesh, val glass: GpuMesh, val seat: Seat)
    private class PilotMeshes(val rig: PilotRig, val pieces: Map<Piece, GpuMesh>)
    private val pods = Cache<List<Any>, PodMeshes>(40) { for (m in listOf(it.left, it.right, it.body, it.glass)) m.delete() }
    private val pilots = Cache<List<Any>, PilotMeshes>(30) { p -> p.pieces.values.forEach { it.delete() } }
    private val decals = Cache<List<Any>, Int>(40) { gl.deleteTexture(it) }
    private val wing = upload(wingMesh()); private val flap = upload(flapMesh())

    /** Whitens everything drawn, from 0 to 1. */
    var flash = 0.0
    /** Shows this much of what is behind the pod, from 0 to 1, as gaps between dots. */
    var thin = 0.0

    private fun upload(a: FloatArray) = GpuMesh(gl, a.size / Mesh.STRIDE, Mesh.STRIDE * 4, LAYOUT, directBytes(a))

    private fun meshes(b: Build) = pods.get(SHAPED_BY.map { b[it] } + LOOKS_SHAPED_BY.map { b[it] } + DIALS_SHAPED_BY.map { b[it] }) {
        val c = cockpitMesh(b); PodMeshes(upload(engineMesh(b, -1.0)), upload(engineMesh(b, 1.0)), upload(c.body), upload(c.glass), c.seat)
    }
    private fun meshes(p: Pilot) = pilots.get(listOf(p.species, p.headgear, roundInt(p.feature * 100), roundInt(p.build * 100))) { val rig = PilotRig(p); PilotMeshes(rig, rig.pieces.mapValues { upload(it.value) }) }
    fun rig(p: Pilot) = meshes(p).rig

    private fun decal(b: Build) = decals.get(listOf(b.number, b[Look.FONT], b[Paint.TRIM], b[Paint.SECOND], b[Look.DECAL], b[Paint.DECAL])) {
        val t = gl.genTexture(); gl.activeTexture(Gl.TEXTURE0); gl.bindTexture(Gl.TEXTURE_2D, t); gl.texImage2D(Gl.TEXTURE_2D, 0, Gl.RGBA8, Decals.WIDTH, Decals.HEIGHT, Gl.RGBA, Gl.UNSIGNED_BYTE, Decals.picture(b))
        gl.generateMipmap(Gl.TEXTURE_2D); gl.texParameteri(Gl.TEXTURE_2D, Gl.TEXTURE_MIN_FILTER, Gl.LINEAR_MIPMAP_LINEAR); t
    }

    /** Call before drawing pods into the picture. */
    fun begin(s: Scenery) { r.light(program, s); flash = 0.0; thin = 0.0 }

    private fun set(name: String, rgb: Int) = program.set(name, Colour.rgb(rgb))

    private fun paint(b: Build, cockpit: Boolean) {
        val own = cockpit && b.splitPaint; val f = FINISHES[Look.FINISH.index(b[Look.FINISH])]
        set("uC1", b[if (own) Paint.COCKPIT else Paint.MAIN]); set("uC2", b[if (own) Paint.COCKPIT_SECOND else Paint.SECOND]); set("uC3", b[Paint.TRIM]); set("uHelmet", b[Paint.HELMET]); set("uCanopy", b[Paint.CANOPY]); set("uGlowC", b[Paint.GLOW])
        program.set("uRough", f[0]); program.set("uMetal", f[1]); program.set("uClear", f[2]); program.set("uPearl", f[3]); program.set("uWear", b[Dial.WEAR]); program.set("uGrime", b[Dial.GRIME])
        program.set("uPatS", b[Dial.PATTERN_SIZE]); program.set("uPatA", b[Dial.PATTERN_ANGLE] * PI / 180); program.set("uPat", Look.PATTERN.index(if (own) b.cockpitPattern else b[Look.PATTERN])); program.set("uPilot", 0.0); program.set("uFlash", flash)
        val picture = decal(b); gl.activeTexture(Gl.TEXTURE0); gl.bindTexture(Gl.TEXTURE_2D, picture); program.set("uDecalR", b[Dial.DECAL_PLACE], 1.3 * b[Dial.DECAL_SIZE], 0.0, 1.0)
    }

    private fun paint(p: Pilot) {
        set("uC1", p.suit); set("uC2", p.trim); set("uC3", p.trim); set("uSkin", p.skin); set("uEye", p.eyes); set("uHair", p.hair); set("uHelmet", if (p.trim == 0x14161C) 0xF3EEDF else p.suit); program.set("uCanopy", V3(0.4, 0.7, 0.9))
        program.set("uPat", 0); for (u in listOf("uWear", "uGrime", "uPearl")) program.set(u, 0.0); program.set("uPatS", 1.0); program.set("uPatA", 0.0); program.set("uPilot", 1.0); program.set("uDecalR", 0.0, 1.0, 0.0, 0.0)
    }

    /** [part] sets it apart from the parts it touches, for the ink lines. */
    private fun draw(m: GpuMesh, at: Mat4, part: Int = 0, damage: Double = 0.0) {
        if (r.inShadow) { r.shadowOf(m, at); return }
        program.set("uM", at); program.set("uDmg", damage); program.set("uPart", part.toDouble()); m.draw()
    }

    /** Draws a pod, with [pilot] in it if there is one. [damage] is the cockpit's. */
    fun pod(b: Build, pilot: Pilot?, pose: PodPose, damage: Double = 0.0) {
        val m = meshes(b); if (!r.inShadow) { paint(b, false); program.set("uThin", thin) }
        pose.engines.forEachIndexed { i, e -> draw(if (e.side < 0) m.left else m.right, e.at, i % 2 * 2, e.damage) }
        if (pose.wing != null) draw(wing, pose.wing, 1, damage)
        if (r.inShadow) { draw(m.body, pose.cockpit); return }
        if (b.splitPaint) paint(b, true)
        draw(m.body, pose.cockpit, 3, damage); draw(m.glass, pose.cockpit, 3)
        if (!pose.far && pose.brakes > 0.02) flaps(b, pose)
        if (pilot != null) seat(pilot, m.seat, pose)
    }

    private fun flaps(b: Build, pose: PodPose) {
        if (b.splitPaint) paint(b, false)
        val e = EngineShape.of(b); val (z, half) = e.outline[e.outline.size / 2]; val size = b[Dial.ENGINE_SIZE]; val wide = size * GIRTH; val long = size * b[Dial.ENGINE_LENGTH] * LONG
        for (q in pose.engines) for (s in intArrayOf(1, -1)) {
            val at = Mat4().set(q.at).translate(0.0, s * half * e.yk * wide, (z + 0.6) * long).rotate(s * pose.brakes * 1.05, 0.0, if (s > 0) 0.0 else PI).scale(half * e.xk * wide * 1.15, 1.0, 0.9 * long); draw(flap, at, 1, q.damage)
        }
    }

    /** Sits [p] so that their head comes up to the same place whatever their size. */
    private fun seat(p: Pilot, seat: Seat, pose: PodPose) {
        val d = rig(p).bones; val size = seat.size * 0.95 / (d.torso + d.neck + d.head * 0.24); val height = (0.06 + d.torso + d.neck + d.head * 0.22) * size
        pilot(p, Mood.SEATED, r.time, Mat4().set(pose.cockpit).translate(0.0, seat.y - height, seat.z), size, pose.driver, if (pose.far) SEEN_FAR else SEEN_SEATED)
    }

    /** Draws a pilot standing at [root], or only the pieces in [only]. */
    fun pilot(p: Pilot, mood: Mood, t: Double, root: Mat4, size: Double = 1.0, seated: Seated = Seated(), only: Set<Piece>? = null) {
        val m = meshes(p); m.rig.pose(mood, t, root, size, seated); if (!r.inShadow) { paint(p); program.set("uThin", thin) }
        for (j in m.rig.joints) {
            if (only != null && j.piece !in only) continue
            val at = m.rig.matrices[j.ordinal]; if (j.piece == Piece.HEAD) at.scale(m.rig.bones.head); draw(m.pieces.getValue(j.piece), at, 100 + j.limb)
        }
    }

    private companion object {
        val LAYOUT = listOf(Attribute(0, 3, Gl.FLOAT, 0), Attribute(1, 3, Gl.FLOAT, 12), Attribute(2, 1, Gl.FLOAT, 24))
        // what changes a pod's shape rather than its colours
        val SHAPED_BY = listOf(Slot.ENGINE, Slot.COCKPIT, Slot.INTAKE, Slot.STAB, Slot.NOZZLE, Slot.PLATING, Slot.RAM)
        val LOOKS_SHAPED_BY = listOf(Look.NOSE, Look.GREEBLE, Look.SPOILER)
        val DIALS_SHAPED_BY = listOf(Dial.ENGINE_SIZE, Dial.ENGINE_LENGTH, Dial.COCKPIT_SIZE, Dial.FINS)
        /** Roughness, metal, clear coat and pearl of each Look.FINISH. */
        val FINISHES = listOf(
            doubleArrayOf(0.18, 0.0, 1.0, 0.0), doubleArrayOf(0.34, 0.6, 0.4, 0.0), doubleArrayOf(0.95, 0.0, 0.0, 0.0), doubleArrayOf(0.08, 1.0, 0.2, 0.0),
            doubleArrayOf(0.2, 0.15, 1.0, 0.9), doubleArrayOf(0.1, 0.35, 1.0, 0.4), doubleArrayOf(0.42, 0.9, 0.0, 0.0),
        )
        val SEEN_SEATED = setOf(Piece.TORSO, Piece.HEAD, Piece.UPPER_ARM, Piece.FOREARM, Piece.HAND)
        val SEEN_FAR = setOf(Piece.TORSO, Piece.HEAD)
    }
}
