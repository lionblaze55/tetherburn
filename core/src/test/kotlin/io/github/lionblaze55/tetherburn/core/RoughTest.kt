/*
 * How rough races are on an ordinary driver: rivals look where they're going, and only the ones with a grudge go
 * out of their way to hit you.
 */
package io.github.lionblaze55.tetherburn.core

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.data.Story
import io.github.lionblaze55.tetherburn.core.data.Upkeep
import io.github.lionblaze55.tetherburn.core.race.Mode
import io.github.lionblaze55.tetherburn.core.race.RaceSetup
import io.github.lionblaze55.tetherburn.core.sim.Event
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceListener
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.STEP
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.Rng
import org.junit.Assert.assertTrue
import org.junit.Test

class RoughTest {
    private class Toll(val races: Int) { var rams = 0; var bumps = 0; var wrecked = 0; var hull = 0.0; override fun toString() = "each race: %.1f rams, %.1f bumps, %.2f wrecks by rivals, %.2f hulls lost".format(rams.toDouble() / races, bumps.toDouble() / races, wrecked.toDouble() / races, hull / races) }

    /** A driver who holds a decent line, drifts off it now and then, and doesn't look out for anyone. */
    private fun race(setups: List<RaceSetup>) = Toll(setups.size).apply {
        for ((n, s) in setups.withIndex()) {
            val g = Rng(n * 991 + s.course.seed); val me = Racer("me", Build(), Pilot(), ai = false, local = true, upkeep = if (s.even) Upkeep.EVEN else null); var lost = 0.0; var wrong = 0.0
            val race = Race(Track(s.course), s.grid().map { it.racer(even = s.even) } + me, s.rules(0.5), g::next, RaceListener { e, r, o, _, _ -> if (o === me) { if (e == Event.RAM) rams++; if (e == Event.TAKEDOWN) wrecked++ }; if (e == Event.BUMP && (r === me || o === me)) bumps++ })
            while (!race.over && race.t < 400) { me.ai = true; me.skill = 0.9; race.think(me); me.skill = 1.0; me.ai = false; lost -= STEP; if (lost < -5) { lost = g.range(0.0, 0.6); wrong = g.range(-0.8, 0.8) }; if (lost > 0) me.input.steer = wrong; race.step() }
            hull += me.damageTaken
        }
    }

    @Test fun anOrdinaryRaceIsNotABeating() {
        for (d in 0..3) {
            val toll = race(Course.ALL.flatMap { c -> (1..2).map { RaceSetup(Mode.QUICK, c, tier = d, skill = RaceSetup.QUICK_SKILL[d], seed = it * 77, items = true, even = true) } }); println("    ## ${RaceSetup.DIFFICULTIES[d]}, $toll")
            assertTrue("$d $toll", toll.rams <= toll.races * 3 && toll.wrecked <= toll.races * 0.25 && toll.hull <= toll.races * 1.8)
        }
    }

    @Test fun villainsStillComeForYou() {
        val i = Story.CHAPTERS.indexOfFirst { it.ambush > 0 }; val c = Story.CHAPTERS[i]; val toll = race(List(16) { RaceSetup(Mode.STORY, Course.of(c.course)!!, laps = c.laps, tier = c.tier, skill = RaceSetup.STORY_SKILL[c.tier], spread = 0.08, seed = i * 31 + 7 + it, chapter = i, feud = true) })
        println("    ## ambush, $toll"); assertTrue("$toll", toll.rams >= toll.races * 3)
    }
}
