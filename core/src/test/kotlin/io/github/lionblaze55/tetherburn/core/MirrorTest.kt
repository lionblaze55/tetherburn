/*
 * A race in a room, with the host and a guest side by side and a slow network between them.
 */
package io.github.lionblaze55.tetherburn.core

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.data.Rivals
import io.github.lionblaze55.tetherburn.core.net.Member
import io.github.lionblaze55.tetherburn.core.net.Mirror
import io.github.lionblaze55.tetherburn.core.net.Move
import io.github.lionblaze55.tetherburn.core.net.Reins
import io.github.lionblaze55.tetherburn.core.net.RoomRules
import io.github.lionblaze55.tetherburn.core.net.entryFrom
import io.github.lionblaze55.tetherburn.core.net.snapshot
import io.github.lionblaze55.tetherburn.core.net.toJson
import io.github.lionblaze55.tetherburn.core.save.obj
import io.github.lionblaze55.tetherburn.core.sim.Event
import io.github.lionblaze55.tetherburn.core.sim.Input
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceListener
import io.github.lionblaze55.tetherburn.core.sim.RaceRules
import io.github.lionblaze55.tetherburn.core.sim.STEP
import io.github.lionblaze55.tetherburn.core.sim.Team
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.Rng
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max

class MirrorTest {
    @Test fun aGuestSeesTheSameRace() = race(false, 1.0, "ochre")
    @Test fun aGuestSeesTheSameItems() = race(true, 0.65, "ochre")
    /** Magnets, waves, repulsors and the rest have to agree on both sides. */
    @Test fun aGuestSeesTheSameCourses() { for (c in Course.ALL) race(false, 1.0, c.id) }

    private fun race(items: Boolean, speed: Double, course: String) {
        val people = listOf(Member("host", Pilot("Hana"), Build(), host = true, help = 0.15), Member("p1", Pilot("Gus"), Build(), mapOf("engine:scrapjet" to 2), help = 0.8))
        val bots = Rivals.NAMES.take(6).mapIndexed { i, n -> Member.bot("b$i", n, 1, if (i % 2 == 0) Team.BLUE else Team.ORANGE) }
        val grid = RoomRules(teams = items).grid(people + bots, 99); val sent = grid.map { entryFrom(Json.parseToJsonElement(it.toJson().toString()).obj!!) }; assertEquals(8, sent.size)
        val track = Track(Course.of(course)!!); val news = ArrayList<JsonElement>(); val said = ArrayList<Event>()
        val host = Race(track, grid.map { it.racer(it.netId == "host") }, RaceRules(untilAllFinish = true, rubberBand = false, comebacks = true, items = items, speed = speed), Rng(5)::next, RaceListener { e, r, o, i, v -> said += e; Mirror.event(e, r, o, i, v)?.let { news.add(it) } })
        val guest = Race(track, sent.map { it.racer(it.netId == "p1") }, RaceRules(untilAllFinish = true, rubberBand = false, comebacks = true, remote = true, items = items, speed = speed), Rng(11)::next); val heard = ArrayList<Event>(); var used = 0; val mirror = Mirror(guest, RaceListener { e, r, _, _, _ -> heard += e; if (e == Event.USE && r === guest.player) used++ })
        host.racers.zip(guest.racers).forEach { (a, b) -> assertEquals(a.stats.top, b.stats.top, 1e-9); assertEquals(a.name, b.name); assertEquals(a.help, b.help) }; assertEquals(listOf(0.15, 0.8), host.racers.takeLast(2).map { it.help })

        val hana = host.racers[6]; val gus = host.racers[7]; val me = guest.player!!; assertEquals("Gus", me.name); val hands = Rng(3)
        // 40 ms each way, give or take 15
        val down = ArrayDeque<Pair<Double, JsonObject>>(); val up = ArrayDeque<Pair<Double, Move>>(); val reins = Reins(); var now = 0.0; var worst = 0.0; var total = 0.0; var n = 0; var step = 0; val seen = ArrayDeque<DoubleArray>(); val back = DoubleArray(8) { -1.0 }
        fun drive(race: Race, i: Int, into: Input) { val r = race.racers[i]; r.ai = true; race.think(r); r.ai = false; if (r.input !== into) error("") }
        while (host.t < 45) {
            drive(host, 6, hana.input); while (up.isNotEmpty() && up.first().first <= now) reins.add(up.removeAt(0).second); reins.take(host.t, gus.input)
            host.step(); if (++step % 3 == 0) { down += (now + hands.range(0.025, 0.055)) to Json.parseToJsonElement(snapshot(host, news).toString()).obj!!; news.clear() }
            now += STEP; while (down.isNotEmpty() && down.first().first <= now) mirror.hear(down.removeAt(0).second, now, 0.08)
            drive(guest, 7, me.input); up += (now + hands.range(0.025, 0.055)) to me.input.let { Move(mirror.due, it.steer, it.boost, it.drift, it.item, me.tier) }; mirror.frame(STEP, now); seen += doubleArrayOf(guest.t, me.s, me.d)
            // coming back from a wreck can be past a gap, which takes a moment to hear about
            for (i in 0..7) if (host.racers[i].respawn > 0 || guest.racers[i].respawn > 0) back[i] = now
            // a guest's race runs ahead: hold what it saw against how things are here once that moment comes
            var mine: DoubleArray? = null; while (seen.isNotEmpty() && seen.first().let { it[0] <= host.t }) mine = seen.removeAt(0)
            if (mine != null && host.t > 1 && now - back[7] > 0.3) { val off = abs(mine[1] - gus.s) + abs(mine[2] - gus.d); worst = max(worst, off); total += off; n++ }
            // and everyone else is not far ahead of where they are here
            if (host.t > 1) for (i in 0..6) { val a = host.racers[i]; if (now - back[i] > 0.3) assertTrue("${a.name} ${a.s} ${guest.racers[i].s}", a.s - guest.racers[i].s in -30.0..30.0) }
        }
        // everything still on its way, and one last snapshot: two racers could have swapped places in between
        down.forEach { mirror.hear(it.second, now, 0.08) }
        mirror.hear(Json.parseToJsonElement(snapshot(host, news).toString()).obj!!, now, 0.08); mirror.frame(STEP, now)
        if (items) {
            for (e in listOf(Event.USE, Event.MINED, Event.UNHOOKED, Event.STRUCK, Event.STALLED)) assertEquals("$e", said.count { it == e }, heard.count { it == e }); assertTrue("the guest used some of its own", used > 0); assertEquals(host.racers.map { it.power }, guest.racers.map { it.power })
            assertEquals(host.powers!!.mines.size, guest.powers!!.mines.size); assertEquals(host.racers.map { it.hook?.id }, guest.racers.map { it.hook?.id })
        }
        println("$course: a guest's own pod is %.1f m from where the host has it, %.0f m at worst".format(total / n, worst))
        for (e in listOf(Event.TRICK, Event.TRICKED, Event.SLING, Event.SNAP)) { val a = said.count { it == e }; val b = heard.count { it == e }; assertTrue("$e $a $b", abs(a - b) <= max(5, a / 7)) }
        assertTrue(total / n < 4); assertTrue(worst < 40); assertEquals(1, heard.count { it == Event.GO }); assertTrue(heard.count { it == Event.BLOWUP } >= host.racers.sumOf { it.blowups } - 1)
        assertEquals(host.racers.map { it.place }, guest.racers.map { it.place }); assertEquals(host.racers.map { it.lap }, guest.racers.map { it.lap })
    }

    /** Whoever is told about a finish on a guest's machine can already say which place it was. */
    @Test fun aGuestKnowsItsPlaceAsItFinishes() {
        val people = listOf("host", "p1").map { Member(it, Pilot(it), Build(), host = it == "host") }; val grid = RoomRules().grid(people + Rivals.NAMES.take(4).mapIndexed { i, n -> Member.bot("b$i", n, 1, Team.BLUE) }, 7)
        val track = Track(Course.of("bantam")!!); val rules = { far: Boolean -> RaceRules(laps = 1, untilAllFinish = true, remote = far) }; val news = ArrayList<JsonElement>(); val places = HashMap<Int, Int>()
        val host = Race(track, grid.map { it.racer(it.netId == "host") }, rules(false), Rng(5)::next, RaceListener { e, r, o, i, v -> Mirror.event(e, r, o, i, v)?.let { news.add(it) } })
        val guest = Race(track, grid.map { it.racer(it.netId == "p1") }, rules(true), Rng(6)::next); val mirror = Mirror(guest, RaceListener { e, r, _, _, _ -> if (e == Event.FINISH) places[r!!.id] = r.finishPlace })
        var step = 0; while (!host.over && host.t < 200) { for (r in host.racers) if (r.human) { r.ai = true; host.think(r); r.ai = false }; host.step(); if (++step % 3 == 0) { mirror.hear(Json.parseToJsonElement(snapshot(host, news).toString()).obj!!, step * STEP, 0.0); news.clear() } }
        mirror.hear(Json.parseToJsonElement(snapshot(host, news).toString()).obj!!, step * STEP, 0.0)
        val theirs = host.racers.filter { it.finished }.associate { it.id to it.finishPlace }; assertTrue(theirs.size >= 2 && guest.player!!.id in theirs); assertEquals(theirs, places)
    }
}
