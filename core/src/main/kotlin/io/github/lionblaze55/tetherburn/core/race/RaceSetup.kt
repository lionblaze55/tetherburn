/*
 * What a race is: where, against whom and what is at stake, and how its grid is filled.
 */
package io.github.lionblaze55.tetherburn.core.race

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Look
import io.github.lionblaze55.tetherburn.core.data.Paint
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.data.Rivals
import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.data.Story
import io.github.lionblaze55.tetherburn.core.data.Upkeep
import io.github.lionblaze55.tetherburn.core.sim.RaceKind
import io.github.lionblaze55.tetherburn.core.sim.RaceRules
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.Team
import io.github.lionblaze55.tetherburn.core.util.Rng
import kotlin.math.max

/** How fast a race is: [of] is the share of full speed. The story and the career are always [FAST]. */
enum class Speed(val label: String, val of: Double) { SLOW("Slow", 0.65), MEDIUM("Medium", 0.8), FAST("Fast", 1.0) }

/** What best laps on a course are kept under, with a list of their own for each speed, and for even pods. Time trials add the number of laps. */
fun recordKey(course: Course, reverse: Boolean, speed: Speed, even: Boolean) = course.id + (if (course.layout > 1) "." + course.layout else "") + (if (reverse) "-r" else "") + (if (speed == Speed.FAST) "" else "-" + speed.name.lowercase()) + (if (even) "-even" else "")

enum class Mode { QUICK, TRIAL, /** One race of a cup. */ CUP, STORY, CAREER, ROOM, /** A lesson in flight school. */ SCHOOL }

/** A bet on finishing ahead of [rival] (a place in the grid): credits, or [mine] against [theirs]. */
sealed class Wager(val rival: Int) {
    class Credits(rival: Int, val amount: Int) : Wager(rival)
    class Slip(rival: Int, val slot: Slot, val mine: String, val theirs: String) : Wager(rival)
}

/** Someone on the grid. [skill] and [aggro] are for the ones the game drives; [netId] is who drives it in a room. */
class Entry(val name: String, val build: Build, val pilot: Pilot, val ai: Boolean = true, val skill: Double = 1.0, val aggro: Double = 0.0, val castId: String? = null, val netId: String? = null, val upkeep: Upkeep? = null, val team: Team? = null, /** In a room: how much steering help they have chosen. */ val help: Double? = null) {
    fun racer(local: Boolean = false, even: Boolean = false) = Racer(name, build, pilot, ai, skill, aggro, local, castId, netId, if (even) Upkeep.EVEN else upkeep, team).also { it.help = help }
}

/** [skill] is the slowest rival's, and [spread] how much better the best one is. [seed] settles who turns up. */
class RaceSetup(
    val mode: Mode, val course: Course, val reverse: Boolean = false, val laps: Int = 3, val kind: RaceKind = RaceKind.RACE, val rivals: Int = 7, val tier: Int = 1, val skill: Double = 0.84, val spread: Double = 0.09,
    val fights: Boolean = true, val seed: Int = 1234, /** Item boxes on the course. */ val items: Boolean = false, val speed: Speed = Speed.FAST, /** Everyone's pod is as quick as the next ([Upkeep.even]). In a room that is already in [entries]. */ val even: Boolean = false,
    /** Story: which chapter, and whether Tobin Rusk has it in for you. */
    val chapter: Int? = null, val feud: Boolean = false,
    /** Career: which league and race. */
    val league: Int = 0, val fixture: Int = 0, val wager: Wager? = null,
    /** Shown over the race. */
    val goal: String = "",
    /** Cups: the same rivals in every race. */
    val cast: List<Entry>? = null,
    /** Flight school: which lesson. */
    val lesson: Lesson? = null,
    /** Rooms: everyone, already chosen by the host. */
    val entries: List<Entry>? = null,
) {
    val record get() = recordKey(course, reverse, speed, even); val trialRecord get() = "$record:$laps"

    /** The rules it is raced by, with [assist] from the player's settings. Rooms differ in who decides things and when it ends. */
    fun rules(assist: Double, remote: Boolean = false) = (mode == Mode.ROOM).let { room -> RaceRules(laps, kind, assist, fights, remote, untilAllFinish = room, rubberBand = !room, pack = mode == Mode.QUICK || mode == Mode.CUP, comebacks = mode != Mode.TRIAL && lesson?.practice != true, items = items, speed = speed.of) }

    /** Everyone but the player. The same setup always gives the same grid. */
    fun grid(): List<Entry> {
        if (cast != null) return cast
        val rng = Rng(seed + course.seed); val out = ArrayList<Entry>(); val names = Rivals.NAMES.toMutableList(); for (i in names.size - 1 downTo 1) { val j = rng.int(0, i); val t = names[i]; names[i] = names[j]; names[j] = t }
        val chapter = chapter?.let { Story.CHAPTERS[it] }
        for (id in chapter?.cast.orEmpty()) {
            val c = Story.character(id); val dress = c.dress ?: continue; val b = dress(Rivals.build(rng, tier, c.name))
            out += Entry(c.name, b, c.pilot, skill = skill + spread * (when (id) { "sable" -> 1.0; "tobin" -> 0.8; else -> 0.6 }), aggro = if (id == "tobin") (if (feud) 0.9 else 0.35) else 0.0, castId = id)
        }
        val cast = out.map { it.name }.toSet()
        for (i in 1..(chapter?.ambush ?: 0)) {
            val b = Rivals.build(rng, tier, "Gilt Hand $i").with(Paint.MAIN, 0x14161C).with(Paint.SECOND, 0xFFB400).with(Look.PATTERN, "hazard").with(Slot.RAM, "blades"); out += Entry("Gilt Hand $i", b, Rivals.pilot(rng, "Gilt Hand"), skill = skill + 0.04, aggro = 0.95)
        }
        var k = 0
        while (out.size < rivals) {
            val name = names[k++ % names.size]; if (name in cast) continue
            val aggro = if (fights && rng.next() < 0.25) rng.range(0.3, 0.8) else 0.0; val b = Rivals.build(rng, tier, name); val p = Rivals.pilot(rng, name); out += Entry(name, b, p, skill = skill + out.size.toDouble() / max(1, rivals - 1) * spread + rng.range(-0.012, 0.012), aggro = aggro)
        }
        val w = wager; if (w is Wager.Slip) { val e = out[w.rival]; out[w.rival] = Entry(e.name, e.build.with(w.slot, w.theirs), e.pilot, true, e.skill, e.aggro, e.castId) }
        return out
    }

    companion object {
        /** How good rivals are, by difficulty or league. */
        val QUICK_SKILL = listOf(0.78, 0.84, 0.91, 0.99); val STORY_SKILL = listOf(0.77, 0.81, 0.83, 0.83); val CAREER_SKILL = listOf(0.77, 0.82, 0.85, 0.87)
        val DIFFICULTIES = listOf("Relaxed", "Fair", "Hard", "Brutal")
        /** A knockout goes on until one is left. */
        const val ENDLESS = 99
    }
}
