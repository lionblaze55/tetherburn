/*
 * What the game remembers: settings, and for each character their money, parts, pods, career and
 * story. SaveJson.kt writes it down.
 */
package io.github.lionblaze55.tetherburn.core.save

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Part
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.data.PlayStyle
import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.data.Upkeep
import io.github.lionblaze55.tetherburn.core.data.partKey
import io.github.lionblaze55.tetherburn.core.util.round
import kotlin.math.max

enum class Steering { STICK, TILT, SIDES }

/** [assist] is 0 off, 1 some, 2 lots. [sharpness] scales the picture before it is stretched over the screen. */
data class Settings(
    val steering: Steering = Steering.STICK, val assist: Int = 1, val sensitivity: Double = 1.0, val leftHanded: Boolean = false, val invertTilt: Boolean = false,
    val farCamera: Boolean = false, val streaks: Boolean = true, val shake: Boolean = true, val vibration: Boolean = true, val quality: Int = 1, val sharpness: Double = 1.0,
    val sound: Double = 0.8, val music: Double = 0.6, /** Look for updates by itself. */ val autoUpdate: Boolean = true,
    /** The PeerJS server that room codes go through. */
    val server: String = PUBLIC_SERVER,
) {
    /** [assist] as a share, for [io.github.lionblaze55.tetherburn.core.sim.RaceRules.assist]. */
    val help get() = listOf(0.15, 0.5, 0.8)[assist]
    companion object { const val PUBLIC_SERVER = "wss://0.peerjs.com/peerjs" }
}

/** The best run at a course: how long it took, and where the pod was five times a second (s, d, yaw and height by turns). */
class Ghost(val time: Double, val path: IntArray)

/** How the career is going. Races are kept under [League] keys (race/Career.kt). */
class Career {
    val cleared = LinkedHashSet<String>()
    /** Best place in each race. */
    val medals = LinkedHashMap<String, Int>()
    var debt = 0
    /** Races in a row finished in debt. */
    var debtRaces = 0
    var races = 0; var wins = 0; var takedowns = 0; var earned = 0
    /** Shut out of the Crown League until winning in the Dust League. */
    var blacklisted = false
}

/** How far the story is. [choice] is what you told Kade ("accept" or "refuse"), [order] what you did about the Cup ("defy" or "obey"). */
class StoryProgress { var chapter = 0; val done = LinkedHashSet<Int>(); var choice: String? = null; var order: String? = null; var ending: String? = null }

/** One character. Free parts are always owned. */
class Profile(var pilot: Pilot) {
    var id = "p" + java.lang.Long.toString(System.currentTimeMillis(), 36) + (Math.random() * 1e4).toInt()
    var created = System.currentTimeMillis()
    var credits = 1800
    val owned = Slot.entries.associateWith { it.free.mapTo(LinkedHashSet()) { p -> p.id } }
    /** Upgrades and wear, by [partKey]. */
    private val levels = HashMap<String, Int>()
    private val wear = HashMap<String, Double>()
    val builds = mutableListOf(Build(name = (pilot.name + "'s pod").take(20)))
    var active = 0
    val career = Career()
    val story = StoryProgress()
    /** Best laps by track key, and best time trials by track key and laps. */
    val bestLaps = HashMap<String, Double>()
    val ghosts = HashMap<String, Ghost>()
    /** Best place in each cup, by [io.github.lionblaze55.tetherburn.core.race.Payout.trophyKey]. */
    val trophies = HashMap<String, Int>()
    /** Hints that have been shown. */
    val seen = LinkedHashSet<String>()

    var build: Build get() = builds[active]; set(v) { builds[active] = v }

    /** Upgrades done to a part, 0 to 2, and its condition, 100 as new. */
    fun level(s: Slot, id: String) = levels[partKey(s, id)] ?: 0
    fun setLevel(s: Slot, id: String, v: Int) { levels[partKey(s, id)] = v }
    fun condition(s: Slot, id: String) = wear[partKey(s, id)] ?: 100.0
    fun setCondition(s: Slot, id: String, v: Double) { wear[partKey(s, id)] = v }
    /** What upgrades, and in the career wear, do to this character's parts. */
    fun upkeep(career: Boolean = false) = Upkeep(levels.toMap(), if (career) wear.toMap() else emptyMap())

    /** The best engine they own that plays like [s]. */
    fun engine(s: PlayStyle) = Slot.ENGINE.parts.last { it.style == s && it.id in owned.getValue(Slot.ENGINE) }

    fun buy(s: Slot, p: Part) { credits -= p.price; owned.getValue(s) += p.id; setCondition(s, p.id, 100.0); build = build.with(s, p.id) }
    fun upgrade(s: Slot, p: Part) { val to = level(s, p.id) + 1; credits -= upgradeCost(p, to); setLevel(s, p.id, to) }
    fun serviceCost(s: Slot, id: String): Int { val c = condition(s, id); return max(if (c < 100) 15 else 0, round((100 - c) / 100 * max(300, s.part(id).price) * 0.28).toInt()) }
    fun service(s: Slot, id: String) { credits -= serviceCost(s, id); setCondition(s, id, 100.0) }

    /** Takes a part away. A free one can't go, so it is wrecked instead. True if it is gone. */
    fun lose(s: Slot, id: String): Boolean {
        if (s.part(id).price == 0) { setCondition(s, id, 35.0); return false }
        owned.getValue(s) -= id; wear -= partKey(s, id); levels -= partKey(s, id); for (i in builds.indices) if (builds[i][s] == id) builds[i] = builds[i].with(s, s.starter.id); return true
    }

    companion object {
        val LEVELS = listOf("Stock", "Mk II", "Mk III")
        fun upgradeCost(p: Part, level: Int) = max(if (level == 1) 150 else 400, round(p.price * if (level == 1) 0.35 else 0.7).toInt())
        const val MOST_BUILDS = 8
    }
}

/** Everything saved. [current] is the character being played, or -1. */
class SaveData(var settings: Settings = Settings(), val profiles: MutableList<Profile> = mutableListOf(), var current: Int = -1) {
    val profile get() = profiles[current]
    companion object { const val MOST_PROFILES = 12 }
}
