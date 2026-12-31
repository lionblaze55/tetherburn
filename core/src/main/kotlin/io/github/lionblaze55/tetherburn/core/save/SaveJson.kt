/*
 * The save as JSON. The save file and the backup file are the same thing, and the names in it are the
 * ones Tetherburn has always used, so backups from the first versions still load.
 */
package io.github.lionblaze55.tetherburn.core.save

import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.util.clamp
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.Instant

object SaveJson {
    private const val FORMAT = "tetherburn-backup"
    private val pretty = Json { prettyPrint = true; prettyPrintIndent = " " }

    fun write(d: SaveData): String = pretty.encodeToString(JsonObject.serializer(), buildJsonObject {
        put("format", FORMAT); put("version", 2); put("exported", Instant.now().toString()); put("settings", settings(d.settings)); put("profiles", buildJsonArray { d.profiles.forEach { add(profile(it)) } }); put("cur", d.current)
    })

    /** A backup that has been read but not loaded yet. [from] is the day it was made. */
    class Backup(val profiles: List<Profile>, val settings: Settings?, val current: Int, val from: String?)
    /** Reads a save or backup. Throws an [IllegalArgumentException] that says what is wrong with it. */
    fun read(text: String): Backup {
        val o = (runCatching { Json.parseToJsonElement(text) }.getOrNull() ?: throw IllegalArgumentException("That file is not valid JSON.")).obj
        require(o != null && o["format"].text == FORMAT && o["profiles"] != null) { "That file is not a Tetherburn backup." }
        val l = o["profiles"].list.take(SaveData.MOST_PROFILES).map(::profileFrom); return Backup(l, o["settings"].obj?.let(::settingsFrom), (o["cur"].int ?: 0).coerceIn(-1, l.size - 1), o["exported"].text?.take(10))
    }

    private fun settings(s: Settings) = buildJsonObject {
        put("steer", s.steering.name.lowercase()); put("assist", s.assist); put("sens", s.sensitivity); put("left", s.leftHanded); put("invert", s.invertTilt); put("camera", if (s.farCamera) 1 else 0); put("streaks", s.streaks); put("shake", s.shake)
        put("haptics", s.vibration); put("quality", s.quality); put("res", s.sharpness); put("sfx", s.sound); put("music", s.music); put("updates", s.autoUpdate); put("broker", s.server)
    }
    private fun settingsFrom(o: JsonObject): Settings {
        val u = Settings()
        return Settings(
            Steering.entries.firstOrNull { it.name.equals(o["steer"].text, true) } ?: u.steering, (o["assist"].int ?: u.assist).coerceIn(0, 2), clamp(o["sens"].num ?: u.sensitivity, 0.6, 1.35), o["left"].flag ?: u.leftHanded, o["invert"].flag ?: u.invertTilt,
            o["camera"].int == 1, o["streaks"].flag ?: u.streaks, o["shake"].flag ?: u.shake, o["haptics"].flag ?: u.vibration, (o["quality"].int ?: u.quality).coerceIn(0, 1), clamp(o["res"].num ?: u.sharpness, 0.3, 1.0),
            clamp(o["sfx"].num ?: u.sound, 0.0, 1.0), clamp(o["music"].num ?: u.music, 0.0, 1.0), o["updates"].flag ?: u.autoUpdate, o["broker"].text?.takeIf { it.startsWith("ws") } ?: u.server,
        )
    }

    private fun profile(p: Profile) = buildJsonObject {
        put("id", p.id); put("created", p.created); put("pilot", p.pilot.toJson()); put("credits", p.credits); put("active", p.active); put("builds", buildJsonArray { p.builds.forEach { add(it.toJson()) } })
        putJsonObject("owned") { for ((s, l) in p.owned) putJsonArray(s.key) { l.forEach { add(it) } } }
        putJsonObject("upg") { for ((s, l) in p.owned) putJsonObject(s.key) { for (id in l) if (p.level(s, id) > 0) put(id, p.level(s, id)) } }
        putJsonObject("cond") { for ((s, l) in p.owned) for (id in l) if (p.condition(s, id) < 100) put("${s.key}:$id", p.condition(s, id)) }
        val c = p.career
        putJsonObject("career") {
            putJsonObject("done") { c.cleared.forEach { put(it, true) } }; putJsonObject("medals") { c.medals.forEach { (k, v) -> put(k, v) } }
            put("debt", c.debt); put("debtRaces", c.debtRaces); put("races", c.races); put("wins", c.wins); put("earned", c.earned); put("takedowns", c.takedowns); if (c.blacklisted) put("blacklist", 1)
        }
        val s = p.story; putJsonObject("story") { put("ch", s.chapter); putJsonObject("done") { s.done.forEach { put("$it", true) } }; put("choice", s.choice); put("choice2", s.order); put("ended", s.ending) }
        putJsonObject("trophies") { p.trophies.forEach { (k, v) -> put(k, v) } }
        putJsonObject("best") { p.bestLaps.forEach { (k, v) -> put(k, v) } }; putJsonObject("ghosts") { p.ghosts.forEach { (k, g) -> putJsonObject(k) { put("t", g.time); putJsonArray("d") { g.path.forEach { add(it) } } } } }; putJsonObject("seen") { p.seen.forEach { put(it, 1) } }
    }

    private fun profileFrom(e: JsonElement): Profile {
        val o = e.obj ?: JsonObject(emptyMap()); val p = Profile(pilotFrom(o["pilot"])); o["id"].text?.let { p.id = it.take(40) }; o["created"].num?.let { p.created = it.toLong() }; p.credits = o["credits"].int ?: p.credits
        for (s in Slot.entries) for (id in o["owned"].obj?.get(s.key).list.mapNotNull { it.text }) if (s.parts.any { it.id == id }) p.owned.getValue(s) += id
        for (s in Slot.entries) for ((id, v) in o["upg"].obj?.get(s.key).obj.orEmpty()) p.setLevel(s, id, (v.int ?: 0).coerceIn(0, 2))
        for ((k, v) in o["cond"].obj.orEmpty()) Slot.of(k.substringBefore(":"))?.let { p.setCondition(it, k.substringAfter(":"), clamp(v.num ?: 100.0, 0.0, 100.0)) }
        // never let a build use a part the character doesn't own
        o["builds"].list.take(Profile.MOST_BUILDS).map(::buildFrom).takeIf { it.isNotEmpty() }?.let { l -> p.builds.clear(); p.builds += l.map { b -> Slot.entries.fold(b) { c, s -> if (c[s] in p.owned.getValue(s)) c else c.with(s, s.starter.id) } } }
        p.active = (o["active"].int ?: 0).coerceIn(0, p.builds.size - 1)
        o["career"].obj?.let { c ->
            p.career.cleared += truthy(c["done"]); c["medals"].obj.orEmpty().forEach { (k, v) -> v.int?.let { p.career.medals[k] = it } }; fun n(k: String) = (c[k].int ?: 0).coerceAtLeast(0)
            p.career.debt = n("debt"); p.career.debtRaces = n("debtRaces"); p.career.races = n("races"); p.career.wins = n("wins"); p.career.earned = n("earned"); p.career.takedowns = n("takedowns"); p.career.blacklisted = n("blacklist") == 1
        }
        o["story"].obj?.let { s -> p.story.chapter = (s["ch"].int ?: 0).coerceIn(0, 12); p.story.done += truthy(s["done"]).mapNotNull { it.toIntOrNull() }; p.story.choice = s["choice"].text; p.story.order = s["choice2"].text; p.story.ending = s["ended"].text }
        o["trophies"].obj.orEmpty().forEach { (k, v) -> v.int?.let { p.trophies[k] = it.coerceIn(1, 3) } }
        o["best"].obj.orEmpty().forEach { (k, v) -> v.num?.let { p.bestLaps[k] = it } }; p.seen += o["seen"].obj.orEmpty().keys
        o["ghosts"].obj.orEmpty().forEach { (k, g) -> val t = g.obj?.get("t").num; val d = g.obj?.get("d").list.mapNotNull { it.int }; if (t != null && d.size in 8..LONGEST_GHOST) p.ghosts[k] = Ghost(t, d.toIntArray()) }
        return p
    }
    /** Numbers in the path of a run of about 25 minutes. Seven slow laps of the longest course take a third of that. */
    private const val LONGEST_GHOST = 30_000
    /** The keys of an object whose values are true, or 1. */
    private fun truthy(e: JsonElement?) = e.obj.orEmpty().filterValues { it.flag == true || it.int == 1 }.keys
}
