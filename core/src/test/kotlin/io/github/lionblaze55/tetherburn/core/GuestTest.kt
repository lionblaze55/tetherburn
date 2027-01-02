/*
 * Checks that a room is fair to guests: one who is just as good as three others at the host, but has a network in
 * between, wins as often as they do. If this fails, something a guest does gets lost or comes too late.
 */
package io.github.lionblaze55.tetherburn.core

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.data.Upkeep
import io.github.lionblaze55.tetherburn.core.net.Mirror
import io.github.lionblaze55.tetherburn.core.net.Move
import io.github.lionblaze55.tetherburn.core.net.Reins
import io.github.lionblaze55.tetherburn.core.net.snapshot
import io.github.lionblaze55.tetherburn.core.sim.Input
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceListener
import io.github.lionblaze55.tetherburn.core.sim.RaceRules
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.STEP
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.Rng
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max

class GuestTest {
    /** Somebody good, [race] and all, who lets go of a drift just after it turns pink and does a trick in every jump. */
    private class Driver(val race: Race, val r: Racer, val rng: Rng) {
        private val moves = ArrayDeque<Input>(); private var drifting = false; private var wobble = 0.0; private var wobbleT = 0.0
        fun drive() {
            r.ai = true; r.skill = 0.97; race.think(r); r.ai = false; val i = r.input; wobbleT -= STEP; if (wobbleT <= 0) { wobbleT = 0.9; wobble = rng.range(-0.1, 0.1) }; r.aiError = 0.0; r.aiOffset = wobble * 14
            var drift = i.drift; if (r.drift != 0.0) drift = r.tier < 3 || r.tierT < 0.05 else if (r.air > 0.05) drift = !drifting && r.trick <= 0 && race.airLeft(r) > 0.62
            moves.addLast(Input().apply { steer = i.steer + wobble * 0.25; this.drift = drift; boost = i.boost; item = i.item }); if (moves.size > 5) moves.removeFirst()
            moves.first().let { i.steer = it.steer; i.drift = it.drift; i.boost = it.boost; i.item = it.item }; drifting = i.drift
        }
    }

    /** The place a guest [away] seconds from the host comes in. */
    private fun race(course: Course, seed: Int, away: Double): Int {
        val net = Rng(seed); val luck = Rng(seed * 131 + 7); val guest = seed % 4; val track = Track(course); val news = ArrayList<JsonElement>()
        fun racers(local: Int) = List(4) { Racer("$it", Build(), Pilot(), ai = false, local = it == local, netId = "$it", upkeep = Upkeep.EVEN) }
        fun rules(remote: Boolean) = RaceRules(laps = course.laps, comebacks = true, rubberBand = false, untilAllFinish = true, items = true, remote = remote)
        val host = Race(track, racers(-1), rules(false), luck::next, RaceListener { e, r, o, i, v -> Mirror.event(e, r, o, i, v)?.let { news.add(it) } }); val there = Race(track, racers(guest), rules(true), Rng(seed + 50)::next); val mirror = Mirror(there, RaceListener { _, _, _, _, _ -> })
        val drivers = List(4) { i -> if (i == guest) Driver(there, there.racers[i], Rng(seed * 17 + i)) else Driver(host, host.racers[i], Rng(seed * 17 + i)) }
        val down = ArrayDeque<Pair<Double, JsonObject>>(); val up = ArrayDeque<Pair<Double, Move>>(); val reins = Reins(); var now = 0.0; var step = 0; var sent = emptyList<Boolean>()
        /** Messages take about as long as each other, and never overtake. */
        fun arrives(before: Double?) = max(now + away * net.range(0.85, 1.15), before ?: 0.0)
        while (!host.over && host.t < 400) {
            drivers.forEachIndexed { i, d -> if (i != guest) d.drive() }; while (up.isNotEmpty() && up.first().first <= now) reins.add(up.removeFirst().second); reins.take(host.t, host.racers[guest].input)
            host.step(); if (++step % 3 == 0) { down.addLast(arrives(down.lastOrNull()?.first) to snapshot(host, news)); news.clear() }
            now += STEP; while (down.isNotEmpty() && down.first().first <= now) mirror.hear(down.removeFirst().second, now, away * 2)
            drivers[guest].drive(); val i = there.racers[guest].input; val buttons = listOf(i.boost, i.drift, i.item)
            if (step % 2 == 0 || buttons != sent) { sent = buttons; up.addLast(arrives(up.lastOrNull()?.first) to Move(mirror.due, i.steer, i.boost, i.drift, i.item, there.racers[guest].tier)) }; mirror.frame(STEP, now)
        }
        return host.racers[guest].place
    }

    @Test fun aGuestWinsAsOftenAsTheRest() {
        for (away in listOf(0.03, 0.1)) {
            val places = Course.ALL.flatMap { c -> (1..8).map { c to it } }.parallelStream().map { (c, seed) -> race(c, seed, away) }.toList(); val wins = places.count { it == 1 } * 100 / places.size
            println("%.0f ms from the host, a guest as good as three others wins %d%% of the time, and comes %.2f of 4 on average".format(away * 1000, wins, places.average())); assertTrue("$wins", wins in 13..37); assertEquals(2.5, places.average(), 0.35)
        }
    }

    /** A tap that is over before the next message is due still arrives, and moves wait for their moment. */
    @Test fun noTapIsLost() {
        val reins = Reins(); val hands = Input(); reins.add(Move(1.0, 0.5, true, false, false)); reins.add(Move(1.0 + STEP, 0.2, false, false, false))
        reins.take(0.9, hands); assertEquals(false, hands.boost); reins.take(1.0, hands); assertEquals(true, hands.boost); reins.take(1.0 + STEP, hands); assertEquals(false, hands.boost)
        reins.add(Move(2.0, 0.0, true, false, false)); reins.add(Move(2.0 + STEP, 0.0, false, false, false)); reins.take(2.5, hands); assertEquals("late", true, hands.boost); reins.take(2.5 + STEP, hands); assertEquals(false, hands.boost)
    }
}
