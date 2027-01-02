/*
 * Shows a race: where every pod is drawn, the camera behind yours, and the dust, sparks and wreckage.
 */
package io.github.lionblaze55.tetherburn.core.gfx

import io.github.lionblaze55.tetherburn.core.data.Biome
import io.github.lionblaze55.tetherburn.core.data.Dial
import io.github.lionblaze55.tetherburn.core.data.Look
import io.github.lionblaze55.tetherburn.core.data.Paint
import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.gfx.world.AURORA
import io.github.lionblaze55.tetherburn.core.gfx.world.MARSH
import io.github.lionblaze55.tetherburn.core.gfx.world.Scenery
import io.github.lionblaze55.tetherburn.core.gfx.world.Thing
import io.github.lionblaze55.tetherburn.core.sim.Box
import io.github.lionblaze55.tetherburn.core.sim.Cell
import io.github.lionblaze55.tetherburn.core.sim.Crate
import io.github.lionblaze55.tetherburn.core.sim.Event
import io.github.lionblaze55.tetherburn.core.sim.Field
import io.github.lionblaze55.tetherburn.core.sim.Item
import io.github.lionblaze55.tetherburn.core.sim.Obstacle
import io.github.lionblaze55.tetherburn.core.sim.Power
import io.github.lionblaze55.tetherburn.core.sim.Powers
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.sim.Zone
import io.github.lionblaze55.tetherburn.core.util.Colour
import io.github.lionblaze55.tetherburn.core.util.TAU
import io.github.lionblaze55.tetherburn.core.util.V3
import io.github.lionblaze55.tetherburn.core.util.clamp
import io.github.lionblaze55.tetherburn.core.util.lerp
import io.github.lionblaze55.tetherburn.core.util.sgn
import io.github.lionblaze55.tetherburn.core.util.smoothstep
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** [quality] 0 is low, 1 full. [farCamera] sits further back. */
class ViewOptions(val quality: Int = 1, val farCamera: Boolean = false, val shake: Boolean = true, val streaks: Boolean = true)

class RaceView(private val r: Renderer, private val race: Race, private val options: ViewOptions) {
    private val track = race.track
    private val scenery = Scenery.of(track.biome)
    private val dust = V3.mix(scenery.ground, WHITE, 0.25)

    /** How one racer is drawn. The numbers ease towards what the race says, so nothing snaps. */
    class Drawn(val racer: Racer) {
        val shape = PodShape(racer.build)
        val flame = Colour.rgb(racer.build[Paint.FLAME]); val trail = Colour.rgb(racer.build[Paint.TRAIL])
        /** The engines' middle and directions, and the cockpit, dragged behind on [drag]. */
        var at = V3.ZERO; var forward = V3.Z; var up = V3.Y; var right = V3.X; var cockpit = V3.ZERO; var cockpitForward = V3.Z; var drag: V3? = null
        var roll = 0.0; var pitch = 0.0; var brakes = 0.0; var swing = 0.0; var tilt = 0.0; var bump = 0.0; /** How far a knock has it rocked over, and how fast that is changing. */ var rock = 0.0; var rockV = 0.0; /** How long until the ion pulse it is charging goes off. */ var chargeT = 0.0; /** How long an ion pulse still crackles round it. */ var zapT = 0.0; /** What is left of a trick, 1 to 0, and which way it rolls. */ var spin = 0.0; var spinWay = 1.0
        /** Seconds left to show their hull, and the flash of a new drift tier. */
        var hullT = 0.0; var sparkT = 0.0
        var pose: PodPose? = null
        val ribbon = ArrayList<Triple<V3, V3, V3>>()
        val place get() = PodPlace(at, right, up, forward, cockpit, cockpitForward)
    }

    val drawn = race.racers.map(::Drawn)
    private var ghost: Drawn? = null
    fun addGhost(racer: Racer) { ghost = Drawn(racer) }

    private fun chance(p: Double) = Math.random() < p
    /** A random number from -[k] to [k]. */
    private fun jitter(k: Double) = (Math.random() - 0.5) * 2 * k
    private fun jitter3(k: Double) = V3(jitter(k), jitter(k), jitter(k))

    // --- particles ---

    /** [grow] is added to its size each second, [fall] pulls it down, [long] stretches solid ones along their path. */
    private class Particle(var p: V3, var v: V3, val shape: Shape, var size: Double, val c: V3, val life: Double, val grow: Double, val fall: Double, val inked: Boolean, val long: Double) { var left = life; val turn = Math.random() * 6.28; val odd = (Math.random() * 255).toInt() }
    /** A piece of something broken. */
    private class Wreckage(var p: V3, var v: V3, val thing: Thing) { val size = 0.3 + Math.random() * 0.45; val spin = (Math.random() - 0.5) * 16; var rx = Math.random() * 6; var ry = Math.random() * 6; var left = 0.9 }

    private val particles = ArrayList<Particle>()
    private val wreckage = ArrayList<Wreckage>()
    private val most = if (options.quality >= 1) 300 else 170
    /** When each crate was smashed. They come back after a while. */
    private val broken = HashMap<Item, Double>()

    private fun spawn(p: V3, v: V3, life: Double, size: Double, c: V3, shape: Shape, grow: Double = 0.0, fall: Double = 0.0, inked: Boolean = false, long: Double = 0.0) {
        if (particles.size >= most) particles.removeAt(0); particles += Particle(p, v, shape, size, c, life, grow, fall, inked, long)
    }
    /** [n] at once, flying apart at [speed] on top of [drift]. */
    private fun burst(p: V3, n: Int, speed: Double, life: Double, size: Double, colours: List<V3>, shape: Shape = Shape.PUFF, drift: V3 = V3.ZERO, grow: Double = 0.0, fall: Double = 0.0, inked: Boolean = false, long: Double = 0.0) {
        for (i in 0 until n) spawn(p, V3(jitter(speed / 2) + drift.x, (Math.random() - 0.2) * speed * 0.7 + drift.y, jitter(speed / 2) + drift.z), life * (0.6 + Math.random() * 0.7), size * (0.6 + Math.random() * 0.8), colours[i % colours.size], shape, grow, fall, inked, long)
    }
    private fun scatter(p: V3, v: V3, n: Int, vararg things: Thing) {
        for (i in 0 until n) if (wreckage.size < 40) wreckage += Wreckage(p + V3(jitter(1.0), Math.random() * 1.5, jitter(1.0)), V3(v.x + jitter(18.0), v.y + 8 + Math.random() * 16, v.z + jitter(18.0)), things[i % things.size])
    }

    // --- things that happen ---

    /** Rocks two pods that touch away from each other, and returns the place where they met. */
    private fun knock(a: Drawn, b: Drawn, k: Double): V3 { val way = if (a.racer.d > b.racer.d) 1 else -1; a.rockV += way * k; b.rockV -= way * k; a.bump = 1.0; b.bump = 1.0; return V3.mix(a.at, b.at, 0.5) }

    /** Jolts the camera. */
    fun jolt(k: Double) { shake = max(shake, k) }
    /** Flashes the edges of the screen red. */
    var hurt = 0.0
    private var shake = 0.0

    fun on(e: Event, racer: Racer?, other: Racer?, item: Item?, value: Double) {
        val d = racer?.let { drawn[it.id] } ?: return; val mine = racer === race.player; if (!mine && (d.at - r.eye).length > 320) return
        val p = d.at
        /** The way the pod is going, at [k] times its speed. */
        fun going(k: Double) = V3(d.forward.x * racer.v * k, 0.0, d.forward.z * racer.v * k)
        val dusty = listOf(dust)
        when (e) {
            Event.WALL, Event.SCRAPE -> {
                val at = p.mad(d.right, sgn(racer.d) * 2); val hard = e == Event.WALL; burst(at, if (hard) 14 else 3, 40.0, 0.4, 0.12, SPARKS, Shape.SOLID, going(0.7), fall = 30.0, long = 1.6)
                if (hard) { spawn(at, going(0.9), 0.28, 3.2, V3(1.0, 0.85, 0.25), Shape.STAR, grow = 4.0); burst(at, 5, 14.0, 0.6, 1.0, dusty, drift = going(0.5), grow = 3.0) }
            }
            Event.HIT -> {
                spawn(p, going(0.8), 0.3, 4.6, V3(1.0, 0.55, 0.2), Shape.STAR, grow = 6.0); burst(p, 9, 26.0, 0.7, 1.2, dusty, drift = going(0.4), grow = 3.0, inked = true)
                burst(p, 12, 55.0, 0.5, 0.14, listOf(SPARKS[0]), Shape.SOLID, going(0.6), fall = 25.0, long = 2.0)
            }
            Event.SMASH -> {
                val o = item as Obstacle; if (o.breaks) scatter(track.at(o.s, o.dAt(race.t), 1.5), going(0.75), 10, Thing.ROCK_0, Thing.ROCK_1, Thing.ROCK_2)
                spawn(p, going(0.8), 0.3, 5.0, V3(1.0, 0.82, 0.2), Shape.STAR, grow = 8.0); burst(p, 8, 30.0, 0.6, 1.5, dusty, drift = going(0.5), grow = 4.0, inked = true)
            }
            Event.CRATE -> { broken[item!!] = race.t; val at = track.at(item.s, item.d, 1.0); scatter(at, going(0.8), 4, Thing.CRATE); burst(at, 8, 30.0, 0.45, 0.16, listOf(V3(1.0, 0.8, 0.35), V3(1.0, 1.0, 0.9)), Shape.SOLID, going(0.8), fall = 20.0, long = 1.2) }
            Event.CELL -> if (mine) { val at = track.at(item!!.s, item.d, (item as Cell).h); spawn(at, going(0.96), 0.22, 1.4, V3(1.0, 0.87, 0.25), Shape.RING, grow = 9.0); burst(at, 4, 16.0, 0.3, 0.4, listOf(V3(1.0, 0.95, 0.6)), Shape.STAR, going(0.95)) }
            Event.BUMP -> {
                val v = drawn[other!!.id]; val at = knock(d, v, 4.0 + value * 4); spawn(at, going(0.97), 0.22, 1.4, V3(0.5, 1.0, 0.95), Shape.RING, grow = 12.0 + value * 8)
                burst(at, 6 + (value * 8).toInt(), 40.0, 0.4, 0.13, SPARKS, Shape.SOLID, going(0.85), fall = 24.0, long = 1.8); if (value > 0.5) spawn(at, going(0.97), 0.2, 1.6, V3(1.0, 0.95, 0.7), Shape.STAR, grow = 5.0)
            }
            Event.RAM -> {
                val v = drawn[other!!.id]; v.hullT = 2.2; val at = knock(d, v, 8.0); spawn(at, going(0.95), 0.32, 3.8, V3(1.0, 0.85, 0.25), Shape.STAR, grow = 8.0)
                burst(at, 14, 60.0, 0.45, 0.14, SPARKS, Shape.SOLID, going(0.8), fall = 20.0, long = 1.8)
            }
            Event.BLOWUP -> {
                spawn(p, V3.ZERO, 0.4, 6.0, V3(1.0, 0.75, 0.2), Shape.STAR, grow = 22.0)
                burst(p, 16, 34.0, 1.1, 2.6, listOf(V3(1.0, 0.55, 0.16), V3(1.0, 0.82, 0.28), V3(0.3, 0.24, 0.32), V3(0.95, 0.3, 0.2)), drift = V3(0.0, 6.0, 0.0), grow = 5.0, inked = true)
                scatter(p, V3(0.0, 6.0, 0.0), 8, Thing.ROCK_0, Thing.ROCK_1); burst(p, 18, 90.0, 0.7, 0.2, listOf(V3(1.0, 0.9, 0.5)), Shape.SOLID, fall = 20.0, long = 3.0)
            }
            Event.LAND -> { val under = p.mad(d.up, -1.0); burst(under, if (value > 0.5) 10 else 5, 24.0, 0.55, 1.1, dusty, drift = going(0.6).up(2.0), grow = 4.0); if (mine && value > 0.5) spawn(under, going(0.9), 0.35, 2.0, WHITE, Shape.RING, grow = 16.0) }
            Event.NEAR -> if (mine) burst(p, 5, 20.0, 0.25, 0.1, listOf(WHITE), Shape.SOLID, going(0.6), long = 3.0)
            Event.TIER -> d.sparkT = 0.18
            Event.KICK -> spawn(p.mad(d.forward, d.shape.tail), going(0.9), 0.3, 1.6, TIERS[value.toInt()], Shape.RING, grow = 14 + value * 4)
            Event.TRICK -> { d.spin = 1.0; d.spinWay = value }
            Event.TRICKED -> { val c = if (value % 1 > 0) V3(1.0, 0.35, 0.6) else V3(1.0, 0.72, 0.2); spawn(p, going(0.95), 0.35, 2.2, c, Shape.RING, grow = 16.0); if (mine) burst(p, 6, 26.0, 0.4, 0.4, listOf(c, WHITE), Shape.STAR, going(0.9)) }
            Event.FLUB -> { burst(p.mad(d.up, -1.0), 12, 34.0, 0.6, 1.2, dusty, drift = going(0.5), grow = 4.0); burst(p, 8, 44.0, 0.4, 0.12, SPARKS, Shape.SOLID, going(0.7), fall = 30.0, long = 1.6) }
            Event.SLING -> spawn(p.mad(d.forward, d.shape.tail), going(0.9), 0.3, 1.8, TIERS[1], Shape.RING, grow = 18.0)
            Event.PAD, Event.BOOST, Event.PERFECT -> spawn(p.mad(d.forward, d.shape.tail), going(0.9), 0.3, 1.6, d.flame, Shape.RING, grow = 12.0)
            Event.TETHERBURN -> { spawn(p, going(1.0), 0.45, 3.0, V3(1.0, 0.85, 0.25), Shape.RING, grow = 34.0); spawn(p, going(1.0), 0.3, 5.0, V3(1.0, 1.0, 0.8), Shape.STAR, grow = 20.0); jolt(0.7) }
            Event.FIX -> burst(p, 8, 14.0, 0.6, 0.5, listOf(V3(0.4, 1.0, 0.65)), Shape.STAR, going(0.95).up(5.0))
            Event.BOX -> if (mine) { val at = track.at(item!!.s, item.d, 1.8); val c = if ((item as Box).gold) V3(1.0, 0.78, 0.2) else V3(0.3, 0.95, 0.88); spawn(at, going(0.96), 0.25, 1.8, c, Shape.RING, grow = 12.0); burst(at, 8, 26.0, 0.4, 0.45, listOf(c, WHITE), Shape.STAR, going(0.9)) }
            Event.USE -> when (Power.entries[value.toInt()]) {
                Power.CELL, Power.OVERCHARGE -> { spawn(p, going(1.0), 0.35, 2.0, V3(1.0, 0.85, 0.25), Shape.RING, grow = 16.0); burst(p, 8, 20.0, 0.4, 0.5, listOf(V3(1.0, 0.95, 0.6)), Shape.STAR, going(0.95)) }
                Power.PATCH -> { spawn(p, going(1.0), 0.45, 2.0, V3(0.4, 1.0, 0.65), Shape.RING, grow = 12.0); burst(p, 8, 14.0, 0.6, 0.5, listOf(V3(0.4, 1.0, 0.65)), Shape.STAR, going(0.95).up(5.0)) }
                Power.MINE -> burst(p.mad(d.forward, -8.0), 4, 12.0, 0.4, 0.7, dusty, drift = going(0.1), grow = 3.0); Power.HARPOON -> { other?.let { drawn[it.id].hullT = 2.2 }; spawn(p.mad(d.forward, d.shape.nose), going(1.0), 0.2, 1.6, V3(1.0, 0.85, 0.25), Shape.STAR, grow = 8.0) }
                Power.SEEKER -> { spawn(p.mad(d.up, 2.0), going(1.2), 0.3, 1.6, V3(1.0, 0.3, 0.3), Shape.RING, grow = 14.0); burst(p.mad(d.up, 2.0), 6, 14.0, 0.5, 0.6, dusty, drift = going(0.8), grow = 2.5) }
                Power.PULSE -> d.chargeT = race.powers!!.pulseAt - race.t
            }
            Event.STRUCK -> if (value > 0) { spawn(p, going(0.5), 0.35, 4.0, V3(1.0, 0.35, 0.3), Shape.STAR, grow = 18.0); burst(p, 9, 28.0, 0.7, 1.4, FLAMES, drift = going(0.4).up(4.0), grow = 4.0, inked = true); burst(p, 14, 60.0, 0.5, 0.15, SPARKS, Shape.SOLID, going(0.6), fall = 25.0, long = 2.0); d.rockV += if (chance(0.5)) 7.0 else -7.0 } else { spawn(p.mad(d.up, 3.0), going(0.3), 0.3, 2.0, WHITE, Shape.RING, grow = 20.0); burst(p.mad(d.up, 3.0), 8, 40.0, 0.5, 0.15, SPARKS, Shape.SOLID, going(0.2), fall = 25.0, long = 1.6) }
            Event.STALLED -> if (value > 0) { d.zapT = value; spawn(p, going(0.9), 0.35, 2.0, ION, Shape.STAR, grow = 9.0) }
            Event.MINED -> { spawn(p, going(0.5), 0.35, 4.0, V3(1.0, 0.7, 0.2), Shape.STAR, grow = 16.0); burst(p, 9, 28.0, 0.8, 1.6, listOf(V3(1.0, 0.55, 0.16), V3(1.0, 0.82, 0.28), V3(0.3, 0.24, 0.32)), drift = going(0.4).up(4.0), grow = 4.0, inked = true); burst(p, 14, 60.0, 0.5, 0.15, SPARKS, Shape.SOLID, going(0.6), fall = 25.0, long = 2.0) }
            Event.UNHOOKED -> if (value > 0) burst(p.mad(d.forward, d.shape.tail), 8, 40.0, 0.35, 0.12, SPARKS, Shape.SOLID, going(0.8), fall = 20.0, long = 1.6)
            Event.BOUNCE -> { spawn(p.mad(d.up, -1.2), going(0.5), 0.35, 2.4, WHITE, Shape.RING, grow = 16.0); burst(p.mad(d.up, -1.2), 6, 22.0, 0.45, 0.5, listOf(V3(1.0, 0.85, 0.35), WHITE), Shape.STAR, going(0.7).up(4.0)) }
            Event.LAUNCH -> { spawn(p, going(0.3), 0.5, 5.0, V3(1.0, 0.75, 0.2), Shape.STAR, grow = 26.0); burst(p, 16, 40.0, 1.0, 2.4, listOf(WHITE, V3(0.85, 0.82, 0.86)), drift = going(0.15).up(4.0), grow = 6.0, inked = true); burst(p, 16, 80.0, 0.6, 0.18, SPARKS, Shape.SOLID, going(0.5), fall = 15.0, long = 2.6); if (mine) jolt(1.1) }
            Event.FIELD -> when (Field.entries[value.toInt()]) {
                Field.DEEP, Field.SURF -> { val c = scenery.liquid?.colour2 ?: WHITE; burst(p.mad(d.up, -1.0), 12, 30.0, 0.6, 0.5, listOf(c, V3.mix(c, WHITE, 0.4)), Shape.PUFF, going(0.6).up(9.0), grow = 1.0, fall = 30.0, inked = mine) }
                Field.FIRE -> { spawn(p.mad(d.up, -1.0), going(0.7), 0.35, 3.0, V3(1.0, 0.75, 0.2), Shape.STAR, grow = 16.0); burst(p.mad(d.up, -1.0), 10, 30.0, 0.5, 1.2, FLAMES, drift = going(0.5), grow = 4.0, inked = true); if (mine) jolt(0.6) }
                Field.AURORA -> spawn(p.mad(d.up, -1.2), going(0.9), 0.4, 2.0, AURORA, Shape.RING, grow = 16.0)
                Field.HAUL, Field.JET -> spawn(p.mad(d.forward, d.shape.tail), going(0.9), 0.3, 1.6, d.flame, Shape.RING, grow = 12.0)
                else -> {}
            }
            Event.SNAP -> {
                val c = if (value > 0) V3(1.0, 0.35, 0.6) else V3(1.0, 0.85, 0.25); val nose = p.mad(d.forward, d.shape.nose)
                for (k in 0..1) spawn(p, going(0.6 + k * 0.3), 0.4, 3.0, if (k == 0) c else WHITE, Shape.RING, grow = 52.0 - k * 22); spawn(nose, going(1.0), 0.25, 3.0, WHITE, Shape.STAR, grow = 24.0)
                burst(nose, 16, 70.0, 0.45, 0.16, listOf(c, WHITE), Shape.SOLID, going(0.7), long = 2.4); if (mine) jolt(0.9)
            }
            Event.TOSS -> { spawn(p, V3(0.0, 8.0, 0.0), 0.5, 3.0, WHITE, Shape.RING, grow = 14.0); burst(p, 12, 34.0, 0.8, 1.2, dusty, drift = going(0.4).up(14.0), grow = 4.0, inked = true) }
            Event.SIZZLE -> burst(p.mad(d.up, -0.8), 7, 20.0, 0.5, 0.6, FLAMES, Shape.PUFF, going(0.6).up(6.0), grow = 2.0, inked = true)
            Event.RESPAWN -> spawn(p, going(0.8), 0.4, 2.0, WHITE, Shape.RING, grow = 18.0)
            else -> {}
        }
        if (e == Event.LAND || e == Event.HIT || e == Event.WALL || e == Event.RAM || e == Event.MINED || e == Event.FLUB) d.bump = 1.0
    }

    // --- each frame ---

    private fun live(d: Drawn) = !d.racer.gone && !d.racer.out

    fun update(dt: Double) {
        for (d in drawn) if (live(d)) pose(d, dt)
        ghost?.let { if (!it.racer.gone) pose(it, dt) }
        particles.removeAll { a -> a.left -= dt; if (a.left > 0) { a.p = a.p.mad(a.v, dt); a.v = a.v.up(-a.fall * dt); a.size += a.grow * dt }; a.left <= 0 }
        wreckage.removeAll { a -> a.left -= dt; a.p = a.p.mad(a.v, dt); a.v = a.v.up(-40 * dt); a.rx += a.spin * dt; a.ry += a.spin * 0.7 * dt; a.left <= 0 }
        for (d in drawn) if (live(d)) emit(d, dt)
        shake = max(0.0, shake - dt * 2.6); camera(dt)
    }

    private fun pose(d: Drawn, dt: Double) {
        val q = d.racer; val h = q.y - track.heightAt(q.s, q.d); val f = track.tilted(q.s, q.d); val t = race.t; val boost = q.boosting || q.pad > 0 || q.kick > 0
        fun ease(now: Double, want: Double, speed: Double) = now + (want - now) * min(1.0, dt * speed)
        val ahead = (f.t * cos(q.yaw) + f.n * sin(q.yaw)).norm(); val side = (f.n * cos(q.yaw) - f.t * sin(q.yaw)).norm(); val top = (side cross ahead).norm()
        d.roll = ease(d.roll, q.steer * 0.42 + q.drift * 0.3, 8.0)
        // a trick is once round, and up a little to keep the engines off the road
        d.spin = max(0.0, d.spin - dt / Race.TRICK); d.rockV -= (d.rock * 130 + d.rockV * 8) * dt; d.rock += d.rockV * dt; val turn = d.roll + d.rock + d.spinWay * 2 * PI * smoothstep(0.0, 1.0, 1 - d.spin); val lift = sin(PI * d.spin) * d.shape.reach * 0.7
        val x = (side * cos(turn) - top * sin(turn)).norm(); val up = (side * sin(turn) + top * cos(turn)).norm()
        d.pitch = ease(d.pitch, clamp(if (q.air > 0.1) q.vy * 0.012 else 0.0, -0.32, 0.3), 6.0); val forward = (ahead + top * d.pitch).norm()
        d.at = track.at(q.s, q.d, h); val p = d.at.mad(top, lift); d.forward = forward; d.up = up; d.right = x
        d.brakes = ease(d.brakes, if (q.input.drift) 1.0 else 0.0, 9.0); d.swing = ease(d.swing, q.steer * 0.13, 8.0); d.tilt = ease(d.tilt, (if (boost) 0.07 else 0.0) - d.brakes * 0.08, 5.0)

        // the engines swing and rattle on their own
        val rattle = (0.006 + clamp(q.v / 130, 0.0, 1.0) * 0.022) * (if (q.tetherburn > 0) 3 else if (q.boosting) 2 else 1) * (1 + (1 - q.hp) * 2)
        val ef = (forward * (cos(d.swing) * cos(d.tilt)) + x * sin(d.swing) + up * sin(d.tilt)).norm(); val ex = (up cross ef).norm(); val eu = ef cross ex
        val engines = d.shape.mounts.mapIndexed { i, m ->
            val bob = sin(t * 5 + q.id + i * 1.7) * 0.06 + sin(t * 61 + i * 3) * rattle + d.bump * 0.12 * sin(t * 30 + i); val at = p + x * (m.x + sin(t * 53 + i) * rattle * 0.5) + forward * m.z + up * bob
            EnginePose(Mat4().basis(ex * m.size, eu * m.size, ef * m.size, at), m.side, if (q.hp < 0.85) clamp(1.05 - q.hp + (if (i % 2 == 1) 0.12 else 0.0), 0.0, 1.0) else 0.0, at)
        }
        val wing = if (q.build[Slot.FRAME] == "wing") Mat4().basis(x * d.shape.reach, up, forward * 1.4, p.mad(up, -0.05)) else null

        // the cockpit is dragged along behind
        val old = d.drag?.let { carried(q, it, dt) } ?: (forward * -d.shape.tether); val want = forward * -d.shape.tether + up * 0.35; val drag = (old + (want - old) * min(1.0, dt * (if (q.drift != 0.0) 5 else 8))).norm() * d.shape.tether
        d.drag = drag; d.cockpit = p + drag; d.cockpitForward = drag.norm() * -1.0; val cx = (up cross d.cockpitForward).norm()
        d.bump = max(0.0, d.bump - dt * 3)
        val driver = Seated(q.steer, q.boosting, d.bump, if (q.finished) 0.0 else clamp(q.yaw - q.drive, -0.3, 0.3), q.finished && q.finishPlace <= 3)
        d.pose = PodPose(engines, Mat4().basis(cx, d.cockpitForward cross cx, d.cockpitForward, d.cockpit), wing, d.brakes, (d.cockpit - r.eye).length > 55, driver)
    }

    /** A direction that belongs to [q], turned as far as a loop has turned the road in the last [dt], so it doesn't lag behind. */
    private fun carried(q: Racer, v: V3, dt: Double): V3 {
        val l = track.turning(q.s) ?: return v; val a = min(q.v * dt, track.wrap(q.s) - l.from) / l.radius; val n = track.frame(q.s).n
        return v * cos(a) + (n cross v) * sin(a) + n * ((n dot v) * (1 - cos(a)))
    }

    /** Dust, sparks, trails and smoke coming off a pod. */
    private fun emit(d: Drawn, dt: Double) {
        val q = d.racer; val pose = d.pose; if (q.respawn > 0 || pose == null || (d.at - r.eye).length > 300) { d.ribbon.clear(); return }
        val me = q === race.player; val low = q.air < 0.1; val fast = clamp((q.v - 25) / 60, 0.0, 1.0); val n = 60 * dt; val g = d.shape; val back = d.forward * (q.v * 0.72); val going = V3(d.forward.x * q.v, 0.0, d.forward.z * q.v)
        fun under(x: Double, y: Double, z: Double) = d.at.mad(d.right, x).mad(d.up, y).mad(d.forward, z)
        if (low && chance(0.42 * n * fast * (if (me) 0.7 else 0.3))) {
            val side = if (chance(0.5)) -1 else 1; spawn(under(side * (g.reach + 0.3), -1.1, g.tail), going * 0.25 + V3(d.right.x * side * 5, 1.5 + Math.random() * 2, d.right.z * side * 5), 0.5 + Math.random() * 0.3, 0.5, dust, Shape.PUFF, grow = 3.4)
        }
        if (q.drift != 0.0 && low) {
            for (i in 0 until if (me) 2 else 1) if (chance(n)) {
                val away = -q.drift * (8 + Math.random() * 14)
                spawn(under(-q.drift * g.reach * 0.9, -1.0, g.tail * 0.8), going * 0.45 + V3(d.right.x * away, 3 + Math.random() * 9, d.right.z * -q.drift * (8 + Math.random() * 14)), 0.32, if (q.tier > 0) 0.15 else 0.1, TIERS[q.tier], Shape.SOLID, fall = 24.0, long = 1.5)
            }
            if (chance((if (me) 0.4 else 0.2) * n)) spawn(under(-q.drift * g.reach, -1.0, 0.0), (back + jitter3(3.0)) * 0.4, 0.5, 0.7, dust, Shape.PUFF, grow = 3.0, inked = me)
        }
        wake(d, n * (if (me) 1.0 else 0.5), if (low) track.fieldAt(q.s, q.d, race.t, q.boosting) else Field.NONE, going)
        val trail = q.build[Look.TRAIL]
        if (trail != "none" && chance((if (q.boosting) 0.9 else 0.4) * n * (if (me) 1.0 else 0.5))) {
            val e = pose.engines.random(); val at = e.position.mad(d.forward, g.tail - 1); fun wind(k: Double) = back + jitter3(k)
            when (trail) {
                "ember" -> spawn(at, wind(9.0), 0.6, 0.09, d.trail, Shape.SOLID, fall = 6.0, long = 0.8)
                "smoke" -> spawn(at, wind(2.0), 0.8, 0.5, d.trail * 0.8, Shape.PUFF, grow = 3.0)
                "plasma" -> spawn(at, wind(4.0), 0.45, 0.45, d.trail, Shape.STAR, grow = -0.6)
                "rainbow" -> spawn(at, wind(1.0), 0.5, 0.45, Colour.rgb(Colour.fromHsl(((race.t * 220 + e.position.x * 20) % 360 + 360) % 360, 1.0, 0.6)), Shape.PUFF, grow = 0.6)
                "ghost" -> spawn(at, wind(1.0), 0.7, 0.8, d.trail, Shape.GLOW, grow = 3.0)
                "stars" -> spawn(at + jitter3(1.0), wind(3.0), 0.7, 0.4, if (chance(0.4)) WHITE else d.trail, Shape.STAR, grow = -0.3)
                else -> spawn(at, wind(1.0), 0.3, 0.5, d.trail, Shape.GLOW, grow = 2.0)
            }
        }
        if (q.hp < 0.42 && chance((0.6 - q.hp) * 1.3 * n)) spawn(pose.engines[0].position.mad(d.up, 0.4), (going * 0.6).up(5.0), 0.7, 0.45, if (chance(0.3)) V3(1.0, 0.5, 0.15) else V3(0.32, 0.27, 0.36), Shape.PUFF, grow = 1.8, inked = me)
        // ribbons of light behind the outer engines while surging
        if (q.boosting || q.kick > 0 || q.pad > 0 || q.drift != 0.0) {
            d.ribbon += Triple(pose.engines.first().position.mad(d.forward, g.tail).mad(d.right, -g.radius), pose.engines.last().position.mad(d.forward, g.tail).mad(d.right, g.radius), d.up)
        } else repeat(2) { d.ribbon.removeFirstOrNull() }
        if (d.ribbon.size > 16) d.ribbon.removeAt(0)
    }

    /** What a pod kicks up out of [f]: [n] is how much. */
    private fun wake(d: Drawn, n: Double, f: Field, going: V3) {
        val g = d.shape; val side = if (chance(0.5)) -1 else 1; val out = d.at.mad(d.right, side * g.reach).mad(d.up, -1.0); val tail = d.at.mad(d.right, side * g.reach * 0.7).mad(d.forward, g.tail)
        fun up(x: Double, y: Double) = going * 0.5 + V3(d.right.x * side * x, y, d.right.z * side * x)
        when (f) {
            // water thrown up on both sides
            Field.DEEP, Field.SURF, Field.JET -> if (chance(n * (if (f == Field.JET) 0.35 else 0.9))) { val c = scenery.liquid?.colour2 ?: WHITE; spawn(out.mad(d.forward, g.tail * 0.5), up(7 + Math.random() * 8, 6 + Math.random() * 6), 0.45, 0.35, if (chance(0.5)) WHITE else c, Shape.PUFF, grow = 2.2, fall = 30.0) }
            // engines coughing, or trailing fire
            Field.GAS -> if (chance(n * 0.35)) spawn(tail, up(1.0, 3.0), 0.5, 0.5, V3(0.33, 0.26, 0.4), Shape.PUFF, grow = 2.5)
            Field.FIRE -> if (chance(n)) spawn(tail.mad(d.up, -0.8), up(3.0, 3.0) * 0.6, 0.45, 0.8, FLAMES[if (chance(0.6)) 0 else 1], Shape.PUFF, grow = 2.5)
            Field.HEAT -> if (chance(n * 0.5)) spawn(out, up(2.0, 9.0), 0.5, 0.12, FLAMES[0], Shape.SOLID, long = 1.2)
            Field.AURORA -> if (chance(n * 0.5)) spawn(out.mad(d.up, -1.2), up(1.0, 4.0), 0.4, 0.3, AURORA, Shape.STAR, grow = -0.4)
            Field.HAUL, Field.DRAG -> if (chance(n * 0.5)) spawn(out, up(6.0, 7.0), 0.28, 0.1, if (f == Field.HAUL) SPARKS[0] else FLAMES[0], Shape.SOLID, fall = 24.0, long = 1.5)
            Field.NONE -> {}
        }
    }

    // --- the camera ---

    private var heading: V3? = null; private var above: V3? = null
    /** How many rivals are just ahead, eased: the camera rises to see over them. */
    private var crowd = 0.0
    private var behind = 5.0; private var fov = 1.05; private var speed = 0.0; private var glow = 0.0; private var finishedAt = Double.NaN

    private fun camera(dt: Double) {
        val q = race.player ?: return; val d = drawn[q.id]; if (d.pose == null) return
        val fast = clamp((q.v - 20) / 85, 0.0, 1.3); val burning = q.tetherburn > 0; val surge = q.boosting || q.kick > 0 || q.pad > 0; val f = track.frame(q.s + 4); val turn = q.drive * 0.62 + q.yaw * 0.2
        fun ease(now: Double, want: Double, k: Double) = now + (want - now) * min(1.0, dt * k)
        fun ease(now: V3?, want: V3, k: Double) = if (now == null) want else (now + (want - now) * min(1.0, dt * k)).norm()
        heading = heading?.let { carried(q, it, dt) }; above = above?.let { carried(q, it, dt) }
        val ahead = ease(heading, (f.t * cos(turn) + f.n * sin(turn)).norm(), 7.0); heading = ahead; val up = ease(above, f.u, 6.0); above = up
        speed = ease(speed, if (burning) 1.0 else if (q.boosting) 0.62 else if (surge) 0.45 else max(if (q.drafting) 0.38 else 0.0, max(0.0, fast - 0.72) * 0.7), 5.0); glow = ease(glow, if (burning) 1.0 else 0.0, 7.0); hurt = max(0.0, hurt - dt * 1.6)
        val near = race.racers.count { val ds = it.s - q.s; it !== q && it.respawn <= 0 && !it.gone && !it.out && ds > 3 && ds < 48 && abs(it.d - q.d) < 11 }; crowd = ease(crowd, if (track.turning(q.s) != null || track.inTunnel(q.s)) 0.0 else min(1.0, near * 0.5), 2.2)
        val far = if (options.farCamera) 1.35 else 0.0; val wide = clamp(d.shape.reach / 2.4, 0.92, 1.35)
        behind = ease(behind, (5.7 + far * 2.4) * wide + fast * 0.35 + (if (surge) 1.0 else 0.0) + (if (burning) 0.8 else 0.0) + crowd * 0.9, 3.4)
        var eye = V3.mix(d.cockpit, d.at.mad(ahead, -d.shape.tether), 0.45).mad(ahead, -behind).mad(up, (2.75 + far) * sqrt(wide) + crowd * 2.1)
        // stay between the walls and off the ground
        val s = q.s - d.shape.tether - behind; val c = track.frame(s); val from = eye - track.at(s, 0.0, 0.0); val x = from dot c.n; val edge = track.halfAt(s) - 0.6; if (abs(x) > edge) eye = eye.mad(c.n, sgn(x) * edge - x)
        val h = (from dot c.u) - track.steep(s) * x * x; val lift = if (h < 1.5 && q.air < 0.2) 1.5 - h else 0.0; eye = eye.mad(c.u, lift)
        var target = d.at.mad(ahead, 24.0).mad(up, 0.3 - (if (track.turning(s) != null) lift * 2 else 0.0)); if (shake > 0 && options.shake) eye += jitter3(shake * shake * 0.275)
        fov = ease(fov, (if (r.width < r.height) 1.3 else 0.98) + fast * 0.13 + (if (burning) 0.3 else if (q.boosting) 0.17 else if (surge) 0.12 else 0.0), 4.5)
        var top = up.mad(d.right, -d.roll * 0.16).norm()
        // swing round the pod before the start and after the finish
        val middle = V3.mix(d.at, d.cockpit, 0.45).mad(up, 0.7); val t = race.t; fun orbit(angle: Double, away: Double, high: Double) = middle.mad(ahead, -cos(angle) * away).mad(d.right, sin(angle) * away).mad(up, high)
        if (t < 0) { val k = smoothstep(-3.6, -0.7, t); val blend = smoothstep(0.5, 1.0, k); eye = V3.mix(orbit(lerp(2.75, 0.5, k), lerp(8.0, 11.0, k), lerp(1.0, 2.6, k)), eye, blend); target = V3.mix(middle, target, blend); top = V3.mix(up, top, blend) }
        if (q.finished || q.out) { if (finishedAt.isNaN()) finishedAt = t; val since = t - finishedAt; val k = smoothstep(0.0, 1.2, since); eye = V3.mix(eye, orbit(0.5 + since * 0.42, 9.5, 2.2), k); target = V3.mix(target, middle, k) }
        r.camera(eye, target, top, fov); r.time = t + 100
    }

    // --- drawing ---

    /** Draws the course and your own pod only, to measure how much everything else hides. */
    var alone = false
    /** Turned off when the phone can't keep up. */
    var shadows = options.quality > 0

    private fun shown(d: Drawn, reach: Double) = !(alone && d.racer !== race.player) && d.racer.respawn <= 0 && live(d) && d.pose != null && r.visible(d.at, reach)
    /**
     * How see-through a rival is. They stay solid, right beside you too, so that you can see who you are fighting. Only
     * one that gets between the camera and your pod fades, since it would fill the screen.
     */
    private fun thin(d: Drawn): Double {
        val q = race.player ?: return 0.0; if (d.racer === q || q.finished || race.t < 0) return 0.0
        val me = drawn[q.id]; val depth = (me.cockpit - r.eye) dot r.forward; var most = 0.0
        for (p in listOf(d.at, d.cockpit, V3.mix(d.at, d.cockpit, 0.5), d.at.mad(d.forward, d.shape.nose))) {
            val x = p - r.eye; val z = x dot r.forward; if (z < -3) continue
            most = max(most, (1 - smoothstep(depth - 1.5, depth + 1.5, z)) * (1 - smoothstep(0.0, 1.6, abs(x dot r.right) - 1.7 - max(0.0, z) * 0.16)))
        }
        return most * 0.85
    }

    /** Draws the frame onto [target], a framebuffer, at [x], [y] and [w] by [h] pixels. */
    fun draw(target: Int, x: Int, y: Int, w: Int, h: Int) {
        val me = race.player; val focus = drawn[(me ?: race.racers[0]).id]; r.shadows = shadows; val centre = focus.at.mad(r.forward, 78.0)
        r.shadows(scenery, centre, 112.0) { r.shadowWorld(); things(); for (d in drawn) if (d.racer.respawn <= 0 && live(d) && d.pose != null && (d.at - centre).length < 140) r.pods.pod(d.racer.build, null, d.pose!!) }
        r.begin(scenery); r.pods.begin(scenery)
        for (d in drawn) if (shown(d, 24.0)) { r.pods.thin = thin(d); r.pods.flash = if (d.racer.shield > 0 && sin(race.t * 40) > 0) 0.55 else 0.0; r.pods.pod(d.racer.build, d.racer.pilot, d.pose!!, (1 - d.racer.hp) * 0.8) }
        r.pods.thin = 0.0
        ghost?.let { if (it.pose != null && !it.racer.gone && (it.at - r.eye).length > 7 && r.visible(it.at, 24.0)) { r.pods.flash = 0.6; r.pods.pod(it.racer.build, null, it.pose!!) } }
        r.drawWorld(); r.beginThings(scenery); things(); r.drawSky(scenery)
        r.fx.begin(); if (track.zones.isNotEmpty() || track.lively) weather(); geysers(); for (d in drawn) if (shown(d, 30.0)) { r.fx.strength = max(0.0, 1 - 1.3 * thin(d)); effects(d) }; r.fx.strength = 1.0; if (race.powers != null) items(); startLights()
        if (!alone) for (a in particles) {
            val k = a.left / a.life
            if (a.shape == Shape.SOLID) { val near = ((a.p - r.eye) dot r.forward) / 14; if (near > 0.3) { val z = min(1.0, near); r.fx.beam(Shape.SOLID, a.p, a.p.mad(a.v.norm(), -a.long * z * (0.4 + 0.6 * k)), a.size * z * k, a.size * z * k * 0.2, a.c, 1.0) } }
            else {
                // nothing that only decorates may fill the view: the nearer it is, the smaller it is allowed to be
                val depth = (a.p - r.eye) dot r.forward; val puff = a.shape == Shape.PUFF
                if (depth >= 5 + a.size) r.fx.sprite(if (puff) Shape.SMOKE else a.shape, a.p, clamp(a.size, 0.01, depth * (if (a.shape == Shape.RING) 0.16 else if (a.shape == Shape.STAR) 0.05 else 0.075)), a.c, if (puff) min(1.0, k * 1.7) else k, a.inked, if (a.shape == Shape.RING) 0.0 else a.turn, a.odd)
            }
        }
        r.fx.draw(scenery)
        r.finish.speed = if (options.streaks) clamp(speed, 0.0, 1.0) else 0.0; r.finish.tetherburn = glow
        r.finish.hurt = clamp(hurt + if (me != null && me.hp < 0.3 && !me.finished && me.respawn <= 0) 0.35 + 0.2 * sin(race.t * 8) else 0.0, 0.0, 1.0); r.finish(scenery, target, x, y, w, h)
    }

    /** [o] taken by [me] on the lap they would be on when they get there. */
    private fun taken(me: Racer, o: Item) = me.touched[o.id] == floor((me.s + track.ahead(o.s, track.wrap(me.s))) / track.length).toInt() + 1

    /** Rocks, movers, crates and cells near the player, for the picture and for the shadows. */
    private fun things() {
        val meshes = r.loaded!!.things; val me = race.player ?: race.racers[0]; val w = track.wrap(me.s); val t = race.t; val shadow = r.inShadow; val ahead = if (shadow) 3 else 12; var number = 0
        fun gone(o: Item) = broken[o]?.let { t - it < 14 } ?: false
        fun taken(o: Item) = taken(me, o)
        fun put(thing: Thing, p: V3, f: Track.Frame, sx: Double, sy: Double, sz: Double, yaw: Double, id: Int) { val c = cos(yaw); val s = sin(yaw); r.thing(meshes.getValue(thing), Mat4().basis((f.n * c + f.t * s) * sx, f.u * sy, (f.t * c - f.n * s) * sz, p), id) }
        track.obstaclesNear(w, 1, ahead) { o ->
            number = (number + 7) % 60; val there = race.whole(o); val since = race.brokenFor(o); val flung = there < 1 && since < FLUNG && o.kind != Obstacle.Kind.ROCK
            if (there > 0 || flung) {
                val os = if (flung) o.sAt(t - since) + since * 40 else o.sAt(t); val d = o.dAt(t); val high = o.rise(t) + (if (flung) since * 46 else 0.0); val tip = if (flung) since * 9 else o.pitch(t)
                val f = track.tilted(os, d).let { if (tip == 0.0) it else Track.Frame(it.t * cos(tip) + it.u * sin(tip), it.n, it.u * cos(tip) - it.t * sin(tip)) }; val p = track.at(os, d, high)
                // a worm reaches all the way across from where it starts
                if (shadow || if (o.kind == Obstacle.Kind.WORM) r.visible(track.at(os, 0.0, 6.0), 26.0) else r.visible(p, o.h + 4)) when (o.kind) {
                    Obstacle.Kind.ROCK -> put(ROCKS[o.index % 3], p, f, o.r * 1.05 * there, o.h * 0.72 * there, o.r * 1.05 * there, o.index * 1.7, number)
                    Obstacle.Kind.PILLAR -> put(Thing.PILLAR, p, Track.Frame(V3(f.t.x, 0.0, f.t.z), V3(f.n.x, 0.0, f.n.z), V3.Y), o.r, o.h, o.r, o.index.toDouble(), number)
                    Obstacle.Kind.MOVER -> { val k = o.r * 0.82 * (if (flung) 1.0 else there); r.thing(meshes.getValue(Thing.MOVER), Mat4().basis(f.n * k, f.u * k, f.t * k, p.mad(f.u, o.r)).rotate(0.0, 0.0, -(d - o.d) / o.r).translate(0.0, -1.0, 0.0), number) }
                    Obstacle.Kind.GEYSER -> put(Thing.VENT, p, f, o.r, 1.3, o.r, 0.0, number)
                    Obstacle.Kind.WRECKER -> { val hang = track.at(os, 0.0, 19.0); val ball = p.mad(f.u, o.r + 0.4 + 4.2 * (1 - cos((d - o.d) / o.swing * 1.1))); r.thing(meshes.getValue(Thing.BALL), Mat4().basis(f.n * o.r, f.u * o.r, f.t * o.r, ball), number); r.thing(meshes.getValue(Thing.PILLAR), pole(ball, hang, 0.22), number + 1) }
                    Obstacle.Kind.BOULDER -> { val k = o.r; r.thing(meshes.getValue(Thing.BOULDER), Mat4().basis(f.n * k, f.u * k, f.t * k, p.mad(f.u, k * 0.95)).rotate((os - o.from) / o.r, 0.0, 0.0), number) }
                    Obstacle.Kind.PRESS -> { val y = o.erupting(t); val shake = if (o.cycle(t) in 0.4..0.56) sin(t * 70) * 0.12 else 0.0; put(Thing.PRESS, p.mad(f.u, (1 - y) * 8.6).mad(f.n, shake), f, o.r, o.r * 0.8, o.r * 0.8, 0.0, number) }
                    Obstacle.Kind.TRUCK -> { put(TRUCKS[o.index % 3], p.mad(f.u, 0.5 + sin(t * 3 + o.index) * 0.15), f, o.r, o.r, o.r * 1.12, if (o.along < 0) PI else 0.0, number) }
                    Obstacle.Kind.WORM -> if (o.lead) worm(o, os, meshes, number)
                    Obstacle.Kind.TWISTER, Obstacle.Kind.BOLT -> {}
                }
            }
        }
        for (q in -1..ahead - 3) track.cratesNear(w + q * 40) { o: Crate ->
            if (!gone(o) && !taken(o)) { val p = track.at(o.s, o.d, 0.0); if (shadow || r.visible(p, 3.0)) { number = (number + 7) % 60; put(Thing.CRATE, p, track.frame(o.s), 1.05, 1.05, 1.05, (o.index % 5 - 2) * 0.14, number) } }
        }
        track.cellsNear(w, 1, ahead - 2) { o -> if (!taken(o)) { val p = track.at(o.s, o.d, o.h + sin(t * 3 + o.s) * 0.18); if (shadow || r.visible(p, 2.0)) put(Thing.CELL, p, track.frame(o.s), 0.85, 0.85, 0.85, t * 2.6 + o.s * 0.1, 30) } }
        race.powers?.let { l ->
            for (o in track.boxes) { val ds = track.ahead(o.s, w); if (ds > -30 && ds < ahead * 40 && !taken(o)) { val p = track.at(o.s, o.d, 2.3 + sin(t * 2.6 + o.d) * 0.22); if (shadow || r.visible(p, 3.0)) put(if (o.gold) Thing.GOLD_BOX else Thing.BOX, p, track.frame(o.s), 1.6, 1.6, 1.6, t * 1.6 + o.index, 31) } }
            for (m in l.mines) { val ds = track.ahead(m.s, w); if (ds > -30 && ds < ahead * 40) { val p = track.at(m.s, m.d, 0.1); if (shadow || r.visible(p, 3.0)) put(Thing.MINE, p, track.frame(m.s), 1.35, 1.35, 1.35, t * 0.8, 32) } }
            l.seeker?.let { k -> val ds = track.ahead(track.wrap(k.s), w); if (ds > -40 && ds < ahead * 40) { val p = track.at(k.s, k.d, 4.6 + sin(t * 5) * 0.3); if (shadow || r.visible(p, 3.0)) put(Thing.SEEKER, p, track.frame(k.s), 1.3, 1.3, 1.3, if (k.over > 0) sin(t * 20) * 0.3 else 0.0, 33) } }
        }
        if (!shadow && !alone) for (a in wreckage) if (((a.p - r.eye) dot r.forward) > 16) r.thing(meshes.getValue(a.thing), Mat4().translate(a.p.x, a.p.y, a.p.z).scale(a.size).rotate(a.rx, a.ry, 0.0), 40)
    }

    /** A thin pole from [a] to [b]. */
    private fun pole(a: V3, b: V3, w: Double): Mat4 { val y = b - a; val x = (y.norm() cross V3.Z).norm(); return Mat4().basis(x * w, y, (x cross y.norm()) * w, a) }

    /** A worm coming out of the ground at one end of its arch and going in at the other. */
    private fun worm(o: Obstacle, s: Double, meshes: Map<Thing, GpuMesh>, number: Int) {
        val c = o.cycle(race.t); if (c < 0.44) return
        val from = o.d; val to = from - sgn(from) * 18; val head = (c - 0.46) / 0.2; val tail = (c - 0.84) / 0.2; val f = track.frame(s); val n = 17
        fun on(u: Double): V3 = track.at(s, lerp(from, to, u), -3 + 17 * sin(clamp(u, 0.0, 1.0) * PI)) // the arch, from one hole to the other
        for (q in 0..n) { val u = q / n.toDouble(); if (u > head || u < tail) continue; val p = on(u); val along = (on(u + 0.02) - on(u - 0.02)).norm(); val x = f.t; val k = o.r * (0.9 + 0.08 * sin(q * 1.3 - race.t * 9)); r.thing(meshes.getValue(Thing.WORM), Mat4().basis(x * k, along * (k * 1.05), (x cross along) * k, p), (number + q) % 60) }
        if (head < 1.05) { val u = clamp(head, 0.0, 1.0); val along = (on(u + 0.02) - on(u - 0.02)).norm(); r.thing(meshes.getValue(Thing.WORM_HEAD), Mat4().basis(f.t * o.r * 0.85, along * (o.r * 0.85), (f.t cross along) * (o.r * 0.85), on(u)), number) }
    }

    /** Tides, twisters, lightning and wind near the player. */
    private fun weather() {
        val fx = r.fx; val t = race.t; val me = race.player ?: race.racers[0]; val w = track.wrap(me.s)
        for (z in track.zones) {
            val ds = track.ahead(z.from, w); if (ds > 420 || ds < -(z.to - z.from) - 30) continue
            if (z.tidal) tide(z)
            else if (z.kind == Zone.Kind.GAS) gas(z)
            else if (z.kind == Zone.Kind.AURORA) { curtains(z, w); for (q in 0 until 40) { // light streaming up off the road, out at the sides
                val s = w + (q * 41 % 160) - 8; if (s < z.from || s > z.to) continue; val u = ((t * 0.55 + q * 0.31) % 1 + 1) % 1; val x = (if (q % 2 == 0) 1 else -1) * (track.halfAt(s) * (0.55 + 0.5 * ((q * 7) % 10) / 10.0)); val p = track.at(s, x, 0.2 + u * 9)
                fx.beam(Shape.SOLID, p, p.up(1.6 + 2.2 * (1 - u)), 0.07, 0.02, if (q % 3 == 0) VIOLET else AURORA, 0.9 * (1 - u), 0.0)
            } }
            else if (z.kind == Zone.Kind.JET) for (q in 0 until 18) { // and the wind over a river, faster than any pod
                val s = w + ((t * 130 + q * 29.3) % 170) - 20; if (s < z.from || s > z.to - 16) continue; val x = ((q * 5) % 9 - 4) / 4.0 * z.right; val h = 0.7 + (q * 3 % 5) * 0.55; fx.beam(Shape.SOLID, track.at(s, x, h), track.at(s + 14, x + sin(t * 3 + q) * 0.6, h + 0.2), 0.0, 0.07, WHITE, 0.0, 0.7)
            }
            else if (z.kind == Zone.Kind.WIND) { val g = z.gust(t); if (g > 0.05) for (q in 0 until 16) {
                val s = w + (q * 37 % 120) - 10; if (s < z.from || s > z.to) continue; val f = track.frame(s); val x = (((t * z.push * 2.6 + q * 23.7) % 60 + 60) % 60 - 30); val p = track.at(s, x, 1.0 + q * 5 % 9); fx.beam(Shape.SOLID, p, p.mad(f.n, sgn(z.push) * (5 + 6 * g)), 0.02, 0.09, WHITE, 0.0, 0.75 * g)
            } }
        }
        track.obstaclesNear(w, 1, 9) { o ->
            if (o.kind == Obstacle.Kind.TWISTER) {
                val d = o.dAt(t); val p = track.at(o.s, d, 0.0); val c = V3.mix(scenery.ground, scenery.shade, 0.35)
                for (q in 0 until 13) { val u = q / 12.0; val a = t * 9 + q * 1.9; val wide = o.r * (0.35 + 0.95 * u * u); fx.sprite(Shape.PUFF, p + V3(cos(a) * wide * 0.55 + sin(t * 2 + u * 3) * u * 2, 0.6 + u * 17, sin(a) * wide * 0.55), wide * 0.62, if (q % 3 == 0) V3.mix(c, WHITE, 0.45) else c, 1.0, inked = true, odd = q) }
                for (q in 0 until 5) { val a = t * 7 + q * 1.26; fx.sprite(Shape.PUFF, p + V3(cos(a) * o.r, 0.5, sin(a) * o.r), 0.9, c, 0.8, odd = q) }
            } else if (o.kind == Obstacle.Kind.BOLT) {
                val c = o.cycle(t); val f = track.frame(o.s); val p = track.at(o.s, o.d, 0.15); val hot = V3(1.0, 0.92, 0.45)
                if (c > 0.55 && c < 0.88) { val k = (c - 0.55) / 0.33; val w2 = o.r * (1.5 - 0.5 * k); fx.flat(Shape.RING, p, f.n * w2, f.t * w2, hot, 0.5 + 0.5 * k); fx.flat(Shape.GLOW, p, f.n * o.r, f.t * o.r, hot, 0.2 + 0.7 * k) }
                val k = o.erupting(t); if (k > 0) { var a = p.up(70.0) + V3(sin(o.s) * 14, 0.0, cos(o.s) * 14); for (q in 1..7) { val u = q / 7.0; val b = V3.mix(p.up(70.0), p, u) + V3(sin(q * 5.3 + o.index) * 7 * (1 - u), 0.0, cos(q * 7.1 + o.index) * 7 * (1 - u)); fx.beam(Shape.SOLID, a, b, 1.5 * k, 1.3 * k, scenery.ink, 1.0); fx.beam(Shape.SOLID, a, b, 0.9 * k, 0.8 * k, V3(1.0, 1.0, 0.85), 1.0); a = b }; fx.sprite(Shape.STAR, p.up(1.0), 6.0 * k, hot, 1.0, inked = true, turn = t * 20); fx.sprite(Shape.GLOW, p.up(2.0), 8 * k, hot, 0.8) }
            }
        }
    }

    /** Sheets of light that wave over both edges of an aurora field. */
    private fun curtains(z: Zone, w: Double) {
        for (side in intArrayOf(-1, 1)) for (layer in 0..1) { var s = z.from; while (s < z.to - 1) { val e = min(s + 8, z.to); if (track.ahead(s, w) in -12.0..260.0) {
            fun at(x: Double, h: Double) = track.at(x, side * (track.halfAt(x) + 2.2 + layer * 1.5 + sin(x * 0.11 + race.t * 1.2 + layer * 2) * 0.9), h)
            fun top(x: Double) = 7 + 3 * sin(x * 0.07 - race.t * 0.8 + layer * 1.7)
            val c = if (layer == 0) AURORA else VIOLET; r.fx.sheet(at(s, 0.5), at(e, 0.5), at(e, top(e) * 0.5), at(s, top(s) * 0.5), c, 0.34); r.fx.sheet(at(s, top(s) * 0.5), at(e, top(e) * 0.5), at(e, top(e)), at(s, top(s)), c, 0.16) }; s = e } }
    }

    /** Marsh gas: a low haze over its patch, with bubbles rising through it. Kept below the pods, so it never hides the road. */
    private fun gas(z: Zone) {
        val fx = r.fx; val t = race.t; val room = track.halfAt(z.middle); val left = max(z.left, -room); val right = min(z.right, room); val n = 8
        for (layer in 0..1) for (q in 0 until n) {
            fun rim(i: Int, side: Double): V3 { val u = i / n.toDouble(); val w = sin(u * PI).let { it.coerceAtLeast(0.0) }.let { kotlin.math.sqrt(it) } * (0.97 - layer * 0.2) + 0.03; val mid = (left + right) / 2; return track.at(lerp(z.from, z.to, u), mid + (right - left) / 2 * w * side + sin(t * 1.3 + i * 1.7 + layer) * 0.5 * (1 - abs(u * 2 - 1)), 0.35 + layer * 0.35) }
            fx.sheet(rim(q, -1.0), rim(q, 1.0), rim(q + 1, 1.0), rim(q + 1, -1.0), if (layer == 0) MARSH * 0.8 else MARSH, 0.3)
        }
        for (q in 0 until 16) { val u = ((t * 0.5 + q * 0.37) % 1 + 1) % 1; val p = track.at(lerp(z.from + 6, z.to - 6, (q * 7 % 16) / 15.0), lerp(left + 2, right - 2, (q * 5 % 16) / 15.0) + sin(t * 2 + q) * 0.5, 0.3 + u * 1.5); fx.sprite(Shape.PUFF, p, 0.25 + 0.5 * u, if (q % 3 == 0) V3.mix(MARSH, WHITE, 0.4) else MARSH, 0.9 * (1 - u), odd = q) }
    }

    /** Water or lava over one side of the road. Water comes in behind a crest, high enough to surf on; lava has flames along its edge. */
    private fun tide(z: Zone) {
        val t = race.t; val edge = z.edge(t); val n = 28; if (abs(edge - z.left) < 1.2) return
        val hot = z.kind == Zone.Kind.LAVA; val c = scenery.liquid?.let { if (hot) it.colour else V3.mix(it.colour, WHITE, 0.08) } ?: V3(0.2, 0.6, 0.8); val foam = scenery.liquid?.colour2 ?: WHITE
        fun along(q: Int): Double { val u = q / n.toDouble(); return lerp(z.from, z.to, 0.5 - 0.5 * cos(u * PI)) } // finer at the ends, where it curves
        fun at(q: Int, d: Double, h: Double): V3 { val s = along(q); val room = track.halfAt(s) + 0.4; return track.at(s, clamp(d, -room, room), h) }
        fun rim(q: Int) = along(q).let { s -> z.edge(t, s) + (sin(s * 0.13 + t * 2.4) * 0.9 + sin(s * 0.37 - t * 3.1) * 0.45) * min(1, min(q, n - q)) }
        val way = sgn(z.right - z.left); val deep = if (hot) 0.22 else 0.35
        fun strip(q: Int, from: Double, to: Double, h0: Double, h1: Double, c: V3, alpha: Double) { // between two distances behind the edge
            fun p(i: Int, back: Double, h: Double) = rim(i).let { e -> at(i, e - way * min(back, abs(e - z.left)), h) }
            r.fx.sheet(p(q, from, h0), p(q, to, h1), p(q + 1, to, h1), p(q + 1, from, h0), c, alpha)
        }
        for (q in 0 until n) {
            val crest = if (hot) 0.0 else 1.7 * min(1.0, min(q, n - 1 - q) / 3.0) * (0.8 + 0.2 * sin(t * 3 + q * 0.5))
            strip(q, 99.0, if (hot) 1.3 else 5.5, deep, deep, c, if (hot) 1.0 else 0.88)
            if (!hot) { strip(q, 5.5, 2.6, deep, 0.3 + crest, V3.mix(c, WHITE, 0.18), 0.92); strip(q, 2.8, 1.5, 0.2 + crest, 0.3 + crest, WHITE, 1.0); if (crest > 0.5 && q % 2 == 0) r.fx.sprite(Shape.PUFF, at(q, rim(q) - way * 1.9, 0.5 + crest + 0.3 * sin(t * 9 + q * 2)), 0.55, WHITE, 0.95, odd = q) }
            strip(q, if (hot) 1.3 else 1.5, 0.0, if (hot) 0.26 else 0.3 + crest, 0.2, if (hot) foam else c * 0.8, 1.0)
            for (u in 1..2) { val d = z.left + (rim(q) - z.left) * (u / 3.0) + sin(q + t + u) * 1.2 * min(1, min(q, n - 1 - q)); if (q % 2 == 1) continue; if (!hot && abs(d - rim(q)) < 7) continue; r.fx.sheet(at(q, d, deep + 0.04), at(q, d + 0.5, deep + 0.04), at(q + 1, d + 0.9, deep + 0.04), at(q + 1, d + 0.5, deep + 0.04), foam, 0.6) }
            if (hot && q in 1 until n && q % 2 == 0) { val u = ((t * 1.1 + q * 0.43) % 1 + 1) % 1; r.fx.sprite(Shape.PUFF, at(q, rim(q) - way * (2 + q * 5 % 7), 0.4 + u * 2.2), 0.7 * (1 - u) + 0.15, if (q % 2 == 0) foam else c, 1 - u, odd = q) }
        }
    }

    private fun geysers() {
        val t = race.t; val hot = track.biome == Biome.VOLCANO; val c = if (hot) V3(1.0, 0.5, 0.12) else V3(0.85, 0.97, 1.0); val light = if (hot) V3(1.0, 0.85, 0.3) else WHITE
        track.obstaclesNear(track.wrap((race.player ?: race.racers[0]).s), 1, 9) { o ->
            if (o.kind == Obstacle.Kind.GEYSER) {
                val k = o.erupting(t); val p = track.at(o.s, o.d, 0.3); val cycle = (((t + o.phase) % o.period + o.period) % o.period) / o.period
                if (k > 0) for (q in 0 until 7) { val u = ((q / 7.0 + t * 1.6) % 1 + 1) % 1; r.fx.sprite(Shape.PUFF, p + V3(sin(q * 9 + t * 8) * 0.7 * u, u * o.h * k, cos(q * 5 + t * 7) * 0.7 * u), o.r * (0.62 + 0.5 * u), if (q % 2 == 1) c else light, 1.0, inked = true, odd = q) }
                // a few puffs of warning
                else if (cycle > 0.36) for (q in 0 until 2) r.fx.sprite(Shape.PUFF, p + V3(sin(t * 9 + q * 3) * 0.8, 0.4 + ((t * 3 + q * 0.5) % 1) * 1.4, cos(t * 7 + q) * 0.8), 0.5, light, 0.8, inked = true)
            }
        }
    }

    /** Harpoon cables, and rings on the road under boxes and mines. */
    private fun items() {
        val fx = r.fx; val t = race.t; val me = race.player ?: race.racers[0]; val w = track.wrap(me.s)
        for (d in drawn) { val o = d.racer.hook ?: continue; val b = drawn[o.id]; if (b.pose == null || d.pose == null) continue
            val from = d.at.mad(d.forward, d.shape.nose); val to = b.cockpit.mad(b.up, 0.2); fx.beam(Shape.SOLID, from, to, 0.2, 0.2, scenery.ink, 1.0); fx.beam(Shape.SOLID, from, to, 0.1, 0.1, V3(1.0, 0.85, 0.3), 1.0); fx.sprite(Shape.STAR, to, 1.1, V3(1.0, 0.95, 0.7), 1.0, inked = true, turn = t * 5)
        }
        for (o in track.boxes) { val ds = track.ahead(o.s, w); if (ds > 0 && ds < 420 && !taken(me, o)) { val p = track.at(o.s, o.d, 0.2); val c = if (o.gold) V3(1.0, 0.75, 0.15) else V3(0.25, 0.95, 0.9); val f = track.frame(o.s); fx.flat(Shape.RING, p, f.n * 2.6, f.t * 2.6, c, 0.8) } }
        for (m in race.powers!!.mines) { val ds = track.ahead(m.s, w); if (ds > -20 && ds < 260) { val f = track.frame(m.s); val k = 2.4 + 0.7 * sin(t * 9); fx.flat(Shape.RING, track.at(m.s, m.d, 0.15), f.n * k, f.t * k, V3(1.0, 0.3, 0.3), 0.9); fx.sprite(Shape.GLOW, track.at(m.s, m.d, 1.0), 1.6 + sin(t * 9) * 0.5, V3(1.0, 0.3, 0.25), 0.8) } }
        race.powers!!.seeker?.let { k -> val at = track.at(k.s, k.d, 4.6); val red = V3(1.0, 0.25, 0.25); fx.sprite(Shape.GLOW, at, 2.4, red, 0.7)
            // its sights close in on whoever it hangs over, and it strikes when they meet
            if (k.over > 0) { val f = track.frame(k.prey.s); val p = track.at(k.prey.s, k.prey.d, 0.2); val x = lerp(8.0, 2.2, min(1.0, k.over / Powers.HANG)); fx.flat(Shape.RING, p, f.n * 2.2, f.t * 2.2, WHITE, 0.8); fx.flat(Shape.RING, p, f.n * x, f.t * x, red, 0.65); fx.beam(Shape.SOLID, at, p.up(1.4), 0.05, 0.3, red, 0.7, 0.3) } else fx.beam(Shape.SOLID, track.at(k.s - 9, k.d, 4.6), at, 0.0, 0.35, red, 0.0, 0.8)
        }
    }

    private fun effects(d: Drawn) {
        val q = d.racer; val b = q.build; val g = d.shape; val t = race.t; val f = track.frame(q.s); val h = clamp(q.y - track.heightAt(q.s, q.d), 0.0, 20.0); val fx = r.fx; val pose = d.pose!!; val size = b[Dial.ENGINE_SIZE]; val long = b[Dial.ENGINE_LENGTH]
        val round = !r.shadows
        if (round || b.underglow) for (e in pose.engines) {
            val off = e.position - d.at; val p = track.at(q.s + (off dot f.t), q.d + (off dot f.n), 0.12)
            if (round) fx.flat(Shape.SHADOW, p, f.n * (1.3 * size), f.t * (3 * long * size), V3.ZERO, clamp(0.45 - h * 0.03, 0.12, 0.45))
            if (b.underglow && h < 4) fx.flat(Shape.GLOW, p.mad(f.u, 0.05), f.n * (2.8 * size), f.t * (4.6 * long), Colour.rgb(b[Paint.UNDERGLOW]), 0.55)
        }
        if (round) fx.flat(Shape.SHADOW, track.at(q.s - g.tether, q.d + (d.drag!! dot f.n), 0.12), f.n * 1.3, f.t * 2.2, V3.ZERO, 0.4)
        if (d.ribbon.size > 2) { val c = if (q.tetherburn > 0) V3(1.0, 0.85, 0.3) else if (q.drift != 0.0) TIERS[q.tier] else d.flame; val across = d.ribbon.map { it.third }; fx.ribbon(d.ribbon.map { it.first }, across, 0.16, c, 0.85); fx.ribbon(d.ribbon.map { it.second }, across, 0.16, c, 0.85) }
        fx.podEffects(g, d.place, scenery.ink, t, Thrust(0.55 + 0.5 * clamp(q.v / 100, 0.0, 1.0), q.boosting || q.pad > 0 || q.kick > 0, q.tetherburn > 0))
        if (q.drift != 0.0 && q.tier > 0) for (e in pose.engines) fx.sprite(Shape.GLOW, e.position.mad(d.forward, g.tail), 1.8 + sin(t * 50) * 0.3, TIERS[q.tier], 1.0)
        if (d.sparkT > 0) { d.sparkT -= 1.0 / 60; if (q.tier > 0) fx.sprite(Shape.STAR, d.at.mad(d.forward, g.tail).mad(d.right, -q.drift * g.reach), 1.5, TIERS[q.tier], 1.0, inked = true, turn = t * 9) }
        if (q.tetherburn > 0) {
            val nose = d.at.mad(d.forward, g.nose + 1.2); fx.sprite(Shape.GLOW, nose, 5.0, V3(1.0, 0.75, 0.25), 0.5)
            for (i in 0 until 5) { val a = i / 5.0 * TAU + t * 12; val w = g.reach + 1.6; fx.beam(Shape.SOLID, nose.mad(d.right, cos(a) * w * 0.35).mad(d.up, sin(a) * w * 0.3), d.at.mad(d.forward, g.tail - 1).mad(d.right, cos(a + 0.7) * w * 1.1).mad(d.up, sin(a + 0.7) * w * 0.8), 0.05, 0.16, V3(1.0, 0.93, 0.6), 0.85, 0.2) }
        }
        if (d.hullT > 0 && q !== race.player) hull(d)
        if (d.chargeT > 0) { // rings close in on the pod, and then it lets go
            d.chargeT -= 1.0 / 60; val k = d.chargeT / Powers.CHARGE; for (i in 0..1) fx.sprite(Shape.RING, d.at, 2.5 + 9 * ((k * 3 + i * 0.5) % 1), if (i == 0) ION else WHITE, 0.8)
            if (d.chargeT <= 0) for (i in 0..3) spawn(d.at.mad(d.forward, i * 5.0), f.t * (q.v * (1.25 + i * 0.2)), 0.7, 3.0, if (i % 2 == 0) ION else WHITE, Shape.RING, grow = 60.0)
        }
        if (d.zapT > 0) { d.zapT -= 1.0 / 60; for (k in 0..2) {
            fun near() = d.at.mad(d.right, (Math.random() - 0.5) * 2.4 * g.reach).mad(d.forward, lerp(g.tail, g.nose, Math.random())).mad(d.up, (Math.random() - 0.3) * 1.8)
            val m = near(); fx.beam(Shape.SOLID, near(), m, 0.05, 0.1, ION, 0.95); fx.beam(Shape.SOLID, m, near(), 0.1, 0.03, WHITE, 0.95) } }
    }

    /** A bar over someone you just rammed. */
    private fun hull(d: Drawn) {
        d.hullT -= 1.0 / 60; val q = d.racer; val me = race.player; if (me == null || q.s < me.s + 3) return
        val top = d.at.mad(d.up, 2.6); val x = r.right; val w = clamp((d.at - r.eye).length * 0.045, 0.6, 2.2); val left = top.mad(x, -w); val fx = r.fx
        fx.beam(Shape.SOLID, left.mad(x, -0.1), top.mad(x, w + 0.1), 0.15 * w + 0.03, 0.15 * w + 0.03, scenery.ink, 1.0); fx.beam(Shape.SOLID, left, left.mad(x, 2 * w * q.hp), 0.09 * w, 0.09 * w, if (q.hp < 0.35) V3(1.0, 0.3, 0.3) else V3(1.0, 0.85, 0.25), 1.0)
    }

    private fun startLights() {
        val t = race.t; if (t > 2) return
        val f = track.frame(3.0); val go = t >= 0; val lit = clamp(floor(t + 3.6), 0.0, 3.0)
        for (q in 0 until 3) {
            val p = track.at(3.0, (q - 1) * 4.2, 9.6).mad(f.t, -1.4); val on = go || q < lit; val c = if (go) V3(0.35, 1.0, 0.5) else if (on) V3(1.0, 0.25, 0.25) else V3(0.3, 0.2, 0.3); val size = if (on) 1.35 else 1.1
            r.fx.sprite(Shape.PUFF, p, size * 1.25, scenery.ink, 1.0); r.fx.sprite(Shape.PUFF, p, size, c, 1.0); if (on) r.fx.sprite(Shape.GLOW, p, size * 3.4, c, 0.7)
        }
    }

    companion object {
        /** The colour of each drift tier. */
        val TIERS = listOf(V3(1.0, 1.0, 1.0), V3(0.18, 0.86, 0.8), V3(1.0, 0.6, 0.12), V3(1.0, 0.3, 0.55))
        private val ION = V3(0.55, 0.75, 1.0)
        private val VIOLET = V3(0.65, 0.5, 1.0)
        private val FLAMES = listOf(V3(1.0, 0.6, 0.15), V3(1.0, 0.85, 0.35), V3(0.3, 0.24, 0.3))
        private val SPARKS = listOf(V3(1.0, 0.9, 0.4), V3(1.0, 1.0, 1.0))
        private val TRUCKS = listOf(Thing.TRUCK_0, Thing.TRUCK_1, Thing.TRUCK_2)
        /** Seconds something knocked into the air by a Tetherburn is in sight. */
        private const val FLUNG = 1.6
        private val ROCKS = listOf(Thing.ROCK_0, Thing.ROCK_1, Thing.ROCK_2)
    }
}
