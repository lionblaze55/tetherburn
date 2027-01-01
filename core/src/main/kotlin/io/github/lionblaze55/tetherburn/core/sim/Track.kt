/*
 * Turns a course's corner points into a road: a closed line sampled every two metres, banked into the
 * bends, with the set pieces laid out along it.
 *
 * Everything on a course has two numbers: s, how far along the line it is, and d, how far to the
 * right of it, both in metres.
 */
package io.github.lionblaze55.tetherburn.core.sim

import io.github.lionblaze55.tetherburn.core.data.Biome
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Feature
import io.github.lionblaze55.tetherburn.core.util.Rng
import io.github.lionblaze55.tetherburn.core.util.TAU
import io.github.lionblaze55.tetherburn.core.util.V3
import io.github.lionblaze55.tetherburn.core.util.clamp
import io.github.lionblaze55.tetherburn.core.util.lerp
import io.github.lionblaze55.tetherburn.core.util.roundInt
import io.github.lionblaze55.tetherburn.core.util.sgn
import io.github.lionblaze55.tetherburn.core.util.smoothstep
import kotlin.math.atan
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** Something standing or lying on the course. [id] is unique on its track, [index] within its kind. */
sealed class Item(@JvmField var s: Double, @JvmField val d: Double) {
    @JvmField var id = 0
    @JvmField var index = 0
}

/** [h] is how far off the ground it floats. */
class Cell(s: Double, d: Double, @JvmField val h: Double) : Item(s, d)
class Crate(s: Double, d: Double) : Item(s, d)
/** Holds an item, in races that have them. A [gold] one is somewhere risky and always holds a Burn cell. */
class Box(s: Double, d: Double, @JvmField val gold: Boolean) : Item(s, d)
/** A strip to drive over. [w] is half its width. A [boost] pad speeds you up; the other kind mends the hull. */
class Pad(s: Double, d: Double, @JvmField val w: Double, @JvmField val boost: Boolean) : Item(s, d)

/** Something to steer round. [r] is its radius and [h] its height. */
class Obstacle(val kind: Kind, s: Double, d: Double, @JvmField val r: Double, @JvmField val h: Double) : Item(s, d) {
    enum class Kind { ROCK, PILLAR, MOVER, GEYSER, /** Throws you up without hurting. */ TWISTER, /** A ball on a chain. */ WRECKER, BOULDER, PRESS, TRUCK, /** One end of a worm arching over the road. */ WORM, BOLT }

    /** What swings: how far to each side and how fast. What comes and goes: seconds between. Both: where in the cycle they start. */
    @JvmField var swing = 0.0
    @JvmField var rate = 0.0
    @JvmField var period = 1.0
    @JvmField var phase = 0.0

    /** What drives along the road: metres a second (negative towards you), over [range] metres starting at [from]. [len] is half its length. */
    @JvmField var along = 0.0
    @JvmField var from = 0.0
    @JvmField var range = 0.0
    @JvmField var len = r
    /** Worms: the end that comes out first. */
    @JvmField var lead = false

    fun sAt(t: Double) = if (along == 0.0) s else from + (((t + phase) * along) % range + range) % range
    /** How many metres over the road something driving along is. It comes down out of the sky at one end of its stretch and climbs away at the other, so it never just appears or goes. */
    fun rise(t: Double) = if (along == 0.0) 0.0 else { val x = sAt(t) - from; val k = max(0.0, 1 - min(x, range - x) / CLIMB); SKY * k * k }
    /** How far its nose is up while it climbs or comes down. */
    fun pitch(t: Double) = if (along == 0.0 || kind != Kind.TRUCK) 0.0 else kotlin.math.atan((rise(t + 0.05) - rise(t - 0.05)) / 0.1 / abs(along)).let { if (abs(rise(t + 0.05) - rise(t - 0.05)) > 20) 0.0 else it * 0.7 * (if (along < 0) -1 else 1) }
    /** When something driving along next starts over, after [t]. */
    fun nextRound(t: Double) = t + (if (along > 0) from + range - sAt(t) else sAt(t) - from) / abs(along)
    /** Where it is across the road at race time [t]. The same on every player's machine. */
    fun dAt(t: Double) = if (swing != 0.0) d + swing * sin(t * rate + phase) else d
    /** How hard a geyser is blowing at race time [t], how far down a press is, or how far out a worm is, from 0 to 1. */
    fun erupting(t: Double): Double {
        val p = (((t + phase) % period + period) % period) / period
        return when (kind) { Kind.PRESS -> pressing(p); Kind.WORM -> surfacing(p); Kind.BOLT -> strike(p); else -> if (p > 0.55) min(1.0, min((p - 0.55) * 8, (1 - p) * 8)) else 0.0 }
    }
    /** How far through its cycle it is at [t], from 0 to 1. */
    fun cycle(t: Double) = (((t + phase) % period + period) % period) / period
    /** Only sometimes in the way. */
    val timed get() = kind == Kind.GEYSER || kind == Kind.PRESS || kind == Kind.WORM || kind == Kind.BOLT
    /** Whether it would hit you at [t]. */
    fun solid(t: Double) = if (timed) erupting(t) >= 0.4 else rise(t) < CLEAR
    /** Flies to bits, or off into the air, when a Tetherburn goes through it. The rest stays where it is. */
    val breaks get() = kind == Kind.ROCK || kind == Kind.MOVER || kind == Kind.BOULDER || kind == Kind.TRUCK

    companion object {
        /** Metres of road it takes to come down or climb away, how high that is, and how high clears a pod. */
        const val CLIMB = 80.0
        private const val SKY = 90.0
        private const val CLEAR = 4.0
    }
}

/** A rock fin splitting the road from [from] to [to]. [c] is its middle, [w] half its width, [side] the tight lane's side. */
class Island(@JvmField val from: Double, @JvmField val to: Double, @JvmField val w: Double, @JvmField val side: Double, @JvmField val c: Double)
class Span(@JvmField val from: Double, @JvmField val to: Double)
/** A ramp that ends at [s] after [run] metres and rises [height]. */
class Jump(@JvmField val s: Double, @JvmField val run: Double, @JvmField val height: Double, @JvmField val gap: Double)
/** A set piece laid out around [s]. */
class Placed(@JvmField val type: Feature, @JvmField val s: Double, @JvmField val length: Double, @JvmField val bend: Double)

/** [tidy] is off only for the version 4 courses the tests still race on, where set pieces may crowd each other. */
class Track(val course: Course, val reverse: Boolean = false, private val tidy: Boolean = true) {
    val biome: Biome get() = course.biome
    val name = course.name + if (reverse) " Reverse" else ""

    /** How many samples, and the length of a lap in metres. */
    @JvmField val count: Int
    @JvmField val length: Double

    // One entry per sample: position, then the directions along, to the right of and up from the road.
    @JvmField val px: FloatArray; @JvmField val py: FloatArray; @JvmField val pz: FloatArray
    @JvmField val tx: FloatArray; @JvmField val ty: FloatArray; @JvmField val tz: FloatArray
    @JvmField val nx: FloatArray; @JvmField val ny: FloatArray; @JvmField val nz: FloatArray
    @JvmField val ux: FloatArray; @JvmField val uy: FloatArray; @JvmField val uz: FloatArray
    /** Bend: 1 / radius, positive to the right. */
    @JvmField val bend: FloatArray
    /** Half the road's width. */
    @JvmField val half: FloatArray
    /** The racing line, as a d. */
    @JvmField val line: FloatArray
    /** The slope along the road, smoothed for the frames things are drawn in. */
    private val slope: FloatArray

    val obstacles = ArrayList<Obstacle>()
    val pads = ArrayList<Pad>()
    val cells = ArrayList<Cell>()
    val crates = ArrayList<Crate>()
    val boxes = ArrayList<Box>()
    val islands = ArrayList<Island>()
    val tunnels = ArrayList<Span>()
    val gaps = ArrayList<Span>()
    val jumps = ArrayList<Jump>()
    val features = ArrayList<Placed>()
    val zones = ArrayList<Zone>()
    val caps = ArrayList<Cap>()
    val launchers = ArrayList<Launcher>()
    val pipes = ArrayList<Pipe>()
    val loops = ArrayList<Loop>()
    /** Obstacles that drive along the road. */
    val roamers = ArrayList<Obstacle>()
    /** Whether anything here moves in a way the original courses don't have. */
    val lively by lazy { roamers.isNotEmpty() || obstacles.any { it.kind > Obstacle.Kind.GEYSER } }
    /** No walls: past the edge is a long way down. */
    val open get() = course.open
    /** Items of every kind, by id. */
    val items: List<Item>

    private val buckets: Int
    private val obstaclesNear: Array<List<Obstacle>>
    private val padsNear: Array<List<Pad>>
    private val cellsNear: Array<List<Cell>>
    private val cratesNear: Array<List<Crate>>

    init {
        val road = Centre(centreLine(course, reverse, tidy), if (reverse) course.features.reversed() else course.features); val m = road.order.size
        count = m; length = m * STEP; loops += road.loops
        fun floats() = FloatArray(m)
        px = floats(); pz = floats(); tx = floats(); tz = floats()
        nx = floats(); ny = floats(); nz = floats(); ux = floats(); uy = floats(); uz = floats()
        val ys = floats(); bend = floats()
        for (i in 0 until m) { val j = road.order[i]; px[i] = road.x[j]; pz[i] = road.z[j]; ys[i] = road.y[j]; tx[i] = road.tx[j]; tz[i] = road.tz[j]; bend[i] = if (loops.any { i * STEP >= it.from && i * STEP < it.to }) 0f else road.bend[j] }
        val rng = Rng(course.seed * 7 + if (reverse) 3 else 0)
        fun at(s: Double) = ((floor(s / STEP).toInt() % m) + m) % m

        // --- lay out set pieces: straight ones where the road bends least, canyons and tunnels where it bends most ---
        val list = if (reverse) course.features.reversed() else course.features
        val from = 250.0; val space = (length - 150 - from) / list.size
        fun bendAround(s: Double, r: Double): Double { var w = 0.0; var o = -r; while (o <= r) { w = max(w, abs(bend[at(s + o)].toDouble())); o += 8 }; return w }
        list.forEachIndexed { q, type ->
            if (type == Feature.LOOP) { val l = loops[list.take(q).count { it == Feature.LOOP }]; features += Placed(type, (l.from + l.to) / 2, type.length, 0.0); return@forEachIndexed }
            val len = type.length; val lo = from + space * q + len / 2; val hi = max(lo + 1, from + space * (q + 1) - len / 2)
            var best = lo; var least = 1e9; val straight = type != Feature.TUNNEL && type != Feature.SLOT
            var s = lo
            while (s <= hi) {
                val w = if (straight) bendAround(s, if (type == Feature.JUMP) 75.0 else len * 0.4) else -bendAround(s, 40.0) + rng.next() * 0.002
                if (w < least) { least = w; best = s }
                s += 10
            }
            features += Placed(type, best, len, least)
        }
        // each on its own stretch usually works out. Where it leaves two on top of each other or one round a tight bend, look at the whole lap instead
        fun cramped(f: Placed) = f.type != Feature.TUNNEL && f.type != Feature.SLOT && f.type != Feature.LOOP && bendAround(f.s, f.length / 2) > TIGHT
        if (tidy && (features.any(::cramped) || features.zipWithNext().any { (a, b) -> b.s - a.s - (a.length + b.length) / 2 < 15 })) spread(from, space, ::bendAround)

        // --- width ---
        val usual = course.halfWidth * (if (tidy) ROOMY else 1.0); val wide = FloatArray(m) { usual.toFloat() }
        val wobble = DoubleArray(18) { rng.range(-2.2, 2.2) }
        for (i in 0 until m) { val f = i.toDouble() / m * 18; val a = floor(f).toInt(); wide[i] = (wide[i] + lerp(wobble[a % 18], wobble[(a + 1) % 18], f - a)).toFloat() }
        fun setWidth(s: Double, long: Double, w: Double) { val len = long + (if (tidy && w > usual) 2 * (w - usual) / TAPER else 0.0); var o = -len / 2; while (o <= len / 2) { wide[at(s + o)] = w.toFloat(); o += STEP } }
        setWidth(20.0, 160.0, usual + 4)
        for (f in features) when (f.type) {
            Feature.SLOT -> setWidth(f.s, f.length, if (tidy) 10.0 else 8.2)
            Feature.TUNNEL -> setWidth(f.s, f.length + 20, if (tidy) 14.0 else 11.5)
            Feature.BASIN -> setWidth(f.s, f.length, 27.0)
            Feature.PILLARS -> setWidth(f.s, f.length, 22.0)
            Feature.JUMP -> setWidth(f.s, f.length, if (tidy) 16.0 else 13.0)
            Feature.FORK -> setWidth(f.s, f.length + 30, FIN + 13)
            Feature.MOVER, Feature.GEYSER -> setWidth(f.s, f.length, 17.0)
            else -> widthOf(f.type)?.let { setWidth(f.s, f.length, it) }
        }
        // narrow parts are funnelled into, wide ones open up before they start
        if (tidy) { val k = (TAPER * STEP).toFloat(); for (i in 0 until 2 * m) wide[i % m] = min(wide[i % m], wide[(i + m - 1) % m] + k); for (i in 2 * m downTo 1) wide[i % m] = min(wide[i % m], wide[(i + 1) % m] + k) }
        half = smooth(smooth(wide, 8), 8)

        // --- jumps: a kicker, then a gap in the floor ---
        for (f in features) if (f.type == Feature.JUMP) {
            val lip = f.s - 8; val run = 44.0; val rise = 5.2; val gap = 30.0
            var o = -run
            while (o < 0) { val t = (o + run) / run; val i = at(lip + o); ys[i] = (ys[i] + rise * t * t).toFloat(); o += STEP }
            jumps += Jump(lip, run, rise, gap); gaps += Span(lip + 1, lip + gap)
        } else if (f.type == Feature.WHOOPS) { var x = 0.0; while (x < f.length) { val i = at(f.s - f.length / 2 + x); ys[i] = (ys[i] + whoop(x)).toFloat(); x += STEP } }
        // whatever crosses a gap in the air leaves and lands on the level
        for (f in features) if (f.type == Feature.BOUNCE || f.type == Feature.LAUNCHER) {
            val a = at(f.s - f.length / 2); val n = (f.length / STEP).toInt(); val from = ys[a]; val to = ys[(a + n) % m]
            for (q in 0..n) { val i = (a + q) % m; ys[i] = lerp(ys[i].toDouble(), lerp(from.toDouble(), to.toDouble(), q.toDouble() / n), clamp(min(q, n - q) / 12.0, 0.0, 1.0)).toFloat() }
        }
        py = ys

        // --- the road's frame at each sample, banked into the bends ---
        val bank = smooth(FloatArray(m) { clamp(bend[it].toDouble() * 26, -0.42, 0.42).toFloat() }, 12)
        ty = FloatArray(m) { clamp((ys[(it + 1) % m].toDouble() - ys[(it + m - 1) % m]) / (2 * STEP), -0.6, 0.6).toFloat() }
        for (j in jumps) { var o = -2.0; while (o < 6) { ty[at(j.s + o)] = ty[at(j.s - 6)]; o += STEP } }
        slope = smooth(ty, 3)
        for (i in 0 until m) {
            val rise = slope[i].toDouble(); val l = hypot(1.0, rise)
            val t = V3(tx[i] / l, rise / l, tz[i] / l); val b = bank[i].toDouble(); val cb = cos(b); val sb = sin(b)
            val n = V3(-tz[i].toDouble() * cb, -sb, tx[i].toDouble() * cb); val u = (n cross t).norm()
            nx[i] = n.x.toFloat(); ny[i] = n.y.toFloat(); nz[i] = n.z.toFloat()
            ux[i] = u.x.toFloat(); uy[i] = u.y.toFloat(); uz[i] = u.z.toFloat()
            tx[i] = t.x.toFloat(); tz[i] = t.z.toFloat()
        }

        // --- fill the set pieces, then the stretches in between ---
        for (f in features) fill(f, rng, ::at)
        fun busy(s: Double) = s < 200 || s > length - 110 || features.any { abs(s - it.s) < it.length / 2 + 28 }
        line = smooth(smooth(FloatArray(m) { (clamp(bend[(it + 12) % m].toDouble() * 70, -1.0, 1.0) * (half[it].toDouble() - 4.5) * 0.72).toFloat() }, 12), 12)
        course.lay?.invoke(this); var s = 210.0
        while (course.lay == null && s < length - 120) {
            if (busy(s) || busy(s + 70)) { s += 16; continue }
            val roll = rng.next(); val hw = half[at(s + 30)].toDouble(); val b = bendAround(s + 30, 40.0); val on = line[at(s + 30)].toDouble()
            if (roll < 0.36) { cellRun(s, 5, 13.0) { _, q -> line[at(q)].toDouble() }; s += 80 }
            else if (roll < 0.36 + course.rocks * 0.4 && b < 1.0 / 110) {
                val d = rng.range(-0.55, 0.55) * hw; rock(s + 30, d, rng.range(1.9, 2.9))
                cells += Cell(s + 30, d + (if (d > 0) -1 else 1) * 5.4, 1.6); s += 85
            }
            else if (roll < 0.86) { for (q in 0 until 3) crates += Crate(s + 28 + q * 1.5, clamp(on + (q - 1) * 2.7, -hw + 3, hw - 3)); s += 75 }
            else { pads += Pad(s + 30, clamp(on, -hw + 6, hw - 6), 4.2, rng.chance(0.7)); s += 95 }
        }

        // --- sort everything into 40 metre buckets so racers only look at what is near them ---
        buckets = ceil(length / 40).toInt(); val all = ArrayList<Item>()
        fun <T : Item> bucket(l: List<T>): Array<List<T>> {
            val out = Array(buckets) { ArrayList<T>() }
            l.forEachIndexed { i, o -> o.s = wrap(o.s); o.index = i; o.id = all.size; all += o; out[floor(o.s / 40).toInt() % buckets] += o }
            @Suppress("UNCHECKED_CAST") return out as Array<List<T>>
        }
        obstaclesNear = bucket(obstacles); padsNear = bucket(pads); cellsNear = bucket(cells); cratesNear = bucket(crates)
        placeBoxes(); for (l in listOf(boxes, roamers)) l.forEachIndexed { i, o -> o.s = wrap(o.s); o.index = i; o.id = all.size; all += o }; items = all
    }

    /** Lays the set pieces out again in the same order, 30 metres apart or more, wherever the bends suit them best over the whole lap. */
    private fun spread(from: Double, space: Double, bendAround: (Double, Double) -> Double) {
        val old = features.toList(); val n = ((length - 150 - from) / 10).toInt(); fun spot(p: Int) = from + p * 10.0
        val cost = Array(old.size) { DoubleArray(n) { 1e9 } }; val before = Array(old.size) { IntArray(n) { -1 } }
        for ((q, f) in old.withIndex()) {
            val h = f.length / 2; val apart = if (q > 0) old[q - 1].length / 2 + h + 30 else 0.0; var best = -1; var seen = 0
            for (p in 0 until n) {
                val s = spot(p); if (f.type != Feature.LOOP && (s < from + h || s > length - 150 - h)) continue
                if (q > 0) { while (seen < p && s - spot(seen) >= apart) { if (best < 0 || cost[q - 1][seen] < cost[q - 1][best]) best = seen; seen++ }; if (best < 0 || cost[q - 1][best] >= 1e9) continue }
                if (f.type == Feature.LOOP && abs(s - f.s) > 5) continue // the road was made for these
                val x = bendAround(s, h) / TIGHT; val fit = if (f.type == Feature.SLOT || f.type == Feature.TUNNEL) -0.4 * min(x, 1.5) else x * x * (if (x > 1) 20 else 1)
                val far = (s - from) / space - q - 0.5; cost[q][p] = fit + far * far * 0.4 + (if (q > 0) cost[q - 1][best] else 0.0); before[q][p] = best
            }
        }
        var p = (0 until n).minByOrNull { cost.last()[it] }!!; if (cost.last()[p] >= 1e9) return
        for (q in old.indices.reversed()) { val f = old[q]; if (f.type != Feature.LOOP) features[q] = Placed(f.type, spot(p), f.length, bendAround(spot(p), f.length / 2)); p = before[q][p] }
    }

    /** Two rows of boxes a lap, wherever the road is straight and clear, and a gold one in the tight lane of a fork or right beside a rock. */
    private fun placeBoxes() {
        fun clear(s: Double) = zones.none { s > it.from - 10 && s < it.to + 10 } && pipes.none { s > it.from && s < it.to } && loops.none { s > it.from - APPROACH && s < it.to + APPROACH } && roamers.none { s > it.from - 10 && s < it.from + it.range + 10 } && gapAt(s) == null && gapAt(s + 25) == null && gapAt(s - 25) == null && island(s) == null && !inTunnel(s) && (obstacles + pads + crates).none { abs(ahead(it.s, s)) < 16 }
        for (third in 1..2) {
            val want = length * third / 3
            val s = (-20..20).map { want + it * 12.0 }.minByOrNull { (if (clear(it)) 0.0 else 1e4) + (0..5).maxOf { q -> abs(bendAt(it - q * 10)) } * 2e4 + abs(it - want) }!!; val hw = halfAt(s)
            for (x in doubleArrayOf(-0.66, -0.22, 0.22, 0.66)) boxes += Box(s, x * hw, false)
        }
        val fork = islands.firstOrNull(); val rock = obstacles.filter { it.kind == Obstacle.Kind.ROCK || it.kind == Obstacle.Kind.PILLAR }.minByOrNull { abs(it.s - length * 0.85) + (if (island(it.s) != null) 1e4 else 0.0) }
        if (fork != null) boxes += Box(fork.to - (fork.to - fork.from) * 0.3, pads.first { it.boost && it.s > fork.from && it.s < fork.to }.d, true).also { it.s += if (fork.w < FIN) 14 else 0 }
        else if (rock != null) boxes += Box(rock.s, clamp(rock.d - (if (rock.d > 0) 1 else -1) * (rock.r + 3.4), -halfAt(rock.s) + 2.4, halfAt(rock.s) - 2.4), true)
        else { val s = (0..30).map { length * 0.8 + it * 8 }.first(::clear); boxes += Box(s, (halfAt(s) - 2.6) * (if (bendAt(s) > 0) -1 else 1), true) } // nothing risky about, so right by the outside wall
    }

    internal fun rock(s: Double, d: Double, r: Double) { obstacles += Obstacle(Obstacle.Kind.ROCK, s, d, r, r * 1.5) }
    /** A row of [n] cells starting at [s]. [d] is given how far through the row it is (0 to 1) and the place along the road. */
    private inline fun cellRun(s: Double, n: Int, gap: Double, d: (Double, Double) -> Double) {
        for (q in 0 until n) cells += Cell(s + q * gap, d(q.toDouble() / max(1, n - 1), s + q * gap), 1.6)
    }

    private fun fill(f: Placed, rng: Rng, at: (Double) -> Int) {
        val s0 = f.s; val h = f.length / 2; val side = if (rng.chance(0.5)) -1.0 else 1.0
        when (f.type) {
            Feature.SLOT -> cellRun(s0 - h * 0.6, 6, 16.0) { _, _ -> 0.0 }
            Feature.FORK -> {
                // one tight lane with cells and a boost pad, one wide lane with rocks
                val tight = 9.5; val hw = FIN + 13; val lane = side * (hw - tight / 2 - 0.6)
                islands += Island(s0 - h, s0 + h, FIN, side, side * (hw - tight - FIN))
                cellRun(s0 - h * 0.7, 9, h * 1.4 / 8.5) { _, _ -> lane }
                pads += Pad(s0, lane, 4.0, true)
                val wide = -side * (hw - (2 * hw - 2 * FIN - tight) / 2)
                val aside = if (tidy) 7.8 else 4.0; rock(s0 - h * 0.3, wide + aside, 2.4); rock(s0 + h * 0.35, wide - aside, 2.4)
            }
            Feature.JUMP -> {
                for (q in 0 until 4) cells += Cell(s0 - 4 + q * 11, 0.0, 5.5 + sin((q + 0.6) / 4 * PI) * 3)
                pads += Pad(s0 - 40, 0.0, 13.0, true)
            }
            Feature.PILLARS -> {
                var to = side
                for (q in 0 until 4) {
                    val s = s0 - h * 0.8 + q * h * 0.53; val hw = half[at(s)].toDouble()
                    obstacles += Obstacle(Obstacle.Kind.PILLAR, s, to * rng.range(2.0, 5.5), rng.range(2.3, 3.1), rng.range(18.0, 34.0))
                    obstacles += Obstacle(Obstacle.Kind.PILLAR, s + rng.range(24.0, 40.0), -to * (hw - rng.range(1.0, 3.0)), rng.range(2.0, 3.0), rng.range(14.0, 30.0))
                    cells += Cell(s - 7, -to * 3.6, 1.6); cells += Cell(s + 7, -to * 3.6, 1.6)
                    to = -to
                }
            }
            Feature.TUNNEL -> { tunnels += Span(s0 - h, s0 + h); cellRun(s0 - h * 0.5, 7, h / 6.5) { t, _ -> sin(t * PI * 2) * 5 } }
            Feature.BASIN -> {
                for (q in 0 until 6) {
                    val s = s0 - h * 0.85 + q * h * 1.7 / 5; val d = (if (q % 2 == 1) -1 else 1) * side * rng.range(5.5, 17.0)
                    rock(s, d, rng.range(2.2, 4.0)); if (q % 2 == 0) cells += Cell(s, d - sgn(d) * 6.4, 1.6)
                }
                fun open(s: Double, d: Double) = if (!tidy) s else (0..8).map { s + it * 4 }.first { q -> obstacles.none { abs(it.s - q) < 11 && abs(it.d - d) < it.r + 5 } }
                pads += Pad(open(s0 + h * 0.2, -side * 13), -side * 13, 4.5, true); pads += Pad(open(s0 - h * 0.1, side * 20), side * 20, 5.0, false)
            }
            Feature.MOVER -> {
                for (q in 0 until 3) obstacles += Obstacle(Obstacle.Kind.MOVER, s0 - h * 0.65 + q * h * 0.65, 0.0, 3.0, 6.0).apply {
                    swing = 10.5; rate = rng.range(0.9, 1.25) * (if (q % 2 == 1) -1 else 1); phase = rng.range(0.0, TAU)
                }
                cellRun(s0 - h * 0.4, 4, h * 0.65 / 3) { _, _ -> 0.0 }
            }
            Feature.GEYSER -> for (q in 0 until 4) {
                obstacles += Obstacle(Obstacle.Kind.GEYSER, s0 - h * 0.8 + q * h * 1.6 / 3, (q % 3 - 1) * 7.5 * side + rng.range(-1.5, 1.5), 3.0, 16.0).apply {
                    period = rng.range(2.2, 3.0); phase = rng.range(0.0, 3.0)
                }
            }
            Feature.CRATES -> for (q in 0 until 9) {
                val row = q / 3
                crates += Crate(s0 - h * 0.7 + row * h * 0.6 + rng.range(-2.0, 2.0), (q % 3 - 1) * 3.4 + row * side * 3.5 - side * 3.5)
            }
            else -> furnish(f, rng)
        }
    }

    // --- asking about a place on the track ---

    /** The sample at [s], as a number with a fraction for how far it is to the next one. */
    private fun place(s: Double): Double { val f = s / STEP % count; return if (f < 0) f + count else f }
    fun index(s: Double) = place(s).toInt() % count
    /** [s] brought back onto the lap, from 0 to [length]. */
    fun wrap(s: Double) = ((s % length) + length) % length

    /** The spot [d] metres right of the line and [h] above the road at [s]. */
    fun at(s: Double, d: Double, h: Double): V3 {
        if (loops.isNotEmpty()) { val o = aside(s); val l = turning(s); if (l != null) return round(l, s, d + o, h); if (o != 0.0) return flat(s, d + o, h) }
        val k = steep(s); if (k == 0.0) return flat(s, d, h)
        val f = tilted(s, d); return flat(s, d, k * d * d) + f.u * h
    }
    private fun flat(s: Double, d: Double, h: Double): V3 {
        val f = place(s); val i = f.toInt() % count; val j = (i + 1) % count; val t = f - floor(f)
        return V3(
            mix(px, i, j, t) + mix(nx, i, j, t) * d + mix(ux, i, j, t) * h,
            mix(py, i, j, t) + mix(ny, i, j, t) * d + mix(uy, i, j, t) * h,
            mix(pz, i, j, t) + mix(nz, i, j, t) * d + mix(uz, i, j, t) * h,
        )
    }

    /** How high the road is at ([s], [d]). */
    fun heightAt(s: Double, d: Double): Double {
        val f = place(s); val i = f.toInt() % count; val j = (i + 1) % count; val t = f - floor(f)
        return mix(py, i, j, t) + mix(ny, i, j, t) * d + (if (pipes.isEmpty()) 0.0 else steep(s) * d * d)
    }

    /** How steeply the road at [s] curves up at the sides. */
    fun steep(s: Double): Double { if (pipes.isEmpty()) return 0.0; val w = wrap(s); for (i in pipes.indices) { val p = pipes[i]; if (w > p.from && w < p.to) return p.steep * smoothstep(0.0, 45.0, min(w - p.from, p.to - w)) }; return 0.0 }

    // --- loops: the road keeps its s and d and is only drawn bent over, so driving through one is like driving along ---

    /** The loop [s] is going round, or null. */
    fun turning(s: Double): Loop? { if (loops.isEmpty()) return null; val w = wrap(s); for (i in loops.indices) { val l = loops[i]; if (w >= l.from && w < l.to) return l }; return null }
    /** How far a loop has moved the road sideways at [s]: one way before it and the other after, so it misses itself. */
    private fun aside(s: Double): Double {
        val w = wrap(s)
        for (l in loops) if (w > l.from - APPROACH && w < l.to + APPROACH) return l.shift / 2 * (if (w < l.from) -smoothstep(l.from - APPROACH, l.from - 8, w) else if (w >= l.to) 1 - smoothstep(l.to + 8, l.to + APPROACH, w) else -1 + 2 * smoothstep(0.12, 0.88, (w - l.from) / (l.to - l.from)))
        return 0.0
    }
    private fun round(l: Loop, s: Double, d: Double, h: Double): V3 {
        val f = round(l, s); val i = index(l.from); val a = (wrap(s) - l.from) / (l.to - l.from) * TAU; val e = V3(tx[i].toDouble(), 0.0, tz[i].toDouble()).norm()
        return V3(px[i].toDouble(), py[i].toDouble(), pz[i].toDouble()) + e * (l.radius * sin(a)) + V3.Y * (l.radius * (1 - cos(a))) + f.n * d + f.u * h
    }
    private fun round(l: Loop, s: Double): Frame { val i = index(l.from); val a = (wrap(s) - l.from) / (l.to - l.from) * TAU; val e = V3(tx[i].toDouble(), 0.0, tz[i].toDouble()).norm(); return Frame(e * cos(a) + V3.Y * sin(a), V3(-e.z, 0.0, e.x), V3.Y * cos(a) - e * sin(a)) }

    /** The road's directions at one place: [t] along it, [n] to the right and [u] up. */
    class Frame(val t: V3, val n: V3, val u: V3)
    fun frame(s: Double): Frame {
        turning(s)?.let { return round(it, s) }
        val f = place(s); val i = f.toInt() % count; val j = (i + 1) % count; val t = f - floor(f)
        fun dir(a: FloatArray, b: FloatArray, c: FloatArray) = V3(mix(a, i, j, t), mix(b, i, j, t), mix(c, i, j, t)).norm()
        return Frame(dir(tx, slope, tz), dir(nx, ny, nz), dir(ux, uy, uz))
    }

    /** [frame], leaning with the side of a pipe at [d]. */
    fun tilted(s: Double, d: Double): Frame { val f = frame(s); val k = steep(s); if (k == 0.0) return f; val a = atan(2 * k * d); return Frame(f.t, f.n * cos(a) + f.u * sin(a), f.u * cos(a) - f.n * sin(a)) }

    private fun mix(a: FloatArray, i: Int, j: Int, t: Double): Double { val v = a[i].toDouble(); return v + (a[j] - v) * t }

    fun halfAt(s: Double): Double { val f = place(s); val i = f.toInt() % count; return mix(half, i, (i + 1) % count, f - floor(f)) }
    fun bendAt(s: Double) = bend[index(s)].toDouble()
    fun lineAt(s: Double) = line[index(s)].toDouble()

    /** How far ahead [a] is of [b] on the loop, negative when it is behind. */
    fun ahead(a: Double, b: Double): Double { var d = (a - b) % length; if (d > length / 2) d -= length; if (d < -length / 2) d += length; return d }

    fun island(s: Double): Island? { val w = wrap(s); for (i in islands.indices) { val q = islands[i]; if (w >= q.from - 0.01 && w <= q.to + 0.01) return q }; return null }
    /** Half the width of [q] at [s]: it tapers to nothing at both ends. */
    fun islandWidth(q: Island, s: Double): Double { val t = clamp((wrap(s) - q.from) / (q.to - q.from), 0.0, 1.0); return q.w * min(1.0, sin(t * PI).pow(0.55) * 1.12) }
    fun gapAt(s: Double): Span? { val w = wrap(s); for (i in gaps.indices) { val g = gaps[i]; if (w > g.from && w < g.to) return g }; return null }
    fun inTunnel(s: Double): Boolean { val w = wrap(s); return tunnels.any { w > it.from && w < it.to } }

    private fun bucket(s: Double, q: Int) = (floor(wrap(s) / 40).toInt() + q + buckets * 4) % buckets
    // Each of these visits everything from [back] buckets behind [s] to [ahead] buckets in front.
    fun obstaclesNear(s: Double, back: Int, ahead: Int, visit: (Obstacle) -> Unit) { for (q in -back..ahead) { val l = obstaclesNear[bucket(s, q)]; for (i in l.indices) visit(l[i]) }; for (i in roamers.indices) { val o = roamers[i]; val ds = ahead(o.from, wrap(s)); if (ds < (ahead + 1) * 40 && ds > -o.range - back * 40) visit(o) } }
    fun cellsNear(s: Double, back: Int, ahead: Int, visit: (Cell) -> Unit) { for (q in -back..ahead) { val l = cellsNear[bucket(s, q)]; for (i in l.indices) visit(l[i]) } }
    /** What a pod at [s] and [d] is flying through at race time [t]. [lit] is whether it is boosting. */
    fun fieldAt(s: Double, d: Double, t: Double, lit: Boolean): Field {
        if (zones.isNotEmpty()) { val w = wrap(s); for (i in zones.indices) { val z = zones[i]; if (w >= z.from && w <= z.to) { val f = z.field(d, t, w, lit); if (f != Field.NONE) return f } } }
        return Field.NONE
    }
    fun padsNear(s: Double, visit: (Pad) -> Unit) { val l = padsNear[bucket(s, 0)]; for (i in l.indices) visit(l[i]) }
    fun cratesNear(s: Double, visit: (Crate) -> Unit) { val l = cratesNear[bucket(s, 0)]; for (i in l.indices) visit(l[i]) }

    companion object {
        /** Metres between samples. */
        const val STEP = 2.0
        /** Bends sharper than this are no place for a set piece. */
        private const val TIGHT = 1.0 / 110
        /** How long before and after a loop the road moves over to miss itself. */
        const val APPROACH = 90.0
        private const val MIN_RADIUS = 56.0
        /** The same for pods that should sweep round it, and how often the line is smoothed after that. */
        private const val EASY_RADIUS = 76.0; private const val EASING = 30
        /** How many metres wider or narrower the road may get per metre. */
        private const val TAPER = 0.13
        private const val SCALE = 0.6
        /** Half the width of the rock fin at a fork. */
        private const val FIN = 9.0
        /** How much wider roads are than in version 4, so there is room to pick a line and to pass. */
        private const val ROOMY = 1.25

        /** Averages each value with the [w] before and after it, going round the loop. */
        private fun smooth(a: FloatArray, w: Int): FloatArray {
            val m = a.size; val out = FloatArray(m); var s = 0.0
            for (j in -w..w) s += a[(j + m * 4) % m]
            for (i in 0 until m) { out[i] = (s / (2 * w + 1)).toFloat(); s += a[(i + w + 1) % m].toDouble() - a[(i - w + m * 4) % m] }
            return out
        }

        /** The middle of the road: a smooth curve through the corner points with its tightest corners opened out. */
        private fun centreLine(def: Course, reverse: Boolean, tidy: Boolean): List<V3> {
            val least = if (tidy) EASY_RADIUS else MIN_RADIUS; val reach = if (tidy) 16 else 7
            // here y is the height and x, z the ground, worked out together
            val pts = def.points.mapIndexed { i, (x, z) ->
                V3(x * SCALE * def.scale, if (def.climb.isNotEmpty()) def.height + def.climb[i] else def.height + def.hills * 0.62 * (sin(i * 0.95 + def.seed) + 0.55 * sin(i * 2.3 + def.seed * 2)), z * SCALE * def.scale)
            }.let { if (reverse) it.reversed() else it }
            fun curve(a: Double, b: Double, c: Double, d: Double, t: Double) = 0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t)
            val n = pts.size; val dense = ArrayList<V3>()
            for (i in 0 until n) {
                val a = pts[(i + n - 1) % n]; val b = pts[i]; val c = pts[(i + 1) % n]; val d = pts[(i + 2) % n]
                val seg = max(8, ceil(hypot(c.x - b.x, c.z - b.z) / 3).toInt())
                for (j in 0 until seg) { val t = j.toDouble() / seg; dense += V3(curve(a.x, b.x, c.x, d.x, t), curve(a.y, b.y, c.y, d.y, t), curve(a.z, b.z, c.z, d.z, t)) }
            }
            var p = resample(dense, 4.0)
            for (pass in 0 until 700) {
                val m = p.size; val pull = FloatArray(m); var any = false
                for (i in 0 until m) {
                    val a = p[(i + m - 3) % m]; val b = p[i]; val c = p[(i + 3) % m]
                    val ax = b.x - a.x; val az = b.z - a.z; val bx = c.x - b.x; val bz = c.z - b.z
                    if (abs(atan2(ax * bz - az * bx, ax * bx + az * bz)) / 12 > 1 / least) {
                        any = true
                        for (o in -reach..reach) { val j = (i + o + m) % m; pull[j] = max(pull[j].toDouble(), 0.3 * (1 - abs(o) / (reach + 1.0))).toFloat() }
                    }
                }
                if (!any) break
                val old = p
                p = old.mapIndexed { j, v ->
                    if (pull[j] == 0f) v else { val l = old[(j + m - 2) % m]; val h = old[(j + 2) % m]; V3(v.x + ((l.x + h.x) / 2 - v.x) * pull[j], v.y, v.z + ((l.z + h.z) / 2 - v.z) * pull[j]) }
                }
            }
            // what eases each bend in and out, so a pod leans into it instead of being thrown
            repeat(if (tidy) EASING else 3) { val old = p; val m = old.size; p = old.mapIndexed { i, v -> val a = old[(i + m - 1) % m]; val c = old[(i + 1) % m]; V3((a.x + v.x * 2 + c.x) / 4, v.y, (a.z + v.z * 2 + c.z) / 4) } }
            return resample(p, STEP)
        }

        /** The middle of the road with its directions and bends, before [order] puts the loops in: which of these samples each finished one is. */
        private class Centre(points: List<V3>, pieces: List<Feature>) {
            private val n = points.size
            val x = FloatArray(n) { points[it].x.toFloat() }; val z = FloatArray(n) { points[it].z.toFloat() }; val y = smooth(smooth(FloatArray(n) { points[it].y.toFloat() }, 20), 20)
            val tx = FloatArray(n); val tz = FloatArray(n); val bend: FloatArray; val loops = ArrayList<Loop>(); val order: IntArray

            init {
                for (i in 0 until n) {
                    val a = (i + n - 4) % n; val b = (i + 4) % n
                    val dx = x[b].toDouble() - x[a]; val dz = z[b].toDouble() - z[a]; val l = hypot(dx, dz).let { if (it == 0.0) 1.0 else it }
                    tx[i] = (dx / l).toFloat(); tz[i] = (dz / l).toFloat()
                }
                bend = smooth(FloatArray(n) { val a = (it + n - 4) % n; val b = (it + 4) % n; (atan2(tx[a].toDouble() * tz[b] - tz[a].toDouble() * tx[b], tx[a].toDouble() * tx[b] + tz[a].toDouble() * tz[b]) / (8 * STEP)).toFloat() }, 4)
                // each loop goes on the straightest bit of its share of the lap, and holds the road still for one turn
                val all = pieces.count { it == Feature.LOOP }; val total = (n + all * TURN) * STEP; val space = (total - 400) / pieces.size; val at = ArrayList<Int>()
                pieces.forEachIndexed { q, f -> if (f == Feature.LOOP) {
                    val lo = 250 + space * q + 130 - at.size * TURN * STEP; val hi = max(lo + 1, 250 + space * (q + 1) - 130 - at.size * TURN * STEP)
                    fun worst(s: Double) = (-9..9).maxOf { abs(bend[((s / STEP).toInt() + it * 5 + n) % n].toDouble()) }
                    val i = (generateSequence(lo) { it + 10 }.takeWhile { it <= hi }.minBy(::worst) / STEP).toInt(); val from = (i + at.size * TURN) * STEP; loops += Loop(from, from + TURN * STEP, TURN * STEP / TAU, (if (at.size % 2 == 1) -1 else 1) * 21.0); at += i
                } }
                order = if (all == 0) IntArray(n) { it } else (0 until n).flatMap { i -> List(1 + TURN * at.count { it == i }) { i } }.toIntArray()
            }
        }
        /** Samples in one turn of a loop. */
        private const val TURN = 70

        private fun resample(p: List<V3>, step: Double): List<V3> {
            val m = p.size; val far = DoubleArray(m + 1)
            for (i in 0 until m) { val q = p[(i + 1) % m]; far[i + 1] = far[i] + hypot(q.x - p[i].x, q.z - p[i].z) }
            val total = far[m]; val c = roundInt(total / step); val out = ArrayList<V3>(c); var j = 0
            for (i in 0 until c) {
                val s = i.toDouble() / c * total; while (far[j + 1] < s) j++
                val gap = far[j + 1] - far[j]; out += V3.mix(p[j], p[(j + 1) % m], (s - far[j]) / if (gap == 0.0) 1.0 else gap)
            }
            return out
        }
    }
}
