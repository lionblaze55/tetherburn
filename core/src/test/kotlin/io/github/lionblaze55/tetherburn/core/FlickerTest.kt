/*
 * Checks that no model has two surfaces in exactly the same place. The screen can't decide which of them is in
 * front, so the picture flickers between the two as the camera moves.
 */
package io.github.lionblaze55.tetherburn.core

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Look
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.data.Species
import io.github.lionblaze55.tetherburn.core.gfx.Mesh
import io.github.lionblaze55.tetherburn.core.gfx.Paddock
import io.github.lionblaze55.tetherburn.core.gfx.cockpitMesh
import io.github.lionblaze55.tetherburn.core.gfx.engineMesh
import io.github.lionblaze55.tetherburn.core.gfx.flapMesh
import io.github.lionblaze55.tetherburn.core.gfx.pilotPieces
import io.github.lionblaze55.tetherburn.core.gfx.wingMesh
import io.github.lionblaze55.tetherburn.core.gfx.world.Scenery
import io.github.lionblaze55.tetherburn.core.gfx.world.WorldMesh
import io.github.lionblaze55.tetherburn.core.gfx.world.buildWorld
import io.github.lionblaze55.tetherburn.core.gfx.world.things
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.V3
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class FlickerTest {
    /** A triangle, and a number for how it looks. */
    private class Tri(val p: List<V3>, val look: Int) {
        val cross = (p[1] - p[0]) cross (p[2] - p[0]); val n = cross.norm(); val area = cross.length / 2
        val x0 = p.minOf { it.x }; val x1 = p.maxOf { it.x }; val y0 = p.minOf { it.y }; val y1 = p.maxOf { it.y }; val z0 = p.minOf { it.z }; val z1 = p.maxOf { it.z }
    }

    /** Leaves out what faces straight down, which nobody sees from below. */
    private fun triangles(m: WorldMesh): List<Tri> { val b = m.data; return List(m.count / 3) { t -> val o = t * 3 * WorldMesh.STRIDE
        Tri(List(3) { val a = o + it * WorldMesh.STRIDE; V3(b.getFloat(a).toDouble(), b.getFloat(a + 4).toDouble(), b.getFloat(a + 8).toDouble()) }, b.getInt(o + 16) and 0xFFFFFF) }.filter { it.n.y > -0.9 } }
    private fun triangles(f: FloatArray) = List(f.size / Mesh.STRIDE / 3) { t -> val o = t * 3 * Mesh.STRIDE; Tri(List(3) { val a = o + it * Mesh.STRIDE; V3(f[a].toDouble(), f[a + 1].toDouble(), f[a + 2].toDouble()) }, f[o + 6].toInt()) }

    /** How much of [a] is covered by [b], which lies in the same plane. */
    private fun shared(a: Tri, b: Tri): Double {
        var poly = a.p; val turn = if (a.n dot b.n > 0) 1.0 else -1.0
        for (i in 0..2) {
            val from = b.p[i]; val into = b.n cross (b.p[(i + 1) % 3] - from); val out = ArrayList<V3>()
            for (k in poly.indices) { val p = poly[k]; val q = poly[(k + 1) % poly.size]; val dp = (p - from) dot into; val dq = (q - from) dot into; if (dp >= 0) out += p; if (dp >= 0 != dq >= 0) out += p + (q - p) * (dp / (dp - dq)) }
            poly = out; if (poly.size < 3) return 0.0
        }
        var sum = V3.ZERO; for (k in 1 until poly.size - 1) sum += (poly[k] - poly[0]) cross (poly[k + 1] - poly[0]); return turn * (sum dot b.n) / 2
    }

    /** Where [all] has surfaces facing the same way, looking different and less than [gap] metres apart, with at least [least] square metres in common. */
    private fun clashes(all: List<Tri>, gap: Double, least: Double): List<Pair<Tri, Double>> {
        val l = all.filter { it.area > least }.sortedBy { it.x0 }; val out = ArrayList<Pair<Tri, Double>>()
        for (i in l.indices) { val a = l[i]; var k = i + 1; while (k < l.size && l[k].x0 < a.x1 + gap) { val b = l[k++]
            if (a.look == b.look || b.y0 > a.y1 + gap || b.y1 < a.y0 - gap || b.z0 > a.z1 + gap || b.z1 < a.z0 - gap || (a.n dot b.n) < 0.9999 || b.p.any { abs((it - a.p[0]) dot a.n) > gap }) continue
            val s = shared(a, b); if (s > least) out += a to s } }
        return out
    }
    private fun say(name: String, c: List<Pair<Tri, Double>>) = if (c.isEmpty()) null else "$name: ${c.size}, %.3f m2 in all, first at %s facing %s".format(c.sumOf { it.second }, c.maxBy { it.second }.first.p[0], c.maxBy { it.second }.first.n)

    @Test fun nothingFlickers() {
        val wrong = ArrayList<String?>(); val b = Scenery.PADDOCK
        wrong += say("podium", clashes(triangles(Paddock.podiumMesh()), 0.003, 0.001)); wrong += say("paddock", clashes(triangles(Paddock.padMesh(b)), 0.003, 0.01))
        for (c in Course.ALL.distinctBy { it.biome }) { val sc = Scenery.of(c.biome); for ((t, m) in things(sc)) wrong += say("${c.biome} $t", clashes(triangles(m), 0.003, 0.002)) }
        val builds = ArrayList<Pair<String, Build>>(); for (s in Slot.entries) for (p in s.parts) builds += "$s ${p.id}" to Build().with(s, p.id); for (k in Look.entries) for ((id, name) in k.options) builds += "$k $name" to Build().with(k, id)
        // up to 15 square centimetres is let through on pods: the grips of the steering yoke, behind the pilot's hands
        for ((n, x) in builds) { for (out in listOf(-1.0, 1.0)) wrong += say("engine $n $out", clashes(triangles(engineMesh(x, out)), 0.001, 0.0015)); val c = cockpitMesh(x); wrong += say("cockpit $n", clashes(triangles(c.body), 0.001, 0.0015)) }
        wrong += say("wing", clashes(triangles(wingMesh()), 0.001, 0.0015)); wrong += say("flap", clashes(triangles(flapMesh()), 0.001, 0.0015))
        for (s in Species.ALL) for ((h, _) in Pilot.HEADGEAR) for ((k, f) in pilotPieces(Pilot(species = s.id, headgear = h))) wrong += say("${s.id} $h $k", clashes(triangles(f), 0.0005, 0.0001))
        // buildings that run into each other can come within a millimetre by chance, which is far enough
        for (c in Course.ALL) for (back in listOf(false, true)) for ((i, m) in buildWorld(Track(c, back)).chunks.withIndex()) wrong += say("${c.id} $back $i", clashes(triangles(m), 0.0005, 0.05))
        val found = wrong.filterNotNull(); assertTrue(found.joinToString("\n", "\n"), found.isEmpty())
    }
}
