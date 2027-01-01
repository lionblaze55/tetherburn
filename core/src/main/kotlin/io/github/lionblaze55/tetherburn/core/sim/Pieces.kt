/*
 * The set pieces that give a course its character: loops, mass drivers, repulsors, mag lanes, waves, gas,
 * traffic and the rest. Track.kt decides where each one goes; this file says what is in it.
 *
 * Everything that moves is worked out from the race time alone, so it is the same on every player's machine.
 */
package io.github.lionblaze55.tetherburn.core.sim

import io.github.lionblaze55.tetherburn.core.data.Biome
import io.github.lionblaze55.tetherburn.core.data.Feature
import io.github.lionblaze55.tetherburn.core.sim.Obstacle.Kind
import io.github.lionblaze55.tetherburn.core.util.Rng
import io.github.lionblaze55.tetherburn.core.util.TAU
import io.github.lionblaze55.tetherburn.core.util.clamp
import io.github.lionblaze55.tetherburn.core.util.smoothstep
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What a pod flying over a [Zone] has to deal with. Pods never touch the road: they ride on repulsors and are dragged by
 * engines, so this is about what happens to those. [lift] is how many metres higher it floats, [grip] how much of its
 * push sideways is left, [choke] how much of its speed it loses, and [carry] how many metres a second it is swept along.
 */
enum class Field(@JvmField val lift: Double = 0.0, @JvmField val grip: Double = 1.0, @JvmField val choke: Double = 0.0, @JvmField val carry: Double = 0.0) {
    NONE, /** Marsh gas chokes the engines. */ GAS(choke = 0.42), /** Boosting through it sets it alight, which shoves you on. */ FIRE(lift = 0.4),
    /** Aurora charge lifts a pod so high that its repulsors have little to push against. */ AURORA(lift = 2.3, grip = 0.42, carry = 7.0),
    /** Magnets in the road haul the engines along, or hold them back. */ HAUL(lift = -0.3, carry = 24.0), DRAG(lift = -0.3, carry = -18.0),
    /** The air that rushes down a gorge with the river. */ JET(lift = 0.4, grip = 0.75, carry = 20.0),
    /** The front of a wave, to surf on, and the deep water behind it, which gives way under the repulsors. */ SURF(lift = 1.3, carry = 15.0), DEEP(lift = -0.35, choke = 0.42),
    /** Hot air off lava feeds the engines and cooks the hull. */ HEAT(lift = 0.6),
}

/** Road from [from] to [to] and [left] to [right] that does something to whoever flies over it. */
class Zone(@JvmField val kind: Kind, @JvmField val from: Double, @JvmField val to: Double, @JvmField val left: Double, @JvmField val right: Double, /** For wind, metres a second across the road. For mag lanes, which way they pull: 1 or -1. */ @JvmField val push: Double = 0.0) {
    enum class Kind { /** A strip of magnets. */ MAG, /** A river at the bottom of a pipe, and the wind over it. */ JET, WIND, AURORA, GAS, /** Water that comes and goes. */ TIDE, LAVA }

    /** Tides and wind: seconds between waves or gusts, and where in that the race starts. */
    @JvmField var period = 0.0
    @JvmField var phase = 0.0
    private fun wave(t: Double) = 0.5 - 0.5 * kotlin.math.cos((t + phase) / period * TAU)
    val middle get() = (from + to) / 2
    val tidal get() = kind == Kind.TIDE || kind == Kind.LAVA
    /** How hard the wind blows at race time [t], from 0 to 1. */
    fun gust(t: Double) = smoothstep(0.3, 0.75, wave(t))
    /** Where a tide's edge is at [t], [s] along the lap. It comes in from [left] towards [right], whichever way round those are, and less far at its ends. */
    fun edge(t: Double, s: Double = middle) = left + (right - left) * smoothstep(0.12, 0.88, wave(t)) * sqrt(clamp(min(s - from, to - s) / 22, 0.0, 1.0))
    fun covers(d: Double, t: Double, s: Double) = if (tidal) { val e = edge(t, s); if (right > left) d < e - 0.4 else d > e + 0.4 } else d > left && d < right
    /** What a pod feels at [d] across and [s] along at race time [t]. [lit] is whether it is boosting. */
    fun field(d: Double, t: Double, s: Double, lit: Boolean) = if (kind == Kind.WIND || !covers(d, t, s)) Field.NONE else when (kind) {
        Kind.MAG -> if (push > 0) Field.HAUL else Field.DRAG; Kind.JET -> Field.JET; Kind.AURORA -> Field.AURORA; Kind.GAS -> if (lit) Field.FIRE else Field.GAS; Kind.LAVA -> Field.HEAT
        else -> if (abs(d - edge(t, s)) < CREST) Field.SURF else Field.DEEP
    }
    companion object { /** How many metres of a wave can be surfed. */ const val CREST = 5.0 }
}

/** A repulsor to bounce off, in or before a gap. [far] is how many metres on the next one is, and [next] how far across. */
class Cap(@JvmField val s: Double, @JvmField val d: Double, @JvmField val r: Double, @JvmField val far: Double, @JvmField val next: Double)
/** Fires whoever drives into it at [s] over to [to]. */
class Launcher(@JvmField val s: Double, @JvmField val to: Double)
/** Road curved up at both sides. The edges are [steep] times the distance out, squared, higher than the middle. */
class Pipe(@JvmField val from: Double, @JvmField val to: Double, @JvmField val steep: Double)
/** The road goes over in a circle between [from] and [to], coming down [shift] metres to the right of where it went up. */
class Loop(@JvmField val from: Double, @JvmField val to: Double, @JvmField val radius: Double, @JvmField val shift: Double)

/** Half the width each piece gives the road, or null to leave it as it is. */
internal fun widthOf(f: Feature): Double? = when (f) {
    Feature.ZIP -> 18.0; Feature.TWISTERS -> 21.0; Feature.WHOOPS, Feature.BOUNCE, Feature.PIPE, Feature.JETSTREAM, Feature.MAGLANES, Feature.GALE -> 15.0; Feature.TIDE -> 17.0; Feature.BOULDERS -> 20.0; Feature.WRECKERS, Feature.GAS, Feature.BOLTS -> 16.0
    Feature.WORMS -> 18.0; Feature.AURORA, Feature.TRAFFIC, Feature.ONCOMING -> 21.0; Feature.PRESSES -> 14.0; Feature.BRAID -> 21.0; Feature.LAUNCHER -> 12.0; Feature.LOOP -> 8.6; else -> null
}

/** Rounded bumps to fly between, in metres above the road, [x] metres into a stretch of them. */
internal fun whoop(x: Double) = 1.55 * (1 - kotlin.math.cos(x / WHOOP * TAU))
internal const val WHOOP = 46.0

/** Fills [f] with what belongs in it. */
internal fun Track.furnish(f: Placed, rng: Rng) {
    val s0 = f.s; val h = f.length / 2; val side = if (rng.chance(0.5)) -1.0 else 1.0
    fun cell(s: Double, d: Double, up: Double = 1.6) { cells += Cell(s, d, up) }
    fun add(kind: Kind, s: Double, d: Double, r: Double, high: Double, set: Obstacle.() -> Unit = {}) { obstacles += Obstacle(kind, s, d, r, high).apply(set) }
    /** Things that drive along the whole of this stretch, over and over. */
    fun roam(kind: Kind, n: Int, speed: Double, r: Double, len: Double, high: Double, lane: (Int) -> Double) {
        val spare = Obstacle.CLIMB / 2 // it starts and ends a bit outside, high over the road
        for (q in 0 until n) roamers += Obstacle(kind, s0 - h, lane(q), r, high).apply { from = s0 - h - spare; range = 2 * (h + spare); along = speed; this.len = len; phase = (q + rng.range(-0.2, 0.2)) / n * range / abs(speed) }
    }
    when (f.type) {
        Feature.ZIP -> for (q in 0 until 4) { val s = s0 - h + 15 + q * 84.0; val d = side * (if (q % 2 == 1) -1 else 1) * 7.0; pads += Pad(s, d, 4.6, true); if (q < 3) for (u in 1..3) cell(s + u * 21, d * (1 - u / 2.0)) }
        Feature.WHOOPS -> for (q in 0 until (f.length / WHOOP).toInt()) for (u in -1..1) cell(s0 - h + (q + 1) * WHOOP + u * 8.0, side * (if (q % 2 == 1) -5.0 else 5.0), 6.4 - abs(u) * 0.8)
        Feature.TWISTERS -> for (q in 0 until 3) add(Kind.TWISTER, s0 - h * 0.7 + q * h * 0.7, (q - 1) * 4.0 * side, 4.4, 20.0) { swing = 11.0; rate = rng.range(0.5, 0.75) * (if (q % 2 == 1) -1 else 1); phase = rng.range(0.0, TAU) }
        Feature.BOUNCE -> {
            val lip = s0 - h + 20; var to = side; val ds = DoubleArray(5) { if (it == 0 || it == 4) 0.0 else { to = -to; to * rng.range(2.5, 5.0) } }
            gaps += Span(lip, lip + HOP * 4)
            for (q in 0 until 4) {
                val s = lip - 5 + HOP * q; caps += Cap(s, ds[q], if (q == 0) 30.0 else 7.5, if (q == 3) HOP + 20 else HOP, ds[q + 1])
                for (u in 1..3) cell(s + HOP * u / 4, ds[q] + (ds[q + 1] - ds[q]) * u / 4, 5.0 + 2.6 * sin(u * PI / 4))
            }
        }
        Feature.TIDE -> for (q in 0..1) {
            val from = side * (if (q == 1) -1 else 1); val hw = 17.5; val a = s0 - h + q * (h + 6)
            zones += Zone(if (biome.hot) Zone.Kind.LAVA else Zone.Kind.TIDE, a, a + h - 6, from * (hw + 1), -from * hw * 0.28).apply { period = 7.0; phase = rng.range(0.0, 7.0) }
            for (u in 0 until 4) cell(a + 24 + u * 26, from * 9.0); if (q == 0) pads += Pad(a + h * 0.55, from * 11.0, 4.2, true)
        }
        Feature.PIPE, Feature.JETSTREAM -> {
            pipes += Pipe(s0 - h, s0 + h, 0.034); for (q in 0 until 3) { val d = side * (if (q % 2 == 1) -1 else 1) * 11.0; for (u in -1..1) cell(s0 - h * 0.66 + q * h * 0.66 + u * 9.0, d) }
            if (f.type == Feature.JETSTREAM) { zones += Zone(Zone.Kind.JET, s0 - h * 0.94, s0 + h * 0.94, -6.5, 6.5); for (q in 0 until 3) rock(s0 - h * 0.5 + q * h * 0.6, side * (if (q % 2 == 1) -1 else 1) * rng.range(1.5, 4.0), rng.range(1.7, 2.3)) }
            else { pads += Pad(s0 - h * 0.25, side * 10.5, 3.6, true); pads += Pad(s0 + h * 0.3, -side * 10.5, 3.6, true) }
        }
        Feature.WRECKERS -> for (q in 0 until 3) { val s = s0 - h * 0.75 + q * h * 0.75; add(Kind.WRECKER, s, 0.0, 3.3, 7.0) { swing = 10.5; rate = 1.35; phase = q * 1.9 }; for (u in 0..1) cell(s + 30 + u * 14, 0.0) }
        Feature.AURORA -> { zones += Zone(Zone.Kind.AURORA, s0 - h, s0 + h, -40.0, 40.0); for (q in 0..1) { val d = side * (if (q % 2 == 1) -1 else 1) * rng.range(10.0, 13.0); val s = s0 - h * 0.35 + q * h * 0.75; rock(s, d, rng.range(2.0, 2.9)); for (u in -1..1) cell(s + u * 9, d * -0.35) } }
        Feature.GAS -> for (q in 0 until 3) { val e = side * (if (q % 2 == 1) -1.0 else 1.0); val a = s0 - h + 4 + q * (2 * h / 3); zones += Zone(Zone.Kind.GAS, a, a + 2 * h / 3 - 42, if (e < 0) -40.0 else -1.5, if (e < 0) 1.5 else 40.0); for (u in 0..2) cell(a + 12 + u * 15, -e * 7.0) }
        Feature.BOULDERS -> roam(Kind.BOULDER, 4, -20.0, 3.5, 3.5, 7.0) { side * (it % 3 - 1) * 9.0 + rng.range(-2.0, 2.0) }
        Feature.MAGLANES -> for (half in 0..1) for (lane in -1..1) {
            val fast = (lane == 0) == (half == 1); val a = s0 - h + half * (h + 4); zones += Zone(Zone.Kind.MAG, a, a + h - 4, lane * 10.0 - 4.7, lane * 10.0 + 4.7, if (fast) 1.0 else -1.0)
            if (fast && (lane == 0 || lane.toDouble() == side)) for (u in 0 until 4) cell(a + 20 + u * 22, lane * 10.0)
        }
        Feature.PRESSES -> for (q in 0 until 3) for (lane in -1..1) add(Kind.PRESS, s0 - h * 0.8 + q * h * 0.8, lane * 9.2, 4.2, 9.0) { period = 3.0; phase = (lane + 1) + q * 1.15 }
        Feature.TRAFFIC -> roam(Kind.TRUCK, 7, 36.0, 2.7, 6.5, 5.5) { (it * 2 % 4 - 1.5) * 8.4 * side }
        Feature.ONCOMING -> { roam(Kind.TRUCK, 3, 36.0, 2.7, 6.5, 5.5) { side * (if (it % 2 == 1) 4.4 else 12.8) }; roam(Kind.TRUCK, 4, -20.0, 2.7, 6.5, 5.5) { -side * (if (it % 2 == 1) 4.4 else 12.8) } }
        Feature.BRAID -> for (q in 0 until 3) {
            val tight = side * (if (q % 2 == 1) -1 else 1); val a = s0 - h + q * (2 * h / 3); val b = a + 2 * h / 3 - 12; val w = 6.0; val c = tight * 5.5; islands += Island(a, b, w, tight, c)
            val lane = tight * ((abs(c) + w + 21) / 2); pads += Pad((a + b) / 2, lane, 3.2, true); for (u in 0 until 5) cell(a + 28 + u * (b - a - 56) / 4, if (u == 2) lane else lane)
        }
        Feature.WORMS -> for (q in 0..1) for (leg in intArrayOf(-1, 1)) add(Kind.WORM, s0 - h * 0.5 + q * h, leg * 9.0 + side * (q * 2 - 1) * 3, 3.6, 16.0) { period = 6.4; phase = q * 2.6 - (if (leg.toDouble() == side) 0.7 else 0.0); lead = leg.toDouble() == side }
        Feature.LAUNCHER -> { val s = s0 - h + 40; val to = s0 + h - 34; launchers += Launcher(s, to); gaps += Span(s + 9, to - 14); for (q in 0 until 4) cell(s - 34 + q * 9, 0.0); for (q in 1..6) cell(s + (to - s) * q / 7, 0.0, 4 * LOFT * q / 7.0 * (1 - q / 7.0)) }
        Feature.GALE -> { for (q in 0..1) zones += Zone(Zone.Kind.WIND, s0 - h + q * h, s0 + q * h, -90.0, 90.0, side * (if (q == 1) -17.0 else 17.0)).apply { period = 4.6; phase = rng.range(0.0, 4.6) }; for (q in 0 until 6) cell(s0 - h * 0.8 + q * h * 0.32, side * (if (q % 2 == 1) -5.0 else 5.0)) }
        Feature.BOLTS -> for (q in 0 until 6) add(Kind.BOLT, s0 - h * 0.85 + q * h * 0.34, (q * 2 % 3 - 1) * 8.5 * side + rng.range(-2.0, 2.0), 3.8, 40.0) { period = 2.8; phase = q * 1.1 }
        Feature.LOOP -> for (q in 0 until 7) cell(s0 - 60 + q * 20, 0.0)
        else -> {}
    }
}

/** How far apart repulsors are, and how high a mass driver throws you, in metres. */
internal const val HOP = 62.0
internal const val LOFT = 34.0

/** Places whose tides are lava. */
internal val Biome.hot get() = this == Biome.VOLCANO || this == Biome.FORGE

/** How far a press has come down at [p] of the way through its cycle: 0 is up and 1 is on the floor. */
internal fun pressing(p: Double) = if (p < 0.56) 0.0 else if (p < 0.63) ((p - 0.56) / 0.07).pow(2) else if (p < 0.8) 1.0 else 1 - (p - 0.8) / 0.2
/** How far a worm is out of the ground. */
internal fun surfacing(p: Double) = max(0.0, min(1.0, min((p - 0.5) * 9, (0.96 - p) * 9)))
internal fun strike(p: Double) = if (p > 0.88) clamp((1 - p) / 0.06, 0.0, 1.0) else 0.0
