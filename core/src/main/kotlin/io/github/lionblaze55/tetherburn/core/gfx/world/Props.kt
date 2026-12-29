/*
 * Things that stand beside the road, and the loose things on it. Each prop is drawn at a point on the
 * ground at some scale, with random numbers so no two are alike.
 */
package io.github.lionblaze55.tetherburn.core.gfx.world

import io.github.lionblaze55.tetherburn.core.gfx.world.Surface.CLOTH
import io.github.lionblaze55.tetherburn.core.gfx.world.Surface.CRYSTAL
import io.github.lionblaze55.tetherburn.core.gfx.world.Surface.GROUND
import io.github.lionblaze55.tetherburn.core.gfx.world.Surface.LAVA
import io.github.lionblaze55.tetherburn.core.gfx.world.Surface.LEAF
import io.github.lionblaze55.tetherburn.core.gfx.world.Surface.METAL
import io.github.lionblaze55.tetherburn.core.gfx.world.Surface.PLAIN
import io.github.lionblaze55.tetherburn.core.gfx.world.Surface.ROCK
import io.github.lionblaze55.tetherburn.core.gfx.world.Surface.WINDOWS
import io.github.lionblaze55.tetherburn.core.util.Rng
import io.github.lionblaze55.tetherburn.core.util.TAU
import io.github.lionblaze55.tetherburn.core.util.V3
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class Prop {
    STACK, HOODOO, SPIRE, MONOLITH, SALTPILE, SKELETON, FLAGS, SHARD, GEM, PINE, TREE, BUSH, MUSHROOM, MANGROVE, HUT, LAVAFALL, ISLE, BALLOON,
    RUIN, CONTAINERS, JUNK, PIPE, CRANE, TOWER, SIGN, STANDS
}

/** Draws [kind] at [p], [k] times its usual size. */
fun WorldMesh.prop(kind: Prop, p: V3, k: Double, r: Rng, b: Scenery) {
    fun at(x: Double, y: Double, z: Double) = V3(p.x + x, p.y + y, p.z + z)
    when (kind) {
        Prop.STACK -> {
            var y = -1.0
            for (q in 0 until r.int(2, 4)) {
                val h = r.range(3.0, 6.0) * k; val w = r.range(2.6, 4.6) * k * (1 - q * 0.16); part(if (q % 2 == 1) b.wall2 else b.wall, ROCK)
                column(at(r.range(-1.0, 1.0) * k * 0.6, y, r.range(-1.0, 1.0) * k * 0.6), 0.0 to w, h * 0.85 to w * 0.96, h to w * 0.8, n = 6, rng = r, jag = 0.22, yaw = r.next() * 3); y += h * 0.92
            }
        }
        Prop.HOODOO -> {
            val h = r.range(9.0, 17.0) * k; val w = r.range(1.5, 2.4) * k
            part(b.wall, ROCK); column(at(0.0, -1.0, 0.0), 0.0 to w * 1.7, h * 0.2 to w, h * 0.7 to w * 0.7, h * 0.78 to w * 1.1, n = 7, rng = r, jag = 0.2)
            part(b.wall2, ROCK); column(at(0.2, h * 0.77 - 1, 0.0), 0.0 to w * 1.6, h * 0.1 to w * 1.9, h * 0.2 to w * 1.1, n = 7, rng = r, jag = 0.2)
        }
        Prop.SPIRE -> for (q in 0 until 3) {
            val h = r.range(8.0, 22.0) * k * (if (q > 0) 0.55 else 1.0); val w = r.range(1.8, 3.0) * k; val x = if (q > 0) r.range(-4.0, 4.0) * k else 0.0; val z = if (q > 0) r.range(-4.0, 4.0) * k else 0.0
            part(if (q % 2 == 1) b.wall2 else b.wall, ROCK); column(at(x, -1.5, z), 0.0 to w * 1.4, h * 0.35 to w, h * 0.8 to w * 0.45, h to 0.12, n = 5, rng = r, jag = 0.25, yaw = r.next() * 3, leanX = r.range(-0.12, 0.12), leanZ = r.range(-0.12, 0.12))
        }
        Prop.MONOLITH -> {
            val h = r.range(16.0, 34.0) * k; val w = r.range(3.0, 5.0) * k; part(b.wall, ROCK); box(at(0.0, h / 2 - 2, 0.0), w * 1.6, h, w * 0.8, r.next() * 3, r.range(-0.1, 0.1))
            part(b.wall2); box(at(0.0, h * 0.7, 0.0), w * 1.7, h * 0.05, w * 0.9)
        }
        Prop.SALTPILE -> { part(b.cap, GROUND); column(at(0.0, -0.5, 0.0), 0.0 to 4 * k, 2.2 * k to 1.8 * k, 3.2 * k to 0.2, n = 8, rng = r, jag = 0.15) }
        Prop.SKELETON -> {
            val a = r.next() * 3; val ca = cos(a); val sa = sin(a); fun turned(x: Double, y: Double, z: Double) = at(x * ca + z * sa, y, -x * sa + z * ca)
            part(V3(1.0, 0.95, 0.84))
            for (q in 0 until 6) {
                val s = (1 - abs(q - 2.5) * 0.18) * k; val z = (q - 2.5) * 2 * k
                for (d in intArrayOf(-1, 1)) { var last = turned(0.0, 4.4 * s, z); for (t in 1..4) { val u = t / 4.0 * 2.3; val next = turned(d * sin(u) * 3 * s, 1.6 * s + cos(u) * 2.8 * s, z); tube(last, next, 0.3 * k * (1.1 - t * 0.17), 0.3 * k * (1 - t * 0.17), 5); last = next } }
            }
            tube(turned(0.0, 4 * k, -6 * k), turned(0.0, 4 * k, 6 * k), 0.4 * k, 0.3 * k)
        }
        Prop.FLAGS -> for (q in 0 until 3) {
            val x = q * 2.6 - 2.6; val h = r.range(7.0, 10.0); part(b.metal); tube(at(x, -1.0, 0.0), at(x, h, 0.0), 0.13, 0.1, 5)
            part(b.cloth[q % b.cloth.size], CLOTH); quad(at(x, h, 0.0), at(x, h - 3.4, 0.0), at(x + 0.4, h - 3, 2.1), at(x + 0.3, h - 0.6, 2.3))
        }
        Prop.SHARD -> for (q in 0 until r.int(2, 4)) {
            val h = r.range(6.0, 17.0) * k * (if (q > 0) 0.6 else 1.0); val w = r.range(1.2, 2.4) * k; part(if (q % 2 == 1) b.cap else b.wall2, CRYSTAL)
            column(at((if (q > 0) r.range(-3.0, 3.0) else 0.0) * k, -1.0, (if (q > 0) r.range(-3.0, 3.0) else 0.0) * k), 0.0 to w * 0.8, h * 0.7 to w, h to 0.1, n = 5, rng = r, jag = 0.15, yaw = r.next() * 3, leanX = r.range(-0.28, 0.28), leanZ = r.range(-0.28, 0.28))
        }
        Prop.GEM -> {
            val c = r.pick(b.gem)
            for (q in 0 until r.int(3, 5)) {
                val h = r.range(5.0, 15.0) * k * (if (q > 0) 0.55 else 1.0); val w = r.range(0.9, 2.0) * k; part(c, CRYSTAL, glow = 0.32)
                column(at((if (q > 0) r.range(-3.0, 3.0) else 0.0) * k, -1.0, (if (q > 0) r.range(-3.0, 3.0) else 0.0) * k), 0.0 to w * 0.75, h * 0.72 to w, h to 0.05, n = 6, rng = r, jag = 0.06, yaw = r.next() * 3, leanX = r.range(-0.4, 0.4), leanZ = r.range(-0.4, 0.4))
            }
        }
        Prop.PINE -> {
            val h = r.range(8.0, 14.0) * k; part(V3(0.42, 0.3, 0.38)); tube(at(0.0, -1.0, 0.0), at(0.0, h * 0.4, 0.0), 0.4 * k, 0.3 * k, 5)
            for (q in 0 until 3) { part(if (q % 2 == 1) V3(0.25, 0.5, 0.62) else V3(0.3, 0.6, 0.68)); column(at(0.0, h * (0.2 + q * 0.24), 0.0), 0.0 to (2.9 - q * 0.75) * k, h * 0.36 to 0.1, n = 7, rng = r, jag = 0.1) }
        }
        Prop.TREE -> {
            val h = r.range(8.0, 16.0) * k; val leanX = r.range(-0.12, 0.12); val leanZ = r.range(-0.12, 0.12); val top = at(leanX * h, h, leanZ * h)
            part(V3(0.5, 0.32, 0.3)); tube(at(0.0, -1.5, 0.0), top, 0.75 * k, 0.4 * k)
            val c = if (r.next() < 0.18) b.leaf[3] else r.pick(b.leaf.take(3)); val n = r.int(3, 4); id++
            for (q in 0 until n) {
                paint(c, LEAF); val a = q.toDouble() / n * TAU + r.next(); val out = if (q > 0) 2.6 * k else 0.0
                blob(V3(top.x + cos(a) * out, top.y + (if (q > 0) -0.8 else 1.2) * k, top.z + sin(a) * out), r.range(2.8, 3.9) * k, r.range(1.9, 2.7) * k, r.range(2.8, 3.9) * k, 8, 5)
            }
        }
        Prop.BUSH -> { id++; for (q in 0 until 3) { paint(r.pick(b.leaf), LEAF); blob(at(r.range(-1.8, 1.8) * k, 0.5 * k, r.range(-1.8, 1.8) * k), r.range(1.2, 2.0) * k, r.range(1.0, 1.7) * k, r.range(1.2, 2.0) * k, 7, 4) } }
        Prop.MUSHROOM -> {
            val h = r.range(5.0, 12.0) * k; part(V3(0.98, 0.9, 0.78)); tube(at(0.0, -1.0, 0.0), at(0.0, h, 0.0), 0.8 * k, 0.5 * k, 7)
            part(r.pick(listOf(V3(0.93, 0.36, 0.45), V3(1.0, 0.62, 0.25), V3(0.55, 0.75, 0.9)))); column(at(0.0, h - 0.4, 0.0), 0.0 to 3.4 * k, 0.8 * k to 3.2 * k, 1.7 * k to 2.2 * k, 2.2 * k to 0.6 * k, n = 10)
            part(V3(1.0, 0.96, 0.86)); for (q in 0 until 5) { val a = q * 1.26; blob(at(cos(a) * 2.3 * k, h + 0.95 * k, sin(a) * 2.3 * k), 0.5 * k, 0.35 * k, 0.5 * k, 6, 3) }
        }
        Prop.MANGROVE -> {
            val h = r.range(8.0, 15.0) * k; part(V3(0.45, 0.33, 0.3)); val top = at(r.range(-1.5, 1.5), h, r.range(-1.5, 1.5)); val mid = at(0.0, h * 0.35, 0.0)
            for (q in 0 until 4) { val a = q * 1.57 + r.next(); tube(at(cos(a) * 2.8 * k, -4.0, sin(a) * 2.8 * k), mid, 0.32 * k, 0.4 * k, 5) }
            tube(mid, top, 0.6 * k, 0.3 * k); val leaf = r.pick(b.leaf); id++
            for (q in 0 until 4) { val a = q * 1.57; paint(leaf, LEAF); blob(V3(top.x + cos(a) * 3 * k, top.y - 0.4 * k * (q % 2), top.z + sin(a) * 3 * k), 3.6 * k, 1.5 * k, 3.6 * k, 8, 4) }
            part(leaf * 0.86); for (q in 0 until 5) { val a = q * 1.3; val x = top.x + cos(a) * 4.6 * k; val z = top.z + sin(a) * 4.6 * k; tube(V3(x, top.y, z), V3(x, top.y - r.range(2.0, 5.0) * k, z), 0.14, 0.04, 4) }
        }
        Prop.HUT -> {
            val y = 3.4; part(V3(0.55, 0.42, 0.32)); for (x in intArrayOf(-1, 1)) for (z in intArrayOf(-1, 1)) tube(at(x * 2.4, -4.0, z * 2.4), at(x * 2.2, y, z * 2.2), 0.22, 0.2, 5)
            box(at(0.0, y, 0.0), 6.0, 0.3, 6.0); part(V3(0.86, 0.66, 0.42), METAL); box(at(0.0, y + 1.7, 0.0), 4.4, 3.2, 4.4); part(V3(1.0, 0.82, 0.4), glow = 0.9); box(at(0.0, y + 1.7, 0.0), 1.2, 1.2, 4.5)
            part(b.cloth[0]); column(at(0.0, y + 3.2, 0.0), 0.0 to 4.0, 2.6 to 0.2, n = 4, yaw = 0.78)
        }
        Prop.LAVAFALL -> {
            part(b.wall, ROCK); column(at(0.0, -6.0, 0.0), 0.0 to 7 * k, 14 * k to 5 * k, 20 * k to 3.4 * k, n = 7, rng = r, jag = 0.2)
            part(V3(1.0, 0.55, 0.14), LAVA, glow = 1.0); column(at(0.0, 13.4 * k, 0.0), 0.0 to 3.5 * k, 1.0 to 2.9 * k, n = 7, rng = r, jag = 0.1)
            quad(at(-1.4 * k, 14 * k, 4 * k), at(1.4 * k, 14 * k, 4 * k), at(2 * k, -5.0, 7.4 * k), at(-2 * k, -5.0, 7.4 * k))
        }
        Prop.ISLE -> {
            val w = r.range(7.0, 16.0) * k; val h = w * r.range(1.1, 1.7); val y = r.range(-22.0, 14.0); part(b.wall, ROCK); column(at(0.0, y - h, 0.0), 0.0 to 0.4, h * 0.4 to w * 0.45, h * 0.85 to w * 0.95, h to w, n = 8, rng = r, jag = 0.2)
            part(b.ground, GROUND); column(at(0.0, y - 0.3, 0.0), 0.0 to w * 1.04, 1.1 to w * 0.98, n = 8, rng = r, jag = 0.08)
            for (q in 0 until r.int(1, 3)) prop(Prop.TREE, at(r.range(-0.5, 0.5) * w, y + 0.8, r.range(-0.5, 0.5) * w), k * 0.75, r, b)
        }
        Prop.BALLOON -> {
            val y = r.range(8.0, 30.0); part(r.pick(listOf(V3(1.0, 0.36, 0.36), V3(1.0, 0.62, 0.15), V3(0.2, 0.72, 0.72))), CLOTH); blob(at(0.0, y, 0.0), 5 * k, 6 * k, 5 * k, 12, 8)
            part(V3(0.6, 0.42, 0.3)); box(at(0.0, y - 9 * k, 0.0), 1.8 * k, 1.4 * k, 1.8 * k); for (a in intArrayOf(-1, 1)) tube(at(a * 0.8 * k, y - 8.4 * k, 0.0), at(a * 2.6 * k, y - 4.6 * k, 0.0), 0.06, 0.06, 4)
        }
        Prop.RUIN -> {
            val a = r.next() * 3; id++
            for (q in 0 until 3) { part(if (q % 2 == 1) b.wall2 else b.wall, METAL); val h = r.range(4.0, 12.0) * k; val x = (q - 1) * 4.4 * k; box(at(cos(a) * x, h / 2 - 1.5, -sin(a) * x), 2 * k, h, 2 * k, a, r.range(-0.12, 0.12)) }
            part(b.cap, METAL); box(at(0.0, 6 * k, 0.0), 11 * k, 1.5 * k, 2.3 * k, a, 0.14)
        }
        Prop.CONTAINERS -> {
            val a = r.next() * 0.6 - 0.3; val n = r.int(2, 4)
            for (q in 0 until n) { part(r.pick(CONTAINERS), METAL); box(at(r.range(-0.8, 0.8), 1.6 * k + q * 3.3 * k, 0.0), 9 * k, 3.2 * k, 3.6 * k, a + r.range(-0.12, 0.12)) }
            if (r.next() < 0.5) { part(r.pick(CONTAINERS), METAL); box(at(1.0, 1.6 * k, 4.4 * k), 9 * k, 3.2 * k, 3.6 * k, a + 0.3) }
        }
        Prop.JUNK -> for (q in 0 until 6) {
            part(r.pick(JUNK), METAL)
            box(at(r.range(-3.4, 3.4) * k, r.range(0.0, 3.6) * k, r.range(-3.4, 3.4) * k), r.range(1.5, 4.4) * k, r.range(1.0, 2.4) * k, r.range(1.5, 4.0) * k, r.next() * 3, r.range(-0.5, 0.5))
        }
        Prop.PIPE -> {
            part(b.metal, METAL); val a = r.next() * 3; val x = cos(a) * 7 * k; val z = sin(a) * 7 * k
            for (q in 0 until 3) { val y = 1.2 + if (q > 1) 2.2 else 0.0; val o = q * 2.4 - if (q > 1) 3.6 else 0.0; tube(at(-x, y, -z + o), at(x, y, z + o), 1.2, 1.2, 8) }
        }
        Prop.CRANE -> {
            val h = 30 * k; val a = r.next() * 6; val c = cos(a); val s = sin(a); part(b.cap, METAL); box(at(0.0, h / 2 - 1, 0.0), 2.2, h, 2.2); box(at(c * 7, h, -s * 7), 26.0, 1.8, 1.8, a)
            part(V3(0.24, 0.2, 0.26)); box(at(-c * 5, h - 1.5, s * 5), 4.0, 3.0, 3.0, a); tube(at(c * 17, h, -s * 17), at(c * 17, h - 12, -s * 17), 0.12, 0.12, 4)
            part(V3(0.78, 0.36, 0.2), METAL); box(at(c * 17, h - 13.4, -s * 17), 5.0, 2.6, 2.8, a)
        }
        Prop.TOWER -> {
            val w = r.range(10.0, 17.0) * k; val d = r.range(10.0, 17.0) * k; val h = r.range(40.0, 120.0) * k; val a = r.next() * 0.5 - 0.25
            part(r.pick(listOf(b.wall, b.wall2, b.metal)), WINDOWS, shade = r.next()); box(at(0.0, -60 + (h + 60) / 2, 0.0), w, h + 60, d, a); part(b.cap); box(at(0.0, h + 0.6, 0.0), w * 1.06, 1.2, d * 1.06, a)
            part(r.pick(b.lights), glow = 1.0); if (r.next() < 0.6) box(at(0.0, h * r.range(0.3, 0.9), 0.0), w * 1.03, 0.9, d * 1.03, a); tube(at(0.0, h, 0.0), at(0.0, h + 12 * k, 0.0), 0.25, 0.05, 4)
        }
        Prop.SIGN -> {
            val h = r.range(9.0, 16.0); val a = r.next() * 0.8 - 0.4; part(b.metal, METAL); tube(at(0.0, -20.0, 0.0), at(0.0, h, 0.0), 0.5, 0.4); part(V3(0.06, 0.08, 0.2)); box(at(0.0, h, 0.0), 8.0, 5.0, 0.6, a)
            part(r.pick(b.lights), glow = 1.0); box(at(0.0, h + 1.1, 0.0), 6.4, 0.7, 0.8, a); box(at(0.0, h - 0.2, 0.0), 6.4, 0.7, 0.8, a); box(at(-1.4 * cos(a), h - 1.5, 1.4 * sin(a)), 3.4, 0.7, 0.8, a)
        }
        Prop.STANDS -> grandstand(p, r, b, 0.0)
    }
}

/** Six steps of seats full of people, under an awning, facing the way [yaw] turns it. */
fun WorldMesh.grandstand(p: V3, r: Rng, b: Scenery, yaw: Double) {
    val c = cos(yaw); val s = sin(yaw); fun at(x: Double, y: Double, z: Double) = V3(p.x + x * c + z * s, p.y + y, p.z - x * s + z * c)
    for (q in 0 until 6) {
        part(if (q % 2 == 1) V3(0.93, 0.86, 0.8) else V3(0.84, 0.76, 0.74)); box(at(q * 2.1, q * 1.5 + 0.4, 0.0), 2.2, 1.6 + q * 0.01, 26.0, yaw)
        for (u in 0 until 13) { if (r.next() < 0.18) continue; paint(r.pick(CROWD), PLAIN, (u * 17 + q * 31) and 255); box(at(q * 2.1, q * 1.5 + 1.9 + r.next() * 0.25, -12.0 + u * 2), 0.75, 1.4, 0.85, yaw) }
    }
    part(b.cloth[0], CLOTH); quad(at(13.0, 16.0, -13.5), at(13.0, 16.0, 13.5), at(-1.0, 13.5, 13.5), at(-1.0, 13.5, -13.5))
    part(b.metal); for (z in doubleArrayOf(-13.0, 0.0, 13.0)) { tube(at(13.0, -2.0, z), at(13.0, 16.0, z), 0.35, 0.3); tube(at(13.0, 10.0, z), at(1.0, 13.8, z), 0.2, 0.2, 5) }
}

private val CROWD = listOf(V3(0.98, 0.35, 0.33), V3(1.0, 0.82, 0.25), V3(0.2, 0.75, 0.72), V3(0.98, 0.95, 0.9), V3(0.35, 0.32, 0.62))
private val CONTAINERS = listOf(V3(0.78, 0.36, 0.2), V3(0.25, 0.55, 0.58), V3(0.88, 0.7, 0.24), V3(0.55, 0.33, 0.3), V3(0.36, 0.42, 0.62))
private val JUNK = listOf(V3(0.7, 0.38, 0.24), V3(0.4, 0.42, 0.5), V3(0.85, 0.68, 0.28), V3(0.3, 0.5, 0.52))

/** Things on the road that move or break. They are drawn one at a time, each where it is now. */
enum class Thing { ROCK_0, ROCK_1, ROCK_2, PILLAR, MOVER, CRATE, CELL, VENT, /** Item boxes, plain and gold. */ BOX, GOLD_BOX, MINE, /** The paddock's own scenery. */ PADDOCK, PODIUM }

/** An item box: a glowing drum between two [caps]. Few parts, so it still reads from far off. */
private fun WorldMesh.box(caps: V3, light: V3) {
    paint(light, PLAIN, 106, glow = 1.0); column(V3(0.0, -0.6, 0.0), 0.0 to 0.8, 1.2 to 0.8, n = 8)
    paint(caps, PLAIN, 107, glow = 0.35); for (y in doubleArrayOf(-1.05, 0.4)) column(V3(0.0, y, 0.0), 0.0 to 0.86, 0.16 to 1.0, 0.5 to 1.0, 0.65 to 0.86, n = 8)
}

/** Every loose thing, in the colours of [b]. */
fun things(b: Scenery): Map<Thing, WorldMesh> {
    fun make(build: WorldMesh.() -> Unit) = WorldMesh().apply(build)
    fun up(y: Double) = V3(0.0, y, 0.0)
    val rocks = listOf(Thing.ROCK_0, Thing.ROCK_1, Thing.ROCK_2).withIndex().associate { (q, name) ->
        name to make {
            val r = Rng(11 + q * 7)
            if (b.floating) { paint(b.cloth[0], PLAIN, 91); column(up(-0.4), 0.0 to 1.0, 0.5 to 0.95, 1.5 to 0.55, n = 6); paint(b.curb[0], PLAIN, 92); column(up(0.25), 0.0 to 0.97, 0.35 to 0.86, n = 6) }
            else { paint(if (b.scrap) b.metal else b.wall, ROCK, 90 + q); rock(up(0.45), 1.0, r, 1.05); paint(b.wall2, ROCK, 94); rock(V3(0.75, 0.1, 0.4), 0.45, r, 0.9) }
        }
    }
    return rocks + mapOf(
        Thing.PILLAR to make {
            val r = Rng(5); val metal = b.builtUp; paint(if (metal) b.metal else b.wall, if (metal) METAL else ROCK, 95)
            column(up(-0.02), 0.0 to 1.25, 0.08 to 1.0, 0.5 to 0.86, 0.92 to 1.02, 1.0 to 0.9, n = 7, rng = if (metal) null else r, jag = 0.14)
            paint(if (metal) b.cloth[0] else b.cap, if (metal) PLAIN else GROUND, 96); column(up(0.985), 0.0 to 1.1, 0.03 to 0.9, n = 7)
        },
        Thing.MOVER to make {
            paint(b.cloth[0], PLAIN, 97); blob(up(1.0), 1.0, 1.0, 1.0, 12, 8); paint(b.ink, PLAIN, 98)
            for (q in 0 until 8) for (e in doubleArrayOf(-0.6, 0.0, 0.6)) { val a = q / 8.0 * TAU; val d = V3(cos(a + e) * cos(e), sin(e), sin(a + e) * cos(e)); tube(up(1.0).mad(d, 0.9), up(1.0).mad(d, 1.4), 0.16, 0.01, 5) }
            paint(V3(1.0, 1.0, 0.9), PLAIN, 99, glow = 1.0); blob(V3(0.0, 1.0, 0.82), 0.32, 0.32, 0.3, 8, 5)
        },
        Thing.CRATE to make {
            paint(V3(0.98, 0.72, 0.3), PLAIN, 100); box(up(0.9), 1.7, 1.7, 1.7); paint(V3(0.55, 0.3, 0.2), PLAIN, 101); for (y in doubleArrayOf(0.12, 1.68)) box(up(y), 1.86, 0.24, 1.86)
            for (x in intArrayOf(-1, 1)) for (z in intArrayOf(-1, 1)) box(V3(x * 0.82, 0.9, z * 0.82), 0.24, 1.8, 0.24)
        },
        Thing.CELL to make {
            paint(V3(1.0, 0.86, 0.2), CRYSTAL, 102, glow = 0.8); column(up(-0.95), 0.0 to 0.05, 0.95 to 0.72, 1.9 to 0.05, n = 6)
            paint(V3(1.0, 1.0, 0.92), PLAIN, 103, glow = 1.0); column(up(-0.45), 0.0 to 0.04, 0.45 to 0.76, 0.9 to 0.04, n = 6, yaw = 0.52)
        },
        Thing.BOX to make { box(V3(0.16, 0.86, 0.82), V3(0.92, 1.0, 0.96)) }, Thing.GOLD_BOX to make { box(V3(1.0, 0.7, 0.1), V3(1.0, 0.97, 0.75)) },
        Thing.MINE to make {
            paint(V3(0.26, 0.2, 0.34), METAL, 110); column(up(0.0), 0.0 to 1.0, 0.3 to 1.0, 0.55 to 0.6, n = 8); paint(V3(1.0, 0.8, 0.2), PLAIN, 111); column(up(0.16), 0.0 to 1.06, 0.12 to 1.06, n = 8)
            for (q in 0 until 8) { val a = q / 8.0 * TAU; val d = V3(cos(a), 0.35, sin(a)); paint(V3(0.85, 0.85, 0.92), METAL, 112); tube(up(0.2).mad(d, 0.85), up(0.2).mad(d, 1.45), 0.13, 0.01, 5) }
            paint(V3(1.0, 0.25, 0.25), PLAIN, 113, glow = 1.0); blob(up(0.6), 0.36, 0.34, 0.36, 8, 5)
        },
        Thing.VENT to make {
            val hot = b.liquid?.kind == Liquid.Kind.LAVA; paint(b.wall, ROCK, 104); column(up(-0.2), 0.0 to 1.25, 0.45 to 0.85, n = 8)
            paint(if (hot) V3(1.0, 0.55, 0.15) else b.ink, PLAIN, 105, glow = if (hot) 1.0 else 0.0); column(up(0.2), 0.0 to 0.62, 0.08 to 0.6, n = 8)
        },
    )
}
