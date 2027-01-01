/*
 * What the HUD shows, worked out by the race loop and drawn by ui/HudView.kt.
 */
package io.github.lionblaze55.tetherburn.game

import io.github.lionblaze55.tetherburn.core.data.DIAL_SPEED
import io.github.lionblaze55.tetherburn.core.data.Paint
import io.github.lionblaze55.tetherburn.core.race.Control
import io.github.lionblaze55.tetherburn.core.race.Mode
import io.github.lionblaze55.tetherburn.core.race.RaceSetup
import io.github.lionblaze55.tetherburn.core.race.School
import io.github.lionblaze55.tetherburn.core.sim.Power
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceKind
import io.github.lionblaze55.tetherburn.core.sim.Team
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.sim.teamPoints
import io.github.lionblaze55.tetherburn.core.util.raceTime
import io.github.lionblaze55.tetherburn.core.util.roundInt
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** The big words in the middle. [big] ones slam in. */
class Message(val id: Int, val text: String, val big: Boolean)
/** A few words beside your pod. [x] and [y] are shares of the screen. */
class Pop(val id: Int, val text: String, val loud: Boolean, val colour: Int, val x: Float, val y: Float, val born: Double)

/** The course seen from above, in a square from 0 to 1. */
class TrackMap(val track: Track) {
    private val xs = track.px; private val zs = track.pz; private val x0 = (xs.min() + xs.max()) / 2; private val z0 = (zs.min() + zs.max()) / 2; private val size = 0.89f / max(xs.max() - xs.min(), zs.max() - zs.min())
    private fun point(i: Int) = Pair((xs[i] - x0) * size + 0.5f, (zs[i] - z0) * size + 0.5f)
    val line = (0 until track.count step 8).map(::point)
    fun at(s: Double) = point(track.index(s))
}
class Dot(val at: Pair<Float, Float>, val colour: Int, val person: Boolean)

data class HudFrame(
    /** Null in time trials, where there is nobody to be ahead of. */
    val place: Int? = null, val racers: Int = 0, val lap: String = "", val time: String = "", val hull: Float = 1f, val speed: Int = 0,
    val burn: Float = 0f, val full: Boolean = false, val tetherburn: Boolean = false, /** Now is the moment to snap it. */ val snap: Boolean = false, /** The drift tier, 1 to 3. */ val tier: Int = 0, /** In the air for long enough to do a trick. */ val trick: Boolean = false,
    val clock: String? = null, val clockHot: Boolean = false, val goal: String = "", val count: String = "", val message: Message? = null, val pops: List<Pop> = emptyList(),
    val map: TrackMap? = null, val dots: List<Dot> = emptyList(), val me: Pair<Float, Float>? = null, /** Show which keys do what. */ val keys: Boolean = true,
    /** Races with items: what you hold, and whether using it now would do anything. */
    val items: Boolean = false, val item: Power? = null, val itemReady: Boolean = false,
    /** Team races: what each side has as things stand, your own first. */
    val teams: List<Pair<Team, Int>> = emptyList(),
    /** Flight school: what the coach says, and which controls are on screen. */
    val coach: Coach? = null, val controls: Set<Control> = Control.entries.toSet(),
)

/** Where a lesson is. [text] still has names like {boost} in it (ui/SchoolScreens.kt), and [hands] are what is being held, by you or to show you. */
class Coach(
    val title: String, val at: Int, val of: Int, val text: String, val tip: String, val good: Boolean, val progress: Float, val need: Int, val controls: Set<Control>,
    val stopped: Boolean, val passed: Boolean, val showing: Boolean, val stuck: Boolean, val steer: Float, val drift: Boolean, val boost: Boolean, val item: Boolean,
)

private fun coachOf(s: School): Coach {
    val p = s.step; val i = s.me.input; val text = (if (s.stopped) p.ask else p.text).replace("{side}", if (s.bend() < 0) "left" else "right").replace("{rival}", s.rival?.name.orEmpty())
    return Coach(s.lesson.title, s.index + 1, s.lesson.steps.size, text, s.tip.replace("{rival}", s.rival?.name.orEmpty()), s.tipGood, s.progress.toFloat(), p.need.toInt(), p.controls, s.stopped, s.passed, s.showing, s.stuck, i.steer.toFloat(), i.drift, i.boost, i.item)
}

fun hudOf(setup: RaceSetup, race: Race, map: TrackMap, school: School? = null): HudFrame {
    val p = race.player!!; val knockout = race.rules.kind == RaceKind.KNOCKOUT; val left = if (knockout) race.racers.count { !it.out } else race.racers.size; val wrecks = if (p.takedowns > 0) "Takedowns ${p.takedowns}" else ""; val practice = setup.lesson?.practice == true
    val clock = if (knockout && race.go && !race.over && left > 1) max(0, ceil(race.knockoutAt - race.t).toInt()) else null
    return HudFrame(
        place = p.place.takeIf { setup.mode != Mode.TRIAL && !practice }, racers = left, lap = if (practice) "" else if (knockout) wrecks else "Lap ${min(race.rules.laps, max(0, p.lap) + 1)} of ${race.rules.laps}   $wrecks".trim(), time = if (practice) "" else raceTime(max(0.0, race.t)),
        hull = p.hp.toFloat().coerceAtLeast(0f), speed = roundInt(p.v * DIAL_SPEED), burn = p.burn.toFloat().coerceIn(0f, 1f), full = p.burn >= Race.FULL && p.tetherburn <= 0, tetherburn = p.tetherburn > 0, snap = p.tetherburn > 0 && p.tetherburn < Race.SNAP + 0.1, tier = if (p.drift != 0.0) p.tier else 0, trick = p.air > 0.05 && race.go && race.airLeft(p) > Race.TRICK * 0.8,
        clock = clock?.let { "Last place out in $it" }, clockHot = clock != null && p.place == left && clock <= 6, goal = setup.goal, map = map.takeIf { !practice },
        dots = race.racers.filter { it !== p && !it.gone && !it.out }.map { Dot(map.at(it.s), it.team?.colour ?: it.build[Paint.MAIN], it.human) }, me = map.at(p.s), keys = race.t < 14 && school == null,
        items = race.powers != null && !p.finished, item = p.power, itemReady = when (p.power) { null -> false; Power.HARPOON -> race.powers?.target(p) != null; Power.CELL, Power.OVERCHARGE -> p.tetherburn <= 0; else -> true },
        teams = if (p.team == null) emptyList() else teamPoints(race.order.map { it.team }).toList().sortedByDescending { it.first == p.team },
        coach = school?.takeIf { !it.done && (practice || it.index == 0) }?.let(::coachOf), controls = setup.lesson?.controls ?: Control.entries.toSet(),
    )
}
