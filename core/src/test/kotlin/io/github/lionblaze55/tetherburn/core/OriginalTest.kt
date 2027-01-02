/*
 * Checks that the game still is the Tetherburn it was ported from. The files in test/resources/original
 * were written by the old JavaScript version: its random numbers, courses, pods and whole races.
 */
package io.github.lionblaze55.tetherburn.core

import io.github.lionblaze55.tetherburn.core.data.Biome
import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.data.Rivals
import io.github.lionblaze55.tetherburn.core.gfx.Mesh
import io.github.lionblaze55.tetherburn.core.gfx.cockpitMesh
import io.github.lionblaze55.tetherburn.core.gfx.engineMesh
import io.github.lionblaze55.tetherburn.core.gfx.flapMesh
import io.github.lionblaze55.tetherburn.core.gfx.wingMesh
import io.github.lionblaze55.tetherburn.core.gfx.world.Scenery
import io.github.lionblaze55.tetherburn.core.gfx.world.Thing
import io.github.lionblaze55.tetherburn.core.gfx.world.WorldMesh
import io.github.lionblaze55.tetherburn.core.gfx.world.things
import io.github.lionblaze55.tetherburn.core.save.buildFrom
import io.github.lionblaze55.tetherburn.core.save.int
import io.github.lionblaze55.tetherburn.core.save.list
import io.github.lionblaze55.tetherburn.core.save.num
import io.github.lionblaze55.tetherburn.core.save.obj
import io.github.lionblaze55.tetherburn.core.save.pilotFrom
import io.github.lionblaze55.tetherburn.core.save.text
import io.github.lionblaze55.tetherburn.core.save.toJson
import io.github.lionblaze55.tetherburn.core.sim.Obstacle
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.Rng
import io.github.lionblaze55.tetherburn.core.util.fractalNoise
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Test

class OriginalTest {
    private fun read(name: String) = Json.parseToJsonElement(javaClass.getResource("/original/$name")!!.readText())
    private val world by lazy { read("world.json").obj!! }
    private val JsonElement.nums get() = list.map { it.num!! }

    @Test fun randomNumbersMatch() {
        val g = Rng(77); for (x in world["rng"]!!.nums) assertEquals(x, g.next(), 0.0)
        val noise = world["noise"]!!.nums
        assertEquals(noise[0], fractalNoise(1.3, 2.7, 4), 1e-12); assertEquals(noise[1], fractalNoise(-4.2, 9.9, 4), 1e-12); assertEquals(noise[2], fractalNoise(120.5, -33.3, 4), 1e-12)
    }

    @Test fun coursesMatch() {
        for (w in world["tracks"].list) {
            val o = w.obj!!; val t = Track(OriginalCourses.of(o["id"].text), o["rev"].toString() == "true", tidy = false); val name = t.name
            assertEquals(name, o["count"].int, t.count)
            o["at"].list.forEachIndexed { q, a ->
                val i = q * 97; val mine = listOf(t.px[i], t.py[i], t.pz[i], t.nx[i], t.ny[i], t.uy[i], t.bend[i], t.half[i], t.line[i], t.ty[i])
                a.nums.forEachIndexed { k, v -> assertEquals("$name sample $i value $k", v, mine[k].toDouble(), 2e-4) }
            }
            fun same(key: String, mine: List<List<Double>>) { val theirs = o[key].list; assertEquals("$name $key", theirs.size, mine.size); theirs.forEachIndexed { i, a -> a.nums.forEachIndexed { k, v -> assertEquals("$name $key $i", v, mine[i][k], 2e-3) } } }
            same("obstacles", t.obstacles.map { listOf(it.s, it.d, it.r, it.h) }); same("pads", t.pads.map { listOf(it.s, it.d, if (it.boost) 1.0 else 0.0) })
            same("cells", t.cells.map { listOf(it.s, it.d, it.h) }); same("crates", t.crates.map { listOf(it.s, it.d) })
            check(t.obstacles.filter { it.kind == Obstacle.Kind.MOVER }.all { it.swing > 0 })
        }
    }

    /** Engines are picked another way now, and tuning is gone. Everything else about a rival is as it was. */
    @Test fun rivalsMatch() {
        for (w in world["builds"].list) {
            val o = w.obj!!; val seed = o["seed"].int!!; val g = Rng(seed); val theirs = buildFrom(o["build"])
            val b = Rivals.build(g, o["tier"].int!!, theirs.name); val p = Rivals.pilot(g, "x")
            assertEquals("$seed", theirs.with(Slot.ENGINE, b[Slot.ENGINE]).toJson(), b.toJson()); assertEquals(p, pilotFrom(o["pilot"]))
        }
    }

    /** One number for each kind of value in a mesh. Any vertex that moves changes them. */
    private fun fingerprint(a: FloatArray): List<Double> {
        val s = DoubleArray(Mesh.STRIDE); for (i in a.indices) s[i % Mesh.STRIDE] += a[i].toDouble() * ((i / Mesh.STRIDE * 31 + 7) % 97)
        return listOf(a.size.toDouble() / Mesh.STRIDE) + s.toList()
    }
    private fun sameMesh(what: String, theirs: JsonElement?, mine: FloatArray) {
        val m = fingerprint(mine); val t = theirs!!.nums; assertEquals("$what vertices", t[0], m[0], 0.0)
        for (i in 1 until t.size) assertEquals("$what value $i", t[i], m[i], 0.05 + mine.size * 2e-6)
    }

    @Test fun podsMatch() {
        val models = read("models.json").obj!!
        sameMesh("wing", models["wing"], wingMesh()); sameMesh("flap", models["flap"], flapMesh())
        models["builds"].list.forEachIndexed { i, w ->
            val o = w.obj!!; val b = buildFrom(o["build"]); val c = cockpitMesh(b)
            if (b[Slot.ENGINE] != "blade") { // which has been redrawn since
                sameMesh("pod $i left", o["left"], engineMesh(b, -1.0)); sameMesh("pod $i right", o["right"], engineMesh(b, 1.0))
            }
            sameMesh("pod $i body", o["body"], c.body); sameMesh("pod $i glass", o["glass"], c.glass)
            assertEquals(o["seat"]!!.nums[0], c.seat.y, 1e-9)
        }
    }

    private fun fingerprint(m: WorldMesh): List<Double> {
        val b = m.data; val s = DoubleArray(13)
        for (i in 0 until m.count) { val w = (i * 31 + 7) % 97; val at = i * WorldMesh.STRIDE; for (q in 0 until 3) { s[q] += b.getFloat(at + q * 4).toDouble() * w; s[3 + q] += b.get(at + 12 + q).toDouble() * w }; for (q in 0 until 7) s[6 + q] += (b.get(at + 16 + q).toInt() and 255).toDouble() * w }
        return listOf(m.count.toDouble()) + s.toList()
    }
    private fun same(what: String, theirs: List<Double>, mine: List<Double>, loose: Double) {
        assertEquals("$what vertices", theirs[0], mine[0], 0.0)
        // bytes may land either side of a rounding step, so the sums get a little room
        for (i in 1 until theirs.size) assertEquals("$what value $i", theirs[i], mine[i], if (i > 3) 60 + theirs[0] * loose else 1 + theirs[0] * 0.02)
    }

    @Test fun looseThingsMatch() {
        val o = read("scenery.json").obj!!
        val names = mapOf("rock0" to Thing.ROCK_0, "rock1" to Thing.ROCK_1, "rock2" to Thing.ROCK_2, "pillar" to Thing.PILLAR, "mover" to Thing.MOVER, "crate" to Thing.CRATE, "cell" to Thing.CELL, "vent" to Thing.VENT)
        for ((b, l) in o["things"].obj!!) { val mine = things(Scenery.of(Biome.valueOf(b.uppercase()))); for ((k, v) in names) same("$b $k", l.obj!![k]!!.nums, fingerprint(mine.getValue(v)), 0.3) }
    }
}
