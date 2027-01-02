/*
 * The app's state above the screens: which screen is showing, who is playing, the race or room that is
 * on, and the links to the race loop, sound and save. Each platform's start-up code makes one.
 */
package io.github.lionblaze55.tetherburn.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.lionblaze55.tetherburn.core.audio.Effect
import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Choice
import io.github.lionblaze55.tetherburn.core.data.Line
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.data.Story
import io.github.lionblaze55.tetherburn.core.gfx.Exhibit
import io.github.lionblaze55.tetherburn.core.gfx.Mood
import io.github.lionblaze55.tetherburn.core.input.Hands
import io.github.lionblaze55.tetherburn.core.net.Member
import io.github.lionblaze55.tetherburn.core.net.Result
import io.github.lionblaze55.tetherburn.core.race.Entry
import io.github.lionblaze55.tetherburn.core.race.Goals
import io.github.lionblaze55.tetherburn.core.race.Lesson
import io.github.lionblaze55.tetherburn.core.race.Mode
import io.github.lionblaze55.tetherburn.core.race.Outcome
import io.github.lionblaze55.tetherburn.core.race.Payout
import io.github.lionblaze55.tetherburn.core.race.RaceSetup
import io.github.lionblaze55.tetherburn.core.race.Standings
import io.github.lionblaze55.tetherburn.core.save.Profile
import io.github.lionblaze55.tetherburn.core.save.SaveData
import io.github.lionblaze55.tetherburn.core.save.SaveJson
import io.github.lionblaze55.tetherburn.core.save.Settings
import io.github.lionblaze55.tetherburn.core.save.Steering
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.winningTeam
import io.github.lionblaze55.tetherburn.game.Engine
import io.github.lionblaze55.tetherburn.game.Stage
import io.github.lionblaze55.tetherburn.game.Start
import io.github.lionblaze55.tetherburn.net.Lan
import io.github.lionblaze55.tetherburn.net.Online
import io.github.lionblaze55.tetherburn.net.RoomCode
import io.github.lionblaze55.tetherburn.net.Updates
import io.github.lionblaze55.tetherburn.platform.Platform
import io.github.lionblaze55.tetherburn.platform.Release
import io.github.lionblaze55.tetherburn.platform.Sound
import io.github.lionblaze55.tetherburn.session.Room
import io.github.lionblaze55.tetherburn.session.RoomEvents
import io.github.lionblaze55.tetherburn.store.SaveStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate

sealed class Screen {
    data object Title : Screen()
    data object Characters : Screen()
    /** [first] is the very first character, with nothing to go back to. [edit] changes the one being played. */
    class Create(val first: Boolean = false, val edit: Boolean = false) : Screen()
    class Restore(val backup: SaveJson.Backup) : Screen()
    data object StoryMap : Screen()
    class Talk(val lines: List<Line>, val then: () -> Unit) : Screen()
    class Ask(val choice: Choice, val then: (String) -> Unit) : Screen()
    data object Career : Screen()
    class Fixture(val league: Int, val race: Int) : Screen()
    data object Quick : Screen()
    data object School : Screen()
    /** Offers flight school to someone new. */
    data object Welcome : Screen()
    data object Rooms : Screen()
    data object Lobby : Screen()
    data object Workshop : Screen()
    data object Settings : Screen()
    class Done(val outcome: Outcome) : Screen()
    data object CupDone : Screen()
    class RoomDone(val results: List<Result>) : Screen()
}

/** A cup being raced alone: the same [cast] in all four races of [choice]. */
class CupRun(val choice: QuickChoice, val cast: List<Entry>) { val cup get() = choice.cup; var standings = Standings(); /** Everyone, best last race first. */ var order = emptyList<Racer>(); /** Paid at the end. */ var prize = 0 }
/** What a racer is kept under in a cup's standings. */
val Racer.cupId get() = if (local) "me" else name

/** What is on: menus, the loading screen, or a race. */
enum class Phase { MENU, LOADING, RACING }

class AppModel(val platform: Platform, private val store: SaveStore, val engine: Engine, val sound: Sound, val hands: Hands) : RoomEvents {
    val scope = CoroutineScope(SupervisorJob() + platform.ui)
    val data: SaveData = store.data

    // --- the save ---

    /** Goes up with every change to the save. Reading [profile] or [settings] reads this, so screens that show them stay up to date. */
    private var revision by mutableStateOf(0); private var writing = false
    val profile: Profile get() { revision; return data.profile }
    val profiles: List<Profile> get() { revision; return data.profiles }
    val settings: Settings get() { revision; return data.settings }

    /** Something in the save changed: show it, and write it down in a moment. */
    fun changed() { revision++; if (writing) return; writing = true; platform.post(400, ::flush) }
    /** Writes the save now, if it has changed. */
    fun flush() { if (writing) { writing = false; store.write() } }
    fun set(s: Settings) { val helped = data.settings.help; data.settings = s; apply(); changed(); if (s.help != helped && room != null) lookAt() }
    private fun apply() { val s = data.settings; engine.settings = s; Online.server = s.server; sound.synth.volumes(s.sound, s.music) }
    /** Changes the pod being used, and shows the room. */
    fun build(b: Build) { profile.build = b; changed(); if (room?.racing == false) lookAt() }
    private var lookDue = false
    private fun lookAt() { if (lookDue) return; lookDue = true; platform.post(800) { lookDue = false; room?.look(member()) } }

    // --- getting around ---

    val stack = mutableStateListOf<Screen>()
    val screen get() = stack.last()
    var phase by mutableStateOf(Phase.MENU); private set
    /** The course being loaded. */
    var loading by mutableStateOf(""); private set
    /** The menu over a race is open. */
    var paused by mutableStateOf(false); private set
    /** Asking whether to close the game. */
    var quitting by mutableStateOf(false)
    /** A short message at the bottom, and when it goes away. */
    var toast by mutableStateOf<Pair<String, Long>?>(null)
    var update by mutableStateOf<Release?>(null)

    // things screens are in the middle of, which show on the stage too
    var draft by mutableStateOf(Pilot())
    var picked by mutableStateOf(0)
    /** A part being looked at in the workshop before buying. */
    var preview by mutableStateOf<Pair<Slot, String>?>(null)
    var talking by mutableStateOf<Pilot?>(null)
    var quick by mutableStateOf(QuickChoice())

    fun say(text: String, ms: Long = 2600) { toast = text to System.currentTimeMillis() + ms }
    fun play(e: Effect) = sound.synth.play(e)

    fun open(s: Screen) {
        when (s) { is Screen.Create -> draft = if (s.edit) profile.pilot else Pilot(name = ""); Screen.Characters -> picked = data.current.coerceAtLeast(0); Screen.Workshop -> engine.drift(); is Screen.Done -> engine.drift(); else -> {} }
        stack += s; if (s == Screen.Title) engine.drift(0.9)
    }
    /** Leaves the screen on top. (removeLast() would crash on phones before Android 15.) */
    fun drop() { stack.removeAt(stack.size - 1) }
    /** Back to the title, then on to [then]. */
    fun home(vararg then: Screen) { stack.clear(); open(Screen.Title); then.forEach(::open) }

    fun begin() {
        engine.onReady = { if (phase == Phase.LOADING) { phase = Phase.RACING; paused = false } }; engine.onFinish = ::finished; engine.onSeen = { data.profile.seen += it; changed() }; engine.onNoTilt = { set(data.settings.copy(steering = Steering.STICK)); say("No tilt sensor readings. Switched to thumb steering.", 3600) }
        apply(); sound.synth.prepare(); sound.synth.play(null); if (data.profiles.isEmpty()) open(Screen.Create(first = true)) else if (data.current < 0) open(Screen.Characters) else open(Screen.Title); lookForUpdate(false)
    }

    /** Android's back button, or Esc. True if the game used it. */
    fun back(): Boolean {
        when {
            phase == Phase.LOADING -> {}
            phase == Phase.RACING -> pause(!paused)
            quitting -> quitting = false
            screen is Screen.Talk || screen is Screen.Ask -> {}
            screen == Screen.Lobby -> { leaveRoom(); drop() }
            (screen as? Screen.Done)?.let { moveOn(it.outcome) } == true -> {}
            stack.size <= 1 -> return false
            else -> { if (screen == Screen.Workshop) preview = null; if (screen == Screen.Rooms) roomError = null; if (screen == Screen.School) passed = null; drop(); play(Effect.TICK); if (screen == Screen.Title) engine.drift(0.9) }
        }
        return true
    }

    /** Back from the results still hands out a cup's prizes, and tells what comes after a chapter. False if there is nothing like that. */
    private fun moveOn(o: Outcome): Boolean { if (o.setup.mode == Mode.CUP && cup?.standings?.over == true) endCup() else if (o.setup.mode == Mode.STORY && o.passed) afterChapter(o.setup.chapter!!) else return false; return true }

    /** What the race loop should show behind the screen. */
    fun stage(): Stage? {
        if (phase != Phase.MENU) return null
        fun pod(beside: Boolean, close: Double = 34.0, shift: Double = 0.53, shiftY: Double = 0.0) = Stage(Exhibit.Pod(preview?.let { profile.build.with(it.first, it.second) } ?: profile.build, profile.pilot, beside, close / 26), shift, shiftY)
        return when (val s = screen) {
            is Screen.Create -> Stage(Exhibit.Person(draft), 0.45)
            Screen.Characters -> Stage(Exhibit.Person(profiles.getOrNull(picked)?.pilot ?: Pilot()), 0.45)
            is Screen.Talk -> Stage(Exhibit.Person(talking ?: return null, Mood.TALK), 0.0)
            is Screen.Done -> Stage(s.outcome.let { o -> if (o.me.place <= 3) Exhibit.Podium(o.race.order.take(3).map { it.pilot }) else Exhibit.Person(profile.pilot, Mood.SAD) })
            Screen.StoryMap, Screen.Career, Screen.Quick, Screen.Settings -> null
            Screen.Title -> pod(true, shift = 0.36, shiftY = 0.34)
            Screen.Workshop -> pod(false, 39.0, shiftY = -0.16)
            is Screen.Restore -> if (data.current < 0) Stage(Exhibit.Person(Pilot()), 0.0) else pod(false, shift = 0.0)
            is Screen.Ask -> pod(false, shift = 0.0)
            is Screen.RoomDone -> pod(false)
            Screen.CupDone -> cup?.let { c -> val top = c.standings.ranked(c.order.map { it.cupId }); Stage(Exhibit.Podium(top.take(3).map { id -> c.order.first { it.cupId == id }.pilot })) }
            else -> pod(true)
        }
    }

    // --- racing ---

    /** The race that is on, or was on last. */
    var racing: RaceSetup? = null; private set

    /** Starts [setup], and comes back to [then] after it. */
    fun race(setup: RaceSetup, vararg then: Screen) {
        preview = null; racing = setup; stack.clear(); stack += Screen.Title; stack += then; val p = data.profile; loading = setup.course.name + if (setup.reverse) " Reverse" else ""; phase = Phase.LOADING; flush()
        val me = if (setup.entries == null) Entry(p.pilot.name, p.build, p.pilot, ai = false, upkeep = p.upkeep(setup.mode == Mode.CAREER)) else null
        val ghost = if (setup.mode == Mode.TRIAL) p.ghosts[setup.trialRecord] else null; val start = Start(setup, me, room.takeIf { setup.mode == Mode.ROOM }, ghost, p.seen.toSet()); engine.post { load(start) }
    }
    /** The cup being raced, or just finished. */
    var cup by mutableStateOf<CupRun?>(null); private set
    fun startCup() { val q = quick; cup = CupRun(q, q.cupSetup(0, null).grid()); nextInCup() }
    fun nextInCup() { val c = cup ?: return; race(c.choice.cupSetup(c.standings.round, c.cast), Screen.Quick) }
    /** All four races are done: hands out the prizes. */
    fun endCup() { val c = cup ?: return; val place = c.standings.ranked(c.order.map { it.cupId }).indexOf("me") + 1; c.prize = Payout.cup(data.profile, c.cup, c.choice.difficulty, place); changed(); flush(); home(Screen.Quick, Screen.CupDone); play(Effect.FINISH) }

    /** The lesson that has just been passed, and what it paid. */
    var passed by mutableStateOf<Lesson?>(null); private set
    var earned = 0; private set
    fun lesson(l: Lesson) { passed = null; race(l.setup(), Screen.School) }
    fun showMe() = engine.post { showMe() }
    fun skipStep() = engine.post { skipStep() }

    fun again() { racing?.let { race(it, *stack.drop(1).filter { s -> s !is Screen.Done }.toTypedArray()) } }

    fun pause(on: Boolean) {
        if (phase != Phase.RACING || paused == on || on && room == null && engine.over) return
        paused = on; if (room == null) { engine.post { paused = on }; if (on) sound.synth.pause() else sound.synth.resume() }; hands.letGo()
    }
    /** The game went to the background, or came back. */
    fun away(gone: Boolean) { if (gone) { hands.letGo(); if (room == null) pause(true); flush(); sound.synth.pause() } else if (!paused || room != null) sound.synth.resume() }

    /** Leaves the race for the menus. */
    fun quitRace() { stopRace(); if (room != null) { leaveRoom(); home(Screen.Rooms) } else if (racing?.mode == Mode.CAREER) { Payout.forfeit(data.profile, racing!!)?.let { say(it, 3600) }; changed(); flush() } }
    private fun stopRace() { engine.post { stop() }; sound.synth.resume(); paused = false; phase = Phase.MENU }

    private fun finished(race: Race, path: IntArray) {
        if (phase != Phase.RACING) return   // quit in the same moment
        phase = Phase.MENU; paused = false; val o = Outcome(racing!!, race, race.player!!); Payout.settle(data.profile, o, path); changed(); flush()
        if (o.setup.mode == Mode.ROOM) { room?.finish(race); return }
        o.setup.lesson?.let { l -> passed = l; earned = o.lines.sumOf { it.amount }; home(Screen.School); play(Effect.FINISH); return }
        cup?.takeIf { o.setup.mode == Mode.CUP }?.let { it.order = race.order.toList(); it.standings = it.standings.after(race.order.map { r -> r.cupId }) }
        open(Screen.Done(o)); play(Effect.FINISH); val c = o.setup.chapter?.let { Story.CHAPTERS[it] }; if (c != null && !o.passed) c.lost.firstOrNull()?.let { l -> say("${l.who?.let { Story.character(it).name } ?: data.profile.pilot.name}: ${l.text}", 4200) }
    }

    // --- the story ---

    fun chapter(i: Int) {
        val s = data.profile.story; val c = Story.CHAPTERS[i]; val lines = if (s.choice == "refuse" && c.beforeRefused != null) c.beforeRefused!! else if (s.choice == "accept") c.before + c.beforeAccepted else c.before
        val go = { race(RaceSetup(Mode.STORY, io.github.lionblaze55.tetherburn.core.data.Course.of(c.course)!!, laps = c.laps, tier = c.tier, skill = RaceSetup.STORY_SKILL[c.tier], spread = 0.08, seed = i * 31 + 7, chapter = i, feud = s.choice == "refuse", goal = Goals.of(c, s).joinToString("  ·  ") { Goals.text(it) }), Screen.StoryMap) }
        talk(lines) { val order = c.order; if (order != null && s.choice == "accept") open(Screen.Ask(order) { s.order = it; changed(); go() }) else go() }
    }

    /** After winning chapter [i]. */
    fun afterChapter(i: Int) {
        val s = data.profile.story; val c = Story.CHAPTERS[i]; val end = { home(Screen.StoryMap); if (s.ending != null && i == Story.CHAPTERS.size - 1) say("${Story.TITLE} is complete", 3000) }; val ask = c.choice
        talk(c.won) { if (ask == null || s.choice != null) end() else open(Screen.Ask(ask) { s.choice = it; if (it == "accept") { data.profile.credits += 2000; say("Kade pays you 2,000 cr") }; changed(); end() }) }
    }
    private fun talk(lines: List<Line>, then: () -> Unit) { if (lines.isEmpty()) then() else open(Screen.Talk(lines, then)) }

    // --- rooms ---

    var room by mutableStateOf<Room?>(null); private set
    /** Why the last room ended, for the multiplayer screen. */
    var roomError by mutableStateOf<String?>(null)
    private fun member() = data.profile.let { Member("", it.pilot, it.build, it.upkeep().levels, help = data.settings.help) }

    /** Opens a room, with a code or on the local network. */
    fun host(online: Boolean) {
        leaveRoom(); val r = Room(true, platform, this); room = r; r.open(member()) { ev -> if (online) Online.Host(platform.rtc, RoomCode.make(), ev) else Lan.Host(platform, data.profile.pilot.name + "'s room", ev) }; open(Screen.Lobby)
    }
    /** Joins a room by its code, or by an address on the local network. */
    fun join(online: Boolean, where: String) { leaveRoom(); val r = Room(false, platform, this); room = r; r.join(member()) { ev -> if (online) Online.Client(platform.rtc, where, ev) else Lan.Client(where, ev) }; open(Screen.Lobby) }
    fun sendLook() { room?.look(member()) }
    fun leaveRoom() { roomError = null; room?.close(); room = null }

    override fun onStart(setup: RaceSetup) = race(setup, Screen.Rooms, Screen.Lobby)
    override fun onGone(id: String) = engine.post { leaves(id) }
    override fun onResults(results: List<Result>) {
        val r = room ?: return; if (!r.hosting) { if (phase != Phase.MENU) stopRace(); val i = results.indexOfFirst { it.netId == r.myId }; if (i >= 0) { data.profile.credits += Payout.room(i + 1, results[i].takedowns, results[i].team != null && results[i].team == winningTeam(results.map { it.team })); changed() } }
        if (r.rules.cup && r.standings.over) { val place = r.standings.ranked(results.map { it.id }).indexOf(r.myId) + 1; if (place > 0) { data.profile.credits += Payout.roomCup(place); changed() } }
        stack.clear(); stack += listOf(Screen.Title, Screen.Rooms, Screen.Lobby); open(Screen.RoomDone(results)); play(Effect.FINISH)
    }
    override fun onEnd(why: String) { room = null; if (phase != Phase.MENU) stopRace(); if (stack.any { it == Screen.Lobby }) home(Screen.Rooms); roomError = why; say(why, 4000) }

    // --- backups ---

    fun saveBackup() = platform.saveFile("tetherburn-backup-${LocalDate.now()}.json", SaveJson.write(data)) { ok -> if (ok != null) say(if (ok) "Backup file saved" else "Could not use that file. Try another location.") }
    fun loadBackup() = platform.openFile { if (it == null) say("Could not use that file. Try another location.") else readBackup(it) }
    fun readBackup(text: String) { try { val b = SaveJson.read(text); if (b.profiles.isEmpty()) say("That backup has no characters in it.") else open(Screen.Restore(b)) } catch (e: IllegalArgumentException) { say(e.message ?: "That file is not a Tetherburn backup.") } }
    /** Brings in [b]: next to the characters here, or instead of everything. */
    fun restore(b: SaveJson.Backup, replace: Boolean) {
        if (replace) { data.profiles.clear(); b.settings?.let { data.settings = it }; data.current = b.current.coerceAtLeast(0) } else if (data.current < 0) data.current = 0
        for (p in b.profiles) if (data.profiles.size < SaveData.MOST_PROFILES) { if (data.profiles.any { it.id == p.id }) p.id += "b" + (Math.random() * 999).toInt(); data.profiles += p }
        apply(); changed(); stack.clear(); if (data.current >= 0) stack += Screen.Title; open(Screen.Characters); say(if (replace) "Backup loaded" else "Characters added")
    }
    /** Forgets everything. */
    fun erase() { data.profiles.clear(); data.current = -1; data.settings = Settings(); apply(); changed(); stack.clear(); open(Screen.Create(first = true)) }

    // --- updates ---

    /** Asks GitHub for a newer version: when the player asks, or as the game opens if it hasn't for a few hours (GitHub allows 60 requests an hour). */
    fun lookForUpdate(asked: Boolean) {
        val file = platform.updateFile ?: return; if (!asked && (!data.settings.autoUpdate || System.currentTimeMillis() - store.updateCheck < 6 * 3_600_000L)) return
        scope.launch {
            try { val r = Updates.newer(platform.version, file); store.updateCheck = System.currentTimeMillis(); if (r != null) update = r else if (asked) say("You have the latest version") } catch (e: Exception) { if (asked) say("Couldn't reach GitHub") }
        }
    }

    /** Closes the game down. */
    fun close() { room?.close(); flush(); store.close() }
}
