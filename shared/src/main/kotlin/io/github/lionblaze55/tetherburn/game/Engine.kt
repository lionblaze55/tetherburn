/*
 * The loop that runs and draws the game. It lives on the thread that draws (the window calls [frame]
 * for every frame) and owns the race, the renderer and the HUD's numbers.
 *
 * The UI thread never touches those. It sends commands with [post], sets [stage] and [settings], and
 * reads [hud]. When a race is over the loop hands it back through [onFinish].
 */
package io.github.lionblaze55.tetherburn.game

import io.github.lionblaze55.tetherburn.core.audio.Effect
import io.github.lionblaze55.tetherburn.core.gfx.Exhibit
import io.github.lionblaze55.tetherburn.core.gfx.Gl
import io.github.lionblaze55.tetherburn.core.gfx.Paddock
import io.github.lionblaze55.tetherburn.core.gfx.RaceView
import io.github.lionblaze55.tetherburn.core.gfx.Renderer
import io.github.lionblaze55.tetherburn.core.gfx.ViewOptions
import io.github.lionblaze55.tetherburn.core.input.Hands
import io.github.lionblaze55.tetherburn.core.net.Mirror
import io.github.lionblaze55.tetherburn.core.net.snapshot
import io.github.lionblaze55.tetherburn.core.race.Entry
import io.github.lionblaze55.tetherburn.core.race.Mode
import io.github.lionblaze55.tetherburn.core.race.RaceSetup
import io.github.lionblaze55.tetherburn.core.race.Recorder
import io.github.lionblaze55.tetherburn.core.race.School
import io.github.lionblaze55.tetherburn.core.save.Ghost
import io.github.lionblaze55.tetherburn.core.save.Settings
import io.github.lionblaze55.tetherburn.core.save.Steering
import io.github.lionblaze55.tetherburn.core.sim.Input
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceListener
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.STEP
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.clamp
import io.github.lionblaze55.tetherburn.platform.Platform
import io.github.lionblaze55.tetherburn.platform.Sound
import io.github.lionblaze55.tetherburn.platform.clock
import io.github.lionblaze55.tetherburn.session.Room
import kotlinx.serialization.json.JsonElement
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.max
import kotlin.math.min

/** What to show behind a menu, moved [shift] and [shiftY] half screens aside to make room for it. */
class Stage(val what: Exhibit, val shift: Double = 0.53, val shiftY: Double = 0.0)

/** Everything needed to start: the race, who is driving ([me], unless everyone is in the setup), and what they remember. */
class Start(val setup: RaceSetup, val me: Entry?, val room: Room?, val ghost: Ghost?, val seen: Set<String>)

class Engine(private val platform: Platform, private val sound: Sound, private val hands: Hands) {
    private val commands = ConcurrentLinkedQueue<Engine.() -> Unit>()
    /** Runs [f] on the game's thread at the start of the next frame. */
    fun post(f: Engine.() -> Unit) { commands += f }

    @Volatile var settings = Settings()
    /** What is behind the menus, or null when a menu covers everything. */
    @Volatile var stage: Stage? = null
    @Volatile var hud = HudFrame(); private set

    // --- called on the UI thread ---
    /** A race is loaded and running. */
    var onReady: () -> Unit = {}
    /** A race is over. The path is what a time trial recorded. */
    var onFinish: (Race, IntArray) -> Unit = { _, _ -> }
    var onSeen: (String) -> Unit = {}
    /** The phone never said which way it leans, so tilt steering can't work. */
    var onNoTilt: () -> Unit = {}

    // --- the screen ---
    private var renderer: Renderer? = null; private var paddock: Paddock? = null
    private var w = 2; private var h = 2; private var density = 1.0
    /** How sharp the picture is. It drops in a race the device can't keep up with. */
    private var sharpness = 1.0
    private var last = 0.0; private var frames = 0; private var framesT = 0.0

    /** Starts drawing through [gl]. After losing the screen this is called again, and everything on the GPU is made again. */
    fun start(gl: Gl) { val r = Renderer(gl); renderer = r; paddock = Paddock(r); last = 0.0; running?.let { r.loadWorld(it.race.track, settings.quality); it.show(r) } }
    /** The size to draw, in pixels, and how many of them make one of the menus' units. */
    fun resize(width: Int, height: Int, density: Float) { w = width; h = height; this.density = density.toDouble() }
    /** Turns what is behind the menu by a drag of [dx], [dy], or lets it drift again, from [angle] if given. */
    fun turn(dx: Double, dy: Double) = post { paddock?.turn(dx, dy) }
    fun drift(angle: Double? = null) = post { paddock?.drift(angle) }

    // --- the race ---
    private inner class Running(val start: Start, val race: Race) {
        val setup = start.setup; val me = race.player!!; val map = TrackMap(race.track); val recorder = if (setup.mode == Mode.TRIAL) Recorder() else null
        val ghost = start.ghost?.let { Racer("Ghost", me.build, me.pilot, ai = true).apply { id = 99 } }
        lateinit var view: RaceView; lateinit var cues: Cues
        val mirror = if (race.rules.remote) Mirror(race) { e, r, other, item, value -> cues.on(e, r, other, item, value) } else null
        val school = setup.lesson?.let { School(it, race) }; private var praised = false; private var asked = false; private var cheered = false
        /** What has happened since the last snapshot. */
        val news = ArrayList<JsonElement>()
        var behind = 0.0; var steps = 0; var sentAt = 0.0; var sent = emptyList<Boolean>(); var overT = 0.0; var hudT = 0.0

        fun show(r: Renderer) {
            val s = settings; view = RaceView(r, race, ViewOptions(s.quality, s.farCamera, s.shake, s.streaks)); ghost?.let { view.addGhost(it) }
            cues = Cues(setup, race, view, r, sound, platform, s.vibration, start.seen) { onSeen(it) }
            if (mirror == null) race.listener = RaceListener { e, r2, other, item, value -> if (start.room != null) Mirror.event(e, r2, other, item, value)?.let { news.add(it) }; cues.on(e, r2, other, item, value); school?.on(e, r2, other, value) }
            view.update(0.016)
        }
        /** Marks each step done, and each time it's your turn. */
        fun listen(s: School) {
            if (s.passed && !praised) { sound.synth.play(Effect.KICK, 2.0); sound.synth.play(Effect.PING) }; praised = s.passed
            if (s.stopped && !asked) sound.synth.play(Effect.BEEP); asked = s.stopped; if (s.done && !cheered && s.lesson.practice) { cheered = true; cues.cheer("Lesson done!") }
        }
    }
    @Volatile private var running: Running? = null
    /** The race has been won and lost, and the results are on their way. */
    val over get() = running?.race?.over == true
    private var loading: Start? = null; private var loadIn = 0
    var paused = false
    /** The game drives the player's pod too, for tests and pictures (pc/.../Script.kt). */
    @Volatile var driveItself = false

    /** Loads a race and starts it. A couple of frames pass first, so the loading screen gets drawn. */
    fun load(s: Start) { stop(); loading = s; loadIn = 3 }

    private fun begin(s: Start, r: Renderer) {
        val setup = s.setup; val track = Track(setup.course, setup.reverse); r.loadWorld(track, settings.quality)
        val racers = setup.entries?.map { it.racer(it.netId == s.room?.myId) } ?: (setup.grid().map { it.racer(even = setup.even) } + s.me!!.racer(local = true, even = setup.even))
        val rules = setup.rules(settings.help, remote = s.room?.hosting == false)
        val run = Running(s, Race(track, racers, rules)); running = run; run.show(r)
        paused = false; sharpness = settings.sharpness; frames = 0; framesT = 0.0; hud = hudOf(setup, run.race, run.map); hands.letGo()
        sound.synth.startEngine(run.me.build); sound.synth.play(track); s.room?.loaded(); platform.post { onReady() }
    }

    /** Ends whatever race is on and frees its world. */
    fun stop() { loading = null; if (running == null) return; running = null; paused = false; sound.synth.stopEngine(); sound.synth.play(null); renderer?.freeWorld() }

    /** Someone left the room: the game drives their pod from here on. */
    fun leaves(netId: String) { val r = running?.race?.racers?.firstOrNull { it.netId == netId } ?: return; r.ai = true; r.human = false; r.skill = 0.9; r.name += " (left)" }

    /** Runs the game up to now and draws a frame into framebuffer [target] (0 is the screen). */
    fun frame(target: Int = 0) {
        val now = clock(); val real = if (last == 0.0) 1 / 60.0 else now - last; last = now; val dt = min(0.1, real)
        while (true) { val c = commands.poll() ?: break; c(this) }
        val r = renderer ?: return
        loading?.let { if (--loadIn <= 0) { loading = null; begin(it, r); last = clock() } }
        val run = running; val s = min(density, MOST_DENSE) / density * (if (run != null) sharpness else settings.sharpness)
        val iw = max(2, (w * s).toInt()); val ih = max(2, (h * s).toInt()); if (iw != r.width || ih != r.height) r.resize(iw, ih)
        if (run != null) { if (!paused) play(run, dt, now); running?.view?.draw(target, 0, 0, w, h); keepUp(run, real) }
        else { val on = stage; if (on != null) paddock!!.draw(on.what, dt, on.shift, on.shiftY, settings.quality > 0, target, 0, 0, w, h) else { r.gl.bindFramebuffer(Gl.FRAMEBUFFER, target); r.gl.clearColor(0.145f, 0.09f, 0.247f, 1f); r.gl.clear(Gl.COLOR_BUFFER_BIT) } }
    }

    private val read = Input()
    private fun take(me: Racer) { if (!me.finished) { me.input.steer = read.steer; me.input.boost = read.boost; me.input.drift = read.drift; me.input.item = read.item } }

    /** Flight school: shows how the step is done or stops, and goes on to the next step. */
    fun showMe() { running?.school?.let { it.show(!it.showing) } }
    fun skipStep() { running?.school?.skip() }

    private fun play(run: Running, dt: Double, now: Double) {
        val race = run.race; val me = run.me; val room = run.start.room
        hands.read(dt, settings, read); take(me); val school = run.school
        if (run.mirror != null) follow(run, run.mirror, room!!, dt, now) else {
            run.behind += dt * (school?.pace() ?: 1.0); var n = 0
            while (run.behind >= STEP && n < 6) {
                run.behind -= STEP; n++; if (school != null) { if (driveItself) school.auto(read); val goes = school.drive(read); take(me); if (!goes) continue } else if (driveItself) autopilot(race, me)
                if (room != null) host(run, room); race.step(); school?.tick(); if (room != null && ++run.steps % 3 == 0) { room.broadcast(snapshot(race, run.news)); run.news.clear() }
            }
            if (n == 6) run.behind = 0.0
        }
        run.recorder?.watch(race, me); run.ghost?.let { Recorder.replay(run.start.ghost!!, it, race.t, race.track) }
        school?.let(run::listen); run.view.update(if (school?.stopped == true) 1e-4 else dt * (school?.pace() ?: 1.0)); run.cues.update(dt); listen(race, me)
        run.hudT -= dt; val c = run.cues; val h = hud
        if (run.hudT <= 0 || c.message !== h.message || c.pops !== h.pops || c.count != h.count) { run.hudT = if (school != null) 0.03 else 0.07; hud = hudOf(run.setup, race, run.map, school).copy(message = c.message, pops = c.pops, count = c.count) }
        if (settings.steering == Steering.TILT && race.t in 2.0..2.5 && now - hands.leanAt / 1e9 > 2.5) platform.post { onNoTilt() }
        if (race.over) { run.overT += dt; if (run.overT > if (school != null) 2.0 else 3.2) { val path = run.recorder?.path() ?: IntArray(0); stop(); platform.post { onFinish(race, path) } } }
    }

    private fun autopilot(race: Race, me: Racer) { val item = me.input.item; me.ai = true; me.skill = 0.97; race.think(me); if (item) me.input.item = true; me.skill = 1.0; me.ai = false }

    /** Before a step on the host: wait for everyone to load, and drive the guests' pods with what they sent. */
    private fun host(run: Running, room: Room) {
        if (room.waiting()) run.race.t = -3.6
        for (r in run.race.racers) if (!r.ai) room.reins(r.netId ?: continue)?.take(run.race.t, r.input)
    }

    private fun follow(run: Running, m: Mirror, room: Room, dt: Double, now: Double) {
        while (true) { val (o, at) = room.snapshots.poll() ?: break; m.hear(o, at, room.trip) }
        if (driveItself) autopilot(run.race, run.me)
        // 30 times a second, and a button at once
        val i = run.me.input; val buttons = listOf(i.boost, i.drift, i.item); if (now - run.sentAt > 1 / 30.0 || buttons != run.sent) { run.sentAt = now; run.sent = buttons; room.sendHands(i, m.due, run.me.tier) }; m.frame(dt, now)
    }

    /** Keeps the engine and the music in step with the race. */
    private fun listen(race: Race, p: Racer) {
        val surge = p.boosting || p.pad > 0 || p.kick > 0; sound.synth.engine(if (p.respawn > 0 || p.out) 0.0 else clamp(p.v / (p.stats.top * 1.25), 0.0, 1.0), surge, p.drift != 0.0, p.tetherburn > 0)
        sound.synth.intensity(when {
            p.finished || p.out -> 0.35; race.t < 0 -> 0.3; p.tetherburn > 0 -> 1.0
            else -> min(0.9, 0.5 + (if (p.boosting) 0.2 else 0.0) + (if (p.place <= 2) 0.12 else 0.0) + (if (p.lap >= race.rules.laps - 1) 0.15 else 0.0))
        })
    }

    /** Draws a softer picture, and then no shadows, when frames come too slowly. */
    private fun keepUp(run: Running, real: Double) {
        if (run.race.t < 1 || paused || driveItself) return
        frames++; framesT += real; if (framesT < 3) return
        val fps = frames / framesT; frames = 0; framesT = 0.0; if (fps < 40) { if (sharpness > 0.5) sharpness = max(0.5, sharpness * 0.8) else run.view.shadows = false }
    }

    private companion object { /** Drawing finer than this many pixels to a unit can't be told apart on a phone. */ const val MOST_DENSE = 1.6 }
}
