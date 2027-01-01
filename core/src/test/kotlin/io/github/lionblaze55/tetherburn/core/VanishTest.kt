/* Nothing on the road may pop in or out near a racer: what drives along comes and goes through the sky, and what breaks is gone for everyone. */
package io.github.lionblaze55.tetherburn.core

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.sim.Event
import io.github.lionblaze55.tetherburn.core.sim.Obstacle
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceListener
import io.github.lionblaze55.tetherburn.core.sim.RaceRules
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.STEP
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.Rng
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VanishTest {
    /** From one step to the next, everything that moves is about where it was, unless it is high up in the sky. */
    @Test fun nothingJumps() {
        for (c in Course.ALL) for (back in listOf(false, true)) { val t = Track(c, back); for (o in t.roamers + t.obstacles) for (n in 0 until 2400) {
            val a = n * STEP; val b = a + STEP; val gone = hypot(t.ahead(o.sAt(b), o.sAt(a)), o.dAt(b) - o.dAt(a)) + abs(o.rise(b) - o.rise(a))
            assertTrue("${c.name}: a ${o.kind} jumps $gone m at ${o.rise(a)} m up", gone < 3 || o.rise(a) > 80 && o.rise(b) > 80)
        } }
    }

    private fun racer(name: String) = Racer(name, Build(), Pilot(), ai = false, local = true)
    private fun Racer.at(s: Double, d: Double, race: Race) { this.s = s; this.d = d; v = 75.0; y = race.track.heightAt(s, d) + 1.6; yaw = 0.0; drive = 0.0; air = 0.0; vy = 0.0; shield = 0.0; hitT = 0.0 }

    /** One racer smashes a rock, and the next flies through where it was. Much later it's back. */
    @Test fun whatIsBrokenIsGoneForAll() {
        val a = racer("A"); val b = racer("B"); val said = ArrayList<Pair<Event, Racer?>>(); val race = Race(Track(Course.of("salt")!!), listOf(a, b), RaceRules(laps = 99), Rng(3)::next, RaceListener { e, r, _, _, _ -> said += e to r }); while (!race.go) race.step()
        val rock = race.track.obstacles.first { it.kind == Obstacle.Kind.ROCK }
        fun through(r: Racer, other: Racer, burning: Boolean) { said.clear(); other.at(rock.s + 900, 0.0, race); r.at(rock.s - 12, rock.d, race); repeat(20) { r.d = rock.d; if (burning) { r.tetherburn = 2.0; r.tetherburnFull = 3.0 }; race.step() }; r.tetherburn = 0.0 }
        through(a, b, true); assertTrue(said.any { it.first == Event.SMASH }); assertEquals(0.0, race.whole(rock), 1e-9)
        through(b, a, false); assertTrue("hit something that isn't there", said.none { it.first == Event.HIT })
        repeat((34 / STEP).toInt()) { race.step() }; assertEquals(1.0, race.whole(rock), 1e-9); b.touched.fill(0); through(b, a, false); assertTrue("it never came back", said.any { it.first == Event.HIT })
    }
}
