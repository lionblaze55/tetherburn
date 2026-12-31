/*
 * The set behind the menus: a landing pad in the desert showing a pod, a pilot, both, or a podium.
 */
package io.github.lionblaze55.tetherburn.core.gfx

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Dial
import io.github.lionblaze55.tetherburn.core.data.Paint
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.gfx.world.Prop
import io.github.lionblaze55.tetherburn.core.gfx.world.Scenery
import io.github.lionblaze55.tetherburn.core.gfx.world.Surface
import io.github.lionblaze55.tetherburn.core.gfx.world.WorldMesh
import io.github.lionblaze55.tetherburn.core.gfx.world.prop
import io.github.lionblaze55.tetherburn.core.util.Colour
import io.github.lionblaze55.tetherburn.core.util.Rng
import io.github.lionblaze55.tetherburn.core.util.TAU
import io.github.lionblaze55.tetherburn.core.util.V3
import io.github.lionblaze55.tetherburn.core.util.clamp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** What is on the pad. */
sealed class Exhibit {
    /** [close] is 1 for the usual distance. With [standing] the pilot waits beside the pod instead of sitting in it. */
    class Pod(val build: Build, val pilot: Pilot?, val standing: Boolean = false, val close: Double = 1.0) : Exhibit()
    class Person(val pilot: Pilot, val mood: Mood = Mood.IDLE) : Exhibit()
    /** First, second and third. */
    class Podium(val pilots: List<Pilot>) : Exhibit()
}

class Paddock(private val r: Renderer) {
    private val s = Scenery.PADDOCK
    private val pad = r.upload(padMesh(s)); private val podium = r.upload(podiumMesh())
    private var t = 0.0

    /** Where the camera is round the pad. It drifts round until someone turns it. */
    private var yaw = 0.65; private var pitch = 0.2; private var away = 17.0; private var drifting = true
    fun turn(dx: Double, dy: Double) { drifting = false; yaw -= dx * 0.008; pitch = clamp(pitch + dy * 0.006, 0.02, 1.1) }
    /** Lets the camera drift again, from [angle] if given. */
    fun drift(angle: Double? = null) { drifting = true; if (angle != null) { yaw = angle; pitch = 0.16 } }
    /** Holds the camera at one angle, for screenshots. */
    fun face(angle: Double) { drifting = false; yaw = angle }

    /** Draws [what] onto [target], moved [shift] half widths and [shiftY] half heights to make room for a menu. */
    fun draw(what: Exhibit, dt: Double, shift: Double, shiftY: Double, shadows: Boolean, target: Int, x: Int, y: Int, w: Int, h: Int) {
        t += dt; r.time = t; r.shadows = shadows; if (drifting) yaw += dt * 0.22
        when (what) { is Exhibit.Pod -> pod(what, dt, shift, shiftY); is Exhibit.Person -> person(what, shift); is Exhibit.Podium -> podium(what, shift) }
        r.finish.speed = 0.0; r.finish.tetherburn = 0.0; r.finish.hurt = 0.0; r.finish(s, target, x, y, w, h)
    }

    private fun scene(centre: V3, half: Double, steps: Boolean = false, people: () -> Unit, effects: () -> Unit) {
        fun set() { r.thing(pad); if (steps) r.thing(podium) }
        r.shadows(s, centre, half) { set(); people() }
        r.begin(s); r.pods.begin(s); people(); r.beginThings(s); set(); r.drawSky(s); r.fx.begin(); effects(); r.fx.draw(s)
    }
    /** A round shadow, for when the real ones are off. */
    private fun blob(x: Double, z: Double, w: Double, l: Double) { if (!r.shadows) r.fx.flat(Shape.SHADOW, V3(x, 0.09, z), V3(w, 0.0, 0.0), V3(0.0, 0.0, l), V3.ZERO, 0.4) }

    private fun person(o: Exhibit.Person, shift: Double) {
        val rig = r.pods.rig(o.pilot); val d = rig.bones; val tall = rig.height + 0.05; val middle = V3(0.0, tall * 0.5 + 0.06, 0.0); val away = tall * 1.6 + 1.2
        val turn = if (drifting) sin(t * 0.3) * 0.45 else yaw; val tilt = clamp(pitch * 0.5, 0.03, 0.5)
        r.camera(V3(sin(turn) * cos(tilt) * away, middle.y + sin(tilt) * away * 0.8, cos(turn) * cos(tilt) * away), middle, V3.Y, 0.6, 0.1, 900.0, shift)
        scene(V3.ZERO, 9.0, people = { r.pods.pilot(o.pilot, o.mood, t, Mat4().translate(0.0, 0.06, 0.0)) }) { blob(0.0, 0.0, d.shoulders * 2.4, d.shoulders * 1.7) }
    }

    private fun pod(o: Exhibit.Pod, dt: Double, shift: Double, shiftY: Double) {
        val b = o.build; val g = PodShape(b); val middle = V3(0.0, 1.15, (g.nose - g.tether + g.cockpitTail) / 2); val length = g.tether + g.nose - g.cockpitTail
        away += (o.close * clamp(length * 0.92 + g.reach * 1.2, 11.0, 26.0) - away) * min(1.0, dt * 5)
        r.camera(V3(middle.x + sin(yaw) * cos(pitch) * away, max(0.5, middle.y + sin(pitch) * away), middle.z + cos(yaw) * cos(pitch) * away), middle, V3.Y, 0.72, 0.3, 900.0, shift, shiftY)
        val y = 1.75 + 0.5 * (b[Dial.RIDE] - 1) + g.radius * 0.35; val high = y + sin(t * 1.6) * 0.07; val cockpit = V3(sin(t * 0.9) * 0.14, y - 0.1 + sin(t * 1.3) * 0.06, -g.tether)
        val engines = g.mounts.mapIndexed { i, m -> val at = V3(m.x, high + sin(t * 2 + i) * 0.05, m.z); EnginePose(Mat4().translate(at.x, at.y, at.z).scale(m.size), m.side, 0.0, at) }
        val wing = if (b[Slot.FRAME] == "wing") Mat4().translate(0.0, high - 0.05, 0.0).scale(g.reach, 1.0, 1.4) else null
        val cycle = t % 9; val brakes = if (cycle > 6 && cycle < 8) sin((cycle - 6) / 2 * PI) else 0.0
        val pose = PodPose(engines, Mat4().translate(cockpit.x, cockpit.y, cockpit.z), wing, brakes, false, Seated(sin(t * 0.7) * 0.5, look = sin(t * 0.4) * 0.3)); val beside = Mat4().translate(max(2.2, g.reach + 0.4), 0.07, -g.tether + 0.6).scale(1.35).rotate(0.0, 0.75, 0.0)
        scene(middle, 16.0, people = { r.pods.pod(b, o.pilot.takeIf { !o.standing }, pose); if (o.pilot != null && o.standing) r.pods.pilot(o.pilot, Mood.IDLE, t + 3, beside) }) {
            val size = b[Dial.ENGINE_SIZE]; val long = b[Dial.ENGINE_LENGTH]
            for (e in engines) { blob(e.position.x, e.position.z, 1.2 * size, 3 * size * long); if (b.underglow) r.fx.flat(Shape.GLOW, V3(e.position.x, 0.12, e.position.z), V3(2.6 * size, 0.0, 0.0), V3(0.0, 0.0, 4.5 * long), Colour.rgb(b[Paint.UNDERGLOW]), 0.6) }
            blob(cockpit.x, cockpit.z, 1.2 * b[Dial.COCKPIT_SIZE], 2.2 * b[Dial.COCKPIT_SIZE]); r.fx.podEffects(g, PodPlace(V3(0.0, high, 0.0), V3.X, V3.Y, V3.Z, cockpit, V3.Z), s.ink, t, Thrust(0.5))
        }
    }

    private fun podium(o: Exhibit.Podium, shift: Double) {
        val turn = sin(t * 0.25) * 0.25; r.camera(V3(sin(turn) * 7.4, 2.3, cos(turn) * 7.4), V3(0.0, 1.55, 0.0), V3.Y, 0.62, 0.1, 900.0, shift)
        scene(V3.ZERO, 9.0, steps = true, people = {
            o.pilots.take(3).forEachIndexed { i, p ->
                val (x, y) = STEPS[i]; val size = min(1.0, 1.9 / Body.of(p.species).height); r.pods.pilot(p, if (i == 0) Mood.CHEER else Mood.IDLE, t * (if (i == 0) 1.0 else 0.8) + i * 2.3, Mat4().translate(x, y, 0.05).rotate(0.0, -x * 0.12, 0.0), size)
            }
        }) { for (i in 0 until 34) { val k = (t * 0.35 + i * 0.137) % 1; r.fx.sprite(Shape.STAR, V3(sin(i * 12.9) * 3 + sin(t + i) * 0.2, 4 - k * 4, cos(i * 7.1)), 0.09, CONFETTI[i % 4], 1.0, turn = t * 3 + i) } }
    }

    internal companion object {
        /** Where first, second and third stand. */
        val STEPS = listOf(0.0 to 1.05, -1.5 to 0.72, 1.5 to 0.46)
        val CONFETTI = listOf(0xFFD23F, 0x2FD6C8, 0xFF5D5D, 0xFFF6E0).map(Colour::rgb)

        /** Three steps, each with a dark band just below its top. */
        fun podiumMesh() = WorldMesh().apply {
            val dark = V3(0.17, 0.08, 0.2)
            STEPS.forEachIndexed { i, (x, h) ->
                paint(if (i > 0) V3(0.98, 0.95, 0.88) else V3(1.0, 0.82, 0.25), id = 30 + i); box(V3(x, h / 2, 0.0), 1.46, h, 1.3); paint(dark, id = 34 + i); box(V3(x, h - 0.08, 0.0), 1.5, 0.1, 1.34)
                paint(dark, id = 38); for (q in 0..i) box(V3(x + (q - i / 2.0) * 0.2, h * 0.5, 0.66), 0.09, h * 0.42, 0.03)
            }
        }

        fun padMesh(b: Scenery) = WorldMesh().apply {
            val r = Rng(41)
            fun round(a: Double, d: Double, y: Double) = V3(cos(a) * d, y, sin(a) * d)
            fun Double.of(n: Int) = this / n * TAU
            paint(b.ground, Surface.GROUND, 2)
            for (i in 0 until 40) { val a = i.toDouble().of(40); val c = (i + 1.0).of(40); tri(V3.ZERO, round(a, 60.0, 0.0), round(c, 60.0, 0.0)); quad(round(a, 60.0, 0.0), round(a, 420.0, -6.0), round(c, 420.0, -6.0), round(c, 60.0, 0.0)) }
            // the landing pad and the dashes round it
            val middle = V3(0.0, 0.0, -2.5); paint(V3(0.42, 0.38, 0.5), Surface.METAL, 20); column(middle.up(-0.3), 0.0 to 10.6, 0.36 to 10.4, n = 24); paint(b.cloth[0], id = 21)
            for (i in 0 until 24 step 2) { val a = i.toDouble().of(24); val c = (i + 1.0).of(24); quad(middle + round(a, 9.2, 0.075), middle + round(a, 10.0, 0.075), middle + round(c, 10.0, 0.075), middle + round(c, 9.2, 0.075)) }
            // awnings, drums, crates, flags and rock stacks all the way round, so every angle has something behind it
            fun around(a: Double, d: Double) = V3(sin(a) * d, 0.0, cos(a) * d - 2.5)
            for ((a, d, colour) in listOf(Triple(2.5, 22.0, 0), Triple(3.75, 23.0, 1), Triple(5.2, 25.0, 0), Triple(0.9, 26.0, 1))) awning(around(a, d), a + PI / 2, b.cloth[colour], r)
            for (i in 0 until 22) { val a = i / 22.0 * TAU + r.next() * 0.2; val p = around(a, r.range(48.0, 105.0)); prop(r.pick(listOf(Prop.STACK, Prop.STACK, Prop.HOODOO, Prop.SPIRE)), p, r.range(1.0, 2.1), r, b) }
            for (i in 0 until 5) prop(Prop.FLAGS, around(i * 1.26 + 0.5, 17.0 + i % 2 * 3), 1.0, r, b)
        }

        fun WorldMesh.awning(p: V3, yaw: Double, cloth: V3, r: Rng) {
            val c = cos(yaw); val s = sin(yaw)
            fun at(x: Double, y: Double, z: Double) = V3(p.x + x * c + z * s, y, p.z - x * s + z * c)
            part(V3(0.5, 0.4, 0.5)); for (x in doubleArrayOf(-6.0, 0.0, 6.0)) for (z in doubleArrayOf(-3.5, 3.5)) tube(at(x, 0.0, z), at(x, if (z < 0) 6.2 else 4.6, z), 0.18, 0.16, 5)
            for (q in 0 until 6) { paint(if (q % 2 == 1) V3(1.0, 0.96, 0.86) else cloth, id = 60 + q); val a = -6.6 + q * 2.2; val e = a + 2.2; quad(at(a, 6.4, -4.0), at(e, 6.4, -4.0), at(e, 4.5, 4.2), at(a, 4.5, 4.2)); tri(at(a, 4.5, 4.2), at(e, 4.5, 4.2), at((a + e) / 2, 3.7, 4.3)) }
            for (q in 0 until 5) {
                val o = at(r.range(-5.0, 5.0), 0.0, r.range(-2.5, 2.5))
                if (r.next() < 0.5) { part(r.pick(listOf(V3(0.86, 0.32, 0.25), V3(0.2, 0.62, 0.62), V3(0.95, 0.75, 0.3)))); column(o, 0.0 to 0.75, 1.7 to 0.75, n = 9); part(V3(0.25, 0.2, 0.3)); column(o.up(0.55), 0.0 to 0.79, 0.16 to 0.79, n = 9) }
                else { part(V3(0.82, 0.58, 0.36), Surface.METAL); box(o.up(0.9), 1.8, 1.8, 1.8, r.next()) }
            }
        }
    }
}
