/*
 * Builds everything you see around a course: the land, the walls beside the road, tunnels, gates,
 * signs, props and the road itself. The same course always comes out the same.
 */
package io.github.lionblaze55.tetherburn.core.gfx.world

import io.github.lionblaze55.tetherburn.core.data.Biome
import io.github.lionblaze55.tetherburn.core.data.Feature
import io.github.lionblaze55.tetherburn.core.gfx.world.Surface.CLOTH
import io.github.lionblaze55.tetherburn.core.gfx.world.Surface.GROUND
import io.github.lionblaze55.tetherburn.core.gfx.world.Surface.LAVA
import io.github.lionblaze55.tetherburn.core.gfx.world.Surface.METAL
import io.github.lionblaze55.tetherburn.core.gfx.world.Surface.PLAIN
import io.github.lionblaze55.tetherburn.core.gfx.world.Surface.PULSE
import io.github.lionblaze55.tetherburn.core.gfx.world.Surface.ROCK
import io.github.lionblaze55.tetherburn.core.sim.Obstacle
import io.github.lionblaze55.tetherburn.core.sim.Span
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.Rng
import io.github.lionblaze55.tetherburn.core.util.V3
import io.github.lionblaze55.tetherburn.core.util.clamp
import io.github.lionblaze55.tetherburn.core.util.fractalNoise
import io.github.lionblaze55.tetherburn.core.util.lerp
import io.github.lionblaze55.tetherburn.core.util.smoothstep
import io.github.lionblaze55.tetherburn.core.util.valueNoise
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

/** A stretch of road: ten floats to a vertex. Position, normal, then d, s, kind and half width for the shader. */
class RoadPiece(val data: FloatArray, val centre: V3, val radius: Double) { companion object { const val STRIDE = 10 } }

/** A finished course: [chunks] of scenery and [road] pieces. [liquidY] is how high the liquid lies, if there is any. */
class World(val scenery: Scenery, val chunks: List<WorldMesh>, val road: List<RoadPiece>, val liquidY: Double)

/** [detail] 0 thins the props out. */
fun buildWorld(track: Track, detail: Int = 1): World = WorldBuilder(track, detail).build()

private class WorldBuilder(private val t: Track, detail: Int) {
    private val b = Scenery.of(t.biome)
    private val m = t.count
    private val length = t.length
    private val rng = Rng(t.course.seed * 31 + 7)
    private val walled = b.walled; private val dune = b.style == Style.DUNE; private val city = b.style == Style.CITY
    /** Surrounded by water. */
    private val sea = t.biome == Biome.COAST || t.biome == Biome.REEF
    private val density = (if (detail >= 1) 1.0 else 0.6) * (if (dune || t.biome == Biome.JUNGLE) 1.25 else 1.0)

    /** One mesh for each 96 metres of road, so what is out of sight can be skipped. */
    private val sections = List(ceil(length / SECTION).toInt()) { WorldMesh() }
    private val far = ArrayList<WorldMesh>()
    private fun section(s: Double) = sections[floor(t.wrap(s) / SECTION).toInt() % sections.size]

    fun build(): World {
        if (!b.floating) terrain()
        for (side in intArrayOf(-1, 1)) roadside(side)
        pits(); tunnels(); fins(); gates(); boards(); startGate(); props(); pads(); pieces()
        return World(b, far + sections.filter { it.count > 0 }, road(), lowest + (b.liquid?.y ?: 0.0))
    }

    // --- the lie of the land: how far each spot is from the course, and how high the course is there ---

    private val x0: Double; private val z0: Double; private val x1: Double; private val z1: Double
    private val nx: Int; private val nz: Int
    private val near: FloatArray; private val nearY: FloatArray
    /** How high the land may be, so none of it hangs over a road further down. */
    private val roof: FloatArray
    private var average = 0.0; private var lowest = 1e9

    init {
        var ax = 1e9; var az = 1e9; var bx = -1e9; var bz = -1e9; val pad = if (b.floating) 0 else 460
        for (i in 0 until m step 4) { ax = min(ax, t.px[i].toDouble()); bx = max(bx, t.px[i].toDouble()); az = min(az, t.pz[i].toDouble()); bz = max(bz, t.pz[i].toDouble()) }
        x0 = ax - pad; z0 = az - pad; x1 = bx + pad; z1 = bz + pad; nx = ceil((x1 - x0) / GRID).toInt() + 1; nz = ceil((z1 - z0) / GRID).toInt() + 1
        near = FloatArray(nx * nz) { 1e9f }; nearY = FloatArray(nx * nz); roof = FloatArray(nx * nz) { 1e9f }; val weight = FloatArray(nx * nz)
        for (i in 0 until m) { average += t.py[i].toDouble() / m; lowest = min(lowest, t.py[i].toDouble()) }
        for (i in 0 until m step 5) {
            val a = max(0, floor((t.px[i] - 240 - x0) / GRID).toInt()); val c = min(nx - 1, ceil((t.px[i] + 240 - x0) / GRID).toInt())
            val d = max(0, floor((t.pz[i] - 240 - z0) / GRID).toInt()); val e = min(nz - 1, ceil((t.pz[i] + 240 - z0) / GRID).toInt())
            for (z in d..e) for (x in a..c) { val q = hypot(x0 + x * GRID - t.px[i], z0 + z * GRID - t.pz[i]); val k = z * nx + x; near[k] = min(near[k], q.toFloat()); roof[k] = min(roof[k], (t.py[i] + max(0.0, q - 45) * 0.8).toFloat()); val w = (1e6 / (q * q * q * q + 1)).toFloat(); weight[k] += w; nearY[k] += t.py[i] * w } // where two roads meet at different heights, the land slopes from one to the other
        }
        for (k in nearY.indices) if (weight[k] > 0) nearY[k] /= weight[k]
    }

    /** The land's own shape, before the course flattens it. */
    private fun hills(x: Double, z: Double): Double {
        val n = fractalNoise(x * 0.0045 + t.course.seed, z * 0.0045, 3)
        if (!walled) return (n - 0.35) * (if (dune) 26 else 10) + b.height * 0.3
        val step = valueNoise(x * 0.011 + 9, z * 0.011 + t.course.seed * 3)
        return b.height * (0.82 + 0.5 * n) + (if (step > 0.62) b.height * 0.9 else 0.0) + (if (step > 0.8) b.height * 0.7 else 0.0)
    }

    /** Distance to the course, or its height, at a spot between grid points. */
    private fun field(grid: FloatArray, x: Double, z: Double): Double {
        val fx = clamp((x - x0) / GRID, 0.0, nx - 1.001); val fz = clamp((z - z0) / GRID, 0.0, nz - 1.001); val i = floor(fx).toInt(); val j = floor(fz).toInt(); val u = fx - i; val k = j * nx + i
        return lerp(lerp(grid[k].toDouble(), grid[k + 1].toDouble(), u), lerp(grid[k + nx].toDouble(), grid[k + nx + 1].toDouble(), u), fz - j)
    }

    private fun landY(x: Double, z: Double, d: Double, y: Double): Double {
        if (d > 1e8) return average + hills(x, z)
        return min(field(roof, x, z) + b.height * (if (walled) 1.0 else 0.35), lerp(y, average, smoothstep(90.0, 240.0, d)) + hills(x, z) * smoothstep(if (walled) -60.0 else 20.0, if (walled) 40.0 else 130.0, d) - (if (sea) 26 * smoothstep(34.0, 120.0, d) else 0.0))
    }

    /** The road by the loops, every so often. */
    private val loopRoad = (0 until m step 8).map { it * Track.STEP }.filter(::bare).map { t.at(it, 0.0, 0.0) }

    private fun terrain() {
        val y = FloatArray(nx * nz)
        for (z in 0 until nz) for (x in 0 until nx) {
            val k = z * nx + x; var h = landY(x0 + x * GRID, z0 + z * GRID, near[k].toDouble(), nearY[k].toDouble())
            if (loopRoad.isNotEmpty()) h = lerp(nearY[k] - 1.0, h, smoothstep(58.0, 130.0, loopRoad.minOf { hypot(x0 + x * GRID - it.x, z0 + z * GRID - it.z) })) // open ground round a loop
            if (near[k] < 62) h -= if (walled) 5.0 else 3.2 // tucked under the roadside
            val edge = minOf(x, z, nx - 1 - x, nz - 1 - z); if (edge < 4) h -= (4 - edge) * 7
            y[k] = h.toFloat()
        }
        for (tz in 0 until nz - 1 step TILE) for (tx in 0 until nx - 1 step TILE) {
            val c = WorldMesh()
            for (z in tz until min(nz - 1, tz + TILE)) for (x in tx until min(nx - 1, tx + TILE)) {
                val k = z * nx + x; if (minOf(near[k], near[k + 1], near[k + nx + 1], near[k + nx]) < 31) continue
                fun p(a: Int, b: Int) = V3(x0 + (x + a) * GRID, y[k + a + b * nx].toDouble(), z0 + (z + b) * GRID)
                val a = p(0, 0); val b1 = p(1, 0); val d = p(1, 1); val e = p(0, 1)
                if ((x + z) % 2 == 1) { land(c, a, b1, d); land(c, a, d, e) } else { land(c, a, b1, e); land(c, b1, d, e) }
            }
            if (c.count > 0) far += c
        }
    }

    /** Too steep for anything to grow on. */
    private fun steep(p: V3, q: V3, r: V3) = abs(((q - p) cross (r - p)).norm().y) < 0.84

    private fun land(c: WorldMesh, p: V3, q: V3, r: V3) {
        if (steep(p, q, r)) c.paint(b.wall, ROCK, 1) else c.paint(if (walled) b.cap else b.ground, GROUND, 2)
        c.tri(p, q, r)
    }

    // --- places beside the road ---

    private fun inTunnel(s: Double) = t.tunnels.any { val w = t.wrap(s); w > it.from - 2 && w < it.to + 2 }
    /** How deep into a narrow canyon [s] is, from 0 to 1. */
    private fun slot(s: Double): Double { val w = t.wrap(s); var k = 0.0; for (f in t.features) if (f.type == Feature.SLOT) k = max(k, smoothstep(f.length / 2 + 24, f.length / 2 - 10, abs(t.ahead(w, f.s)))); return k }
    /** The way to the right of the road at sample [i], level with the ground. */
    private fun right(i: Int): V3 = V3(-t.tz[i].toDouble(), 0.0, t.tx[i].toDouble()).norm()
    /** How far out you can go on the inside of a bend before the other side of it gets in the way. */
    private fun limit(i: Int, side: Int): Double { val k = t.bend[i].toDouble() * side; return if (k > 1e-4) 0.86 / k else 1e9 }
    /** [x] metres to one side of the middle of the road and [h] above its edge. */
    private fun beside(s: Double, side: Int, x: Double, h: Double): V3 {
        val i = t.index(s); val r = right(i); val out = min(x, limit(i, side)); val edge = t.at(s, side * t.half[i].toDouble(), 0.0); val c = t.at(s, 0.0, 0.0)
        return V3(c.x + r.x * side * out, edge.y + h, c.z + r.z * side * out)
    }
    /** Where the roadside meets the land. */
    private fun outer(s: Double, side: Int, x: Double): V3 {
        val p = beside(s, side, x, 0.0); return V3(p.x, landY(p.x, p.z, max(field(near, p.x, p.z), 63.0), field(nearY, p.x, p.z)) - (if (walled) 1.0 else 0.5), p.z)
    }
    /** Beside a loop, where a wall would get in the way of the road coming back down. */
    private fun bare(s: Double) = t.loops.any { val w = t.wrap(s); w > it.from - 50 && w < it.to + 50 }
    private fun heading(f: Track.Frame) = atan2(f.t.x, f.t.z)
    private fun heading(s: Double) = t.index(s).let { atan2(t.tx[it].toDouble(), t.tz[it].toDouble()) }

    /** One lump of wall: how far it steps [back], how high it is, and a random number for its details. */
    private class Block(val back: Double, val height: Double, val odd: Double)
    /** A ledge a prop can stand on. */
    private class Ledge(val s: Double, val side: Int, val x: Double, val h: Double, val block: Block)
    private val ledges = ArrayList<Ledge>()

    /** The walls or banks along one side of the road. */
    private fun roadside(side: Int) {
        val rows = ArrayList<Pair<Double, Block>>(); var s = 0.0
        while (s < length - 3) {
            val deep = slot(s); val len = if (walled || deep > 0.3) rng.range(9.0, 26.0) else rng.range(14.0, 26.0); val end = min(length, s + len)
            var k = Block(rng.next() * rng.next() * 9, rng.range(0.72, 1.32), rng.next())
            if (walled && rng.next() < 0.12 && deep < 0.1) k = Block(rng.range(9.0, 15.0), rng.range(0.5, 0.8), rng.next())
            if (walled && Prop.STANDS in b.props && (s > length - 95 || s < 165)) k = Block(19.0, k.height, 0.0) // room for the grandstands
            rows += s + 0.7 to k; rows += min(end - 0.7, s + len / 2) to k; rows += end - 0.7 to k; s = end
        }
        rows += length + 0.7 to rows[0].second
        var last: List<Pair<V3, Int>>? = null
        for ((q, k) in rows) {
            val hw = t.half[t.index(q)].toDouble(); val deep = slot(q); if (b.floating && deep < 0.5 || t.turning(q) != null) { last = null; continue }
            val o = hw + 0.9; val p = ArrayList<Pair<V3, Int>>()
            fun row(x: Double, h: Double, kind: Int) { p += beside(q, side, x, h) to kind }
            if (bare(q)) { row(o, 0.05, BANK); row(o + 3, -0.4, BANK); row(o + 8, -0.8, BANK); row(o + 34, -1.0, BANK); p += beside(q, side, o + 56, -5.0) to BANK }
            else if (walled || deep > 0.45) {
                val back = k.back * (1 - deep) * min(1.0, b.height / 16); val h = lerp(max(b.height, 1.0), max(24.0, b.height * 1.25), deep) * k.height; val odd = k.odd * 1.4
                row(o, 0.05, BANK); row(o + 1.1 + back * 0.35, 0.5 + k.odd, BANK); row(o + 1.7 + back, 2 + odd, BANK); row(o + 2.3 + back, h * 0.42, FACE); row(o + 4 + back + odd, h * 0.45, TOP)
                row(o + 4.8 + back + odd, h * 0.95, FACE); row(o + 6 + back + odd, h, FACE); row(o + 16 + back, h * 1.02, TOP)
                if (walled) { p += outer(q, side, o + 42) to TOP; ledges += Ledge(q, side, o + 10 + back, h, k) } else row(o + 20, -30.0, FACE)
            } else {
                val h = k.height * max(1.0, b.height * 0.35); row(o, 0.05, BANK); row(o + 3 + k.back * 0.5, h * 0.5, BANK); row(o + 8 + k.back, h, BANK); row(o + 20, h * 0.8 + b.height * 0.3, BANK)
                p += outer(q, side, o + 44) to BANK; ledges += Ledge(q, side, o + 5 + k.back * 0.5, h * 0.7, k)
            }
            if (t.gapAt(q) != null) p.add(0, p[0].first.up(-30.0) to FACE)
            val from = last
            if (from != null && !inTunnel(q) && !inTunnel(q - 6) && abs(p.size - from.size) <= 1) {
                val mesh = section(q); val a = max(0, from.size - p.size); val c = max(0, p.size - from.size)
                for (j in 0 until min(p.size - c, from.size - a) - 1) {
                    val cliff = j + 2 == min(p.size - c, from.size - a) && steep(from[j + a].first, p[j + c].first, p[j + 1 + c].first) // where the land is far above or below
                    when (if (cliff) FACE else p[j + 1 + c].second) { FACE -> mesh.paint(if (j % 2 == 1) b.wall else b.wall2, ROCK, 1); TOP -> mesh.paint(b.cap, GROUND, 5); else -> mesh.paint(b.ground, GROUND, 2) }
                    mesh.quad(from[j + a].first, p[j + c].first, p[j + 1 + c].first, from[j + 1 + a].first)
                }
            }
            // the end of a wall, where the ground opens up
            if (from != null && abs(p.size - from.size) > 1) { val end = if (p.size > from.size) p else from; val mesh = section(q); mesh.paint(b.wall, ROCK, 1); for (j in 1 until end.size - 1) mesh.tri(end[0].first, end[j].first, end[j + 1].first) }
            last = p
        }
    }

    /** The bottom of the gaps under the jumps. */
    private fun pits() {
        if (b.floating) return
        for (g in t.gaps) {
            fun corner(s: Double, at: Double, side: Int, h: Double) = beside(s, side, t.halfAt(at) + 3, h)
            if (g.to - g.from > 40) { chasm(g); continue }
            val mesh = section(g.from); val lava = b.liquid?.takeIf { it.kind == Liquid.Kind.LAVA }
            if (lava != null) mesh.paint(lava.colour, LAVA, 7, glow = 1.0) else mesh.paint(b.wall * 0.55, ROCK, 7)
            mesh.quad(corner(g.from - 3, g.from, -1, -30.0), corner(g.from - 3, g.from, 1, -30.0), corner(g.to + 3, g.to, 1, -30.0), corner(g.to + 3, g.to, -1, -30.0))
            mesh.paint(b.wall, ROCK, 1); for (s in doubleArrayOf(g.from, g.to)) mesh.quad(corner(s, s, -1, 0.0), corner(s, s, 1, 0.0), corner(s, s, 1, -30.0), corner(s, s, -1, -30.0))
        }
    }

    /** The bottom and the ends of a wide gap. */
    private fun chasm(g: Span) {
        val lava = b.liquid?.takeIf { it.kind == Liquid.Kind.LAVA }; val water = b.liquid?.takeIf { it.kind == Liquid.Kind.WATER }; val n = ceil((g.to - g.from + 6) / 12).toInt()
        fun corner(s: Double, side: Int, h: Double) = beside(s, side, t.halfAt(s) + 3, h)
        for (q in 0 until n) {
            val a = g.from - 3 + q * 12.0; val c = min(a + 12, g.to + 3); val mesh = section(a)
            if (lava != null) mesh.paint(lava.colour, LAVA, 7, glow = 1.0) else if (water != null) mesh.paint(water.colour, PLAIN, 7) else mesh.paint(b.wall * 0.55, ROCK, 7)
            mesh.quad(corner(a, -1, -29.0), corner(a, 1, -29.0), corner(c, 1, -29.0), corner(c, -1, -29.0))
        }
        for (s in doubleArrayOf(g.from, g.to)) { val mesh = section(s); mesh.paint(b.wall, ROCK, 1); mesh.quad(corner(s, -1, 0.0), corner(s, 1, 0.0), corner(s, 1, -30.0), corner(s, -1, -30.0)) }
    }

    // --- tunnels ---

    /** Points of an arch over the road at [s], [out] wider than it to each side and [ry] tall, from right to left. It leans with the road, so its feet always reach the ground. */
    private fun arch(s: Double, out: Double, ry: Double): List<V3> {
        val r = right(t.index(s)); val c = t.at(s, 0.0, 0.0); val rx = t.halfAt(s) + out; val lean = (t.at(s, 1.0, 0.0).y - t.at(s, -1.0, 0.0).y) / 2
        return List(ARCH + 1) { q ->
            val a = PI * (1 - q.toDouble() / ARCH); val x = cos(a); val d = rx * (if (x < 0) -1 else 1) * abs(x).pow(0.8)
            V3(c.x + r.x * d, c.y - 1.5 + lean * d + ry * sin(a).pow(0.8), c.z + r.z * d)
        }
    }

    private fun tunnels() {
        for (u in t.tunnels) {
            val rx = 1.4; val ry = 13.0; val metal = b.builtUp; val skin = if (metal) METAL else ROCK
            var last: List<V3>? = null; var lastOut: List<V3>? = null; var n = 0; var s = u.from
            while (s <= u.to + 0.1) {
                val a = arch(s, rx, ry); val mesh = section(s)
                last?.let { mesh.paint(if (metal) b.metal else if (n % 2 == 1) b.wall else b.wall2 * 0.92, skin, 1); mesh.strip(it, a) }
                if (!walled) { val o = arch(s, rx + 2.4, ry + 2.6); lastOut?.let { mesh.paint(if (metal) b.metal else b.wall, skin, 8); mesh.strip(it, o) }; lastOut = o }
                if (n % 3 == 1) rib(mesh, s, rx, ry, n / 3 % 3)
                last = a; n++; s += 6
            }
            for (end in doubleArrayOf(u.from, u.to)) mouth(section(end), end, if (end == u.from) 1 else -1, rx, ry, metal)
            if (walled) roof(u.from, u.to)
        }
    }

    /** A hoop inside a tunnel with two lamps on it. */
    private fun rib(mesh: WorldMesh, s: Double, rx: Double, ry: Double, colour: Int) {
        val a = arch(s, rx - 0.1, ry - 0.1); val c = arch(s + 1.1, rx - 0.1, ry - 0.1); val mid = arch(s + 0.55, rx - 1, ry - 1); mesh.paint(b.metal, PLAIN, 9)
        for (q in 0 until ARCH) { mesh.quad(a[q], mid[q], mid[q + 1], a[q + 1]); mesh.quad(c[q], mid[q], mid[q + 1], c[q + 1]) }
        mesh.paint(if (b.lights.isNotEmpty()) b.lights[colour] else if (b.gem.isNotEmpty()) b.gem[colour] else V3(1.0, 0.86, 0.45), PLAIN, 10, glow = 1.0)
        for (q in intArrayOf(2, ARCH - 3)) { val p = V3.mix(mid[q], mid[q + 1], 0.5); mesh.box(p.mad((t.at(s, 0.0, 5.0) - p).norm(), 0.3), 0.7, 0.7, 3.2, heading(s)) }
    }

    /** The way in or out. [dir] is 1 where you drive in. */
    private fun mouth(mesh: WorldMesh, s: Double, dir: Int, rx: Double, ry: Double, metal: Boolean) {
        val a = arch(s, rx, ry)
        if (!walled) {
            val o = arch(s, rx + 3.2, ry + 3.6); mesh.paint(if (metal) b.cloth[0] else b.wall2, PLAIN, 11); mesh.strip(a, o); mesh.strip(o, arch(s + 4 * dir, rx + 3.2, ry + 3.6)); return
        }
        // a cliff with a hole in it, and a rim
        val h = b.height * 1.25 + 10
        val cliff = List(ARCH + 1) { q -> val u = q.toDouble() / ARCH * 2 - 1; beside(s, if (u < 0) -1 else 1, abs((t.halfAt(s) + rx + 38) * u), if (abs(u) > 0.99) -2.0 else h * (1 - 0.25 * u * u)) }
        mesh.paint(b.wall, ROCK, 1); mesh.strip(a, cliff)
        val inner = arch(s - 1.2 * dir, rx + 0.2, ry + 0.2); val outer = arch(s - 1.2 * dir, rx + 2.4, ry + 2.6); val back = arch(s, rx + 2.6, ry + 2.9); mesh.paint(b.cap, PLAIN, 11)
        for (q in 0 until ARCH) { mesh.quad(inner[q], outer[q], outer[q + 1], inner[q + 1]); mesh.quad(outer[q], back[q], back[q + 1], outer[q + 1]); mesh.quad(inner[q], a[q], a[q + 1], inner[q + 1]) }
    }

    /** The land over a tunnel. */
    private fun roof(from: Double, to: Double) {
        var last: List<V3>? = null; val h = b.height * 1.25 + 10; var s = from
        while (s <= to + 0.1) {
            val row = MutableList(9) { q -> val u = q / 8.0 * 2 - 1; beside(s, if (u < 0) -1 else 1, abs(52 * u), (h + rng.range(-1.0, 3.0) * (if (q in 1..7) 1 else 0)) * (1 - 0.25 * u * u)) }
            row[0] = outer(s, -1, 58.0); row[8] = outer(s, 1, 58.0)
            last?.let { val mesh = section(s); mesh.paint(b.cap, GROUND, 5); mesh.strip(it, row) }
            last = row; s += (to - from) / 8
        }
    }

    /** The rock fins that split the road. */
    private fun fins() {
        for (q in t.islands) {
            val metal = b.builtUp; val h = if (metal) 7.0 else max(11.0, b.height * 0.8); val n = 16; var last: List<V3>? = null
            for (j in 0..n) {
                val s = q.from + (q.to - q.from) * clamp(j.toDouble() / n, 0.012, 0.988); val mesh = section(s); val end = min(1.0, min(j, n - j) / 3.0)
                val y = h * (0.35 + 0.65 * end) * (if (metal) 1.0 else rng.range(0.8, 1.2)); val w = max(0.15, t.islandWidth(q, s)); val c = q.c
                val row = listOf(t.at(s, c - w, -1.0), t.at(s, c - w * 0.94, y * 0.5), t.at(s, c - w * 0.7, y * 0.56), t.at(s, c - w * 0.55, y), t.at(s, c + w * 0.55, y * 1.02), t.at(s, c + w * 0.7, y * 0.56), t.at(s, c + w * 0.94, y * 0.5), t.at(s, c + w, -1.0))
                last?.let {
                    for (u in 0 until 7) {
                        val ledge = u == 1 || u == 3 || u == 5; val top = if (u == 3) 5 else 1
                        if (metal) mesh.paint(if (u == 3) b.cap else b.metal, METAL, top) else mesh.paint(if (ledge) b.cap else if (u % 2 == 1) b.wall2 else b.wall, if (ledge) GROUND else ROCK, top)
                        mesh.quad(it[u], row[u], row[u + 1], it[u + 1])
                    }
                }
                last = row
            }
            // a warning board at each end
            for (end in 0..1) {
                val s = if (end == 1) q.to - 3 else q.from + 3; val mesh = section(s); val f = t.frame(s); val yaw = heading(f); val c = t.at(s + (if (end == 1) 4 else -4), q.c, 2.4)
                mesh.paint(SIGN, PLAIN, 40); mesh.box(c, 4.6, 3.6, 0.5, yaw); mesh.paint(b.ink, PLAIN, 41); for (u in -1..1) mesh.box(c.mad(f.n, u * 1.2 * 1.05), 0.45, 3.3, 0.62, yaw, -0.5 * u)
            }
        }
    }

    // --- gates, arches and signs ---

    /** Where a gate would get in the way of something else. */
    private val taken = t.roamers.flatMap { listOf(it.from + 6, it.from + it.range - 6) } + t.obstacles.filter { it.kind == Obstacle.Kind.PRESS || it.kind == Obstacle.Kind.WRECKER }.map { it.s } + t.launchers.flatMap { listOf(it.s - 30, it.s - 5, it.to) }
    private fun busy(s: Double) = taken.any { abs(t.ahead(s, it)) < 34 } || t.tunnels.any { val w = t.wrap(s); w > it.from - 26 && w < it.to + 26 } || t.gaps.any { abs(t.ahead(s, (it.from + it.to) / 2)) < 19 + (it.to - it.from) / 2 } || bare(s)

    /** Where pods are in the air, high enough to meet a beam. */
    private fun flown(s: Double) = t.gaps.any { t.ahead(s, it.to) in 0.0..300.0 } || t.features.any { it.type == Feature.WHOOPS && t.ahead(s, it.s) in -it.length / 2..it.length / 2 + 150 }

    private fun gates() {
        var n = 0; var s = 170.0
        while (s < length - 90) {
            if (!busy(s) && !flown(s)) { val stone = walled && n % 2 == 0; if (stone) n++; if (stone) rockArch(s, n) else { banner(s, n); if (walled) n++; n++ } }
            s += rng.range(210.0, 330.0)
        }
    }

    private fun rockArch(s: Double, number: Int) {
        val mesh = section(s); val f = t.frame(s); val n = 10; val rx = t.half[t.index(s)].toDouble() + 6; val ry = rng.range(15.0, 21.0); val thick = rng.range(2.6, 4.2); val skew = rng.range(-0.4, 0.4); var last: List<V3>? = null; val id = 60 + number * 7
        for (q in 0..n) {
            val a = PI * (1 - q.toDouble() / n); val x = cos(a); val y = sin(a); val k = 1 + (rng.next() - 0.5) * 0.16; val at = s + x * skew * 20
            val inner = t.at(at, x * rx * k, y * ry * k - 2); val outer = t.at(at, x * (rx + thick) * k, y * (ry + thick * 0.9) * k - 2); val d = 3 + rng.next() * 1.6
            val row = listOf(inner.mad(f.t, -d), outer.mad(f.t, -d * 0.7), outer.mad(f.t, d * 0.7), inner.mad(f.t, d))
            last?.let { for (u in 0 until 4) { mesh.paint(if (u == 1) b.cap else if (u % 2 == 1) b.wall2 else b.wall, if (u == 1) GROUND else ROCK, id); mesh.quad(it[u], row[u], row[(u + 1) % 4], it[(u + 1) % 4]) } }
            last = row
        }
    }

    /** Two posts with a beam and pennants. */
    private fun banner(s: Double, number: Int) {
        val mesh = section(s); val f = t.frame(s); val yaw = heading(f); val hw = t.half[t.index(s)].toDouble(); val n = if (walled) number + 1 else number; val h = rng.range(11.5, 13.5); mesh.paint(b.metal, METAL, 60 + ((n * 11) and 63))
        for (side in intArrayOf(-1, 1)) { val p = t.at(s, side * (hw + 2), 0.0); mesh.box(p.up(h / 2 - 1), 1.1, h + 2, 1.1, yaw) }
        val from = t.at(s, -hw - 2, 0.0).up(h); val to = t.at(s, hw + 2, 0.0).up(h); val len = (from - to).length; mesh.box(V3.mix(from, to, 0.5), len, 1.1, 1.1, yaw)
        val cloth = b.cloth[n % b.cloth.size]; val x = (to - from).norm(); val w = len / 5 * 0.42
        for (q in 0 until 5) { val p = V3.mix(from, to, (q + 0.5) / 5); mesh.paint(if (q % 2 == 1) b.curb[0] else cloth, PLAIN, 131 + q); mesh.tri(p.mad(x, -w).up(-0.5), p.mad(x, w).up(-0.5), p.up(-3.4)) }
    }

    /** Arrow boards round the outside of tight bends, and flags or lamps along the straights. */
    private fun boards() {
        var s = 60.0
        while (s < length - 20) {
            val i = t.index(s); val bend = t.bend[i].toDouble(); val hw = t.half[i].toDouble(); val n = (s / 17).toInt()
            if (!busy(s) && t.island(s) == null) {
                val mesh = section(s)
                if (abs(bend) > 1.0 / 125) {
                    val side = if (bend > 0) -1 else 1; val p = t.at(s, side * (hw + 2.0), 0.0); val yaw = heading(t.frame(s)) - side * 0.5; val c = cos(yaw); val z = sin(yaw)
                    mesh.paint(SIGN, PLAIN, 150); mesh.box(p.up(2.1), 3.4, 2.1, 0.3, yaw); mesh.paint(b.ink, PLAIN, 151); mesh.box(p.up(0.6), 0.3, 1.6, 0.2, yaw)
                    for (o in doubleArrayOf(-0.8, 0.4)) for (v in intArrayOf(-1, 1)) mesh.box(V3(p.x + c * o, p.y + 2.1 + v * 0.36, p.z - z * o), 0.36, 1.0, 0.42, yaw, v * side * 0.75)
                } else if (n % 2 == 1) {
                    val pair = (s / 34).toInt(); val p = t.at(s, (if (pair % 2 == 1) 1 else -1) * (hw + 0.7), 0.0); val lamps = b.lights.isNotEmpty() || b.gem.isNotEmpty()
                    mesh.paint(b.curb[1], PLAIN, 160); mesh.box(p.up(1.5), 0.28, 3.4, 0.28); mesh.paint(b.cloth[pair % b.cloth.size], if (lamps) PLAIN else CLOTH, 161, glow = if (lamps) 1.0 else 0.0)
                    if (lamps) mesh.box(p.up(3.3), 0.6, 0.6, 0.6) else mesh.tri(p.up(3.2), p.up(2.1), V3(p.x - t.tx[i] * 1.9, p.y + 2.6, p.z - t.tz[i] * 1.9))
                }
            }
            s += 17
        }
    }

    private fun startGate() {
        val s = 4.0; val hw = t.half[t.index(s)].toDouble(); val mesh = section(s); val yaw = heading(t.frame(s))
        for (side in intArrayOf(-1, 1)) {
            val p = t.at(s, side * (hw + 3), 0.0); mesh.paint(b.cloth[0], PLAIN, 201); mesh.column(p.up(-2.0), 0.0 to 2.6, 15.0 to 1.9, 17.0 to 2.4, 19.0 to 0.4, n = 8)
            mesh.paint(b.curb[0], PLAIN, 202); mesh.column(p.up(5.0), 0.0 to 2.5, 1.4 to 2.45, n = 8); mesh.column(p.up(9.0), 0.0 to 2.3, 1.4 to 2.25, n = 8)
        }
        val from = t.at(s, -hw - 3, 13.0); val to = t.at(s, hw + 3, 13.0); val len = (from - to).length; val c = V3.mix(from, to, 0.5); mesh.paint(b.ink, PLAIN, 203); mesh.box(c, len, 3.6, 1.6, yaw)
        val x = V3(cos(yaw), 0.0, -sin(yaw)); mesh.paint(V3(1.0, 0.97, 0.9), PLAIN, 204)
        for (q in 0 until 14) for (w in 0 until 2) if ((q + w) % 2 == 0) mesh.box(c.mad(x, ((q + 0.5) / 14 - 0.5) * len * 0.94).up(w * 1.4 - 0.7), len * 0.94 / 14, 1.4, 1.75, yaw)
    }

    // --- props ---

    /** Every stretch of road, by the 24 metre square it is in. */
    private val roads = HashMap<Long, ArrayList<Int>>().also { for (i in 0 until m) { val p = t.at(i * Track.STEP, 0.0, 0.0); it.getOrPut(square(p.x, p.z, 0, 0)) { ArrayList() } += i } }
    private fun square(x: Double, z: Double, dx: Int, dz: Int) = (floor(x / 24).toLong() + dx) * 100003 + floor(z / 24).toLong() + dz
    /** Whether [p] is out of the way of anyone on any part of the course. */
    private fun clear(p: V3): Boolean {
        for (dx in -1..1) for (dz in -1..1) for (i in roads[square(p.x, p.z, dx, dz)] ?: continue) {
            val s = i * Track.STEP; val f = t.frame(s); val r = p - t.at(s, 0.0, 0.0); if (abs(r dot f.t) > 3) continue
            val d = r dot f.n; val h = (r dot f.u) - t.steep(s) * d * d; if (abs(d) < t.half[i] + 1.5 && h > -1 && h < 10) return false
        }
        return true
    }
    /** Draws a prop [out] metres from the middle of the road or a bit further, wherever it is out of the way. */
    private fun place(s: Double, side: Int, out: Double, kind: Prop, k: Double, at: (Double) -> V3) {
        val yaw = heading(s) + (if (side > 0) PI else 0.0); val mesh = section(s)
        for (more in 0..2) { val x = out + more * 6; if (x < limit(t.index(s), side) * 0.95 && mesh.attempt(::clear) { mesh.prop(kind, at(x), k, rng, b, yaw) }) return }
    }

    private fun props() {
        for (l in ledges) {
            if (rng.next() > 0.5 * density || inTunnel(l.s) || bare(l.s)) continue
            var kind = rng.pick(b.props); val k = rng.range(0.7, 1.2)
            if (walled) {
                val alcove = l.block.back > 7 && rng.next() < 0.6
                if (alcove && slot(l.s) < 0.1) {
                    if (kind != Prop.STANDS) place(l.s, l.side, t.halfAt(l.s) + 3.6 + l.block.back * 0.4, kind, k * 0.5) { beside(l.s, l.side, it, 0.6) }
                } else {
                    if (kind == Prop.STANDS) kind = Prop.FLAGS
                    val x = min(l.x + (if (kind == Prop.HULL || kind == Prop.PIPE) 11 else 1) + rng.range(0.0, 13.0), limit(t.index(l.s), l.side) * 0.95) // long things further back, or they poke out of the cliff
                    val end = t.halfAt(l.s) + 43; val far = outer(l.s, l.side, end).y
                    place(l.s, l.side, x, kind, k * (if (kind == Prop.TREE) 1.05 else 0.95)) { out -> beside(l.s, l.side, out, l.h).let { p -> V3(p.x, lerp(p.y, far, clamp((out - l.x - 6) / (end - l.x - 6), 0.0, 1.0)), p.z) } }
                }
            } else {
                val big = kind == Prop.MONOLITH || kind == Prop.CRANE || kind == Prop.CONTAINERS; val x = t.halfAt(l.s) + rng.range(if (big) 9.0 else 5.0, 34.0); if (x > limit(t.index(l.s), l.side) * 0.9) continue
                var sunk = false
                fun spot(x: Double): V3 { val p = beside(l.s, l.side, x, 0.0); var y = lerp(p.y + l.h * 0.8, landY(p.x, p.z, max(63.0, field(near, p.x, p.z)), field(nearY, p.x, p.z)), smoothstep(12.0, 50.0, x - t.halfAt(l.s)))
                sunk = sea && y < lowest + b.liquid!!.y + 0.3
                if (b.liquid != null && kind != Prop.MANGROVE && kind != Prop.HUT) y = max(y, t.at(l.s, 0.0, 0.0).y - 1.5); return V3(p.x, y, p.z) }
                spot(x); if (!sunk) place(l.s, l.side, x, kind, k, ::spot)
            }
        }
        if (Prop.STANDS in b.props) for (side in intArrayOf(-1, 1)) for (q in -70 until 150 step 30) {
            val s = q.toDouble(); val i = t.index(s); if (abs(t.bend[i].toDouble()) > 1.0 / 140) continue
            val mesh = section(s); mesh.attempt(::clear) { mesh.grandstand(t.at(s, side * (t.half[i].toDouble() + 4), 0.0).up(-0.5), rng, b, heading(t.frame(s)) + (if (side > 0) PI else 0.0)) }
        }
        if (b.floating) floatingProps()
    }

    /** Towers or islands close to a road in the air, and the pillars that hold it up. */
    private fun floatingProps() {
        var s = 0.0
        while (s < length) {
            for (side in intArrayOf(-1, 1)) {
                if (rng.next() > 0.82 * density) continue
                val i = t.index(s); val hw = t.half[i].toDouble(); val out = if (city) rng.range(9.0, 16.0) else rng.range(22.0, 70.0); val x = hw + out + (if (rng.next() < 0.3) rng.range(18.0, 40.0) else 0.0)
                if (x > limit(i, side) * 0.85) continue
                val p = beside(s, side, x, 0.0); if (field(near, p.x, p.z) < hw + out * 0.8 - 6) continue
                place(s, side, x, rng.pick(b.props), rng.range(0.7, 1.1)) { beside(s, side, it, 0.0) }
            }
            s += if (city) 15 else 26
        }
        s = 0.0
        while (s < length) {
            if (t.gapAt(s) == null && !inTunnel(s) && !above(s)) {
                val p = t.at(s, 0.0, -1.4); val mesh = section(s); mesh.paint(b.metal, METAL, 170); mesh.attempt(::clear) { mesh.box(p.up(-36.0), 4.0, 70.0, 4.0, s); mesh.box(p.up(-1.4), t.halfAt(s) * 1.7, 2.0, 3.4, heading(s)) }
            }
            s += 44
        }
        if (!city) return
        var mesh: WorldMesh? = null
        for (q in 0 until ceil(150 * density).toInt()) {
            val x = x0 + rng.next() * (x1 - x0 + 700) - 350; val z = z0 + rng.next() * (z1 - z0 + 700) - 350
            if (x > x0 && x < x1 && z > z0 && z < z1 && field(near, x, z) < 75) continue
            if (mesh == null || mesh.count >= 16000) { mesh = WorldMesh(); far += mesh }
            mesh.prop(Prop.TOWER, V3(x, average - 12, z), rng.range(1.1, 1.8), rng, b)
        }
    }

    /** Whether another part of the course runs underneath [s]. */
    private fun above(s: Double): Boolean {
        if (t.turning(s) != null) return true
        val p = t.at(s, 0.0, 0.0); for (i in 0 until m step 3) if (abs(t.ahead(i * Track.STEP, s)) > 80 && hypot(t.px[i] - p.x, t.pz[i] - p.z) < 26 && t.py[i] < p.y - 3) return true; return false
    }

    /** Boost and mend pads, floating a hand's width over the road. */
    private fun pads() {
        for (p in t.pads) {
            val mesh = section(p.s); val w = min(p.w, t.halfAt(p.s) - 1); val lift = if (t.steep(p.s) > 0) 0.25 else 0.0
            fun at(ds: Double, x: Double, h: Double) = t.at(p.s + ds, p.d + x, h + lift)
            fun q(ds: Double, x: Double) = at(ds, x, 0.13)
            // in small pieces, to follow a ramp or a pipe, and lit at the edges, to be seen from far off
            fun strip(from: Double, to: Double, left: Double, right: Double, h: Double) { for (i in 0 until 4) { val a = lerp(from, to, i / 4.0); val c = lerp(from, to, (i + 1) / 4.0); val n = if (right - left > 1) 4 else 1; for (j in 0 until n) { val l = lerp(left, right, j.toDouble() / n); val r = lerp(left, right, (j + 1.0) / n); mesh.quad(at(a, l, h), at(a, r, h), at(c, r, h), at(c, l, h)) } } }
            mesh.paint(b.ink, PLAIN, 180); strip(-6.0, 6.0, -w, w, 0.07)
            mesh.paint(if (p.boost) V3(1.0, 0.82, 0.2) else V3(0.35, 1.0, 0.6), PLAIN, 183, glow = 1.0); strip(-6.0, 6.0, -w, -w + 0.4, 0.12); strip(-6.0, 6.0, w - 0.4, w, 0.12)
            if (p.boost) for (u in 0 until 3) {
                mesh.paint(V3(1.0, 0.82, 0.2), PULSE, 181, glow = 1.0, shade = u / 3.0); val o = -5 + u * 3.6
                mesh.quad(q(o, -w * 0.86), q(o + 1.6, -w * 0.86), q(o + 3.4, 0.0), q(o + 1.8, 0.0)); mesh.quad(q(o + 1.8, 0.0), q(o + 3.4, 0.0), q(o + 1.6, w * 0.86), q(o, w * 0.86))
            } else {
                mesh.paint(V3(0.35, 1.0, 0.6), PULSE, 182, glow = 1.0)
                mesh.quad(q(-1.1, -w * 0.7), q(-1.1, w * 0.7), q(1.1, w * 0.7), q(1.1, -w * 0.7)); mesh.quad(q(-4.4, -w * 0.22), q(-4.4, w * 0.22), q(4.4, w * 0.22), q(4.4, -w * 0.22))
            }
        }
    }

    private fun pieces() = WorldPieces(t, b, ::section).build()

    // --- the road itself ---

    /** The road across at one sample. */
    private inner class Across(sample: Int, val s: Double) {
        val i = sample % m; val half = t.half[i].toDouble(); val up = V3(t.ux[i].toDouble(), t.uy[i].toDouble(), t.uz[i].toDouble()); val right = V3(t.nx[i].toDouble(), t.ny[i].toDouble(), t.nz[i].toDouble())
        private val mid = V3(t.px[i].toDouble(), t.py[i].toDouble(), t.pz[i].toDouble())
        val turning = t.turning(s) != null
        /** Loops and pipes bend the road, so ask the track where it is. */
        private val bent = t.turning(s) != null || t.steep(s) > 0 || t.loops.any { s > it.from - Track.APPROACH - 4 && s < it.to + Track.APPROACH + 4 }
        fun at(d: Double, h: Double): V3 { if (!bent) return mid.mad(right, d).mad(up, h); val e = clamp(d, -half, half); return t.at(s, e, 0.0).let { p -> val f = t.tilted(s, e); p.mad(f.n, d - e).mad(f.u, h) } }
        fun normal(d: Double) = if (bent) t.tilted(s, d).u else up
        val pieces = if (t.steep(s) > 0) 10 else 2
    }

    private fun road(): List<RoadPiece> {
        val out = ArrayList<RoadPiece>()
        for (from in 0 until m step PIECE) { val p = RoadMesh(); val end = min(m, from + PIECE); var i = from; while (i < end) {
            // finer over the jumps, where it curves most
            val step = min(if (t.jumps.any { abs(t.ahead(i * Track.STEP, it.s)) < 60 }) 1 else 2, end - i); val j = i + step
            if (t.gapAt(i * Track.STEP + 0.6) == null && t.gapAt(j * Track.STEP - 0.6) == null) roadStep(p, Across(i, i * Track.STEP), Across(j, j * Track.STEP))
            i = j
        }; if (p.count > 0) out += p.finish() }
        return out
    }

    private fun roadStep(p: RoadMesh, a: Across, c: Across) {
        // the last number of a vertex says what it is: 0 road, 2 curb, 3 the end at a gap, 4 the underside
        val n = max(a.pieces, c.pieces); for (q in 0 until n) { val from = -1 + 2.0 * q / n; val to = -1 + 2.0 * (q + 1) / n; p.quad(listOf(a to from, a to to, c to to, c to from)) { (r, d) -> RoadPoint(r.at(d * r.half, 0.0), r.normal(d * r.half), d * r.half, r.s, 0.0, r.half) } }
        for (side in intArrayOf(-1, 1)) {
            fun curb(x0: Double, y0: Double, x1: Double, y1: Double, facing: Int) = p.quad(listOf(Triple(a, x0, y0), Triple(a, x1, y1), Triple(c, x1, y1), Triple(c, x0, y0))) { (r, x, y) ->
                RoadPoint(r.at(side * (r.half + x), y), if (facing == 0) r.up else r.right * (facing.toDouble() * side), side * (r.half + x), r.s, 2.0, r.half)
            }
            curb(0.0, 0.0, 0.12, 0.34, -1); curb(0.12, 0.34, 1.0, 0.34, 0); curb(1.0, 0.34, 1.05, if (b.floating || a.turning) -1.6 else -0.6, 1)
            if (b.floating || a.turning) p.quad(listOf(Triple(a, 1.0, -1.6), Triple(a, 0.0, -2.2), Triple(c, 0.0, -2.2), Triple(c, 1.0, -1.6))) { (r, x, y) -> RoadPoint(r.at(side * x * (r.half + 1), y), r.up * -1.0, 0.0, r.s, 4.0, r.half) }
        }
        for ((r, dir) in listOf(a to -1, c to 1)) if (t.gaps.any { abs(r.s - (if (dir > 0) it.from else it.to)) < 2.2 }) {
            val n = V3(t.tx[r.i].toDouble() * dir, 0.0, t.tz[r.i].toDouble() * dir)
            p.quad(listOf(-1.0 to 0.0, 1.0 to 0.0, 1.0 to -2.4, -1.0 to -2.4)) { (d, y) -> RoadPoint(r.at(d * (r.half + 1), y), n, d, r.s, 3.0, r.half) }
        }
    }

    private class RoadPoint(val p: V3, val n: V3, val d: Double, val s: Double, val kind: Double, val half: Double)
    private class RoadMesh {
        private val data = ArrayList<Float>(); private var lo = V3(1e9, 1e9, 1e9); private var hi = V3(-1e9, -1e9, -1e9)
        val count get() = data.size
        fun <C> quad(corners: List<C>, point: (C) -> RoadPoint) { val q = corners.map(point); for (i in intArrayOf(0, 1, 2, 0, 2, 3)) put(q[i]) }
        private fun put(v: RoadPoint) {
            val p = v.p; for (x in doubleArrayOf(p.x, p.y, p.z, v.n.x, v.n.y, v.n.z, v.d, v.s, v.kind, v.half)) data += x.toFloat()
            lo = V3(min(lo.x, p.x), min(lo.y, p.y), min(lo.z, p.z)); hi = V3(max(hi.x, p.x), max(hi.y, p.y), max(hi.z, p.z))
        }
        fun finish() = RoadPiece(data.toFloatArray(), (lo + hi) * 0.5, (hi - lo).length / 2)
    }

    private companion object {
        /** Metres of road in a section, metres between land points, land points to a tile, and road samples to a piece. */
        const val SECTION = 96.0; const val GRID = 22.0; const val TILE = 9; const val PIECE = 32
        /** Steps in a tunnel's arch. */
        const val ARCH = 9
        /** What a strip of roadside is: a steep face, a sloping bank or a flat top. */
        const val FACE = 1; const val BANK = 2; const val TOP = 3
        val SIGN = V3(1.0, 0.82, 0.25)
    }
}
