/* Even pods: parts change what a pod is good at, and never how quick it is overall. And how close races against them are. */
package io.github.lionblaze55.tetherburn.core

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.data.Rivals
import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.data.Stat
import io.github.lionblaze55.tetherburn.core.data.Stats
import io.github.lionblaze55.tetherburn.core.data.Upkeep
import io.github.lionblaze55.tetherburn.core.data.partKey
import io.github.lionblaze55.tetherburn.core.race.Mode
import io.github.lionblaze55.tetherburn.core.race.RaceSetup
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceRules
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.Rng
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EvenTest {
    private val courses = listOf("bantam", "ochre", "salt", "neon", "gullet", "crown").map { Course.of(it)!! }
    private val dearest = Slot.entries.fold(Build()) { b, s -> b.with(s, s.parts.maxBy { it.price }.id) }
    private val finest = Upkeep(Slot.entries.associate { partKey(it, dearest[it]) to 2 })

    /** Seconds [b] takes alone over two laps of each course. */
    private fun time(b: Build, upkeep: Upkeep?) = courses.sumOf { c ->
        val r = Racer("r", b, Pilot(), ai = false, local = true, upkeep = upkeep); val race = Race(Track(c), listOf(r), RaceRules(laps = 2), Rng(4)::next)
        while (!r.finished && race.t < 400) { r.ai = true; r.skill = 0.95; race.think(r); r.skill = 1.0; r.ai = false; race.step() }; r.finishTime
    }

    @Test fun noPodWinsOnPartsAlone() {
        val cheap = Build(); val own = time(cheap, null) / time(dearest, finest) - 1; val times = (listOf(cheap, dearest) + List(16) { Rivals.build(Rng(it * 13 + 1), it % 4, "x") }).map { time(it, Upkeep.EVEN) }
        val mean = times.average(); val off = times.maxOf { abs(it / mean - 1) }; println("the dearest pod is %.0f%% quicker with its own parts. Evened out, 18 pods are all within %.1f%% of each other".format(own * 100, off * 100))
        assertTrue(own > 0.15); assertTrue("$off", off < 0.03)
    }

    /** They should still feel different. */
    @Test fun partsStillDecideWhatAPodIsGoodAt() {
        val blank = Pilot(); fun of(b: Build) = Stats.of(b, blank, Upkeep.EVEN)
        val quick = of(Build().with(Slot.ENGINE, "sunspear")); val strong = of(Build().with(Slot.ENGINE, "stack"))
        assertTrue(quick[Stat.SPEED] > strong[Stat.SPEED] + 3); assertTrue(strong[Stat.THRUST] > quick[Stat.THRUST] + 5)
        assertEquals("upgrades don't count", of(dearest).top, Stats.of(dearest, blank, Upkeep(finest.levels, even = true)).top, 1e-9)
    }

    /** There is somebody to race all the way, whatever the difficulty, and harder ones are harder. */
    @Test fun someoneIsAlwaysNear() {
        val places = (0..3).map { d ->
            var near = 0; var steps = 0; var place = 0
            for (c in Course.ALL) { val s = RaceSetup(Mode.QUICK, c, laps = c.laps, tier = d, skill = RaceSetup.QUICK_SKILL[d], seed = 77, items = true, even = true); val g = Rng(5); val me = Racer("me", Build(), Pilot(), ai = false, local = true, upkeep = Upkeep.EVEN)
                val race = Race(Track(c), s.grid().map { it.racer(even = true) } + me, s.rules(0.5), g::next); var lazy = 0.0; var hold = false
                while (!race.over && race.t < 500) {
                    me.ai = true; me.skill = 0.85; race.think(me); me.skill = 1.0; me.ai = false; lazy -= 1.0 / 60; if (lazy <= 0) { lazy = 1.5; hold = g.next() < 0.45 }; if (hold) { me.input.drift = false; if (!me.boosting) me.input.boost = false }
                    race.step(); if (race.t > 8 && !me.finished) { steps++; if (race.racers.any { it !== me && abs(it.s - me.s) < 40 }) near++ }
                }
                place += me.finishPlace }
            println("${RaceSetup.DIFFICULTIES[d]}: an ordinary driver comes ${"%.1f".format(place / Course.ALL.size.toDouble())}, with someone within 40 m ${near * 100 / steps}%% of the time"); assertTrue("$d", near * 100 / steps >= (if (d == 0) 30 else 45)); place / Course.ALL.size.toDouble()
        }
        assertTrue("$places", places[0] < 2.2 && places.zipWithNext().all { (a, b) -> b > a })
    }
}
