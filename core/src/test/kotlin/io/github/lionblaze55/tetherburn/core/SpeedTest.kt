/*
 * Races at other speeds than normal: everyone still gets round every course, and it takes as long as it should.
 */
package io.github.lionblaze55.tetherburn.core

import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Rivals
import io.github.lionblaze55.tetherburn.core.race.Speed
import io.github.lionblaze55.tetherburn.core.race.recordKey
import io.github.lionblaze55.tetherburn.core.sim.Event
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceRules
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.Rng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedTest {
    /** Winning times, and how often someone fell in a gap, over every course both ways. */
    private fun drive(speed: Speed): Pair<List<Double>, Int> {
        var falls = 0
        val times = Course.ALL.flatMap { c -> listOf(false, true).map { Track(c, it) } }.map { track ->
            val g = Rng(31); val field = List(8) { Racer("$it", Rivals.build(g, 1, "x"), Rivals.pilot(g, "x"), ai = true, skill = 0.84 + it * 0.013) }
            val race = Race(track, field, RaceRules(laps = 2, untilAllFinish = true, speed = speed.of), g::next, { e, r, _, _, _ -> if (e == Event.BLOWUP && track.gapAt(r!!.s) != null) falls++ })
            while (field.any { !it.finished } && race.t < 400) race.step()
            assertTrue("${track.name} at ${speed.label}", field.all { it.finished }); field.minOf { it.finishTime }
        }
        return times to falls
    }

    @Test fun everyCourseWorksAtEverySpeed() {
        val (full, _) = drive(Speed.FAST)
        for (s in Speed.entries) {
            val (laps, falls) = drive(s); val slower = laps.zip(full).map { (a, b) -> a / b }.average(); println("${s.label}: %.0f s for two laps, %.2f times as long, $falls falls".format(laps.average(), slower))
            assertEquals(s.label, 1 / s.of, slower, 0.2); assertTrue("${s.label} falls", falls <= 8)
        }
    }

    @Test fun eachSpeedHasItsOwnRecords() {
        val c = Course.ALL[0]; val plain = recordKey(c, false, Speed.FAST, false); assertEquals("$plain-r", recordKey(c, true, Speed.FAST, false)); assertEquals(3, Speed.entries.map { recordKey(c, false, it, false) }.toSet().size); assertEquals("$plain-even", recordKey(c, false, Speed.FAST, true))
    }
}
