/*
 * The four play styles, raced against each other by people who make the small mistakes people make. None may be a
 * handicap, each should have courses it likes, and the better driver should win in any of them.
 */
package io.github.lionblaze55.tetherburn.core

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.data.PlayStyle
import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.data.Stats
import io.github.lionblaze55.tetherburn.core.data.Upkeep
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceRules
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.STEP
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.Rng
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StyleTest {
    private val styles = PlayStyle.entries
    private fun pod(s: PlayStyle) = Build().with(Slot.ENGINE, Slot.ENGINE.free.single { it.style == s }.id)

    /** How good a person is: lets go of a drift at spark [tier], [late] steps after it shows, sees everything [lag] steps late, and steers [wobble] off. */
    private class Hands(val tier: Int = 3, val late: Int = 3, val lag: Int = 4, val wobble: Double = 0.1, /** Swerves into whoever is beside them. */ val rams: Boolean = false)
    private val ordinary = Hands(2, 14, 8, 0.25)

    private class Driver(val h: Hands, val race: Race, val r: Racer, val rng: Rng) {
        private class Move(val steer: Double, val drift: Boolean, val boost: Boolean, val item: Boolean)
        private val late = ArrayDeque<Move>(); private var drifting = false; private var off = 0.0; private var wait = 0.0
        fun drive() {
            r.ai = true; r.skill = 0.96; race.think(r); r.ai = false; val i = r.input; wait -= STEP; if (wait <= 0) { wait = 0.9; off = (rng.next() - 0.5) * 2 * h.wobble }; r.aiError = 0.0; r.aiOffset = off * 14
            val need = abs(race.track.bendAt(r.s + r.v * 0.18)) * r.v; var drift = i.drift; var steer = i.steer
            if (r.drift != 0.0) drift = !(r.tier >= h.tier && r.tierT > h.late * STEP) && (need > 0.15 || r.tier == 0) else if (r.air > 0.05) drift = !drifting && r.trick <= 0 && race.airLeft(r) > 0.62
            if (h.rams && r.drift == 0.0) race.racers.filter { it !== r && !it.finished && it.respawn <= 0 && abs(it.s - r.s) < 6 && abs(it.d - r.d) < 10 }.minByOrNull { abs(it.d - r.d) }?.let { steer = if (it.d > r.d) 1.0 else -1.0 }
            late.addLast(Move(steer + off * 0.25, drift, i.boost, i.item)); if (late.size > h.lag + 1) late.removeFirst(); late.first().let { i.steer = it.steer; i.drift = it.drift; i.boost = it.boost; i.item = it.item }; drifting = i.drift
        }
    }

    /** How often each style wins on each course, from 0 to 1, with one of each in [races] races there. Everybody starts from everywhere. */
    private fun race(races: Int, items: Boolean = true, hands: (PlayStyle) -> Hands = { Hands() }): List<List<Double>> = Course.ALL.parallelStream().map { c ->
        val won = IntArray(4); for (n in 0 until races) {
            val rng = Rng(n * 131 + 7); val line = List(4) { styles[(it + n) % 4] }; val field = line.map { Racer(it.label, pod(it), Pilot(), ai = false, upkeep = Upkeep.EVEN) }
            val race = Race(Track(c), field, RaceRules(laps = c.laps, comebacks = true, rubberBand = false, untilAllFinish = true, items = items), rng::next); val drivers = field.mapIndexed { i, r -> Driver(hands(line[i]), race, r, Rng(n * 17 + i)) }
            while (!race.over && race.t < 500) { drivers.forEach { it.drive() }; race.step() }; won[line[field.indexOf(race.order[0])].ordinal]++
        }; won.map { it / races.toDouble() }
    }.toList()
    private fun overall(l: List<List<Double>>) = styles.map { s -> l.map { it[s.ordinal] }.average() }
    private fun told(what: String, l: List<Double>) = println("%-26s %s".format(what, styles.joinToString { "%s %2.0f%%".format(it.label, l[it.ordinal] * 100) }))

    @Test fun everyStyleCanWin() {
        val all = linkedMapOf("good drivers" to race(16), "without items" to race(16, items = false), "ordinary drivers" to race(16) { ordinary }, "a Heavy that rams" to race(16) { Hands(rams = it == PlayStyle.HEAVY) }, "everyone rams" to race(16) { Hands(rams = true) })
        for ((what, l) in all) { val o = overall(l); told(what, o); assertTrue("$what $o", o.all { it in 0.13..0.40 }) }
        val mean = styles.map { s -> all.values.map { overall(it)[s.ordinal] }.average() }; told("all together", mean); assertTrue("$mean", mean.all { it in 0.18..0.32 })
    }

    @Test fun everyStyleHasItsCourses() {
        val l = race(24); val share = overall(l)
        for (s in styles) { val best = l.indices.sortedByDescending { l[it][s.ordinal] }.take(3); println("${s.label} likes ${best.joinToString { "%s (%.0f%%)".format(Course.ALL[it].name, l[it][s.ordinal] * 100) }}"); assertTrue(s.label, l[best[0]][s.ordinal] > share[s.ordinal] + 0.12) }
    }

    @Test fun theBetterDriverWinsInAnyStyle() {
        for (s in styles) { val w = overall(race(8) { if (it == s) Hands() else ordinary })[s.ordinal]; println("one better driver, in a ${s.label} pod, wins ${"%.0f".format(w * 100)}%"); assertTrue("$s $w", w > 0.4) }
    }

    /** Anyone can try any of them from the start, and with even pods nothing else about a pod counts. */
    @Test fun aStyleIsFreeToPick() {
        for (s in styles) { val a = Stats.of(pod(s), Pilot(species = "thrask"), Upkeep.EVEN); val dear = Slot.entries.fold(Build()) { b, q -> b.with(q, q.parts.last { q != Slot.ENGINE || it.style == s }.id) }
            assertEquals(a.rating.toList(), Stats.of(dear, Pilot(), Upkeep.EVEN).rating.toList()); assertEquals(a.mass, s.mass, 0.0) }
    }
}
