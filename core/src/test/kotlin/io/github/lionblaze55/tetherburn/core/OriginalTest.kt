/*
 * Checks that the game still is the Tetherburn it was ported from. The files in test/resources/original
 * were written by the old JavaScript version: its random numbers, courses, pods and whole races.
 */
package io.github.lionblaze55.tetherburn.core

import io.github.lionblaze55.tetherburn.core.data.Biome
import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.data.Rivals
import io.github.lionblaze55.tetherburn.core.data.Stats
import io.github.lionblaze55.tetherburn.core.gfx.Joint
import io.github.lionblaze55.tetherburn.core.gfx.Mat4
import io.github.lionblaze55.tetherburn.core.gfx.Mesh
import io.github.lionblaze55.tetherburn.core.gfx.Mood
import io.github.lionblaze55.tetherburn.core.gfx.Piece
import io.github.lionblaze55.tetherburn.core.gfx.PilotRig
import io.github.lionblaze55.tetherburn.core.gfx.Seated
import io.github.lionblaze55.tetherburn.core.gfx.cockpitMesh
import io.github.lionblaze55.tetherburn.core.gfx.engineMesh
import io.github.lionblaze55.tetherburn.core.gfx.flapMesh
import io.github.lionblaze55.tetherburn.core.gfx.wingMesh
import io.github.lionblaze55.tetherburn.core.gfx.world.Scenery
import io.github.lionblaze55.tetherburn.core.gfx.world.Thing
import io.github.lionblaze55.tetherburn.core.gfx.world.WorldMesh
import io.github.lionblaze55.tetherburn.core.gfx.world.buildWorld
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
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceKind
import io.github.lionblaze55.tetherburn.core.sim.RaceRules
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.Rng
import io.github.lionblaze55.tetherburn.core.util.clamp
import io.github.lionblaze55.tetherburn.core.util.fractalNoise
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.abs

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
            val o = w.obj!!; val t = Track(Course.of(o["id"].text)!!, o["rev"].toString() == "true"); val name = t.name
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

    @Test fun rivalsAndStatsMatch() {
        for (w in world["builds"].list) {
            val o = w.obj!!; val seed = o["seed"].int!!; val g = Rng(seed); val theirs = o["build"].obj!!
            val b = Rivals.build(g, o["tier"].int!!, theirs["name"].text!!); val p = Rivals.pilot(g, "x")
            val mine = b.toJson(); for ((k, v) in theirs) if (v.num == null) assertEquals("$seed $k", v, mine[k]) else assertEquals("$seed $k", v.num!!, mine[k].num!!, 1e-9)
            assertEquals(b.toJson(), buildFrom(theirs).toJson()); assertEquals(p, pilotFrom(o["pilot"]))
            val s = Stats.of(b, p)
            val all = s.rating.toList() + listOf(s.kg.toDouble(), s.top, s.accel, s.sideSpeed, s.hold, s.brake, s.burnRate, s.burnGain, s.boostGain, s.armorMul, s.repairRate, s.slamPower, s.halfWidth)
            o["stats"]!!.nums.forEachIndexed { i, v -> assertEquals("$seed stat $i", v, all[i], 2e-6) }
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
            sameMesh("pod $i left", o["left"], engineMesh(b, -1.0)); sameMesh("pod $i right", o["right"], engineMesh(b, 1.0)); sameMesh("pod $i body", o["body"], c.body); sameMesh("pod $i glass", o["glass"], c.glass)
            assertEquals(o["seat"]!!.nums[0], c.seat.y, 1e-9)
        }
    }

    @Test fun pilotsMatch() {
        val names = mapOf("pelvis" to Piece.PELVIS, "torso" to Piece.TORSO, "head" to Piece.HEAD, "uarm" to Piece.UPPER_ARM, "farm" to Piece.FOREARM, "hand" to Piece.HAND, "thigh" to Piece.THIGH, "shin" to Piece.SHIN, "foot" to Piece.FOOT, "tail" to Piece.TAIL)
        val joints = mapOf("spine" to "SPINE", "sh" to "SHOULDER", "el" to "ELBOW", "hd" to "HAND", "hip" to "HIP", "kn" to "KNEE", "an" to "ANKLE")
        fun joint(n: String) = Joint.entries.first { j -> j.name.equals(n, true) || Regex("([a-z]+)(2?)([LR])").matchEntire(n)?.let { (_, a, two, side) -> j.name == joints[a] + two + "_" + side } == true }
        for (w in read("models.json").obj!!["pilots"].list) {
            val o = w.obj!!; val p = pilotFrom(o["pilot"]); val rig = PilotRig(p); val what = p.species + " " + p.headgear; val theirs = o["pieces"].obj!!
            assertEquals(what, theirs.size, rig.pieces.size)
            for ((k, v) in theirs) sameMesh("$what $k", v, rig.pieces.getValue(names.getValue(k)))
            for ((k, list) in o["poses"].obj!!) {
                val mood = Mood.entries.first { k.startsWith(it.name.lowercase()) }; val t = k.drop(mood.name.length).toDouble()
                rig.pose(mood, t, Mat4().translate(2.0, 3.0, 4.0), 1.3, Seated(0.6, true, 0.3, 0.2)); assertEquals(list.list.size, rig.joints.size)
                for (e in list.list) { val j = joint(e.list[0].text!!); e.list.drop(1).forEachIndexed { i, v -> assertEquals("$what $k $j $i", v.num!!, rig.matrices[j.ordinal].m[i].toDouble(), 3e-4) } }
            }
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

    @Test fun sceneryMatches() {
        val o = read("scenery.json").obj!!
        for (w in o["worlds"].list) {
            val a = w.obj!!; val name = a["id"].text!!; val world = buildWorld(Track(Course.of(name)!!, a["rev"].toString() == "true"), a["q"].int!!); val theirs = a["chunks"].list
            assertEquals("$name chunks", theirs.size, world.chunks.size); theirs.forEachIndexed { i, c -> same("$name chunk $i", c.nums, fingerprint(world.chunks[i]), 0.3) }
            assertEquals("$name road", a["road"].list.size, world.road.size)
            a["road"].list.forEachIndexed { i, c ->
                val d = world.road[i].data; val s = DoubleArray(10); for (k in d.indices) s[k % 10] += d[k].toDouble() * ((k / 10 * 31 + 7) % 97); same("$name road $i", c.nums, listOf(d.size / 10.0) + s.toList(), 0.3)
            }
            a["liq"].num?.let { assertEquals("$name liquid", it, world.liquidY, 1e-3) }
        }
        val names = mapOf("rock0" to Thing.ROCK_0, "rock1" to Thing.ROCK_1, "rock2" to Thing.ROCK_2, "pillar" to Thing.PILLAR, "mover" to Thing.MOVER, "crate" to Thing.CRATE, "cell" to Thing.CELL, "vent" to Thing.VENT)
        for ((b, l) in o["things"].obj!!) { val mine = things(Scenery.of(Biome.valueOf(b.uppercase()))); for ((k, v) in names) same("$b $k", l.obj!![k]!!.nums, fingerprint(mine.getValue(v)), 0.3) }
    }

    private operator fun MatchResult.component1() = value
    private operator fun MatchResult.component2() = groupValues[1]
    private operator fun MatchResult.component3() = groupValues[2]
    private operator fun MatchResult.component4() = groupValues[3]

    /** Runs the same twelve races with the same random numbers and follows them from start to finish. */
    @Test fun racesMatch() {
        for (w in read("races.json").list) {
            val o = w.obj!!; val track = Track(Course.of(o["track"].text)!!, o["rev"].toString() == "true"); val g = Rng(o["seed"].int!!); val tier = o["tier"].int!!
            val racers = (0 until 7).map { i -> val b = Rivals.build(g, tier, "r$i"); Racer("r$i", b, Rivals.pilot(g, "r$i"), ai = true, skill = 0.78 + i * 0.03, aggro = if (i % 3 == 2) 0.6 else 0.0) }
            val me = Racer("me", Build(), Pilot(), ai = false, local = true); val all = racers + me
            val race = Race(track, all, RaceRules(laps = 1, kind = if (o["mode"].text == "knockout") RaceKind.KNOCKOUT else RaceKind.RACE), g::next)
            val trace = o["trace"].list; var n = 0; var worst = 0.0; var apart = -1
            while (!race.over && n < 60 * 150) {
                val k = track.bendAt(me.s + me.v * 0.2)
                me.input.steer = clamp((track.lineAt(me.s + me.v * 0.4) - me.d) * 0.12 + k * 70, -1.0, 1.0); me.input.drift = abs(k) * me.v > 0.6
                me.input.boost = race.t > -0.2 && if (me.boosting) me.burn > 0.05 else me.burn > 0.5
                race.step(); n++
                if (n % 30 == 0 && apart < 0) trace.getOrNull(n / 30 - 1)?.list?.forEachIndexed { i, a ->
                    val v = a.nums; val r = all[i]; val off = maxOf(abs(v[0] - r.s), abs(v[1] - r.d), abs(v[2] - r.v), abs(v[4] - r.burn) * 10); worst = maxOf(worst, if (off < 0.5) off else 0.0); if (off >= 0.5 && apart < 0) apart = n
                }
            }
            println("%-10s %5d steps (%5d before), furthest apart %.5f%s".format(o["track"].text, n, o["steps"].int, worst, if (apart < 0) "" else ", parted at step $apart"))
            assertEquals("${o["track"].text} parted at step $apart", -1, apart); assertEquals(o["steps"].int, n)
            assertEquals(o["places"]!!.nums.map { it.toInt() }, all.map { it.place })
        }
    }
}
