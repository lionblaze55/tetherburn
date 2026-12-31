/*
 * Checks that driving well pays: simulated people who differ only in what their hands can do are timed alone,
 * and raced against each other. If one of these fails, a change has made skill matter less.
 */
package io.github.lionblaze55.tetherburn.core

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceRules
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.STEP
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.Rng
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * [tier] is the colour they hold a drift for, 0 for never drifting, and [late] how many steps after it they let go. [lag] is
 * how many steps behind their hands are, and [wobble] how unsteady. [weaves] drifts from side to side down the straights.
 */
private class Hands(val name: String, val tier: Int = 3, val late: Int = 3, val lag: Int = 0, val wobble: Double = 0.0, val tricks: Boolean = true, val saves: Boolean = true, val eye: Double = 1.0, val weaves: Boolean = false)

private class Person(val h: Hands, val race: Race, val r: Racer, val rng: Rng) {
    private class Moment(val steer: Double, val drift: Boolean, val boost: Boolean)
    private val moments = ArrayDeque<Moment>(); private var drifting = false; private var shake = 0.0; private var shakeT = 0.0

    /** Takes what a rival would do and does it as well as these hands can. */
    fun drive() {
        r.ai = true; r.skill = h.eye; race.think(r); r.ai = false; val i = r.input
        shakeT -= STEP; if (shakeT <= 0) { shakeT = 0.9; shake = (rng.next() - 0.5) * 2 * h.wobble }; r.aiError = 0.0; r.aiOffset = shake * 14
        val need = abs(race.track.bendAt(r.s + r.v * 0.18)) * r.v; var steer = i.steer; var drift = i.drift && h.tier > 0
        if (r.drift != 0.0) drift = h.tier > 0 && !(r.tier >= h.tier && r.tierT > h.late * STEP) && (need > 0.15 || r.tier == 0)
        else if (r.air > 0.05) drift = h.tricks && !drifting && r.trick <= 0 && race.airLeft(r) > 0.62
        if (h.weaves && need < 0.35) { if (r.drift != 0.0) { drift = r.tier < 1; steer = r.drift * 0.2 } else if (!drift && r.air == 0.0 && r.v > 45) { drift = true; steer = if (r.d > 0) -1.0 else 1.0 } }
        val boost = if (h.saves) i.boost else r.burn > (if (r.boosting) 0.01 else 0.15)
        moments.addLast(Moment(steer + shake * 0.25, drift, boost)); if (moments.size > h.lag + 1) moments.removeFirst()
        moments.first().let { i.steer = it.steer; i.drift = it.drift; i.boost = it.boost }; drifting = i.drift
    }
}

class SkillTest {
    private val expert = Hands("expert"); private val good = Hands("good", 2, 14, 5, 0.2, eye = 0.95)
    private val average = Hands("average", 1, 20, 9, 0.5, tricks = false, saves = false, eye = 0.9); private val beginner = Hands("beginner", 0, 0, 14, 1.0, tricks = false, saves = false, eye = 0.85)
    private val courses = listOf("bantam", "ochre", "verdance", "salt", "works", "neon", "gullet", "crown")

    /** Seconds [h] takes alone, over a race on each of the courses. */
    private fun time(h: Hands) = courses.sumOf { id -> (1..2).sumOf { seed ->
        val rng = Rng(seed); val r = Racer(h.name, Build(), Pilot(), ai = false, local = true); val race = Race(Track(Course.of(id)!!), listOf(r), RaceRules(laps = 3), rng::next); val p = Person(h, race, r, rng)
        while (!race.over && race.t < 500) { p.drive(); race.step() }
        r.finishTime / 2
    } }

    @Test fun everythingYouLearnMakesYouFaster() {
        val best = time(expert); fun slower(h: Hands) = (time(h) / best - 1) * 100
        val ladder = listOf(good, average, beginner).map(::slower); val teal = slower(Hands("teal", tier = 1)); val late = slower(Hands("late", late = 20)); val never = slower(Hands("no drifts", tier = 0)); val weaving = slower(Hands("weaving", weaves = true))
        println("slower than an expert: good %.1f%%, average %.1f%%, beginner %.1f%%. Only small drifts %.1f%%, late releases %.1f%%, no drifts %.1f%%, weaving down straights %.1f%%".format(ladder[0], ladder[1], ladder[2], teal, late, never, weaving))
        assertTrue(ladder[0] > 3); assertTrue(ladder[1] > ladder[0] + 2); assertTrue(ladder[2] > ladder[1] + 4)
        assertTrue(teal > 1); assertTrue(late > 0.5); assertTrue(never > teal + 3); assertTrue(weaving > 4)
    }

    @Test fun theBetterDriverUsuallyWins() {
        val hands = listOf(beginner, average, good, expert); var right = 0; var pairs = 0
        for (id in courses) for (seed in 1..3) {
            val rng = Rng(seed * 97 + 3); val order = hands.shuffled(java.util.Random(seed.toLong())); val racers = order.map { Racer(it.name, Build(), Pilot(), ai = false) }; val c = Course.of(id)!!
            val race = Race(Track(c), racers, RaceRules(laps = c.laps, comebacks = true, rubberBand = false, untilAllFinish = true), rng::next); val people = racers.mapIndexed { i, r -> Person(order[i], race, r, rng) }
            while (!race.over && race.t < 500) { people.forEach { it.drive() }; race.step() }
            val places = hands.map { h -> racers.first { it.name == h.name }.place }; for (i in 0..3) for (j in i + 1..3) { pairs++; if (places[j] < places[i]) right++ }
        }
        println("in a room, the better of two drivers finishes ahead ${right * 100 / pairs}% of the time"); assertTrue(right * 100 / pairs >= 85)
    }
}
