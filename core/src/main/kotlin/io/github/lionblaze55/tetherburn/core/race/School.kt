/*
 * Flight school: runs a lesson on top of a race. It watches what you do, stops the clock when it's your turn to
 * try something, says what went wrong, and can take the controls to show you. The lessons themselves are in Lessons.kt.
 *
 * Whoever runs the race calls [drive] before each step and [tick] after it, and passes on what happens through [on].
 */
package io.github.lionblaze55.tetherburn.core.race

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Look
import io.github.lionblaze55.tetherburn.core.data.Paint
import io.github.lionblaze55.tetherburn.core.data.Rivals
import io.github.lionblaze55.tetherburn.core.sim.Event
import io.github.lionblaze55.tetherburn.core.sim.Input
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.STEP
import io.github.lionblaze55.tetherburn.core.util.Rng
import io.github.lionblaze55.tetherburn.core.util.clamp
import io.github.lionblaze55.tetherburn.core.util.sgn
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** What a step has you use. */
enum class Control { STEER, DRIFT, BOOST, ITEM }

/** [controls] are the ones on screen: early lessons only show what they teach. [laps] is [RaceSetup.ENDLESS] for practice, which goes on until every step is done. */
class Lesson(
    val id: String, val title: String, /** What you learn, for the list. */ val about: String, val course: Course, val controls: Set<Control> = Control.entries.toSet() - Control.ITEM,
    val rivals: Int = 0, val laps: Int = RaceSetup.ENDLESS, val items: Boolean = false, val reward: Int = 150, val steps: List<Step>,
) {
    /** What is kept once it has been passed. */
    val key get() = "school-$id"
    val practice get() = laps == RaceSetup.ENDLESS
    /** Practice is a little slower than a race, against a rival who is there to be picked on. */
    fun setup() = RaceSetup(Mode.SCHOOL, course, laps = laps, rivals = rivals, tier = 0, skill = RaceSetup.QUICK_SKILL[0], items = items, speed = if (practice) Speed.MEDIUM else Speed.FAST, lesson = this, cast = if (practice) List(rivals) { SPARRING } else null)
}

/** Not good enough to shake off a harpoon. */
private val SPARRING = Entry("Pip", Build().with(Paint.MAIN, 0xFFD23F).with(Paint.SECOND, 0x25173F).with(Look.PATTERN, "hazard"), Rivals.pilot(Rng(12), "Pip"), skill = 0.8)

/**
 * One thing to do [need] times (or seconds, or how full a bar gets). In the texts {steer}, {drift}, {boost} and {item}
 * stand for how this player does that, {side} for which way the next bend goes and {rival} for who is out there too.
 */
class Step(
    val text: String, val controls: Set<Control>, val need: Double = 1.0,
    /** Shown while the clock is stopped for you to try it. It stops when [stop] says so and carries on once your hands do [go]. */
    val ask: String = "", val stop: (School.() -> Boolean)? = null, val go: School.(Input) -> Boolean = { true },
    /** Stop every time until it's done once, instead of only the first time. */
    val again: Boolean = false,
    /** Seconds to enjoy having done it before the next one. */
    val rest: Double = 1.3,
    val begin: School.() -> Unit = {}, /** Every step of the race. */ val each: School.() -> Unit = {}, /** When something happens. */ val on: School.(e: Event, r: Racer?, other: Racer?, x: Double) -> Unit = { _, _, _, _ -> },
    /** How fast the clock runs, to slow down the moment that matters. */
    val pace: School.() -> Double = { 1.0 },
    /** Does it, by changing what the game's own driver would do with [School.me]'s hands. */
    val show: School.(Input) -> Unit = {},
)

class School(val lesson: Lesson, val race: Race) {
    val me: Racer = race.player!!; val rival: Racer? = race.racers.firstOrNull { it !== me }
    var index = 0; private set
    val step get() = lesson.steps[index]
    var progress = 0.0; private set
    /** What the coach says about your last try, and whether it was any good. */
    var tip = ""; private set
    var tipGood = false; private set
    /** The clock is stopped until you have a go. */
    var stopped = false; private set
    /** This step is done, and the next is about to start. */
    var passed = false; private set
    var done = false; private set
    /** The game has the controls, showing how it's done. */
    var showing = false; private set
    /** Seconds without getting anywhere. */
    var idle = 0.0; private set
    val stuck get() = idle > 14 && !passed

    private var tipT = 0.0; private var restT = 0.0; private var stops = 0; private var shown = 0.0; private var showT = 0.0
    /** Seconds the clock has been stopped, and seconds since the lesson began, stopped or not. */
    private var stopT = 0.0; var now = 0.0; private set
    /** Scratch for the steps to count with. Zero when one begins. */
    var a = 0.0; var b = 0.0; var c = 0.0

    init { if (lesson.practice) { race.t = -1.2 }; begin() }

    private fun begin() { progress = 0.0; passed = false; stopped = false; stops = 0; idle = 0.0; a = 0.0; b = 0.0; c = 0.0; step.begin(this) }

    // --- for the steps to call ---

    /** One more done, or [n] of one. */
    fun score(n: Double = 1.0) { if (passed) return; reach((if (showing) shown else progress) + n) }
    /** So far along. */
    fun reach(n: Double) {
        if (passed) return
        if (showing) { shown = n; if (n >= min(step.need, 2.0) - 1e-6) { showing = false; race.endDrift(me, false); begin(); say("Your turn", true) }; return }
        if (n > progress + 1e-6) idle = 0.0; progress = n
        if (progress >= step.need - 1e-6) { progress = step.need; passed = true; restT = step.rest; if (restT > 0) say(PRAISE[index % PRAISE.size], true) }
    }
    fun say(text: String, good: Boolean = false) { if (!showing) { tip = text; tipGood = good; tipT = 3.2 } }
    /** Which way the next bend goes: -1 is left, 1 is right, and 0 if it's straight on. */
    fun bend(): Double { val k = race.track.bendAt(me.s + me.v * 0.3); return if (abs(k) * me.v / race.rules.speed < 0.45) 0.0 else sgn(k) }

    /** Keeps the rival about [gap] metres in front (or behind, below 0), however you drive, and [beside] you if asked. */
    fun keep(gap: Double, beside: Boolean = false) {
        val r = rival ?: return; val off = r.s - me.s - gap; if (r.respawn > 0) return
        if (abs(off) > 130) { r.s = me.s + gap; r.y = race.track.heightAt(r.s, r.d) + 1.6 }
        r.v = clamp(me.v - off * 0.9, me.v * 0.55, me.v * 1.5 + 12); r.boosting = false; if (beside) r.d += clamp(me.d - r.d, -9.0, 9.0) * STEP
    }

    // --- for whoever runs the race ---

    /** Takes your hands' place while showing, and says whether the clock is running. */
    fun drive(hands: Input, dt: Double = STEP): Boolean {
        now += dt; if (showing) { auto(hands); showT += dt; if (showT > 25) show(false) }
        if (!stopped) return true
        idle += dt; stopT += dt; if (stopT < 0.4 || !step.go(this, hands)) return false // long enough to see what is being asked
        stopped = false; me.held = false; me.driftHeld = false; me.itemHeld = false; return true
    }

    /** What the game's own driver would do, with the step's own touch on top. */
    fun auto(hands: Input) {
        me.ai = true; me.skill = 0.97; race.think(me); me.skill = 1.0; me.ai = false; val i = me.input; i.boost = false; i.item = false; if (!lesson.practice) i.boost = race.track.let { abs(it.bendAt(me.s + me.v * 0.6)) < 1.0 / 120 } && me.burn > 0.4 || me.boosting && me.burn > 0.05
        step.show(this, i); if (hands !== i) { hands.steer = i.steer; hands.drift = i.drift; hands.boost = i.boost; hands.item = i.item }
    }

    fun tick() {
        if (done) return
        if (tipT > 0) { tipT -= STEP; if (tipT <= 0) tip = "" }
        if (lesson.practice && me.hp < 0.4 && me.respawn <= 0) me.hp = 0.4
        if (passed) { restT -= STEP; if (restT <= 0) next(); return }
        if (race.go || !lesson.practice) { idle += STEP; step.each(this) }; if (passed) return
        val stop = step.stop; if (stop != null && race.go && me.respawn <= 0 && (stops == 0 || step.again) && stop(this)) { stopped = true; stops++; stopT = 0.0 }
    }

    private fun next() {
        if (index == lesson.steps.size - 1) { done = true; if (lesson.practice) race.over = true; return }
        index++; tip = ""; begin()
    }

    fun on(e: Event, r: Racer?, other: Racer?, x: Double) { if (!done && !passed) step.on(this, e, r, other, x) }
    fun pace() = if (done || passed) 1.0 else step.pace(this)

    /** Gives the game the controls to show how this step goes, or takes them back. */
    fun show(on: Boolean) { if (done || passed || on == showing) return; showing = on; shown = 0.0; showT = 0.0; begin(); tip = "" }
    /** On to the next step without doing this one. */
    fun skip() { showing = false; stopped = false; if (!done) next() }

    private companion object { val PRAISE = listOf("That's it!", "Nicely done", "You've got it", "Lovely", "Exactly right") }
}
