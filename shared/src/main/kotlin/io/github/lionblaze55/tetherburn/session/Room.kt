/*
 * A room of up to six people, as its host or as a guest: who is in it, the race the host has set up,
 * and the chat. The host's game runs the race and tells everyone where everyone is; each guest sends
 * back what they are doing with their hands. The messages are in core/.../net/Wire.kt.
 *
 * Everything runs on the UI thread, except what the race loop uses, marked below.
 */
package io.github.lionblaze55.tetherburn.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Cup
import io.github.lionblaze55.tetherburn.core.data.Rivals
import io.github.lionblaze55.tetherburn.core.net.MOST_PEOPLE
import io.github.lionblaze55.tetherburn.core.net.MOST_PODS
import io.github.lionblaze55.tetherburn.core.net.Member
import io.github.lionblaze55.tetherburn.core.net.Move
import io.github.lionblaze55.tetherburn.core.net.Reins
import io.github.lionblaze55.tetherburn.core.net.Result
import io.github.lionblaze55.tetherburn.core.net.RoomRules
import io.github.lionblaze55.tetherburn.core.net.entryFrom
import io.github.lionblaze55.tetherburn.core.net.message
import io.github.lionblaze55.tetherburn.core.net.standingsFrom
import io.github.lionblaze55.tetherburn.core.net.toJson
import io.github.lionblaze55.tetherburn.core.race.Entry
import io.github.lionblaze55.tetherburn.core.race.Mode
import io.github.lionblaze55.tetherburn.core.race.RaceSetup
import io.github.lionblaze55.tetherburn.core.race.Standings
import io.github.lionblaze55.tetherburn.core.save.flag
import io.github.lionblaze55.tetherburn.core.save.int
import io.github.lionblaze55.tetherburn.core.save.list
import io.github.lionblaze55.tetherburn.core.save.num
import io.github.lionblaze55.tetherburn.core.save.obj
import io.github.lionblaze55.tetherburn.core.save.text
import io.github.lionblaze55.tetherburn.core.sim.Input
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.Team
import io.github.lionblaze55.tetherburn.net.ClientEvents
import io.github.lionblaze55.tetherburn.net.ClientTransport
import io.github.lionblaze55.tetherburn.net.HostEvents
import io.github.lionblaze55.tetherburn.net.HostTransport
import io.github.lionblaze55.tetherburn.net.Updates
import io.github.lionblaze55.tetherburn.platform.Platform
import io.github.lionblaze55.tetherburn.platform.clock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue

/** Something said in a room. [who] is null for news, like someone joining. */
class Said(val who: String?, val text: String)

/** What a room tells the app. */
interface RoomEvents {
    fun onStart(setup: RaceSetup)
    /** Someone left in the middle of a race. */
    fun onGone(id: String)
    fun onResults(results: List<Result>)
    /** The room is no more, or never was. */
    fun onEnd(why: String)
}

class Room(val hosting: Boolean, private val platform: Platform, private val app: RoomEvents) {
    var myId = if (hosting) "host" else ""; private set
    /** What to tell guests: a room code, or this device's address on the network. */
    var address by mutableStateOf<String?>(null); private set
    /** Guests: the host let us in. */
    var joined by mutableStateOf(hosting); private set
    var members by mutableStateOf(emptyList<Member>()); private set
    var rules by mutableStateOf(RoomRules()); private set
    /** Cups: how many races are done, and everyone's points. */
    var standings by mutableStateOf(Standings()); private set
    val chat = mutableStateListOf<Said>()
    var racing = false; private set
    val me get() = members.firstOrNull { it.id == myId }
    /** Everyone in [members] who isn't a bot. */
    val people get() = members.filter { !it.bot }
    /** Team races need someone on each side. */
    val sided get() = !rules.teams || Team.entries.all { t -> members.any { it.team == t } }
    val canStart get() = hosting && !racing && sided && members.all { it.ready }

    private var host: HostTransport? = null; private var client: ClientTransport? = null; private var closed = false
    private fun ui(f: () -> Unit) = platform.post { if (!closed) f() }

    // --- used by the race loop, on its own thread ---

    private val reins = ConcurrentHashMap<String, Reins>(); private val loading = ConcurrentHashMap.newKeySet<String>()
    @Volatile private var loadBy = 0.0
    /** Snapshots from the host, and when each came. */
    val snapshots = ConcurrentLinkedQueue<Pair<JsonObject, Double>>()
    /** Seconds for a message to reach the host and its answer to come back. */
    @Volatile var trip = 0.08; private set
    /** What guest [id] is doing, for the host to drive their pod by. */
    fun reins(id: String) = reins[id]
    /** The host holds the countdown until everyone has loaded, or for 15 seconds. */
    fun waiting() = loading.isNotEmpty() && clock() < loadBy
    fun broadcast(o: JsonObject) { host?.broadcast(o) }
    /** Tells the host what this guest's hands do from race time [due] on. */
    fun sendHands(i: Input, due: Double, tier: Int) { client?.send(message("i") { put("t", Math.round(due * 1000) / 1000.0); put("s", Math.round(i.steer * 1000) / 1000.0); put("b", i.boost); put("d", i.drift); if (i.item) put("u", true); if (tier > 0) put("c", tier) }) }
    fun loaded() { client?.send(message("loaded")) }

    // --- hosting ---

    /** Opens the room with [me] in it. */
    fun open(me: Member, connect: (HostEvents) -> HostTransport) {
        members = listOf(me.copy(id = myId, ready = true, host = true)); repeat(2) { addBot() }
        val events = object : HostEvents {
            override fun onReady(address: String) = ui { this@Room.address = address }
            override fun onJoin(id: String) {}
            override fun onMessage(id: String, o: JsonObject) { when (o["k"].text) { "i" -> reins.getOrPut(id) { Reins() }.add(Move(o["t"].num ?: 0.0, o["s"].num ?: 0.0, o["b"].flag ?: false, o["d"].flag ?: false, o["u"].flag ?: false, (o["c"].int ?: 0).coerceIn(0, 3))); "ping" -> host?.send(id, message("pong") { put("t", o["t"].num) }); "loaded" -> loading -= id; else -> ui { hear(id, o) } } }
            override fun onLeave(id: String) = ui { left(id) }
            override fun onError(message: String) = ui { if (address == null) end(message) else news("Lost the matchmaking server. Players already here can keep racing, but nobody new can join.") }
        }
        // opening a socket isn't allowed on Android's UI thread
        Thread { val t = connect(events); platform.post { if (closed) t.close() else { host = t; tellAll() } } }.start()
    }

    private fun hear(id: String, o: JsonObject) {
        val who = members.firstOrNull { it.id == id }
        when (o["k"].text) {
            "hello" -> {
                if (who != null) return
                val no = versionMismatch(platform.version, o["version"].text) ?: if (racing) "The race has already started." else if (people.size >= MOST_PEOPLE) "That room is full." else null
                if (no != null) { host?.send(id, message("deny") { put("why", no) }); platform.post(500) { host?.kick(id) }; return }
                if (members.size >= MOST_PODS) members = members - members.last { it.bot }   // a bot gives up its seat
                members = members + Member.from(o).copy(id = id, ready = false, host = false, team = smallerTeam(), skill = null); host?.send(id, message("welcome") { put("id", id) }); news("${members.last().name} joined")
            }
            "ready" -> change(id) { it.copy(ready = o["v"].flag ?: false) }
            "look" -> { val m = Member.from(o); change(id) { it.copy(pilot = m.pilot, build = m.build, levels = m.levels, help = m.help) } }
            "team" -> Team.entries.firstOrNull { it.name == o["v"].text }?.let { t -> change(id) { it.copy(team = t) } }
            "chat" -> if (who != null) add(Said(who.name, o["m"].text.orEmpty().take(120)))
        }
    }

    private fun change(id: String, f: (Member) -> Member) { members = members.map { if (it.id == id) f(it) else it }; tellAll() }
    private fun left(id: String) { val who = members.firstOrNull { it.id == id }; loading -= id; reins -= id; if (who == null) return; members = members - who; if (racing) app.onGone(id); news("${who.name} left") }
    private fun kick(id: String) { host?.send(id, message("deny") { put("why", "The host removed you from the room.") }); platform.post(200) { host?.kick(id); left(id) } }

    // --- who races, which the host decides ---

    private var bots = 0
    private fun smallerTeam() = Team.entries.minBy { t -> members.count { it.team == t } }
    /** Adds a bot as good as the last one. */
    fun addBot() {
        if (members.size >= MOST_PODS) return
        val name = Rivals.NAMES.filter { n -> members.none { it.name == n } }.random(); members = members + Member.bot("bot${++bots}", name, members.lastOrNull { it.bot }?.skill ?: 1, smallerTeam()); tellAll()
    }
    /** How good a bot is, one of [RaceSetup.DIFFICULTIES]. */
    fun setSkill(id: String, skill: Int) = change(id) { if (it.bot) Member.bot(it.id, it.name, skill, it.team) else it }
    /** Puts someone on [team]. The host can move anyone, and guests can move themselves. */
    fun setTeam(id: String, team: Team) { if (hosting) change(id) { it.copy(team = team) } else if (id == myId) { members = members.map { if (it.id == id) it.copy(team = team) else it }; client?.send(message("team") { put("v", team.name) }) } }
    /** Takes a bot or a guest out of the room. */
    fun remove(id: String) { val who = members.firstOrNull { it.id == id } ?: return; if (who.bot) { members = members - who; tellAll() } else if (!who.host) kick(id) }

    private fun news(text: String) = add(Said(null, text))
    private fun add(s: Said) { if (s.text.isBlank()) return; chat += s; if (chat.size > 40) chat.removeAt(0); tellAll() }
    private fun tellAll() {
        val h = host ?: return; h.advertise(members[0].name + "'s room", people.size)
        h.broadcast(message("lobby") { put("members", buildJsonArray { members.forEach { add(it.toJson()) } }); put("rules", rules.toJson()); put("standings", standings.toJson()); put("chat", buildJsonArray { chat.takeLast(30).forEach { s -> add(buildJsonObject { put("n", s.who); put("m", s.text) }) } }) })
    }

    /** Changes the race. Everyone has to say they are ready again. */
    fun set(r: RoomRules) { if (r.cup != rules.cup || r.cup && r.course != rules.course) standings = Standings(); rules = r; unready(); tellAll() }
    private fun unready() { members = members.map { it.copy(ready = it.host || it.bot) } }

    fun start() {
        if (!canStart) return
        if (standings.over) standings = Standings()
        val course = if (rules.cup) Cup.of(Course.of(rules.course)!!).courses[standings.round] else null; val rules = if (course != null) rules.copy(course = course.id, laps = course.laps) else rules
        val grid = rules.grid(members, (1..1_000_000_000).random()); racing = true; reins.clear(); loading += people.filter { !it.host }.map { it.id }; loadBy = clock() + 15
        broadcast(message("start") { put("rules", rules.toJson()); put("grid", buildJsonArray { grid.forEach { add(it.toJson()) } }) }); app.onStart(setup(rules, grid))
    }
    private fun setup(r: RoomRules, grid: List<Entry>) = RaceSetup(Mode.ROOM, Course.of(r.course)!!, r.reverse, r.laps, fights = r.fights, items = r.items, speed = r.speed, even = r.even, entries = grid, goal = if (r.cup) "${Cup.of(Course.of(r.course)!!).label}, race ${standings.round % Standings.RACES + 1} of ${Standings.RACES}" else "")

    /** The race the host ran is over. */
    fun finish(race: Race) { racing = false; val l = race.order.map(::Result); if (rules.cup) standings = standings.after(l.map { it.id }, l.map { it.team }); broadcast(message("end") { put("standings", standings.toJson()); put("results", buildJsonArray { l.forEach { add(it.toJson()) } }) }); unready(); tellAll(); app.onResults(l) }

    // --- as a guest ---

    /** Joins with [me]. */
    fun join(me: Member, connect: (ClientEvents) -> ClientTransport) {
        client = connect(object : ClientEvents {
            override fun onOpen() = ui { client?.send(JsonObject(me.toJson() + message("hello") { put("version", platform.version) })); ping() }
            override fun onMessage(o: JsonObject) { when (o["k"].text) { "s" -> snapshots += o to clock(); "pong" -> trip = trip * 0.7 + (clock() - (o["t"].num ?: clock())) * 0.3; else -> ui { heed(o) } } }
            override fun onClose(reason: String) = ui { end(if (joined) "The host closed the room." else reason) }
        })
    }

    private fun heed(o: JsonObject) {
        when (o["k"].text) {
            "welcome" -> { myId = o["id"].text.orEmpty(); joined = true }
            "deny" -> end(o["why"].text ?: "The host closed the room.")
            "lobby" -> { members = o["members"].list.mapNotNull { it.obj?.let(Member::from) }; rules = RoomRules.from(o["rules"]); standings = standingsFrom(o["standings"]); chat.clear(); chat += o["chat"].list.mapNotNull { it.obj }.map { Said(it["n"].text, it["m"].text.orEmpty()) } }
            "start" -> { racing = true; snapshots.clear(); app.onStart(setup(RoomRules.from(o["rules"]), o["grid"].list.mapNotNull { it.obj?.let(::entryFrom) })) }
            "end" -> { racing = false; standings = standingsFrom(o["standings"]); app.onResults(o["results"].list.mapNotNull { it.obj?.let(Result::from) }) }
        }
    }

    private fun ping() { if (closed) return; client?.send(message("ping") { put("t", clock()) }); platform.post(1000, ::ping) }

    // --- both ---

    fun say(text: String) { val t = text.trim().take(120); if (hosting) add(Said(me?.name, t)) else if (t.isNotEmpty()) client?.send(message("chat") { put("m", t) }) }
    fun setReady(v: Boolean) { members = members.map { if (it.id == myId) it.copy(ready = v) else it }; client?.send(message("ready") { put("v", v) }) }
    /** Your pod, your pilot or your steering help changed. */
    fun look(m: Member) { if (hosting) change(myId) { it.copy(pilot = m.pilot, build = m.build, levels = m.levels, help = m.help) } else client?.send(JsonObject(m.toJson() + message("look"))) }

    private fun end(why: String) { close(); app.onEnd(why) }
    /** Leaves, or closes the room for everyone. */
    fun close() { if (closed) return; closed = true; broadcast(message("deny") { put("why", "The host closed the room.") }); val h = host; val c = client; Thread { Thread.sleep(150); h?.close(); c?.close() }.start() }
}

/**
 * What to tell a guest whose version differs from the host's, or null if they're the same. Driving and courses
 * change between versions, and each side works them out for itself, so only the same version can race together.
 */
internal fun versionMismatch(host: String, guest: String?): String? = when {
    host == guest -> null
    guest == null || Updates.isNewer(host, guest) -> "The host has Tetherburn $host. Update yours to race together."
    else -> "The host has Tetherburn $host and you have $guest. They need to update to race with you."
}
