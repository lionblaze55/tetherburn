/*
 * What you hear, feel and read when something happens in a race, and the hints for new players.
 */
package io.github.lionblaze55.tetherburn.game

import io.github.lionblaze55.tetherburn.core.audio.Effect
import io.github.lionblaze55.tetherburn.core.data.Feature
import io.github.lionblaze55.tetherburn.core.gfx.RaceView
import io.github.lionblaze55.tetherburn.core.gfx.Renderer
import io.github.lionblaze55.tetherburn.core.race.Mode
import io.github.lionblaze55.tetherburn.core.race.RaceSetup
import io.github.lionblaze55.tetherburn.core.sim.Event
import io.github.lionblaze55.tetherburn.core.sim.Field
import io.github.lionblaze55.tetherburn.core.sim.Item
import io.github.lionblaze55.tetherburn.core.sim.Power
import io.github.lionblaze55.tetherburn.core.sim.Powers
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceKind
import io.github.lionblaze55.tetherburn.core.sim.RaceListener
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.Zone
import io.github.lionblaze55.tetherburn.core.util.clamp
import io.github.lionblaze55.tetherburn.core.util.ordinal
import io.github.lionblaze55.tetherburn.core.util.raceTime
import io.github.lionblaze55.tetherburn.platform.Platform
import io.github.lionblaze55.tetherburn.platform.Sound
import io.github.lionblaze55.tetherburn.platform.clock
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min

/** [seen] are the hints this character has had; [onSeen] is told of each new one. */
class Cues(
    private val setup: RaceSetup, private val race: Race, private val view: RaceView, private val renderer: Renderer, sound: Sound, private val platform: Platform, private val vibrate: Boolean, seen: Set<String>, private val onSeen: (String) -> Unit,
) : RaceListener {
    private val practice = setup.lesson?.practice == true
    private val synth = sound.synth; private val me = race.player!!; private val seen = seen.toMutableSet(); private val knockout = race.rules.kind == RaceKind.KNOCKOUT
    var message: Message? = null; private set
    var pops = emptyList<Pop>(); private set
    /** The countdown's number. */
    var count = ""; private set
    private var id = 0; private var messageT = 0.0; private var leaderShown = false; private var cells = 0; private var cellAt = -9.0

    private fun buzz(ms: Int) { if (vibrate) platform.buzz(ms) }
    private fun say(text: String, seconds: Double, big: Boolean = false) { message = Message(++id, text, big); messageT = seconds }

    /** Says something has been finished. */
    fun cheer(text: String) { synth.play(Effect.FINISH); say(text, 3.0, true) }

    /** Puts [text] in the sky over your pod, off the road ahead, [dx] hundredths of the screen to the right, in place of any other there. */
    private fun pop(text: String, colour: Int = CREAM, dx: Double = 0.0, loud: Boolean = false) {
        val at = renderer.project(view.drawn[me.id].at) ?: (0.5 to 0.6); val now = clock(); val x = clamp(at.first * 100 + dx, 8.0, 92.0) / 100
        pops = pops.filter { abs(it.x - x) > 0.25 } + Pop(++id, text, loud, if (loud && colour == CREAM) YELLOW else colour, x.toFloat(), 0.38f, now)
    }

    /** Call every frame. */
    fun update(dt: Double) {
        if (messageT > 0) { messageT -= dt; if (messageT <= 0) message = null }
        if (pops.isNotEmpty()) { val now = clock(); pops = pops.filter { now - it.born < 0.9 } }
        val n = if (race.t < 0) ceil(-race.t).toInt().let { if (it > 3) "" else "$it" } else ""; if (n != count) { count = n; if (n != "") synth.play(Effect.BEEP) }
        slipstream(dt); hints(); chased(dt)
    }

    override fun on(e: Event, r: Racer?, other: Racer?, item: Item?, value: Double) {
        if (e == Event.GO) { synth.play(Effect.GO); say("Go!", 0.7, true); return }
        view.on(e, r, other, item, value); if (r == null) return
        val mine = r === me; val side = if (r.d > 0) 1 else -1
        when {
            e == Event.TAKEDOWN -> if (mine) { synth.play(Effect.TAKEDOWN); buzz(60); say("Takedown! ${other!!.name}", 1.5) } else if (other === me) say("Wrecked by ${r.name}", 1.6)
            e == Event.OUT -> if (mine) { synth.play(Effect.BLOW); say("You are out", 3.0, true) } else { synth.play(Effect.OUT); say("${r.name} is out", 1.3) }
            e == Event.RAM && other === me -> { synth.play(Effect.RAM); jolt(1.0, 0.8, 80); pop("Oof!", CORAL, loud = true) }
            e == Event.BUMP && (mine || other === me) -> { synth.play(Effect.BUMP, value, (if ((if (mine) other!! else r).d > me.d) 1 else -1) * 0.5); jolt(0.2 + 0.25 * value, 0.0, 15 + (value * 25).toInt()) }
            e == Event.USE && other === me -> { synth.play(Effect.HOOK); buzz(70); if (Power.entries[value.toInt()] == Power.SEEKER) say("Seeker on its way! Get a kick as it strikes", 2.4) else say("Harpooned by ${r.name}. Swerve or get a kick!", 1.8) }
            e == Event.USE && !mine && Power.entries[value.toInt()] == Power.PULSE && me.s > r.s && !me.mate(r) && !me.finished -> { pulseT = race.powers!!.pulseAt - race.t; synth.play(Effect.HOOK); buzz(70); say("Ion pulse! Get a kick as it goes off", 1.8) }
            e == Event.STRUCK && other === me && !mine -> { synth.play(Effect.PING); if (value > 0) pop("Got ${r.name}!", YELLOW, loud = true) else pop("${r.name} threw it off") }
            e == Event.UNHOOKED && other === me && value > 0 -> { synth.play(Effect.BUMP); pop("They shook it off") }
            e == Event.MINED && other === me && !mine && value > 0 -> { synth.play(Effect.PING); pop("Mine hit ${r.name}", YELLOW) }
            mine -> mine(e, r, other, side, value)
            else -> {
                val far = abs(me.s - r.s); val heard = when (e) { Event.BLOWUP -> Effect.BLOW; Event.RAM -> Effect.RAM; Event.HIT, Event.MINED -> Effect.HIT; else -> null }
                if (heard != null && far < 70 && !r.gone) synth.playFar(heard, 0.4 * (1 - far / 90), clamp((r.d - me.d) / 14, -0.8, 0.8))
                if (e == Event.FINISH && !leaderShown && r.finishPlace == 1 && !knockout) { leaderShown = true; say("${r.name} finished first", 1.6) }
            }
        }
    }

    private fun jolt(k: Double, hurt: Double, ms: Int) { view.jolt(k); if (hurt > 0) view.hurt = hurt; buzz(ms) }

    private fun mine(e: Event, r: Racer, other: Racer?, side: Int, x: Double) {
        val pan = side * 0.55; val n = x.toInt()
        when (e) {
            Event.WALL -> { synth.play(Effect.WALL, 0.0, pan); jolt(0.8, 0.55, 40); pop("Crunch!", dx = side * 9.0, loud = true) }
            Event.SCRAPE -> if (Math.random() < 0.25) synth.play(Effect.SCRAPE, 0.0, pan)
            Event.HIT -> { synth.play(Effect.HIT, 0.0, pan); jolt(1.2, 1.0, 90); pop("Crack!", loud = true) }
            Event.SMASH -> { synth.play(Effect.SMASH, 0.0, pan); jolt(0.5, 0.0, 30); pop("Smash!", dx = side * -7.0, loud = true) }
            Event.RAM -> { val way = if (other!!.d > r.d) 1 else -1; synth.play(Effect.RAM, 0.0, way * 0.5); jolt(0.8, 0.0, 60); pop("Bam!", dx = way * 9.0, loud = true) }
            Event.BLOWUP -> { synth.play(Effect.BLOW); jolt(1.5, 1.0, 240); pop("Boom!", loud = true) }
            Event.RESPAWN -> synth.play(Effect.PAD)
            Event.BOOST -> synth.play(Effect.BOOST)
            Event.PAD -> { synth.play(Effect.PAD); buzz(15) }
            Event.FIX -> { synth.play(Effect.FIX); pop("Hull +50%", GREEN) }
            Event.CELL -> { cells = if (race.t - cellAt < 1.4) cells + 1 else 0; cellAt = race.t; synth.play(Effect.CELL, cells.toDouble()) }
            Event.CRATE -> { synth.play(Effect.CRATE, 0.0, pan); buzz(12) }
            Event.BOX -> { synth.play(Effect.CRATE, 0.0, pan); synth.play(Effect.PING); buzz(20) }
            Event.USE -> when (Power.entries[n]) {
                Power.CELL -> { synth.play(Effect.PAD); pop("Burn +50%", YELLOW) }; Power.OVERCHARGE -> { synth.play(Effect.KICK, 3.0); buzz(60); pop("Full Burn!", YELLOW, loud = true) }
                Power.PATCH -> { synth.play(Effect.FIX); pop("Hull +35%", GREEN) }; Power.MINE -> synth.play(Effect.DROP); Power.HARPOON -> { synth.play(Effect.HOOK); buzz(40) }
                Power.SEEKER -> { synth.play(Effect.HOOK); pop("Seeker away!", YELLOW) }; Power.PULSE -> { synth.play(Effect.SNAP); buzz(80); pop("Charging...", TEAL) }
            }
            Event.MINED -> if (n > 0) { synth.play(Effect.HIT); synth.play(Effect.SMASH); jolt(1.2, 1.0, 110); pop("Mine!", CORAL, loud = true) } else synth.play(Effect.SMASH)
            Event.STRUCK -> if (n > 0) { synth.play(Effect.HIT); synth.play(Effect.BLOW, 0.5); jolt(1.3, 1.0, 140); pop("Struck!", CORAL, loud = true) } else { synth.play(Effect.KICK, 3.0); synth.play(Effect.PING); buzz(50); pop("Threw it off!", TEAL, loud = true) }
            Event.STALLED -> if (x > 0) { synth.play(Effect.SNAP); synth.play(Effect.COUGH); jolt(0.6, 0.3, 90); pop("Stalled!", CORAL, loud = true) } else { synth.play(Effect.PING); buzz(50); pop("Threw it off!", TEAL, loud = true) }
            Event.UNHOOKED -> if (n > 0) { synth.play(Effect.BUMP); pop("Shaken off!", TEAL) }
            Event.NEAR -> { synth.play(Effect.NEAR, x, side * -0.6); buzz(12); pop(if (n > 1) "Near miss x$n" else "Near miss", if (n > 3) ORANGE else if (n > 1) YELLOW else CREAM, side * -8.0) }
            Event.TIER -> { synth.play(Effect.TIER, x); buzz(10 + n * 6) }
            Event.KICK -> { val timed = x > n; synth.play(Effect.KICK, n.toDouble()); if (timed) synth.play(Effect.PING); buzz(20 + n * 12); pop(if (timed) "Perfect drift!" else listOf("Good drift", "Great drift", "Huge drift!")[n - 1], listOf(TEAL, ORANGE, PINK)[n - 1]) }
            Event.TRICK -> { synth.play(Effect.NEAR, 1.0, x * 0.4); buzz(12) }
            Event.TRICKED -> { val crisp = x > n; synth.play(Effect.KICK, min(3, n).toDouble()); if (crisp) synth.play(Effect.PING); buzz(20 + n * 12); val what = if (n < 4) listOf("trick", "double", "triple")[n - 1] else "$n tricks"; pop(if (crisp) "Perfect $what!" else what.replaceFirstChar { it.uppercase() } + "!", if (crisp) PINK else ORANGE) }
            Event.FLUB -> { synth.play(Effect.BUMP); synth.play(Effect.SCRAPE); jolt(0.6, 0.0, 50); pop("Sloppy landing", CORAL) }
            Event.SLING -> { synth.play(Effect.KICK, 2.0); buzz(30); pop("Slingshot!", TEAL) }
            Event.TETHERBURN -> { synth.play(Effect.TETHERBURN); buzz(160); say("Tetherburn!", 1.1, true) }
            Event.TETHERBURN_END -> synth.play(Effect.TBEND)
            Event.LAND -> { synth.play(Effect.LAND, x); view.jolt(min(0.8, 0.2 + x * 0.35)); if (x > 0.6) pop("%.1f s of air".format(java.util.Locale.US, x)) }
            Event.BOUNCE -> { synth.play(Effect.BOUNCE); buzz(25) }
            Event.LAUNCH -> { synth.play(Effect.LAUNCH); buzz(180); say("Launch!", 1.0, true) }
            Event.TOSS -> { synth.play(Effect.BOUNCE); buzz(50); pop("Whoa!", loud = true) }
            Event.SNAP -> { synth.play(Effect.SNAP); buzz(120); if (n > 0) { synth.play(Effect.PING); pop("Perfect snap!", PINK, loud = true) } else pop("Snap!", loud = true) }
            Event.FIELD -> when (Field.entries[n]) {
                Field.DEEP -> { synth.play(Effect.SPLASH, 0.0, pan); buzz(30); pop("Too deep!", CORAL) }; Field.SURF -> { synth.play(Effect.SPLASH, 0.0, pan); buzz(20); pop("Surf!", TEAL) }
                Field.GAS -> { synth.play(Effect.COUGH, 0.0, pan); buzz(50); pop("Choking!", CORAL) }; Field.FIRE -> { synth.play(Effect.WHOOMP, 0.0, pan); buzz(70); pop("Fwoom!", ORANGE, loud = true) }
                Field.AURORA -> { synth.play(Effect.FLOAT); buzz(20) }; Field.DRAG -> { synth.play(Effect.BUMP); buzz(25) }; Field.HAUL, Field.JET -> { synth.play(Effect.PAD); buzz(15) }; Field.HEAT, Field.NONE -> {}
            }
            Event.SIZZLE -> { synth.play(Effect.SIZZLE, 0.0, pan); jolt(0.35, 0.5, 30); pop("Hot!", ORANGE) }
            Event.PERFECT -> { synth.play(Effect.KICK, 3.0); say("Perfect launch", 1.1); buzz(30) }
            Event.LAP -> if (!practice && (r.lap < race.rules.laps || knockout)) { synth.play(Effect.LAP); val last = r.lap == race.rules.laps - 1 && !knockout; if (last) synth.lift(); say((if (last) "Final lap  " else "Lap ${r.lap + 1}  ") + raceTime(r.lapTimes.lastOrNull() ?: 0.0), 1.8) }
            Event.FINISH -> { synth.play(Effect.FINISH); say(if (setup.mode == Mode.TRIAL) raceTime(r.finishTime) else if (r.finishPlace == 1) "You win!" else "${ordinal(r.finishPlace)} place", 3.0, true) }
            else -> {}
        }
    }

    private var draftT = 0.0; private var draftQuiet = 0.0
    /** Beeps while a seeker or an ion pulse is about to get you, faster the nearer it is. */
    private fun chased(dt: Double) {
        val k = race.powers?.seeker?.takeIf { it.prey === me }; pulseT -= dt; if (k == null && pulseT <= 0) { beepT = 0.0; return }
        beepT -= dt; if (beepT <= 0) { beepT = if (pulseT > 0) 0.11 + 0.13 * pulseT / Powers.CHARGE else if (k!!.over > 0) 0.24 - 0.13 * k.over / Powers.HANG else clamp((me.s - k.s) / 700, 0.28, 0.8); synth.play(Effect.BEEP) }
    }
    private var beepT = 0.0; private var pulseT = 0.0

    /** Says so when you have been in someone's slipstream for a moment, and not again straight away. */
    private fun slipstream(dt: Double) { draftQuiet -= dt; draftT = if (me.drafting && !me.finished) draftT + dt else 0.0; if (draftT > 0.45 && draftQuiet <= 0) { draftQuiet = 5.0; pop("Slipstream", TEAL); synth.play(Effect.NEAR, 1.0) } }

    // --- hints, each shown once, when it first matters ---

    private fun hint(id: String, text: String, seconds: Double = 3.0) { if (messageT > 0 || !seen.add(id)) return; say(text, seconds); platform.post { onSeen(id) } }

    private fun hints() {
        val p = me; val t = race.t; val drift = if (platform.touch) "Drift" else "Drift (Shift)"; val boost = if (platform.touch) "Boost" else "Boost (Space)"
        if (practice) return
        if (t in -1.3..-1.2 && setup.lesson == null) { say("Hit Boost right on Go", 1.1); return }
        if (t < 3 || p.finished || p.respawn > 0) return
        if (p.drift == 0.0 && p.drifts == 0 && abs(race.track.bendAt(p.s + p.v * 0.7)) > 1.0 / 85) hint("drift3", "Bend ahead: steer in and hold $drift, then let go for a kick", 2.8)
        if (p.drifts in 3..20) hint("timed1", "Let go right as the sparks change colour for more", 3.2)
        if (p.sling > 0.5) hint("sling1", "Slipstream: stay a second, then pull out")
        if (p.nears == 1) hint("near3", "Skim past rocks and rivals to fill Burn. Chain them for more")
        if (p.tetherburn in 0.01..1.3) hint("snap1", "Press $boost again right at the end to snap it", 1.6)
        if (p.burn >= Race.FULL && p.tetherburn <= 0) hint("full3", "Burn is full. Press $boost for a Tetherburn") else if (p.burn > 0.5 && !p.boosting) hint("sip3", "Hold $boost to spend Burn, or save it up until it is full")
        p.power?.let { hint("item-$it", "${it.label}: ${it.about.replaceFirstChar(Char::lowercase)}. ${if (platform.touch) "Tap it" else "Press E"}", 2.8) }
        if (race.behind(p) > 0.5) hint("behind1", "Far behind, Burn fills faster. Tuck in behind someone for a slipstream", 3.4)
        if (p.hp < 0.55) hint("hull3", "Go a few seconds without a hit and the hull mends itself")
        ahead(p)?.let { (id, text) -> hint(id, text, 2.6) }
        if (race.rules.fights && race.racers.any { it !== p && !it.out && abs(it.s - p.s) < 9 && abs(it.d - p.d) < 11 }) hint("ram3", "Swerve hard into a rival to ram them", 2.4)
    }

    /** What to do about the next set piece, the first time you meet its kind. */
    private fun ahead(p: Racer): Pair<String, String>? {
        val f = race.track.features.firstOrNull { val ds = race.track.ahead(it.s - it.length / 2, race.track.wrap(p.s)); ds > 60 && ds < 260 } ?: return null
        val text = when (f.type) {
            Feature.JUMP -> "Jump ahead. Tap Drift in the air for a trick"; Feature.BOUNCE -> "Steer in the air to land on the next repulsor"; Feature.LAUNCHER -> "Drive into the rings of the mass driver"; Feature.TIDE -> if (race.track.zones.any { it.kind == Zone.Kind.LAVA }) "Heat off the lava fills Burn, but cooks your hull" else "Surf along the front of the wave. Keep out of the deep"
            Feature.GAS -> "Marsh gas chokes your engines. Boost to set it alight"; Feature.AURORA -> "An aurora lifts you up high. Turn early, there's little to push against"; Feature.MAGLANES -> "Yellow magnets pull you along. Red ones hold you back"; Feature.PRESSES -> "Presses shake before they drop"; Feature.WORMS -> "Go under the middle of the worm, or right round it"
            Feature.GALE -> "Crosswind: steer against it"; Feature.BOLTS -> "Lightning strikes where it glows"; Feature.TWISTERS -> "Twisters throw you up. Air fills Burn"; Feature.JETSTREAM -> "The wind over the river sweeps you along"; Feature.LOOP -> "Loop ahead. Just hold on"; Feature.ONCOMING -> "Trucks on one side are coming at you"; else -> return null
        }
        return "ahead-${f.type.name.lowercase()}" to text
    }

    private companion object { const val CREAM = 0xFFF3DC; const val YELLOW = 0xFFD23F; const val CORAL = 0xFF5D5D; const val ORANGE = 0xFF8F3C; const val TEAL = 0x2FD6C8; const val PINK = 0xFF4D8C; const val GREEN = 0x5DFFA0 }
}
