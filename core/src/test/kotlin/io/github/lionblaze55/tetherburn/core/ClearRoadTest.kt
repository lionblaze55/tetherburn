/*
 * Checks that every course is fit to race on, both ways round: no scenery sticks into the road, and nothing on
 * the road is on top of anything else or round a tight bend.
 */
package io.github.lionblaze55.tetherburn.core

import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.race.LESSONS
import io.github.lionblaze55.tetherburn.core.data.Feature
import io.github.lionblaze55.tetherburn.core.gfx.world.WorldMesh
import io.github.lionblaze55.tetherburn.core.gfx.world.buildWorld
import io.github.lionblaze55.tetherburn.core.sim.Obstacle
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.V3
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.floor

class ClearRoadTest {
    private val ways = Course.ALL.flatMap { listOf(Track(it), Track(it, true)) } + LESSONS.filter { it.practice }.map { Track(it.course) }
    private fun check(wrong: List<String>) = assertTrue(wrong.joinToString("\n", "\n"), wrong.isEmpty())

    /** Whether something is meant to be over or on the road around [s]: fins, tunnels, mass drivers, repulsors and portals. */
    private fun built(t: Track, s: Double): Boolean {
        fun near(a: Double, b: Double) = t.ahead(s, a) > -12 && t.ahead(s, b) < 12
        return t.islands.any { near(it.from, it.to) } || t.tunnels.any { near(it.from, it.to) } || t.launchers.any { near(it.s - 40, it.s + 12) } || t.caps.any { near(it.s, it.s) } ||
            t.roamers.any { near(it.from, it.from + it.range) } || t.loops.any { near(it.from - 60, it.to + 60) } || near(0.0, 8.0)
    }

    /** Looks at every corner of everything beside the road, up to 5 metres above it. A few may graze the edge. */
    @Test fun sceneryStaysOffTheRoad() = check(ways.mapNotNull { t ->
        val grid = HashMap<Long, ArrayList<Int>>(); fun square(x: Double, z: Double, dx: Int = 0, dz: Int = 0) = (floor(x / 24).toLong() + dx) * 100003 + floor(z / 24).toLong() + dz
        val at = List(t.count) { t.at(it * Track.STEP, 0.0, 0.0) }; at.forEachIndexed { i, p -> grid.getOrPut(square(p.x, p.z)) { ArrayList() } += i }
        val inside = HashMap<Int, Int>()
        for (c in buildWorld(t).chunks) { val b = c.data; for (v in 0 until c.count) {
            val o = v * WorldMesh.STRIDE; val p = V3(b.getFloat(o).toDouble(), b.getFloat(o + 4).toDouble(), b.getFloat(o + 8).toDouble())
            for (dx in -1..1) for (dz in -1..1) for (i in grid[square(p.x, p.z, dx, dz)].orEmpty()) {
                val s = i * Track.STEP; val f = t.frame(s); val r = p - at[i]; if (abs(r dot f.t) > 1.1) continue
                val d = r dot f.n; val h = (r dot f.u) - t.steep(s) * d * d; if (abs(d) < t.halfAt(s) - 1.2 && h > 0.6 && h < 5.0 && !built(t, s)) inside.merge((s / 50).toInt() * 50, 1, Int::plus)
            }
        } }
        inside.filterValues { it > 6 }.takeIf { it.isNotEmpty() }?.let { "${t.name}: corners in the road from " + it.entries.joinToString { (s, n) -> "$s m ($n)" } }
    })

    @Test fun setPiecesHaveRoom() = check(ways.flatMap { t ->
        val wrong = ArrayList<String>(); fun near(a: Double, b: Double) = abs(t.ahead(a, b))
        t.features.zipWithNext { a, b -> val room = b.s - a.s - (a.length + b.length) / 2; if (room < 15) wrong += "${a.type} and ${b.type} are %.0f m apart".format(room) }
        for (o in t.obstacles + t.pads + t.crates + t.boxes) if (listOf(-6.0, 0.0, 6.0).any { t.gapAt(o.s + it) != null }) wrong += "${o.javaClass.simpleName} by a gap at %.0f".format(o.s)
        for (o in t.obstacles + t.crates) for (p in t.pads) if (near(o.s, p.s) < 9 && abs(o.d - p.d) < 6 && (o !is Obstacle || o.swing == 0.0)) wrong += "${o.javaClass.simpleName} on a pad at %.0f".format(o.s)
        for (a in t.obstacles) for (b in t.obstacles) if (a.id < b.id && a.kind != b.kind && near(a.s, b.s) < 25) wrong += "${a.kind} by ${b.kind} at %.0f".format(a.s)
        for (f in t.features) if (f.type != Feature.SLOT && f.type != Feature.TUNNEL && f.type != Feature.LOOP) (-4..4).maxOf { abs(t.bendAt(f.s + it * f.length / 9)) }.let { if (it > 1.0 / 70) wrong += "${f.type} at %.0f is round a bend of %.0f m".format(f.s, 1 / it) }
        for (i in 0 until t.count) if (abs(t.py[(i + 1) % t.count] - t.py[i]) > 1.7 && t.jumps.none { near(it.s, i * Track.STEP) < 8 }) wrong += "a step at ${i * 2}"
        wrong.map { "${t.name}: $it" }
    })
}
