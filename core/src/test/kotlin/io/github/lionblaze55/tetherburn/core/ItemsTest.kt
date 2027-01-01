/*
 * Races with items on: where the boxes are, what each item does, and whether the best driver still
 * tends to win.
 */
package io.github.lionblaze55.tetherburn.core

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.data.Rivals
import io.github.lionblaze55.tetherburn.core.input.Hands
import io.github.lionblaze55.tetherburn.core.save.Settings
import io.github.lionblaze55.tetherburn.core.sim.Event
import io.github.lionblaze55.tetherburn.core.sim.Input
import io.github.lionblaze55.tetherburn.core.sim.Mine
import io.github.lionblaze55.tetherburn.core.sim.Power
import io.github.lionblaze55.tetherburn.core.sim.Powers
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceListener
import io.github.lionblaze55.tetherburn.core.sim.RaceRules
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.Rng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class ItemsTest {
    @Test fun everyCourseHasBoxesInTheClear() {
        for (c in Course.ALL) for (back in listOf(false, true)) {
            val t = Track(c, back); assertEquals(t.name, 8, t.boxes.count { !it.gold }); assertEquals(t.name, 1, t.boxes.count { it.gold })
            for (b in t.boxes) {
                assertNull("${t.name} gap", t.gapAt(b.s)); assertTrue("${t.name} wall", abs(b.d) < t.halfAt(b.s) - 2); assertTrue(b === t.items[b.id])
                t.island(b.s)?.let { q -> assertTrue("${t.name} fork", abs(b.d - q.c) > t.islandWidth(q, b.s) + 2) }
                for (o in t.obstacles) assertTrue("${t.name} rock", abs(t.ahead(o.s, b.s)) > o.r + 1 || abs(o.d - b.d) > o.r + 2 || o.swing != 0.0)
            }
        }
    }

    private val heard = ArrayList<Event>()
    /** Two pods doing 60 on a straight, the first [apart] metres behind the second. */
    private fun duel(apart: Double, fights: Boolean = true): Race {
        val race = Race(Track(Course.of("salt") ?: Course.ALL[1]), List(2) { Racer("r$it", Build(), Pilot(), ai = false) }, RaceRules(items = true, fights = fights), Rng(1)::next) { e, _, _, _, _ -> heard += e }
        race.t = 0.0; race.go = true; race.racers.forEachIndexed { i, r -> r.s = 40 + i * apart; r.d = 0.0; r.v = 60.0; r.y = race.track.heightAt(r.s, 0.0) + 1.6 }; return race
    }
    private fun Race.press(r: Racer) { r.input.item = true; step(); r.input.item = false }

    @Test fun burnCellAndPatchKit() {
        val race = duel(30.0); val r = race.racers[0]; r.power = Power.CELL; race.press(r); assertEquals(0.75, r.burn, 0.01); assertNull(r.power)
        r.hp = 0.5; r.power = Power.PATCH; race.step(); race.press(r); assertEquals(0.85, r.hp, 0.01); assertTrue(r.shield > 1.9)
    }

    /** A quick tap has to last long enough for a room's host to hear of it, and count once. */
    @Test fun oneTapIsOneUse() {
        val hands = Hands(); val out = Input(); hands.useItem(); val seen = (0 until 30).map { hands.read(1 / 60.0, Settings(), out); out.item }
        assertTrue(seen.take(6).all { it }); assertTrue(seen.drop(12).none { it })
    }

    /** Somebody out in front for a whole race gets a mix, never the same thing twice running, and few patch kits with nothing to patch. */
    @Test fun boxesGiveAMix() {
        fun draws(place: Int, hp: Double): List<Power> { val race = duel(30.0); val r = race.racers[2 - place]; return List(3000) { r.place = place; r.hp = hp; r.power = null; race.powers!!.open(r, race.track.boxes.first { !it.gold }); r.power!! } }
        for (place in 1..2) for (hp in listOf(0.4, 1.0)) {
            val got = draws(place, hp); val share = Power.entries.associateWith { p -> got.count { it == p } * 100 / got.size }; println("place $place, hull $hp: $share")
            assertTrue(got.zipWithNext().none { (a, b) -> a == b }); assertTrue(share.values.max() <= 50); assertTrue(share.values.count { it >= 10 } >= 3); if (hp == 1.0) assertTrue(share.getValue(Power.PATCH) <= 25)
        }
    }

    @Test fun aMineHurtsOnceAndNotTooMuch() {
        val race = duel(30.0); val (back, front) = race.racers; front.power = Power.MINE; race.press(front); assertEquals(1, race.powers!!.mines.size)
        repeat(40) { race.step() }; assertTrue(back.hp in 0.6..0.8); assertTrue(back.v in 20.0..60.0); assertTrue(race.powers!!.mines.isEmpty()); assertTrue(Event.MINED in heard)
        val hp = back.hp; race.powers!!.mines += Mine(race.track.wrap(back.s + 5), back.d, front, race.t); repeat(20) { race.step() }; assertEquals("safe for a moment", hp, back.hp, 1e-9)
        val calm = duel(30.0, fights = false); calm.racers[1].power = Power.MINE; calm.press(calm.racers[1]); repeat(40) { calm.step() }; assertEquals("no damage with wrecking off", 1.0, calm.racers[0].hp, 1e-9)
    }

    @Test fun aHarpoonPullsAndCanBeShakenOff() {
        fun gap(hook: Boolean, swerve: Boolean): Double {
            val race = duel(60.0); val (back, front) = race.racers; if (hook) { back.power = Power.HARPOON; race.press(back); assertEquals(front, back.hook) }
            repeat(150) { front.input.steer = if (swerve) (if (it / 20 % 2 == 0) 1.0 else -1.0) else 0.0; race.step() }; assertNull(if (hook) back.hook.takeIf { swerve } else back.hook); return front.s - back.s
        }
        val free = gap(false, false); val hooked = gap(true, false); val shaken = gap(true, true); println("60 m apart, 2.5 s later: $free free, $hooked hooked, $shaken shaken off")
        assertTrue(hooked < free - 12); assertTrue(shaken > hooked + 6)
        val gone = duel(60.0); val (hunter, prey) = gone.racers; hunter.power = Power.HARPOON; gone.press(hunter); gone.hurt(hunter, 2.0); assertNull("a wreck lets go", gone.powers!!.hookedBy(prey))
        val alone = duel(200.0); alone.racers[0].power = Power.HARPOON; alone.press(alone.racers[0]); assertNotNull("kept when nobody is in reach", alone.racers[0].power)
    }

    /** A seeker goes for whoever leads, and a kick as it strikes throws it off. */
    @Test fun aSeekerStrikesTheLeaderUnlessTheyGetAKick() {
        fun chase(dodge: Boolean): Racer {
            val race = duel(150.0); val (back, front) = race.racers; race.order.sortByDescending { it.s }; heard.clear(); back.power = Power.SEEKER; race.press(back); assertEquals(front, race.powers!!.seeker!!.prey); assertNull(back.power)
            var n = 0; while (race.powers!!.seeker != null && n++ < 900) { front.d = 0.0; if (dodge && race.powers!!.seeker!!.over > Powers.HANG - 0.2) front.kick = 0.5; race.step() }; assertTrue("it never got there", n < 900); assertTrue(Event.STRUCK in heard); return front
        }
        val hit = chase(false); val clear = chase(true); assertTrue("${hit.hp}", hit.hp in 0.7..0.9); assertTrue("${hit.v} ${clear.v}", hit.v < clear.v * 0.7); assertEquals(1.0, clear.hp, 1e-9)
        val race = duel(150.0); race.order.sortByDescending { it.s }; race.racers[1].power = Power.SEEKER; race.press(race.racers[1]); assertNotNull("the leader has no use for one", race.racers[1].power)
    }

    /** There is time to do something about a pulse. If you don't, it stalls you for a moment. */
    @Test fun aPulseStallsEveryoneInFrontForAMoment() {
        class Fate(val far: Double, val stalled: Boolean, val boosted: Boolean)
        fun fate(pulse: Boolean, ready: Racer.() -> Unit = {}): Fate {
            val race = duel(60.0); val (back, front) = race.racers; if (pulse) { back.power = Power.PULSE; race.press(back); assertEquals("there is a warning first", 0.0, front.stall, 1e-9) }
            val from = front.s; while (race.t < Powers.CHARGE - 0.1) { front.d = 0.0; race.step() }; front.burn = 0.8; front.ready(); repeat(12) { front.d = 0.0; race.step() }; val stalled = front.stall > 0
            front.input.boost = true; race.step(); val boosted = front.boosting; front.input.boost = false; repeat(180) { front.d = 0.0; race.step() }; assertTrue(front.stall <= 0); assertEquals(0.0, back.stall, 1e-9); return Fate(front.s - from, stalled, boosted)
        }
        val free = fate(false); val caught = fate(true); println("three seconds on: ${free.far} m free, ${caught.far} m stalled"); assertTrue(free.boosted && !free.stalled); assertTrue(caught.stalled && !caught.boosted); assertTrue(caught.far < free.far - 15)
        assertTrue("a kick throws it off", !fate(true) { kick = 0.5 }.stalled); assertTrue("so does a shield", !fate(true) { shield = 1.0 }.stalled); assertTrue("a full bar breaks out of it", fate(true) { burn = 1.0 }.boosted)
    }

    /** One way out of everything: a mine or a harpoon does nothing to a pod with a kick. */
    @Test fun aKickThrowsOffEverything() {
        val race = duel(60.0); val (back, front) = race.racers; race.powers!!.mines += Mine(race.track.wrap(back.s + 5), back.d, front, race.t); back.kick = 1.0; repeat(20) { race.step() }; assertEquals(1.0, back.hp, 1e-9)
        val hook = duel(60.0); hook.racers[0].power = Power.HARPOON; hook.press(hook.racers[0]); assertNotNull(hook.racers[0].hook); hook.racers[1].kick = 0.5; hook.step(); assertNull(hook.racers[0].hook)
    }

    /** What an item gains whoever uses it, or costs whoever it is used on, twelve seconds later. */
    @Test fun everyItemIsWorthUsing() {
        fun after(course: Course, seed: Int, who: Int, act: Race.() -> Unit): Double {
            val g = Rng(seed); val track = Track(course); val field = List(2) { Racer("$it", Rivals.build(g, 1, "x"), Rivals.pilot(g, "x"), ai = true, skill = 0.9) }
            val race = Race(track, field, RaceRules(laps = 9, items = true), g::next); while (race.t < 15) { field.forEach { it.power = null }; race.step() }
            val (a, b) = field; b.s = a.s + 50; for (r in field) { r.d = 0.0; r.v = 60.0; r.hp = 1.0; r.burn = 0.2; r.tetherburn = 0.0; r.respawn = 0.0; r.shield = 0.0; r.boosting = false; r.kick = 0.0; r.y = track.heightAt(r.s, 0.0) + 1.6 }
            val from = field[who].s; race.act(); repeat(720) { race.step(); field.forEach { it.power = null } }; return field[who].s - from
        }
        fun Racer.give(p: Power) { power = p; aiHold = 9.0 }
        fun worth(name: String, who: Int, act: Race.() -> Unit): Double {
            val gains = Course.ALL.flatMap { c -> (1..8).map { (after(c, it, who, act) - after(c, it, who) {}) / 75 } }.sorted(); val mid = gains.subList(gains.size / 4, gains.size * 3 / 4).average(); println("item %s: %+.2f s".format(name, mid)); return mid
        }
        assertTrue(worth("Burn cell", 0) { racers[0].give(Power.CELL) } > 0.3); assertTrue(worth("Overcharge", 0) { racers[0].give(Power.OVERCHARGE) } > 0.8)
        assertTrue(worth("Harpoon, firing", 0) { racers[0].give(Power.HARPOON) } > 0.2); assertTrue(worth("Harpoon, hooked", 1) { racers[0].give(Power.HARPOON) } < 0.1)
        assertTrue(worth("Mine, hit", 0) { powers!!.mines += Mine(track.wrap(racers[0].s + 4), 0.0, racers[1], t) } < -0.5)
    }

    /** Many races with the same grids, as close as a Fair quick race with the best driver as the player, with items off and on. -Ptetherburn.races=960 gives numbers worth reading. */
    @Test fun theBestStillTendToWin() {
        val races = Integer.getInteger("tetherburn.races", 48)
        class Tally { var wins = 0; var place = 0.0; var link = 0.0; var changes = 0; var time = 0.0; var last = 0.0; var blow = 0.0; val used = HashMap<String, Int>() }
        fun run(items: Boolean) = Tally().also { a ->
            for (n in 0 until races) {
                val g = Rng(n * 97 + 5); val track = Track(Course.ALL[n % Course.ALL.size], n / Course.ALL.size % 2 == 1)
                val order = (0 until 8).sortedBy { g.next() }
                val field = order.map { i -> Racer("$i", Rivals.build(g, 1, "x"), Rivals.pilot(g, "x"), ai = true, skill = 0.84 + i * 0.013, aggro = if (i % 4 == 1) 0.5 else 0.0, local = i == 7) }
                val race = Race(track, field, RaceRules(laps = 3, items = items, untilAllFinish = true), g::next, RaceListener { e, _, _, _, v -> val k = if (e == Event.USE) Power.entries[v.toInt()].name else if (e == Event.MINED || e == Event.UNHOOKED) "$e${v.toInt()}" else if (e == Event.BOX || e == Event.BLOWUP) e.name else null; if (k != null) a.used.merge(k, 1, Int::plus) })
                var leader: Racer? = null; while (field.any { !it.finished } && race.t < 400) { race.step(); if (race.go && race.order[0] !== leader) { leader = race.order[0]; a.changes++ } }
                val best = field.first { it.name == "7" }; if (best.finishPlace == 1) a.wins++; a.place += best.finishPlace.toDouble() / races
                val x = field.map { it.name.toDouble() }; val y = field.map { it.finishPlace.toDouble() }; val mx = x.average(); val my = y.average()
                a.link -= x.indices.sumOf { (x[it] - mx) * (y[it] - my) } / sqrt(x.sumOf { (it - mx) * (it - mx) } * y.sumOf { (it - my) * (it - my) }) / races
                val t = field.map { it.finishTime }; a.time += t.min() / races; a.last += (t.max() - t.min()) / races
            }
        }
        val off = run(false); val on = run(true)
        for ((name, a) in listOf("off" to off, "on" to on)) println("items $name: best driver won ${a.wins * 100 / races}%%, came %.2f on average, skill counts %.2f, %.1f lead changes, winner %.1f s, last +%.1f s, %s".format(a.place, a.link, a.changes.toDouble() / races, a.time, a.last, a.used.mapValues { "%.1f".format(it.value.toDouble() / races) }.toSortedMap()))
        assertTrue(on.link > off.link * 0.6); assertTrue(on.used.keys.containsAll(Power.entries.map { it.name }))
    }
}
