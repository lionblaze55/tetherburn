/*
 * The help for whoever is behind: it makes a comeback possible, and falling back still costs something.
 */
package io.github.lionblaze55.tetherburn.core

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.data.Rivals
import io.github.lionblaze55.tetherburn.core.race.Mode
import io.github.lionblaze55.tetherburn.core.race.RaceSetup
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceRules
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.STEP
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.Rng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComebackTest {
    @Test fun onlyWhoeverIsBehindGetsHelp() {
        fun race(rules: RaceRules) = Race(Track(Course.ALL[1]), List(3) { Racer("$it", Build(), Pilot(), ai = it == 2, local = it == 0) }, rules).apply { go = true; racers[0].s = 300.0; racers[1].s = 1000.0; racers[2].s = 300.0 }
        val alone = race(RaceRules(comebacks = true)); assertEquals(1.0, alone.behind(alone.racers[0]), 1e-9); assertEquals(0.0, alone.behind(alone.racers[1]), 1e-9); assertEquals("rivals have their own way", 0.0, alone.behind(alone.racers[2]), 1e-9)
        val room = race(RaceRules(comebacks = true, rubberBand = false)); assertEquals("bots in a room get it too", 1.0, room.behind(room.racers[2]), 1e-9)
        val without = race(RaceRules()); assertEquals(0.0, without.behind(without.racers[0]), 1e-9)
    }

    /** How often in a hundred a decent driver makes the podium against Hard rivals after stopping dead for [stop] seconds, and how long their race takes. */
    private fun podiums(stop: Double, help: Boolean): Pair<Int, Double> {
        var n = 0; var time = 0.0
        for (id in listOf("ochre", "salt", "tide", "frost", "neon", "skyhook", "storm", "crown")) for (seed in 1..6) {
            val c = Course.of(id)!!; val track = Track(c); val me = Racer("me", Rivals.build(Rng(seed), 2, "me"), Pilot(), ai = false, local = true); val g = Rng(seed * 31 + 5); var held = stop; var lazy = 0.0; var hold = false
            val grid = RaceSetup(Mode.QUICK, c, laps = c.laps, tier = 2, skill = RaceSetup.QUICK_SKILL[2], seed = seed * 7919).grid().map { it.racer() }; val race = Race(track, grid + me, RaceRules(laps = c.laps, comebacks = help), g::next)
            while (!race.over && race.t < 400) {
                me.ai = true; me.skill = 0.9; race.think(me); me.skill = 1.0; me.ai = false
                lazy -= STEP; if (lazy <= 0) { lazy = 1.5; hold = g.next() < 0.45 }; if (hold && !me.boosting) me.input.boost = false // people don't always boost when they could
                if (me.s > track.length * c.laps * 0.4 && held > 0) { held -= STEP; me.v = 4.0; me.input.boost = false }; race.step()
            }
            if (me.place <= 3) n++; time += me.finishTime
        }
        return n * 100 / 48 to time / 48
    }

    @Test fun aComebackIsPossibleButAMistakeStillCosts() {
        val clean = podiums(0.0, true); val slip = podiums(4.0, true); val before = podiums(4.0, false)
        println("podiums against Hard rivals: ${clean.first}% clean, ${slip.first}% after losing 4 seconds, which was ${before.first}% without help. The 4 seconds cost " + "%.1f at the finish".format(slip.second - clean.second))
        assertTrue(slip.first >= before.first + 15); assertTrue(slip.second > clean.second + 2)
    }
}
