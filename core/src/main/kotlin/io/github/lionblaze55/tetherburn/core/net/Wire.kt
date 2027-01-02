/*
 * What is said in a room, as JSON. Each message has a kind, "k":
 *
 *   guest: hello, ready, look (a changed pod), team, chat, loaded, i (steering, and the moment it is for), ping
 *   host:  welcome, deny, lobby, start, s (where everyone is, 20 times a second), end, pong
 */
package io.github.lionblaze55.tetherburn.core.net

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Paint
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.data.Rivals
import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.data.Upkeep
import io.github.lionblaze55.tetherburn.core.data.partKey
import io.github.lionblaze55.tetherburn.core.race.Entry
import io.github.lionblaze55.tetherburn.core.race.RaceSetup
import io.github.lionblaze55.tetherburn.core.race.Speed
import io.github.lionblaze55.tetherburn.core.race.Standings
import io.github.lionblaze55.tetherburn.core.save.buildFrom
import io.github.lionblaze55.tetherburn.core.save.flag
import io.github.lionblaze55.tetherburn.core.save.int
import io.github.lionblaze55.tetherburn.core.save.num
import io.github.lionblaze55.tetherburn.core.save.obj
import io.github.lionblaze55.tetherburn.core.save.pilotFrom
import io.github.lionblaze55.tetherburn.core.save.text
import io.github.lionblaze55.tetherburn.core.save.toJson
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.Team
import io.github.lionblaze55.tetherburn.core.util.Rng
import io.github.lionblaze55.tetherburn.core.util.clamp
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** A message of kind [k]. */
fun message(k: String, fill: JsonObjectBuilder.() -> Unit = {}): JsonObject = buildJsonObject { put("k", k); fill() }

/** The most people in a room, and the most pods in a race. */
const val MOST_PEOPLE = 6
const val MOST_PODS = 8

/** Someone in a room: a person, or a bot with a [skill], one of [RaceSetup.DIFFICULTIES]. [levels] are their parts' upgrades, and [help] is how much steering help they have chosen. [team] only counts in team races. */
data class Member(val id: String, val pilot: Pilot, val build: Build, val levels: Map<String, Int> = emptyMap(), val ready: Boolean = false, val host: Boolean = false, val team: Team = Team.BLUE, val skill: Int? = null, val help: Double = 0.5) {
    val name get() = pilot.name
    val bot get() = skill != null
    fun toJson() = buildJsonObject { put("id", id); put("pilot", pilot.toJson()); put("build", build.toJson()); put("levels", levels.toJson()); put("ready", ready); put("host", host); put("team", team.name); put("help", help); skill?.let { put("skill", it) } }
    companion object {
        fun from(o: JsonObject) = Member(o["id"].text ?: "", pilotFrom(o["pilot"]), buildFrom(o["build"]), levelsFrom(o["levels"]), o["ready"].flag ?: false, o["host"].flag ?: false, teamFrom(o["team"]) ?: Team.BLUE, o["skill"].int?.coerceIn(RaceSetup.DIFFICULTIES.indices), clamp(o["help"].num ?: 0.5, 0.0, 1.0))
        /** The bot called [name]. It is the same pilot and paint at every [skill], with better parts the higher that is. */
        fun bot(id: String, name: String, skill: Int, team: Team): Member { val seed = name.hashCode(); return Member(id, Rivals.pilot(Rng(seed + 1), name), Rivals.build(Rng(seed), skill, name), ready = true, team = team, skill = skill) }
    }
}

/** What the host has chosen. With [even] everyone's pod is as quick as the next ([Upkeep.even]). */
data class RoomRules(val course: String = Course.ALL[0].id, val reverse: Boolean = false, val laps: Int = Course.ALL[0].laps, val fights: Boolean = true, val even: Boolean = true, val items: Boolean = true, val speed: Speed = Speed.FAST, val teams: Boolean = false, /** Race all four courses of the cup [course] is in. */ val cup: Boolean = false) {
    fun toJson() = buildJsonObject { put("course", course); put("reverse", reverse); put("laps", laps); put("fights", fights); put("even", even); put("items", items); put("speed", speed.name); put("teams", teams); put("cup", cup) }

    /** Who races: the bots in front, then the people. In a team race everyone's pod glows in their team's colour. */
    fun grid(members: List<Member>, seed: Int): List<Entry> {
        val rng = Rng(seed)
        return members.sortedByDescending { it.bot }.map { m ->
            var pod = m.build; if (teams) pod = pod.copy(underglow = true).with(Paint.UNDERGLOW, m.team.colour).with(Paint.TETHER, m.team.colour).with(Paint.GLOW, m.team.colour)
            val team = m.team.takeIf { teams }
            if (m.skill != null) Entry(m.name, pod, m.pilot, true, RaceSetup.QUICK_SKILL[m.skill] + rng.range(-0.03, 0.05), if (fights && rng.chance(0.3)) rng.range(0.3, 0.7) else 0.0, upkeep = Upkeep.EVEN.takeIf { even }, team = team)
            else Entry(m.name, pod, m.pilot, ai = false, netId = m.id, upkeep = if (even) Upkeep.EVEN else Upkeep(m.levels), team = team, help = m.help)
        }
    }

    companion object {
        fun from(e: JsonElement?): RoomRules {
            val o = e.obj ?: return RoomRules(); val u = RoomRules()
            return RoomRules(Course.of(o["course"].text)?.id ?: u.course, o["reverse"].flag ?: u.reverse, (o["laps"].int ?: u.laps).coerceIn(1, 9), o["fights"].flag ?: u.fights, o["even"].flag ?: u.even, o["items"].flag ?: u.items, Speed.entries.firstOrNull { it.name == o["speed"].text } ?: u.speed, o["teams"].flag ?: u.teams, o["cup"].flag ?: u.cup)
        }
    }
}

fun Entry.toJson() = buildJsonObject { put("name", name); put("build", build.toJson()); put("pilot", pilot.toJson()); put("ai", ai); put("skill", skill); put("aggro", aggro); netId?.let { put("net", it) }; upkeep?.let { put("levels", it.levels.toJson()); put("even", it.even) }; team?.let { put("team", it.name) }; help?.let { put("help", it) } }
fun entryFrom(o: JsonObject) = Entry(o["name"].text ?: "Racer", buildFrom(o["build"]), pilotFrom(o["pilot"]), o["ai"].flag ?: true, o["skill"].num ?: 1.0, o["aggro"].num ?: 0.0, netId = o["net"].text, upkeep = Upkeep(levelsFrom(o["levels"]), even = o["even"].flag ?: false), team = teamFrom(o["team"]), help = o["help"].num)
private fun teamFrom(e: JsonElement?) = Team.entries.firstOrNull { it.name == e.text }

private fun Map<String, Int>.toJson() = buildJsonObject { for ((k, v) in this@toJson) put(k, v) }
private fun levelsFrom(e: JsonElement?) = Slot.entries.flatMap { s -> s.parts.map { partKey(s, it.id) } }.mapNotNull { k -> e.obj?.get(k).int?.let { k to it.coerceIn(0, 2) } }.toMap()

/** How someone's race went, for the results at the end. */
class Result(val name: String, val netId: String?, val time: Double?, val bestLap: Double?, val takedowns: Int, val team: Team? = null) {
    /** What they are kept under in [Standings]. */
    val id get() = netId ?: name
    constructor(r: Racer) : this(r.name, r.netId.takeIf { r.human }, r.finishTime.takeIf { r.finished }, r.bestLap.takeIf { it.isFinite() }, r.takedowns, r.team)
    fun toJson() = buildJsonObject { put("name", name); put("net", netId); put("time", time); put("best", bestLap); put("wrecks", takedowns); team?.let { put("team", it.name) } }
    companion object { fun from(o: JsonObject) = Result(o["name"].text ?: "Racer", o["net"].text, o["time"].num, o["best"].num, o["wrecks"].int ?: 0, teamFrom(o["team"])) }
}

fun Standings.toJson() = buildJsonObject { put("round", round); put("points", points.toJson()) }
fun standingsFrom(e: JsonElement?) = Standings(e.obj?.get("round").int ?: 0, e.obj?.get("points").obj.orEmpty().mapNotNull { (k, v) -> v.int?.let { k to it } }.toMap())

/** Where everyone is, sent by the host every third step, with [events] since the last one. */
fun snapshot(race: Race, events: List<JsonElement>) = message("s") {
    fun n(x: Double, places: Double) = JsonPrimitive(Math.round(x * places) / places)
    put("t", n(race.t, 1000.0)); if (events.isNotEmpty()) put("e", buildJsonArray { events.forEach(::add) })
    put("r", buildJsonArray { for (r in race.racers) add(buildJsonArray {
        add(n(r.s, 100.0)); add(n(r.d, 100.0)); add(n(r.yaw, 1000.0)); add(n(r.drive, 1000.0)); add(n(r.v, 10.0)); add(n(r.y, 100.0)); add(n(r.steer, 100.0)); add(n(r.hp, 1000.0)); add(n(r.drift * (1 + r.tier), 1.0)); add(n(r.burn, 1000.0))
        add(JsonPrimitive(Flag.of(r))); add(JsonPrimitive(r.lap)); add(JsonPrimitive(r.place)); add(JsonPrimitive(r.takedowns)); add(n(r.respawn, 100.0)); add(JsonPrimitive(r.finishPlace)); add(n(r.finishTime, 100.0)); add(JsonPrimitive(r.blowups)); add(n(r.air, 100.0)); add(JsonPrimitive((r.power?.ordinal ?: -1) + 1)); add(JsonPrimitive((r.hook?.id ?: -1) + 1))
    }) })
    race.powers?.let { p -> put("m", buildJsonArray { for (m in p.mines) add(buildJsonArray { add(n(m.s, 10.0)); add(n(m.d, 100.0)) }) }); p.seeker?.let { k -> put("k", buildJsonArray { add(n(k.s, 10.0)); add(n(k.d, 100.0)); add(JsonPrimitive(k.prey.id)); add(n(k.over, 100.0)) }) } }
}

/** The yes-or-no parts of a racer, as bits of one number. */
internal enum class Flag(val of: (Racer) -> Boolean) {
    BOOSTING({ it.boosting }), TETHERBURN({ it.tetherburn > 0 }), KICK({ it.kick > 0 }), FINISHED({ it.finished }), SHIELD({ it.shield > 0 }), PAD({ it.pad > 0 }), GONE({ it.gone });
    infix fun on(bits: Int) = bits and (1 shl ordinal) != 0
    companion object { fun of(r: Racer) = entries.sumOf { if (it.of(r)) 1 shl it.ordinal else 0 } }
}
