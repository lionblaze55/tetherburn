/*
 * Bots and teams in a room: who ends up on the grid, how teams are scored, and that teammates can't hurt each other.
 */
package io.github.lionblaze55.tetherburn.core

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Paint
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.net.Member
import io.github.lionblaze55.tetherburn.core.net.RoomRules
import io.github.lionblaze55.tetherburn.core.net.entryFrom
import io.github.lionblaze55.tetherburn.core.net.toJson
import io.github.lionblaze55.tetherburn.core.sim.Mine
import io.github.lionblaze55.tetherburn.core.sim.Power
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceRules
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.Team
import io.github.lionblaze55.tetherburn.core.sim.Team.BLUE
import io.github.lionblaze55.tetherburn.core.sim.Team.ORANGE
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.sim.teamPoints
import io.github.lionblaze55.tetherburn.core.sim.winningTeam
import io.github.lionblaze55.tetherburn.core.util.Rng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TeamTest {
    @Test fun aBiggerTeamHasNoAdvantage() {
        assertEquals(mapOf(BLUE to 18, ORANGE to 11), teamPoints(listOf(BLUE, BLUE, ORANGE, ORANGE)))
        // orange has one racer, so only blue's best counts
        assertEquals(mapOf(BLUE to 8, ORANGE to 10), teamPoints(listOf(ORANGE, BLUE, BLUE, BLUE))); assertEquals(ORANGE, winningTeam(listOf(ORANGE, BLUE, BLUE, BLUE)))
        assertEquals("a tie goes to the one in front", BLUE, winningTeam(listOf(BLUE, ORANGE, ORANGE, null, BLUE).let { l -> l.also { assertEquals(14, teamPoints(it)[BLUE]); assertEquals(14, teamPoints(it)[ORANGE]) } }))
        assertNull(winningTeam(listOf(null, null)))
    }

    @Test fun eachBotKeepsItsOwnSkill() {
        val easy = Member.bot("a", "Ida Quench", 0, BLUE); val hard = Member.bot("a", "Ida Quench", 3, ORANGE); assertEquals("same paint at any skill", easy.build.paints, hard.build.paints); assertEquals(easy.pilot, hard.pilot); assertNotEquals(easy.build.parts, hard.build.parts)
        val person = Member("p", Pilot("Pat"), Build(), team = ORANGE); for (m in listOf(hard, person)) assertEquals(m.toJson(), Member.from(m.toJson()).toJson())
        val grid = RoomRules().grid(listOf(person, easy, Member.bot("b", "Fen Calloway", 3, BLUE)), 7); assertEquals(listOf("Ida Quench", "Fen Calloway", "Pat"), grid.map { it.name }); assertTrue(grid[0].skill in 0.74..0.84); assertTrue(grid[1].skill in 0.95..1.05); assertTrue(grid.all { it.team == null })
        val sides = RoomRules(teams = true).grid(listOf(person, easy), 7).map { entryFrom(it.toJson()) }; assertEquals(listOf(BLUE, ORANGE), sides.map { it.team }); assertEquals(listOf(BLUE.colour, ORANGE.colour), sides.map { it.build[Paint.UNDERGLOW] }); assertEquals(RoomRules(teams = true), RoomRules.from(RoomRules(teams = true).toJson()))
    }

    /** Two pods doing 60 side by side, or one behind the other. */
    private fun pair(a: Team?, b: Team?, side: Double, apart: Double): Race {
        val race = Race(Track(Course.ALL[1]), listOf(a, b).mapIndexed { i, t -> Racer("$i", Build(), Pilot(), ai = false, team = t) }, RaceRules(items = true), Rng(1)::next)
        race.t = 0.0; race.go = true; race.racers.forEachIndexed { i, r -> r.s = 40 + i * apart; r.d = i * side; r.v = 60.0; r.y = race.track.heightAt(r.s, r.d) + 1.6 }; return race
    }

    @Test fun teammatesCantHurtEachOther() {
        for ((other, safe) in listOf(BLUE to true, ORANGE to false, null to false)) {
            val burn = pair(BLUE, other, 2.0, 0.0); burn.racers[0].tetherburn = 2.0; repeat(10) { burn.step() }; assertEquals("Tetherburn into $other", safe, burn.racers[1].hp == 1.0)
            val slam = pair(BLUE, other, 7.6, 0.0); slam.racers[0].drive = 0.6; repeat(12) { slam.step() }; assertEquals("ram into $other", safe, slam.racers[1].hp == 1.0)
            val mined = pair(BLUE, other, 0.0, 40.0); mined.powers!!.mines += Mine(mined.track.wrap(mined.racers[1].s + 10), 0.0, mined.racers[0], 0.0); repeat(20) { mined.step() }; assertEquals("mine under $other", safe, mined.racers[1].hp == 1.0)
            val hook = pair(BLUE, other, 0.0, 60.0); hook.racers[0].power = Power.HARPOON; hook.racers[0].input.item = true; hook.step(); assertEquals("harpoon at $other", safe, hook.racers[0].hook == null)
        }
    }
}
