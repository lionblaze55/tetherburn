/*
 * The energy that comes with every pod: tethers to the cockpit, the arc between the engines, flames.
 */
package io.github.lionblaze55.tetherburn.core.gfx

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Dial
import io.github.lionblaze55.tetherburn.core.data.Look
import io.github.lionblaze55.tetherburn.core.data.Paint
import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.data.engineLayout
import io.github.lionblaze55.tetherburn.core.util.Colour
import io.github.lionblaze55.tetherburn.core.util.V3
import io.github.lionblaze55.tetherburn.core.util.hash2
import io.github.lionblaze55.tetherburn.core.util.sgn
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** The sizes of a built pod in metres. z is forward from the middle of the engines. */
class PodShape(val build: Build) {
    private val engine = EngineShape.of(build)
    private val size = build[Dial.ENGINE_SIZE]
    private val long = size * build[Dial.ENGINE_LENGTH] * LONG
    val mounts = engineLayout(build)
    val tail = engine.tail.first * long
    val nose = engine.outline[0].first * long
    /** The engines the tethers hang from. */
    val rear = mounts.minOf { it.z }.let { z -> mounts.filter { abs(it.z - z) < 0.01 } }
    /** How far out the outermost engine is. */
    val reach = mounts.maxOf { abs(it.x) }
    val cockpitNose = cockpitEnds(build).first * build[Dial.COCKPIT_SIZE]
    val cockpitTail = cockpitEnds(build).second * build[Dial.COCKPIT_SIZE]
    /** From the engines back to the cockpit. */
    val tether = -minOf(0.0, mounts.minOf { it.z + tail * it.size }) + cockpitNose + 0.9 + 2.2 * build[Dial.TETHER]
    val radius = engine.outline[engine.outline.size / 2].second * engine.xk * size * GIRTH
    val nozzle = engine.tail.second * size * GIRTH * (if (engine.xk != 1.0) 1.2 else 1.0)
    /** How far each of a double engine's two bodies is from its middle, or 0. */
    val twin = engine.twin * size * GIRTH
    val tetherStyle = build.part(Slot.BINDER).tether
}

/** Where a pod is: the middle of its engines [at] with its directions, and the cockpit with the way it points. */
class PodPlace(val at: V3, val right: V3, val up: V3, val forward: V3, val cockpit: V3, val cockpitForward: V3)

/** How hard the engines burn: [throttle] from 0 to 1. */
class Thrust(val throttle: Double, val boost: Boolean = false, val tetherburn: Boolean = false)

fun Effects.podEffects(g: PodShape, p: PodPlace, ink: V3, t: Double, thrust: Thrust) {
    val b = g.build; val tether = Colour.rgb(b[Paint.TETHER])
    fun engine(x: Double, z: Double) = p.at + (p.right * x + p.forward * z)
    val nose = p.cockpit.mad(p.cockpitForward, g.cockpitNose * 0.92)
    for (q in g.rear) {
        val a = engine(q.x, q.z).mad(p.forward, g.tail * q.size * 0.86)
        if (g.mounts.size == 1) { tether(g, p, a.mad(p.right, -0.5), nose, tether, ink, t); tether(g, p, a.mad(p.right, 0.5), nose, tether, ink, t) } else tether(g, p, a.mad(p.right, -sgn(q.x) * g.radius * 0.5), nose, tether, ink, t)
    }
    // the arc that holds engines side by side together
    for (row in g.mounts.groupBy { "%.2f".format(it.z) }.values) for ((i, pair) in row.sortedBy { it.x }.zipWithNext().withIndex()) {
        val (l, r) = pair; val a = engine(l.x + g.radius * 0.8 * l.size, l.z + g.nose * 0.18); val c = engine(r.x - g.radius * 0.8 * r.size, r.z + g.nose * 0.18); val jump = floor(t * 22).toInt() + i * 9
        val points = List(8) { q -> if (q == 0 || q == 7) V3.mix(a, c, q / 7.0) else V3.mix(a, c, q / 7.0).mad(p.up, (hash2(jump, q) - 0.5) * 0.75) }
        line(points, 0.13, tether); line(points, 0.055, WHITE); sprite(Shape.GLOW, a, 1.0, tether, 0.8); sprite(Shape.GLOW, c, 1.0, tether, 0.8)
    }
    flames(g, p, t, thrust, ::engine)
}

private fun Effects.line(points: List<V3>, wide: Double, c: V3) { for (i in 0 until points.size - 1) beam(Shape.SOLID, points[i], points[i + 1], wide, wide, c, 1.0) }

/** One tether from [a] on an engine to the cockpit's nose, drawn the way its binder looks: cable, chain, beam, double beam or helix. */
private fun Effects.tether(g: PodShape, p: PodPlace, a: V3, nose: V3, c: V3, ink: V3, t: Double) {
    when (g.tetherStyle) {
        0, 1 -> {
            val chain = g.tetherStyle == 1; val sag = 0.22 + 0.05 * sin(t * 7); val points = List(7) { V3.mix(a, nose, it / 6.0).mad(p.up, -sin(it / 6.0 * PI) * sag) }
            for (i in 0 until 6) { beam(Shape.SOLID, points[i], points[i + 1], 0.15, 0.15, ink, 1.0); beam(Shape.SOLID, points[i], points[i + 1], 0.08, 0.08, if (chain) V3(0.8, 0.8, 0.86) else c, 1.0) }
            if (chain) for (q in points) sprite(Shape.PUFF, q, 0.2, V3(0.75, 0.75, 0.82), 1.0, inked = true)
        }
        4 -> {
            var last = a
            for (q in 1..16) {
                val k = q / 16.0; val w = sin(k * PI) * 0.42; val next = V3.mix(a, nose, k) + (p.up * (cos(k * 22 + t * 16) * w) + p.right * (sin(k * 22 + t * 16) * w))
                beam(Shape.SOLID, last, next, 0.13, 0.13, c, 1.0); beam(Shape.SOLID, last, next, 0.05, 0.05, WHITE, 1.0); last = next
            }
        }
        else -> for (s in if (g.tetherStyle == 3) listOf(-1, 1) else listOf(0)) {
            val from = a.mad(p.up, 0.24 * s); val to = nose.mad(p.up, 0.24 * s); val w = 0.17 + 0.04 * sin(t * 40 + s); beam(Shape.SOLID, from, to, w, w, c, 1.0); beam(Shape.SOLID, from, to, w * 0.42, w * 0.42, WHITE, 1.0)
        }
    }
    sprite(Shape.GLOW, a, 0.9, c, 0.7)
}

private fun Effects.flames(g: PodShape, p: PodPlace, t: Double, o: Thrust, engine: (Double, Double) -> V3) {
    val b = g.build; val kind = b[Look.FLAME]; val nozzle = b[Slot.NOZZLE]; val c = if (o.tetherburn) V3(1.0, 0.78, 0.2) else Colour.rgb(b[Paint.FLAME]); val length = b[Dial.FLAME_LENGTH] * (if (o.tetherburn) 2.1 else if (o.boost) 1.55 else 1.0) * o.throttle
    for (q in g.mounts) for (side in if (g.twin > 0) listOf(-1, 1) else listOf(0)) {
        val a = engine(q.x + side * g.twin * q.size, q.z + g.tail * q.size + 0.12); val r = g.nozzle * q.size * 0.92
        val flicker = (if (kind == "pulse") 0.6 + 0.4 * sin(t * 38 + q.x) else 1.0) * (0.9 + 0.2 * hash2(floor(t * 40).toInt(), (q.x * 7).toInt()))
        val len = (when (kind) { "long" -> 5.4; "wide" -> 2.6; "twin" -> 3.3; else -> 3.8 }) * length * flicker * sqrt(q.size)
        val w = (when (kind) { "wide" -> 1.35; "long" -> 0.78; else -> 1.0 }) * r * (if (nozzle == "flare") 1.2 else 1.0) * (if (o.tetherburn) 1.25 else 1.0); val odd = (t * 400 + q.x * 40).toInt() and 255
        fun tongue(from: V3, wide: Double) = beam(Shape.FLAME, from, from.mad(p.forward, -len), wide, wide * 0.2, c, 1.0, odd = odd)
        if (kind == "twin" || nozzle == "twinport") bothSides { tongue(a.mad(p.right, it * r * 0.5), w * 0.55) } else tongue(a, w)
        if (kind == "ring" || o.tetherburn) for (u in 1 until 4) sprite(Shape.RING, a.mad(p.forward, -len * u / 4.6), w * (1.25 - u * 0.18), V3(1.0, 1.0, 0.9), 0.5)
        sprite(Shape.GLOW, a, w * (if (o.boost) 4.4 else 3.0), c, 0.75)
    }
}

internal val WHITE = V3(1.0, 1.0, 1.0)
