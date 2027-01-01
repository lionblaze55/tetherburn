/*
 * The parts of the set pieces in sim/Pieces.kt that stand still: repulsors, mass drivers, mag lanes, gas vents,
 * and the frames that hold up whatever moves. gfx/RaceView.kt draws what moves.
 */
package io.github.lionblaze55.tetherburn.core.gfx.world

import io.github.lionblaze55.tetherburn.core.gfx.world.Surface.GROUND
import io.github.lionblaze55.tetherburn.core.gfx.world.Surface.METAL
import io.github.lionblaze55.tetherburn.core.gfx.world.Surface.PLAIN
import io.github.lionblaze55.tetherburn.core.gfx.world.Surface.PULSE
import io.github.lionblaze55.tetherburn.core.sim.Launcher
import io.github.lionblaze55.tetherburn.core.sim.Cap
import io.github.lionblaze55.tetherburn.core.sim.Obstacle.Kind
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.sim.Zone
import io.github.lionblaze55.tetherburn.core.util.TAU
import io.github.lionblaze55.tetherburn.core.util.V3
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The light of repulsors and magnets. */
private val FIELD = V3(0.3, 0.95, 0.9)
/** The light of an aurora field, and of marsh gas. */
internal val AURORA = V3(0.35, 1.0, 0.72)
internal val MARSH = V3(0.78, 0.5, 0.98)

/** [section] is the mesh for a place along the course. */
internal class WorldPieces(private val t: Track, private val b: Scenery, private val section: (Double) -> WorldMesh) {
    private fun heading(s: Double) = t.frame(s).let { atan2(it.t.x, it.t.z) }

    fun build() {
        t.caps.forEach(::cap); t.launchers.forEach(::launcher); t.zones.forEach(::zone)
        for ((s, l) in t.obstacles.filter { it.kind == Kind.WRECKER || it.kind == Kind.PRESS }.groupBy { it.s }) gantry(s, if (l[0].kind == Kind.PRESS) 13.5 else 19.0)
        for (o in t.roamers.distinctBy { it.from }) for (s in doubleArrayOf(o.from + 6, o.from + o.range - 6)) hoop(s)
        for (l in t.loops) for (q in intArrayOf(-1, 1)) { // struts, standing clear of the road in and out
            val s = (l.from + l.to) / 2 + q * (l.to - l.from) * 0.19; val f = t.frame(s); val side = q * (if (l.shift > 0) 1 else -1); val p = t.at(s, side * (t.halfAt(s) + 2), 0.0); val foot = p.mad(t.frame(l.from).n, side * (abs(l.shift) * 0.31 + 3))
            val mesh = section(s); mesh.paint(b.metal, METAL, 214); mesh.tube(V3(foot.x, t.at(l.from, 0.0, 0.0).y - 20, foot.z), p.mad(f.u, 1.0), 1.5, 0.9, 8)
        }
    }

    /** A sheet over the road from [from] to [to] and [left] to [right], [h] above it, following its shape. [ragged] ends look less laid by hand. */
    private fun sheet(from: Double, to: Double, left: Double, right: Double, h: Double, ragged: Boolean = false) {
        fun end(s: Double, x: Double) = if (ragged) (4.5 + 3 * sin(x * 0.5 + from) + 1.5 * sin(x * 1.15)).let { s.coerceIn(from + it, to - it) } else s
        var s = from
        while (s < to - 0.1) {
            fun lane(at: Double, d: Double) = d.coerceIn(-t.halfAt(at) + 0.1, t.halfAt(at) - 0.1)
            val e = min(to, s + 6); val mesh = section(s); val n = if (ragged) 10 else if (t.steep(s) > 0) 4 else 2; val wide = (right - left) / n
            for (q in 0 until n) { val x = left + q * wide; val y = x + wide; mesh.quad(t.at(end(s, x), lane(s, x), h), t.at(end(s, y), lane(s, y), h), t.at(end(e, y), lane(e, y), h), t.at(end(e, x), lane(e, x), h)) }
            s = e
        }
    }
    private fun paint(from: Double, to: Double, set: WorldMesh.() -> Unit) { var s = from; while (s < to + 96) { section(min(s, to)).set(); s += 48 } }

    private fun zone(z: Zone) {
        when (z.kind) {
            Zone.Kind.AURORA -> { // coils along both edges, and bands of light from one to the other
                var s = z.from; while (s < z.to) { val m = section(s); for (e in intArrayOf(-1, 1)) { val p = t.at(s, e * (t.halfAt(s) + 2.4), 0.0); m.paint(b.metal, METAL, 215); m.column(p.up(-1.2), 0.0 to 0.9, 1.5 to 0.7, 3.4 to 0.5, n = 8); m.paint(AURORA, PLAIN, 216, glow = 1.0); m.blob(p.up(3.0), 0.75, 0.75, 0.75, 8, 5) }
                    m.paint(AURORA * 0.85, PLAIN, 3, glow = 0.8); sheet(s, s + 0.9, -40.0, 40.0, 0.1); s += 20 }
            }
            Zone.Kind.GAS -> { // cracked ground with vents in it
                val l = max(z.left, -t.halfAt(z.from)); val r = min(z.right, t.halfAt(z.from)); val c = (l + r) / 2; val w = (r - l) / 2; val mid = (z.from + z.to) / 2; val len = (z.to - z.from) / 2
                paint(z.from, z.to) { paint(V3.mix(b.road, V3(0.22, 0.14, 0.27), 0.75), PLAIN, 215) }; blot(mid, c, len, w, 0.08)
                for (q in 0 until 9) { val s = mid + ((q * 5) % 9 - 4) / 4.8 * len; val d = c + ((q * 4) % 9 - 4) / 5.2 * w; paint(s, s) { paint(V3(0.15, 0.1, 0.19), PLAIN, 216) }; blot(s, d, 1.9, 1.3, 0.13); paint(s, s) { paint(MARSH, PULSE, 217, glow = 1.0, shade = q / 9.0) }; blot(s, d, 1.1, 0.7, 0.18) }
            }
            Zone.Kind.JET -> { val c = b.liquid?.colour ?: V3(0.2, 0.6, 0.8); paint(z.from, z.to) { paint(c, PLAIN, 215, glow = 0.4) }; sheet(z.from, z.to, z.left, z.right, 0.25, ragged = true); var q = 0; var s = z.from + 4; while (s < z.to - 16) { val m = section(s); m.paint(V3.mix(c, V3(1.0, 1.0, 1.0), 0.6), PULSE, 216, glow = 1.0, shade = (q * 0.37) % 1); streak(s, ((q * 5) % 7 - 3) * 1.8, 0.4, 12.0, 0.34); s += 7; q++ } }
            Zone.Kind.MAG -> { // round coils set into dark plates, with lit edges. They light up one after the other, the way they pull
                val on = z.push > 0; val light = if (on) V3(1.0, 0.82, 0.2) else V3(1.0, 0.33, 0.3); val dark = V3(0.13, 0.13, 0.2); paint(z.from, z.to) { paint(dark, METAL, 215) }; sheet(z.from, z.to, z.left, z.right, 0.1)
                paint(z.from, z.to) { paint(light, PLAIN, 217, glow = 0.8) }; for (d in doubleArrayOf(z.left, z.right - 0.3)) sheet(z.from, z.to, d, d + 0.3, 0.16)
                val w = (z.right - z.left) / 2 - 1; val c = (z.left + z.right) / 2; val dir = if (on) 1 else -1; var q = 0; var s = z.from + 6
                while (s < z.to - 8) {
                    val m = section(s); val turn = (if (on) q % 4 else 3 - q % 4) / 4.0; fun coil(r: Double, h: Double) { for (e in intArrayOf(-1, 1)) blot(s, c + e * w * 0.52, r, r, h) }
                    m.paint(V3(0.42, 0.44, 0.58), PLAIN, 219); coil(1.8, 0.14); m.paint(light, PULSE, 218, glow = 1.0, shade = turn); coil(1.35, 0.18); m.paint(dark, PLAIN, 220); coil(0.75, 0.22)
                    m.paint(light, PULSE, 218, glow = 1.0, shade = turn); val o = s + 4.5 - 1.65 * dir; for (e in intArrayOf(-1, 1)) m.quad(t.at(o, c + e * w * 0.7, 0.18), t.at(o + 1.3 * dir, c + e * w * 0.7, 0.18), t.at(o + 3.3 * dir, c, 0.18), t.at(o + 2 * dir, c, 0.18)); s += 9; q++
                }
            }
            Zone.Kind.WIND -> { var s = z.from + 14; while (s < z.to) { for (e in intArrayOf(-1, 1)) sock(s, e, if (z.push > 0) 1 else -1); s += 48 } }
            Zone.Kind.TIDE, Zone.Kind.LAVA -> { // a stained strip where it reaches
                paint(z.from, z.to) { paint(if (z.kind == Zone.Kind.LAVA) b.road * 0.5 else V3.mix(b.road, b.liquid?.colour ?: b.ground, 0.35), PLAIN, 215) }; sheet(z.from, z.to, min(z.left, z.right), max(z.left, z.right), 0.05, ragged = true)
            }
        }
    }
    /** A thin stripe along the road. */
    private fun streak(s: Double, d: Double, w: Double, len: Double, h: Double, slant: Double = 0.0) { val m = section(s); val e = d.coerceIn(-t.halfAt(s) + 2, t.halfAt(s) - 2); m.quad(t.at(s, e - w, h), t.at(s, e + w, h), t.at(s + len, e + w + slant, h), t.at(s + len, e - w + slant, h)) }
    /** A flat round patch. */
    private fun blot(s: Double, d: Double, len: Double, w: Double, h: Double) { val n = 14; val m = section(s); val rim = List(n + 1) { val a = it / n.toDouble() * TAU; val k = 1 + 0.07 * sin(a * 3 + s); t.at(s + cos(a) * len * k, (d + sin(a) * w * k).coerceIn(-t.halfAt(s), t.halfAt(s)), h) }; for (q in 0 until n) m.tri(t.at(s, d, h), rim[q], rim[q + 1]) }

    /** A windsock. The one upwind stands further out, so it doesn't blow over the road. */
    private fun sock(s: Double, side: Int, dir: Int) {
        val m = section(s); val p = t.at(s, side * (t.halfAt(s) + (if (side == dir) 1.5 else 8.5)), 0.0); val f = t.frame(s); m.paint(b.metal, METAL, 219); m.tube(p.up(-1.0), p.up(8.0), 0.22, 0.16, 6)
        var last = p.up(7.6); for (q in 0 until 4) { val next = last.mad(f.n, dir * 1.5).up(-0.12 * q); m.paint(if (q % 2 == 0) V3(1.0, 0.35, 0.3) else V3(1.0, 0.98, 0.92), PLAIN, 220 + q); m.tube(last, next, 0.85 - q * 0.14, 0.85 - (q + 1) * 0.14, 8); last = next }
    }

    /** A floating disc with a field on top that throws pods back up, and the strip at the edge of the gap that gets you to the first one. */
    private fun cap(c: Cap) {
        val m = section(c.s); val f = t.frame(c.s); val p = t.at(c.s, c.d, 0.0); val r = c.r; val dark = V3(0.2, 0.22, 0.32)
        if (r > 20) {
            val w = t.halfAt(c.s) - 0.6; m.paint(dark, METAL, 221); sheet(c.s - 4, c.s + 4, -w, w, 0.2); m.paint(FIELD, PLAIN, 222, glow = 1.0); for (q in intArrayOf(-1, 1)) sheet(c.s + q * 3.7 - 0.25, c.s + q * 3.7 + 0.25, -w, w, 0.28)
            for (q in -2..2) { val d = q * w / 2.6; m.paint(FIELD, PULSE, 223, glow = 1.0, shade = (q + 2) / 5.0); for (e in intArrayOf(-1, 1)) m.quad(t.at(c.s - 2.6, d + e * 1.8, 0.3), t.at(c.s - 1.2, d + e * 1.8, 0.3), t.at(c.s + 2.4, d, 0.3), t.at(c.s + 1.0, d, 0.3)) }; return
        }
        m.paint(b.metal, METAL, 221); m.column(p.up(-3.4), 0.0 to r * 0.3, 1.0 to r * 0.62, 2.2 to r * 1.02, 2.9 to r * 1.08, 3.2 to r * 1.0, n = 12); m.paint(dark, METAL, 222); m.column(p.up(-0.25), 0.0 to r * 0.96, 0.12 to r * 0.94, n = 12)
        m.paint(FIELD, PLAIN, 223, glow = 1.0); m.column(p.up(-1.0), 0.0 to r * 1.1, 0.35 to r * 1.1, n = 12); for ((q, e) in doubleArrayOf(0.8, 0.5, 0.2).withIndex()) { m.paint(FIELD, PULSE, 224, glow = 1.0, shade = q / 3.0); val n = 20; for (u in 0 until n) { fun rim(x: Int, k: Double) = p.mad(f.n, cos(x * TAU / n) * r * k).mad(f.t, sin(x * TAU / n) * r * k).up(0.02)
            m.quad(rim(u, e), rim(u + 1, e), rim(u + 1, e + 0.1), rim(u, e + 0.1)) } }
        // engines that hold it up
        for (q in 0 until 3) { val a = q / 3.0 * TAU; val o = p.mad(f.n, cos(a) * r * 0.78).mad(f.t, sin(a) * r * 0.78); m.paint(b.metal, METAL, 225); m.tube(o.up(-4.6), o.up(-2.0), 0.9, 1.2, 8); m.paint(FIELD, PLAIN, 226, glow = 1.0); m.tube(o.up(-6.4), o.up(-4.6), 0.1, 0.72, 8) }
    }

    /** A mass driver: a row of magnetic rings between two rails, tipped up towards where it throws you, and a lit pad where you land. */
    private fun launcher(c: Launcher) {
        val m = section(c.s); val from = c.s - 34; val r = t.halfAt(c.s) + 2.2; val n = 8
        fun ring(s: Double, k: Double, lift: Double) = List(n + 1) { q -> val a = (q + 0.5) / n * TAU; t.at(s, cos(a) * r * k, 4.4 + sin(a) * r * 0.78 * k + lift) }
        for (q in 0..5) {
            val s = from + q * 8.6; val lift = q * q * 0.17; val k = 1.0 + q * 0.015; m.paint(if (q == 5) b.cloth[0] else b.metal, METAL, 225 + q % 2)
            m.strip(ring(s, k + 0.16, lift), ring(s + 2.4, k + 0.16, lift)); m.strip(ring(s, k, lift), ring(s, k + 0.16, lift)); m.strip(ring(s + 2.4, k, lift), ring(s + 2.4, k + 0.16, lift)); m.paint(FIELD, PULSE, 227, glow = 1.0, shade = q / 6.0); m.strip(ring(s + 0.3, k - 0.005, lift), ring(s + 2.1, k - 0.005, lift))
            if (q < 5) for (e in intArrayOf(-1, 1)) { m.paint(b.metal, METAL, 228); m.tube(t.at(s + 1, e * r * 1.02, 4.4 + lift), t.at(s + 9.6, e * r * 1.02, 4.4 + (q + 1) * (q + 1) * 0.17), 0.7, 0.7, 6) }
        }
        val land = section(c.to); val p = 24; fun rim(k: Double, h: Double) = List(p + 1) { t.at(c.to + 2 + sin(it * TAU / p) * 11 * k, cos(it * TAU / p) * 10 * k, h) }
        land.paint(V3(0.2, 0.22, 0.32), METAL, 233); val edge = rim(1.0, 0.08); for (u in 0 until p) land.tri(t.at(c.to + 2, 0.0, 0.08), edge[u], edge[u + 1]); for ((q, k) in doubleArrayOf(0.9, 0.6, 0.3).withIndex()) { land.paint(FIELD, PULSE, 234, glow = 1.0, shade = q / 3.0); land.strip(rim(k, 0.13), rim(k - 0.1, 0.13)) }
    }

    /** Two posts and a beam [h] up, for things to hang from. */
    private fun gantry(s: Double, h: Double) {
        val m = section(s); val w = t.halfAt(s) + 1.8; val yaw = heading(s); m.paint(b.metal, METAL, 226)
        for (e in intArrayOf(-1, 1)) m.box(t.at(s, e * w, 0.0).up(h / 2 - 1), 1.5, h + 2, 1.5, yaw); val c = t.at(s, 0.0, h); m.box(c, w * 2 + 2, 1.7, 2.0, yaw); m.paint(V3(1.0, 0.82, 0.25), PLAIN, 227); for (q in -3..3) { val x = q * w / 3.6; m.box(V3(c.x + cos(yaw) * x, c.y, c.z - sin(yaw) * x), 1.1, 1.75, 2.06, yaw) }
    }

    /** Where things that drive along the road come from and go to. */
    private fun hoop(s: Double) {
        val m = section(s); val w = t.halfAt(s) + 2; val n = 12
        fun ring(at: Double, k: Double) = List(n + 1) { q -> val a = q.toDouble() / n * TAU / 2; t.at(at, cos(a) * w * k, sin(a) * 13 * k - 0.5) }
        m.paint(b.metal, METAL, 228); m.strip(ring(s - 1.2, 1.1), ring(s + 1.2, 1.1)); m.strip(ring(s - 1.2, 1.0), ring(s - 1.2, 1.1)); m.strip(ring(s + 1.2, 1.0), ring(s + 1.2, 1.1)); m.paint(if (b.lights.isNotEmpty()) b.lights[0] else b.cloth[0], PULSE, 229, glow = 1.0, shade = 0.4); m.strip(ring(s - 1.2, 1.0), ring(s + 1.2, 1.0))
    }
}
