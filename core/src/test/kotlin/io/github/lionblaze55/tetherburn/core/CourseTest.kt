/*
 * The courses and their cups: rivals can get round every one both ways, the roads don't run into each other,
 * no two courses are alike, and everything new does what it should.
 */
package io.github.lionblaze55.tetherburn.core

import io.github.lionblaze55.tetherburn.core.data.Biome
import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Cup
import io.github.lionblaze55.tetherburn.core.data.Feature
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.data.Rivals
import io.github.lionblaze55.tetherburn.core.race.LESSONS
import io.github.lionblaze55.tetherburn.core.race.Payout
import io.github.lionblaze55.tetherburn.core.race.Standings
import io.github.lionblaze55.tetherburn.core.save.Profile
import io.github.lionblaze55.tetherburn.core.save.SaveData
import io.github.lionblaze55.tetherburn.core.save.SaveJson
import io.github.lionblaze55.tetherburn.core.sim.Event
import io.github.lionblaze55.tetherburn.core.sim.Obstacle
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceRules
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.STEP
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.Rng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class CourseTest {
    private val ways = Course.ALL.flatMap { listOf(Track(it), Track(it, true)) } + LESSONS.filter { it.practice }.map { Track(it.course) }.distinctBy { it.name }

    @Test fun everyCourseCanBeRaced() {
        for (track in ways) {
            val falls = ArrayList<Int>(); val g = Rng(31); val field = List(8) { Racer("$it", Rivals.build(g, 1, "x"), Rivals.pilot(g, "x"), ai = true, skill = 0.84 + it * 0.018) }; var wrecks = 0; var hits = 0
            val race = Race(track, field, RaceRules(laps = 2, untilAllFinish = true), g::next, { e, r, _, _, _ -> if (e == Event.HIT) hits++; if (e == Event.BLOWUP) { wrecks++; if (r!!.y < track.heightAt(r.s, r.d) - 4) falls += track.wrap(r.s).toInt() } })
            while (field.any { !it.finished } && race.t < 400) race.step()
            println("%-26s %4.0f m, best lap %4.1f s, %2d hits, %2d wrecks, falls at %s".format(track.name, track.length, field.minOf { it.bestLap }, hits, wrecks, falls))
            assertTrue(track.name, field.all { it.finished }); assertTrue("${track.name} falls", falls.size <= 3); assertTrue("${track.name} wrecks", wrecks <= 12)
        }
    }

    /** No corner is too tight to sweep round, none starts all at once, and the road never narrows or widens suddenly. */
    @Test fun roadsFlow() {
        for (t in ways) for (i in 0 until t.count) {
            val j = (i + 10) % t.count; val at = "${t.name} at ${i * 2}"; assertTrue("$at is too tight", abs(t.bend[i]) < 1f / 50)
            if (t.loops.none { it.from - 30 < i * Track.STEP && it.to + 30 > i * Track.STEP }) assertTrue("$at turns too suddenly", abs(t.bend[i] - t.bend[j]) < 1f / 100)
            assertTrue("$at changes width too suddenly", abs(t.half[i] - t.half[j]) < 3)
        }
    }

    /** A good driver with the road to itself gets through every fork without touching a rock. */
    @Test fun forksHaveAWayThrough() {
        for (t in ways) if (t.islands.isNotEmpty()) { var hits = 0
            for (seed in 1..3) { val me = Racer("me", Build(), Pilot(), ai = true, skill = 0.97); val race = Race(t, listOf(me), RaceRules(laps = 3), Rng(seed)::next, { e, r, _, item, _ -> if (e == Event.HIT && (item as? Obstacle)?.kind == Obstacle.Kind.ROCK && t.island(r!!.s) != null) hits++ }); while (!race.over && race.t < 400) race.step() }
            assertTrue("${t.name}: $hits hits at the forks", hits <= 2) }
    }

    /** Where one part of a road passes near another, it is well above it. */
    @Test fun roadsDoNotRunIntoEachOther() {
        for (t in ways) for (i in 0 until t.count step 4) for (j in i + 60 until t.count step 4) {
            if (t.count - (j - i) < 60 || t.loops.any { l -> listOf(i, j).any { it * Track.STEP > l.from - 140 && it * Track.STEP < l.to + 140 } }) continue
            val apart = hypot(t.px[i].toDouble() - t.px[j], t.pz[i].toDouble() - t.pz[j]); if (apart < 45) assertTrue("${t.name} at ${i * 2} and ${j * 2}: $apart m apart", abs(t.py[i] - t.py[j]) > 14)
        }
    }

    @Test fun noTwoCoursesAreAlike() {
        assertEquals(24, Course.ALL.size); assertEquals(24, Course.ALL.map { it.biome }.toSet().size); assertEquals(Biome.entries.size, 24); assertEquals(24, Course.ALL.map { it.features.toSet() }.toSet().size)
        assertEquals("every piece is used", Feature.entries.toSet(), Course.ALL.flatMap { it.features }.toSet())
        assertEquals(Course.ALL.map { it.id }, Cup.entries.flatMap { it.courses }.map { it.id }); assertTrue(Cup.entries.all { it.courses.size == Standings.RACES })
    }

    /** A loop is drawn bent over but driven flat: it joins up at both ends and its top is upside down. */
    @Test fun loopsJoinUp() {
        val t = Track(Course.of("somer")!!); assertEquals(3, t.loops.size)
        for (l in t.loops) {
            var last = t.at(l.from - 120, 0.0, 0.0); var s = l.from - 118
            while (s < l.to + 120) { val p = t.at(s, 0.0, 0.0); assertTrue("a step at $s", (p - last).length < 3.6); last = p; s += 2 }
            assertTrue(t.frame((l.from + l.to) / 2).u.y < -0.99); assertEquals(2 * l.radius, t.at((l.from + l.to) / 2, 0.0, 0.0).y - t.at(l.from, 0.0, 0.0).y, 1.0)
        }
    }

    /** One pod driving straight down the middle with its hands off, from just before [f] until it's past it. */
    private fun coast(id: String, f: Feature, v: Double): List<Event> {
        val t = Track(Course.of(id)!!); val r = Racer("r", Build(), Pilot(), ai = false); val seen = ArrayList<Event>(); val race = Race(t, listOf(r), RaceRules(assist = 0.0), Rng(1)::next, { e, _, _, _, _ -> seen += e })
        race.t = 0.0; race.go = true; val at = t.features.first { it.type == f }; r.s = at.s - at.length / 2 - 30; r.y = t.heightAt(r.s, 0.0) + 1.6; r.v = v; while (r.s < at.s + at.length / 2 + 20 && race.t < 20) { r.d = 0.0; r.drive = 0.0; r.v = maxOf(r.v, v); race.stepRacer(r); race.t += STEP }; return seen
    }

    @Test fun massDriversAndRepulsorsReachTheOtherSideAtAnySpeed() {
        for (v in listOf(45.0, 80.0, 130.0)) {
            val shot = coast("skyhook", Feature.LAUNCHER, v); assertTrue("mass driver at $v", Event.LAUNCH in shot && Event.BLOWUP !in shot)
            val hops = coast("verdance", Feature.BOUNCE, v); assertEquals("bounces at $v", 4, hops.count { it == Event.BOUNCE }); assertTrue(Event.BLOWUP !in hops)
        }
    }

    @Test fun cupsAddUp() {
        var s = Standings(); s = s.after(listOf("a", "b", "c")); s = s.after(listOf("b", "a", "c")); assertEquals(mapOf("a" to 18, "b" to 18, "c" to 12), s.points)
        assertEquals("a tie goes to whoever won last", listOf("b", "a", "c"), s.ranked(listOf("b", "a", "c"))); s = s.after(listOf("c", "a", "b")); assertTrue(!s.over); assertTrue(s.after(listOf("a", "b", "c")).over)
        val p = Profile(Pilot("Ada")); val before = p.credits; val won = Payout.cup(p, Cup.FRONTIER, 1, 2); Payout.cup(p, Cup.FRONTIER, 1, 3); Payout.cup(p, Cup.ECLIPSE, 3, 6); assertTrue(won > 0 && p.credits > before + won)
        val back = SaveJson.read(SaveJson.write(SaveData().apply { profiles += p; current = 0 })).profiles[0]; assertEquals(mapOf(Payout.trophyKey(Cup.FRONTIER, 1) to 2), back.trophies)
    }
}
