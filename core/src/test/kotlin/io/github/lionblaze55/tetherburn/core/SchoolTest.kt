/*
 * Flight school: every step of every lesson can be done, the clock only stops until you have a go, the coach can
 * show each step, and nobody gets stuck or wrecked by doing nothing.
 */
package io.github.lionblaze55.tetherburn.core

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.race.LESSONS
import io.github.lionblaze55.tetherburn.core.race.Lesson
import io.github.lionblaze55.tetherburn.core.race.Mode
import io.github.lionblaze55.tetherburn.core.race.Outcome
import io.github.lionblaze55.tetherburn.core.race.Payout
import io.github.lionblaze55.tetherburn.core.race.School
import io.github.lionblaze55.tetherburn.core.save.Profile
import io.github.lionblaze55.tetherburn.core.sim.Event
import io.github.lionblaze55.tetherburn.core.sim.Input
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceListener
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.STEP
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.Rng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SchoolTest {
    private class Visit(val lesson: Lesson, seed: Int = 3) {
        val setup = lesson.setup(); val me = Racer("me", Build(), Pilot(), ai = false, local = true); var wrecks = 0; var seconds = 0.0; val hands = Input()
        val race = Race(Track(lesson.course), setup.grid().map { it.racer() } + me, setup.rules(0.5), Rng(seed)::next); val school = School(lesson, race)
        init { race.listener = RaceListener { e, r, o, _, x -> if (e == Event.BLOWUP && r === me) wrecks++; school.on(e, r, o, x) } }
        private var owed = 0.0
        fun step() { seconds += STEP; if (school.drive(hands)) { owed += school.pace(); while (owed >= 1) { owed--; me.input.steer = hands.steer; me.input.boost = hands.boost; me.input.drift = hands.drift; me.input.item = hands.item; race.step(); school.tick() } } }
    }

    @Test fun everyLessonCanBePassed() {
        for (l in LESSONS) {
            val v = Visit(l); val took = ArrayList<String>(); var at = 0; var since = 0.0
            while (!v.school.done && v.seconds < 400) { v.school.auto(v.hands); v.step(); if (v.school.index != at || v.school.done) { took += "%.0f".format(v.seconds - since); since = v.seconds; at = v.school.index } }
            println("    ## %-8s %4.0f m, %3.0f s in all, steps %s, %d wrecks, at step %d with %.2f of %.0f: %s".format(l.id, v.race.track.length, v.seconds, took, v.wrecks, v.school.index + 1, v.school.progress, v.school.step.need, v.school.tip))
        }
        for (l in LESSONS) { val v = Visit(l, 8); while (!v.school.done && v.seconds < 400) { v.school.auto(v.hands); v.step() }; assertTrue("${l.id} step ${v.school.index + 1}", v.school.done); assertTrue(v.race.over || l.practice) }
    }

    /** Hands that are a fifth of a second late, wobble, and sometimes do the wrong thing for a bit. */
    @Test fun aClumsyLearnerGetsThere() {
        for (l in LESSONS) for (seed in 1..6) {
            val v = Visit(l, seed); val g = Rng(seed * 31); val late = ArrayDeque<DoubleArray>(); var lost = 0.0; var wrong = 0.0; val want = Input()
            while (!v.school.done && v.seconds < 600) {
                v.school.auto(want); late += doubleArrayOf(want.steer, if (want.drift) 1.0 else 0.0, if (want.boost) 1.0 else 0.0, if (want.item) 1.0 else 0.0); lost -= STEP; if (lost < -4) { lost = g.range(0.0, 0.7); wrong = g.range(-1.0, 1.0) }
                if (late.size > 12) { val h = late.removeFirst(); v.hands.steer = if (lost > 0) wrong else h[0] * g.range(0.7, 1.2); v.hands.drift = h[1] > 0 && lost <= 0; v.hands.boost = h[2] > 0; v.hands.item = h[3] > 0 }; v.step()
            }
            println("    ## clumsy %-8s %3.0f s, %d wrecks%s".format(l.id, v.seconds, v.wrecks, if (v.school.done) "" else ", stuck at step ${v.school.index + 1}: ${v.school.tip}")); assertTrue("${l.id} step ${v.school.index + 1}", v.school.done)
        }
    }

    /** The coach shows a step, hands the controls back, and none of it counts. */
    @Test fun everyStepCanBeShown() {
        for (l in LESSONS) { val v = Visit(l); for (i in l.steps.indices) {
            if (i == l.steps.size - 1 && !l.practice) break
            v.school.show(true); var t = 0.0; while (v.school.showing && t < 26) { v.hands.steer = 0.0; v.hands.drift = false; v.hands.boost = false; v.hands.item = false; v.step(); t += STEP }
            println("    ## shown ${l.id} ${i + 1} in %.0f s".format(t)); assertTrue("${l.id} ${i + 1}", t < 25); assertEquals(i, v.school.index); assertEquals(0.0, v.school.progress, 0.95); assertEquals("Your turn", v.school.tip); v.school.skip()
        } }
    }

    @Test fun doingNothingIsSafe() {
        for (l in LESSONS) { val v = Visit(l); while (v.seconds < 60) v.step(); assertTrue(l.id, v.wrecks == 0 && !v.school.done); assertTrue("${l.id} offers to show", v.school.stuck) }
    }

    @Test fun rewardsAreOnlyPaidOnce() {
        val p = Profile(Pilot(name = "Ada")); val l = LESSONS[0]; val before = p.credits; val v = Visit(l)
        repeat(2) { Payout.settle(p, Outcome(v.setup, v.race, v.me), IntArray(0)) }; assertEquals(before + l.reward, p.credits); assertTrue(l.key in p.seen); assertEquals(Mode.SCHOOL, v.setup.mode); assertEquals(LESSONS.size, LESSONS.map { it.id }.toSet().size)
    }
}
