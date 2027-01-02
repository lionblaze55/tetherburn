/* What the air, magnets and water on a course do to a pod, what snapping a Tetherburn is worth, and that pods bounce. */
package io.github.lionblaze55.tetherburn.core

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.HALF_WIDTH
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.sim.Event
import io.github.lionblaze55.tetherburn.core.sim.Field
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceListener
import io.github.lionblaze55.tetherburn.core.sim.RaceRules
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.sim.Zone
import io.github.lionblaze55.tetherburn.core.util.Rng
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HoverTest {
    private fun racer(name: String) = Racer(name, Build(), Pilot(), ai = false, local = true)
    private fun race(course: String, vararg racers: Racer, listener: RaceListener = RaceListener { _, _, _, _, _ -> }) = Race(Track(Course.of(course)!!), racers.toList(), RaceRules(laps = 9), Rng(3)::next, listener).apply { while (!go) step() }
    private fun Racer.at(s: Double, d: Double, race: Race, v: Double = 75.0) { this.s = s; this.d = d; this.v = v; y = race.track.heightAt(s, d) + 1.6; yaw = 0.0; drive = 0.0; air = 0.0; vy = 0.0 }

    /** How far a pod gets in a second and a half from the start of a zone, kept [across] it, and the most it was lifted. */
    private fun through(course: String, kind: Zone.Kind, boost: Boolean = false, across: (Zone) -> Double = { (maxOf(it.left, -9.0) + minOf(it.right, 9.0)) / 2 }): Triple<Double, Double, Field> {
        val me = racer("P"); val race = race(course, me); val z = race.track.zones.first { it.kind == kind }; var lift = 0.0; var felt = Field.NONE
        me.burn = 0.9; me.at(z.from + 8, across(z), race); val from = me.s
        repeat(75) { me.d = across(z); me.input.boost = boost; race.step(); if (abs(me.lift) > abs(lift)) lift = me.lift; if (me.field != Field.NONE) felt = me.field }
        return Triple(me.s - from, lift, felt)
    }

    @Test fun gasChokesUnlessItBurns() { val (slow, _, a) = through("sink", Zone.Kind.GAS); val (quick, _, b) = through("sink", Zone.Kind.GAS, boost = true); assertEquals(Field.GAS, a); assertEquals(Field.FIRE, b); assertTrue("$slow $quick", quick > slow * 1.5) }
    @Test fun aurorasLift() { val (_, lift, f) = through("frost", Zone.Kind.AURORA) { 0.0 }; assertEquals(Field.AURORA, f); assertTrue("$lift", lift > 1.8) }
    @Test fun magnetsPullBothWays() {
        fun far(way: Int): Double { var k = 0; return through("works", Zone.Kind.MAG) { z -> if (k++ == 0) lane = Track(Course.of("works")!!).zones.first { it.from == z.from && it.push == way.toDouble() }.let { (it.left + it.right) / 2 }; lane }.first }
        val on = far(1); val off = far(-1); assertTrue("$on $off", on > off + 30)
    }
    private var lane = 0.0

    @Test fun wavesAreForSurfing() {
        val z = Track(Course.of("tide")!!).zones.first { it.kind == Zone.Kind.TIDE }; val t = (0..70).map { it / 10.0 }.maxBy { abs(z.edge(it) - z.left) }; val edge = z.edge(t); val back = if (z.right > z.left) -1 else 1
        assertEquals(Field.SURF, z.field(edge + back * 2.5, t, z.middle, false)); assertEquals(Field.DEEP, z.field(edge + back * 9, t, z.middle, false)); assertEquals(Field.NONE, z.field(edge - back * 2, t, z.middle, false))
    }

    /** How far on a pod is [after] seconds from lighting a Tetherburn that it snaps with [left] seconds to go, or never. */
    private fun tetherburn(left: Double?, after: Double = 6.0): Double {
        val me = racer("P"); val race = race("salt", me); me.at(600.0, 0.0, race); me.burn = 1.0; val from = me.s; var k = 0.0
        while (k < after) { k += 1.0 / 60; me.d = 0.0; me.hitT = 9.0; me.input.boost = if (me.tetherburn <= 0) k < 0.1 else left != null && me.tetherburn < left; race.step() }
        return me.s - from
    }
    @Test fun theLaterTheSnapTheFurther() { val none = tetherburn(null); val last = tetherburn(0.2); val half = tetherburn(1.7); println("    ## after 6 s: burned out %.0f m, snapped at the end %.0f m, half way %.0f m".format(none, last, half)); assertTrue(last > none + 15); assertTrue(none > half) }

    @Test fun theBlastThrowsOthersAside() {
        val me = racer("P"); val near = racer("N"); val far = racer("F"); var rams = 0; val race = race("salt", me, near, far) { e, _, _, _, _ -> if (e == Event.RAM) rams++ }
        me.at(600.0, 0.0, race); near.at(604.0, 9.0, race); far.at(650.0, 0.0, race); listOf(near, far).forEach { it.shield = 0.0; it.hp = 1.0 }
        me.tetherburn = 2.0; me.tetherburnFull = 3.0; me.input.boost = false; race.step(); me.input.boost = true; race.step()
        assertTrue(near.hp < 0.8 && near.hp > 0); assertEquals(1.0, far.hp, 1e-9); assertEquals(1, rams); assertEquals(0.0, me.tetherburn, 1e-9); assertTrue(me.kick > 0)
    }

    @Test fun podsBounce() {
        val a = racer("A"); val b = racer("B"); var bounced = 0; val race = race("salt", a, b) { e, _, _, _, _ -> if (e == Event.BUMP) bounced++ }; val wide = HALF_WIDTH + HALF_WIDTH
        repeat(40) { race.step() }; a.at(600.0, -wide * 0.47, race); b.at(600.0, wide * 0.47, race); a.drive = 0.04; b.drive = -0.04; repeat(30) { race.step() }
        assertEquals(1, bounced); assertTrue("${b.d - a.d} $wide", b.d - a.d > wide + 1.2); assertEquals(1.0, minOf(a.hp, b.hp), 1e-9)
    }
}
