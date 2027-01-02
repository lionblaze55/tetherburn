/*
 * Checks money, wear, bets, debt, grids and old backups against test/resources/original/career.json,
 * written by the JavaScript version this game was ported from.
 */
package io.github.lionblaze55.tetherburn.core

import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.LEAGUES
import io.github.lionblaze55.tetherburn.core.data.Paint
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.data.Story
import io.github.lionblaze55.tetherburn.core.race.Mode
import io.github.lionblaze55.tetherburn.core.race.Outcome
import io.github.lionblaze55.tetherburn.core.race.Payout
import io.github.lionblaze55.tetherburn.core.race.RaceSetup
import io.github.lionblaze55.tetherburn.core.race.Wager
import io.github.lionblaze55.tetherburn.core.save.Profile
import io.github.lionblaze55.tetherburn.core.save.SaveData
import io.github.lionblaze55.tetherburn.core.save.SaveJson
import io.github.lionblaze55.tetherburn.core.save.ShareCode
import io.github.lionblaze55.tetherburn.core.save.Steering
import io.github.lionblaze55.tetherburn.core.save.buildFrom
import io.github.lionblaze55.tetherburn.core.save.flag
import io.github.lionblaze55.tetherburn.core.save.int
import io.github.lionblaze55.tetherburn.core.save.list
import io.github.lionblaze55.tetherburn.core.save.num
import io.github.lionblaze55.tetherburn.core.save.obj
import io.github.lionblaze55.tetherburn.core.save.pilotFrom
import io.github.lionblaze55.tetherburn.core.save.text
import io.github.lionblaze55.tetherburn.core.save.toJson
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceRules
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.Track
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CareerTest {
    private val original = Json.parseToJsonElement(javaClass.getResource("/original/career.json")!!.readText()).obj!!
    private fun profile(o: JsonElement?) = SaveJson.read("""{"format":"tetherburn-backup","profiles":[$o]}""").profiles[0]

    /** Everything about [p] that a career race can change. */
    private fun state(p: Profile) = buildString {
        val c = p.career; append("${p.credits} cr, debt ${c.debt} for ${c.debtRaces}, ${c.races} races, ${c.wins} wins, ${c.earned} earned, ${c.takedowns} takedowns, blacklisted ${c.blacklisted}, cleared ${c.cleared.sorted()}, medals ${c.medals.toSortedMap()}\n")
        for (s in Slot.entries) append("${s.key}: ${p.owned.getValue(s).sorted().map { "$it ${p.level(s, it)} ${p.condition(s, it)}" }}, fitted ${p.build[s]}\n")
    }

    @Test fun careerRacesSettleTheSame() {
        val track = Track(Course.ALL[0])
        val all = original["settles"].list; var priced = 0; all.forEachIndexed { n, e ->
            val o = e.obj!!; val p = profile(o["before"]); val m = o["me"].obj!!; val w = o["wager"].obj; val build = p.build
            if (w?.get("slot").text == "engine" || o["before"].obj!!["owned"].obj!!["engine"].list.size > 1) { priced++; return@forEachIndexed } // engines cost something else now
            val wager = when (w?.get("kind").text) { "cr" -> Wager.Credits(0, w!!["amount"].int!!); "slip" -> Wager.Slip(0, Slot.of(w!!["slot"].text!!)!!, w["mine"].text!!, w["theirs"].text!!); else -> null }
            val me = Racer("me", build, p.pilot, ai = false, local = true); val rival = Racer("Rival", build, p.pilot, ai = true); val race = Race(track, listOf(rival, me), RaceRules()); fun k(s: String) = m[s].int!!
            me.place = k("place"); me.takedowns = k("takedowns"); me.blowups = k("blowups"); me.tetherburns = k("tbs"); me.nears = k("nears"); me.drifts = k("drifts"); me.damageTaken = m["dmgTaken"].num!!; rival.place = o["rival"].int!!
            val out = Outcome(RaceSetup(Mode.CAREER, track.course, league = o["league"].int!!, fixture = o["race"].int!!, wager = wager), race, me); Payout.settle(p, out, IntArray(0))
            // the names in the list of what was won and lost, and every amount
            assertEquals("bill $n", o["lines"].list.map { "${it.list[0].text!!.removeSuffix(" this season")} ${it.list[1].int}" }, out.lines.map { "${it.text} ${it.amount}" }); assertEquals("character $n", state(profile(o["after"])), state(p))
        }
        assertTrue("${all.size - priced} checked", all.size - priced >= 40)
    }

    @Test fun leavingEarlyLosesTheBet() {
        val p = Profile(Pilot(name = "Test")); p.credits = 900; val bet = RaceSetup(Mode.CAREER, Course.ALL[0], wager = Wager.Credits(6, 250))
        assertEquals("Lost bet against ${bet.grid()[6].name}", Payout.forfeit(p, bet)); assertEquals(650, p.credits); assertEquals(null, Payout.forfeit(p, RaceSetup(Mode.CAREER, Course.ALL[0]))); assertEquals(650, p.credits)
    }

    @Test fun theSameRacersTurnUp() {
        for (e in original["grids"].list) {
            val o = e.obj!!; val i = o["chapter"].int; val c = i?.let { Story.CHAPTERS[it] }; val tier = c?.tier ?: o["tier"].int!!
            val s = if (c != null) RaceSetup(Mode.STORY, Course.of(c.course)!!, tier = tier, skill = RaceSetup.STORY_SKILL[tier], spread = 0.08, seed = i * 31 + 7, chapter = i, feud = o["choice"].text == "refuse")
                else RaceSetup(Mode.QUICK, Course.of(o["course"].text)!!, rivals = o["rivals"].int!!, tier = tier, skill = RaceSetup.QUICK_SKILL[tier], fights = o["wreck"].flag!!, seed = o["seed"].int!!)
            val grid = s.grid(); assertEquals(o["l"].list.size, grid.size)
            o["l"].list.zip(grid).forEach { (x, g) -> val r = x.obj!!; assertEquals(r["name"].text, g.name); assertEquals(r["skill"].num!!, g.skill, 1e-9); assertEquals(r["aggro"].num!!, g.aggro, 1e-9); assertEquals(buildFrom(r["build"]).with(Slot.ENGINE, g.build[Slot.ENGINE]), buildFrom(g.build.toJson())); assertEquals(pilotFrom(r["pilot"]), g.pilot) }
        }
    }

    @Test fun oldBackupsStillLoad() {
        val b = SaveJson.read(original["backup"].toString()); val p = b.profiles.single(); val s = b.settings!!
        assertEquals("Old Hand", p.pilot.name); assertEquals("mireling", p.pilot.species); assertEquals(5, p.story.chapter); assertEquals(setOf(0, 1, 2, 3, 4), p.story.done); assertEquals("refuse", p.story.choice); assertNull(p.story.order); assertTrue(p.career.blacklisted)
        assertEquals(41.25, p.bestLaps.getValue("ochre"), 0.0); assertEquals(130.5, p.ghosts.getValue("ochre:3").time, 0.0); assertArrayEquals(IntArray(12) { it + 1 }, p.ghosts.getValue("ochre:3").path); assertEquals(setOf("drift3"), p.seen)
        assertEquals(Steering.TILT, s.steering); assertEquals(2, s.assist); assertTrue(s.farCamera); assertEquals(0.75, s.sharpness, 0.0); assertEquals(0.3, s.sound, 0.0)
        // and everything comes back out the way it went in
        val again = SaveJson.read(SaveJson.write(SaveData(s, b.profiles.toMutableList(), 0))); assertEquals(s, again.settings); assertEquals(state(p), state(again.profiles[0])); assertEquals(p.pilot, again.profiles[0].pilot); assertEquals(p.builds, again.profiles[0].builds); assertEquals(p.id, again.profiles[0].id)
    }

    @Test fun badBackupsSayWhy() {
        fun why(text: String) = runCatching { SaveJson.read(text) }.exceptionOrNull()?.message
        assertEquals("That file is not valid JSON.", why("{")); assertEquals("That file is not a Tetherburn backup.", why("{}")); assertEquals("That file is not a Tetherburn backup.", why("[1]"))
    }

    @Test fun aSharedLookLeavesThePartsAlone() {
        val a = profile(original["settles"].list[0].obj!!["before"]).build.with(Paint.MAIN, 0x123456); val b = profile(original["settles"].list[1].obj!!["before"]).build; val c = ShareCode.apply(ShareCode.of(a), b)!!
        assertEquals(0x123456, c[Paint.MAIN]); assertEquals(b.name, c.name); for (s in Slot.entries) assertEquals(b[s], c[s]); assertNull(ShareCode.apply("TB2nonsense", b)); assertNull(ShareCode.apply("", b))
    }

    @Test fun leaguesOpenInOrder() {
        val p = Profile(io.github.lionblaze55.tetherburn.core.data.Pilot()); assertTrue(Payout.open(p, 0, 0)); assertTrue(!Payout.open(p, 0, 1) && !Payout.open(p, 1, 0)); LEAGUES[0].races.indices.forEach { p.career.cleared += Payout.key(LEAGUES[0], it) }; assertTrue(Payout.open(p, 1, 0) && !Payout.open(p, 1, 1))
    }
}
