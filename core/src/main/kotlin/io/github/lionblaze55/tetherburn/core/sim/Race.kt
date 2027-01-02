/*
 * The race itself: 60 steps a second, no drawing. In a room the host runs this for everyone; the
 * others run [stepRacer] for their own pod only ([remote]) and take the rest from the host.
 *
 * Drifts, near misses, air, drafting, cells and wrecks fill Burn (0 to 1). Holding boost spends it.
 * Press boost with it full and it all goes at once: a Tetherburn.
 */
package io.github.lionblaze55.tetherburn.core.sim

import io.github.lionblaze55.tetherburn.core.data.Biome
import io.github.lionblaze55.tetherburn.core.data.Stat
import io.github.lionblaze55.tetherburn.core.util.clamp
import io.github.lionblaze55.tetherburn.core.util.lerp
import io.github.lionblaze55.tetherburn.core.util.sgn
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Seconds in one step. */
const val STEP = 1.0 / 60

/** Things that happen in a race. The value that comes along is in brackets. */
enum class Event {
    GO, /** A perfect launch. */ PERFECT, LAP, FINISH, /** Knocked out. */ OUT, RESPAWN,
    BOOST, TETHERBURN, TETHERBURN_END, DRIFT, /** A drift reached [1 to 3]. */ TIER, /** Let go of a drift of tier [1 to 3, and a half more if it was timed right]. */ KICK,
    /** Began a trick in the air, rolling [-1 or 1]. */ TRICK, /** Landed [how many, and a half more if the first was right off the lip]. */ TRICKED, /** Came down in the middle of one. */ FLUB, /** Out of a slipstream with a kick. */ SLING,
    /** Hit a wall [how hard]. */ WALL, SCRAPE, /** Hit an obstacle. */ HIT, /** Went through one in a Tetherburn. */ SMASH, /** Snapped a Tetherburn [1 if it was at the last moment]. */ SNAP,
    PAD, FIX, CELL, CRATE, /** Near miss [chain so far]. */ NEAR, JUMP, /** [seconds in the air] */ LAND,
    BLOWUP, /** The first racer wrecked the other. */ TAKEDOWN, RAM, /** Two pods bounced off each other [how hard, from 0 to 1]. */ BUMP,
    /** Drove into an item box. */ BOX, /** Used an item [which one, as a [Power]'s number], on the other if it was for them. */ USE,
    /** Off a repulsor, and out of a mass driver. */ BOUNCE, LAUNCH, /** Flew into something [a [Field]'s number]. */ FIELD, /** Picked up by a twister. */ TOSS, /** On lava. */ SIZZLE,
    /** Ran over the other's mine [1, or 0 if it did nothing]. */ MINED, /** Off the other's harpoon [1 if it was shaken off]. */ UNHOOKED,
    /** Caught by the other's seeker [1, or 0 if it was thrown off]. */ STRUCK, /** Caught by the other's ion pulse [for how many seconds, or 0 if it was thrown off]. */ STALLED,
}

fun interface RaceListener { fun on(e: Event, r: Racer?, other: Racer?, item: Item?, value: Double) }

enum class RaceKind { RACE, KNOCKOUT }

/** [assist] from 0 to 1 softens walls and bends for people. [fights] allows wrecking rivals. */
class RaceRules(
    val laps: Int = 3, val kind: RaceKind = RaceKind.RACE, val assist: Double = 0.5, val fights: Boolean = true,
    /** A guest in a room: only the host decides laps, damage and wrecks. */
    val remote: Boolean = false,
    /** Over when the player finishes, or only when every person has. */
    val untilAllFinish: Boolean = false,
    /** Rivals ease off when far ahead and push when far behind. */
    val rubberBand: Boolean = true,
    /** The best few rivals hound the player all race, and the rest keep in touch: see [Race.pace]. */
    val pack: Boolean = false,
    /** Whoever is behind gets help to come back: see [Race.behind]. */
    val comebacks: Boolean = false,
    /** Item boxes on the course (Powers.kt). */
    val items: Boolean = false,
    /** How fast everyone goes: 1 is normal. Gravity goes with it, so every jump is the same arc at any speed. */
    val speed: Double = 1.0,
    /** Timed drift releases, tricks and slingshots. Off only for the version 4 races the tests still run. */
    val finesse: Boolean = true,
)

class Race(val track: Track, val racers: List<Racer>, val rules: RaceRules, private val random: () -> Double = { Math.random() }, var listener: RaceListener = RaceListener { _, _, _, _, _ -> }) {
    val player: Racer? = racers.firstOrNull { it.local } ?: racers.firstOrNull { !it.ai }
    /** Race time in seconds. Negative during the countdown. */
    @JvmField var t = -3.6
    @JvmField var go = false
    @JvmField var over = false
    /** Knockout: when the next racer goes. */
    @JvmField var knockoutAt = 22.0
    /** First place to last. */
    val order = racers.toMutableList()
    /** Who wrecked whom. */
    val wrecks = ArrayList<Pair<Racer, Racer>>()
    /** Null when items are off. */
    val powers = if (rules.items) Powers(this, random) else null
    private val speed = rules.speed
    private var finishers = 0
    private var firstHumanT = -1.0

    init { racers.forEachIndexed { i, r -> r.id = i }; lineUp() }

    /** Puts everyone on the grid, last one first, with the countdown about to start. */
    internal fun lineUp() {
        val n = racers.size; t = -3.6; go = false
        racers.forEachIndexed { i, r ->
            val g = n - 1 - i; r.v = 0.0; r.vy = 0.0; r.yaw = 0.0; r.drive = 0.0; r.air = 0.0; r.kick = 0.0; r.boosting = false; r.launchReady = true
            r.s = -12.0 - g / 2 * 13; r.d = (if (g % 2 == 1) 1 else -1) * track.half[0] * 0.34
            r.y = track.heightAt(r.s, r.d) + 1.6; r.place = i + 1
            r.aiOffset = (i % 3 - 1) * 3.0; r.aiLane = if (i % 2 == 1) 1 else -1
            r.touched = IntArray(track.items.size) { Int.MIN_VALUE }
        }
    }

    internal fun tell(e: Event, r: Racer? = null, value: Double = 0.0, other: Racer? = null, item: Item? = null) = listener.on(e, r, other, item, value)

    fun step(dt: Double = STEP) {
        val before = t; t += dt
        if (before < 0 && t >= 0) {
            go = true; tell(Event.GO)
            for (r in racers) if (if (r.ai) random() < r.skill * 0.45 else r.input.boost && r.launchReady) { r.kick = 1.1; r.v = 18.0 * speed; tell(Event.PERFECT, r) }
        }
        for (r in racers) {
            if (r.ai) think(r, dt) else if (r.finished) { r.input.steer = steerTo(r, track.lineAt(r.s + 45)); r.input.boost = false; r.input.drift = false }
            stepRacer(r, dt)
        }
        collide(); rank(); powers?.fly(dt)
        if (rules.kind == RaceKind.KNOCKOUT) knockout()
        checkEnd()
    }

    private fun checkEnd() {
        if (over) return
        over = when {
            rules.kind == RaceKind.KNOCKOUT -> if (rules.untilAllFinish) racers.all { !it.human || it.out || it.finished || it.gone } else player != null && (player.out || player.finished)
            !rules.untilAllFinish -> player != null && player.finished
            else -> racers.all { !it.human || it.finished || it.gone } || (firstHumanT >= 0 && t - firstHumanT > 40)
        }
    }

    /** Whoever is last when the clock runs out is out. */
    private fun knockout() {
        if (!go || t < knockoutAt) return
        val left = order.filter { !it.out && !it.gone }; if (left.size <= 1) return
        knockoutAt = t + KNOCKOUT_EVERY
        val last = left.last(); last.out = true; last.hook = null; last.finishPlace = left.size; last.finishTime = t; last.respawn = 1e9; last.v = 0.0; tell(Event.OUT, last)
        if (left.size == 2) { val w = left[0]; w.finished = true; w.finishPlace = 1; w.finishTime = t; tell(Event.FINISH, w) }
    }

    private fun rank() {
        // in place, keeping the starting order for ties
        for (i in racers.indices) order[i] = racers[i]
        for (i in 1 until order.size) { val r = order[i]; var j = i - 1; while (j >= 0 && ranks(order[j], r) > 0) { order[j + 1] = order[j]; j-- }; order[j + 1] = r }
        for (i in order.indices) order[i].place = i + 1
    }

    private fun ranks(a: Racer, b: Racer): Int {
        val doneA = a.finished || a.out; val doneB = b.finished || b.out
        if (doneA && doneB) return a.finishPlace - b.finishPlace
        if (rules.kind == RaceKind.KNOCKOUT) { if (a.out != b.out) return if (a.out) 1 else -1; if (a.finished) return -1; if (b.finished) return 1 }
        else { if (doneA) return -1; if (doneB) return 1 }
        if (a.gone != b.gone) return if (a.gone) 1 else -1
        return b.s.compareTo(a.s)
    }

    // --- steering ---
    // Steering sets how fast the pod slides across the road, so letting go always settles it. Bends
    // push outward, and steering or drifting has to beat that push.

    private fun slide(r: Racer, steer: Double): Double {
        val v = r.stats.sideSpeed
        return if (r.drift != 0.0) r.drift * v * 1.5 * (0.3 + 0.7 * clamp(steer * r.drift, -0.45, 1.0)) else steer * v
    }
    private fun push(r: Racer, bend: Double) = bend * r.v * (1 - assist(r)) * (if (r.drift != 0.0) 17 else 24) / r.stats.hold
    private fun assist(r: Racer) = if (r.ai || r.finished) 0.6 else r.help ?: rules.assist

    /** The steering that takes [r] to [target] metres right of the middle. */
    internal fun steerTo(r: Racer, target: Double): Double {
        val want = clamp((target - r.d) * 2.1, -30.0, 30.0) + push(r, track.bendAt(r.s + r.v * 0.12)) - r.shove; val v = r.stats.sideSpeed
        return if (r.drift != 0.0) clamp((want * r.drift / (v * 1.5) - 0.3) / 0.7, -0.45, 1.0) * r.drift else clamp(want / v, -1.0, 1.0)
    }

    /** Works out what a rival does with its hands. */
    fun think(r: Racer, dt: Double = STEP) {
        val w = track.wrap(r.s); r.aiTimer -= dt
        if (r.aiTimer <= 0) {
            r.aiTimer = 0.8 + random() * 1.6; r.aiOffset = (random() - 0.5) * track.half[track.index(r.s)] * 0.7
            r.aiSaving = random() < r.skill * 0.7; r.aiError = (1 - r.skill) * (random() - 0.5) * 6
        }
        val i = track.index(r.s + max(26.0, r.v * 0.5)); val edge = track.half[i] - r.stats.halfWidth - 1
        var target = track.line[i] + r.aiOffset * (1 - min(1.0, abs(track.bend[i].toDouble()) * 70)) + r.aiError
        if (track.zones.isNotEmpty()) target = bestGround(r, w, target, edge)
        // go after someone
        if (rules.finesse) hunt(r, dt)?.let { target = lerp(target, it.d + if (abs(it.s - r.s) < 6) (if (it.d >= r.d) 3 else -3) else 0, 0.8) }
        else if (rules.fights && r.aggro > 0 && go) {
            var best: Racer? = null; var closest = 1e9
            for (o in racers) {
                if (o === r || o.respawn > 0 || o.finished || o.out || o.mate(r)) continue
                val ds = o.s - r.s; if (ds < -6 || ds > 34) continue
                val far = 16 + abs(o.d - r.d); if (far < closest) { closest = far; best = o }
            }
            if (best != null && random() < r.aggro) {
                val ds = best.s - r.s
                target = lerp(target, best.d + if (abs(ds) < 6) (if (best.d >= r.d) 3 else -3) else 0, clamp(r.aggro, 0.0, 1.0) * 0.8)
            }
        }
        // go for cells when nothing else is up
        var cellAt = 0.0; var cellD = 0.0
        track.cellsNear(w, 0, 2) { c -> val ds = track.ahead(c.s, w); if (ds > 8 && ds < r.v * 0.8 && abs(c.d - r.d) < 7 && (cellAt == 0.0 || ds < cellAt)) { cellAt = ds; cellD = c.d } }
        if (cellAt > 0 && r.skill > 0.8) target = lerp(target, cellD, 0.6)
        if (powers != null) { target = powers.steer(r, target); r.input.item = powers.wants(r, dt) }
        // steer round what is on the floor
        var dodgeAt = NONE; var dodgeD = 0.0
        fun avoid(ds: Double, eta: Double, od: Double, size: Double) {
            val gap = size + r.stats.halfWidth + 1.5 + (1 - r.skill) * 1.5; val here = r.d + r.slideV * min(eta, 0.35)
            if (abs(target - od) < gap || (ds < r.v * 0.6 && abs(here - od) < gap)) {
                var side = if ((if (abs(here - od) > 1) here else target) >= od) 1 else -1
                val fin = if (rules.finesse) track.island(w + ds) else null // no way round through the rock of a fork
                if (abs(od + side * gap) > edge + 0.6 || fin != null && abs(od + side * gap - fin.c) < track.islandWidth(fin, w + ds) + r.stats.halfWidth) side = -side
                if (dodgeAt == NONE || ds < dodgeAt) { dodgeAt = ds; dodgeD = od + side * (gap + 0.6) }
            }
        }
        val way = if (track.lively) wayThrough(r, w, target, edge) else null
        if (way != null) target = way else obstacles(w, 0, 4) { o ->
            val ds = track.ahead(o.s, w); val eta = ds / max(30.0, r.v)
            val quiet = o.kind == Obstacle.Kind.GEYSER && o.erupting(t + eta) == 0.0 && o.erupting(t + eta + 0.15) == 0.0
            if (ds >= -1 && ds <= r.v * 1.45 + 16 && !quiet && !(dodgeAt != NONE && ds > dodgeAt + 18)) avoid(ds, eta, o.dAt(t + eta), o.r)
        }
        // mines are small: the better the driver, the sooner it sees one
        powers?.mines?.forEach { m -> val ds = track.ahead(m.s, w); if (ds > 0 && ds < r.v * lerp(0.1, 1.0, clamp((r.skill - 0.75) / 0.25, 0.0, 1.0)) && ds < dodgeAt) avoid(ds, ds / max(30.0, r.v), m.d, Powers.MINE_SIZE) }
        val dodging = dodgeAt != NONE
        if (dodging) target = dodgeD
        // and round other pods, unless it means to hit one
        if (rules.finesse && !r.human) target = roomFor(r, target, edge, dodging)
        // pick a lane at a fork and stay in it
        for (q in track.islands) {
            val ds = track.ahead(q.from, w); val len = q.to - q.from
            if (ds < r.v * 1.6 + 10 && ds > -len) {
                val wide = track.islandWidth(q, q.from + clamp(-ds + r.v * 0.45, len * 0.12, len * 0.9)); val side = if (r.aiLane > 0 && r.skill > 0.84) q.side else -q.side
                val a = q.c + side * wide; val b = side * track.halfAt(q.from + len / 2); val mid = (a + b) / 2
                val room = max(0.0, abs(b - a) / 2 - r.stats.halfWidth - 0.5); target = clamp(target, mid - room, mid + room)
            }
        }
        // line up for a mass driver, and for the next repulsor to bounce on
        for (c in track.launchers) { val ds = track.ahead(c.s, w); if (ds > -4 && ds < 150) target = 0.0 }
        for (c in track.caps) { val ds = track.ahead(c.s, w); if (ds > -c.far * 0.12 && ds < 70) { target = if (c.r > 20) clamp(target, -7.0, 7.0) else c.d; break } }
        r.input.steer = steerTo(r, clamp(target, -edge, edge))
        // drift the bends that need it
        val bend = track.bendAt(r.s + r.v * 0.18); val need = abs(bend) * r.v / speed
        r.input.drift = if (r.drift == 0.0) need > 0.62 && r.v > 45 * speed && r.air == 0.0 && !dodging && r.skill > 0.8 && sgn(r.input.steer) == sgn(bend)
            else !((need < 0.4 && r.tier > 0) || need < 0.15 || dodging || r.tier >= if (r.skill > 0.92) 3 else 2)
        // tricks, the better the driver the more often
        if (rules.finesse && r.air > 0.05 && r.drift == 0.0) r.input.drift = !r.driftHeld && r.trick <= 0 && random() < (r.skill - 0.75) * 0.4 && airLeft(r) > TRICK + 0.12
        r.aiSpeed = pace(r)
        val straight = abs(track.bendAt(r.s + r.v * 0.6)) < 1.0 / 120 && need < 1.1
        r.input.boost = if (rules.finesse && r.tetherburn > 0) snaps(r, dt) else if (r.field == Field.GAS || r.field == Field.FIRE) r.burn > 0.04 else if (r.boosting) r.burn > 0.04 && (straight || r.tetherburn > 0)
            else straight && track.gapAt(r.s + 30) == null && !(rules.finesse && r.burn >= FULL && racers.any { it !== r && it.human && it.s - r.s in -4.0..70.0 && abs(it.d - r.d) < 9 && it.respawn <= 0 }) && (r.burn >= FULL || (r.burn > (if (r.aiSaving) 0.97 else 0.42) && r.skill > 0.75))
    }

    /** The ones who hound the player. */
    private val hounds = racers.filter { it.ai }.sortedByDescending { it.skill }.take(HOUNDS).toSet()
    /** How hard a rival drives, as a share of what its pod can do. It is up to how good they are, easing off well ahead of the player and pushing behind. */
    private fun pace(r: Racer): Double {
        val p = player; val sharp = r.skill >= 0.93; val own = lerp(0.72, 1.01, clamp((r.skill - 0.7) / 0.3, 0.0, 1.0)) + (if (rules.pack) max(0.0, r.skill - 1) * 0.5 else 0.0)
        if (!rules.rubberBand || p == null || p.finished || p.out) return own
        val lead = r.s - p.s; val low = if (sharp) 0.9 else 0.84
        if (!rules.pack || lead > 0) return own * clamp(1 - lead / (if (sharp) 2400 else 1500), low, 1.07)
        // the better they are the less help they need, and a lead you still have near the end is yours to keep
        val left = clamp((rules.laps * track.length - p.s) / (HOME * track.length * rules.laps), 0.0, 1.0)
        return own * (1 + left * min(-lead / 400, clamp(0.2 - (r.skill - 0.8) * 0.5, 0.1, 0.2) * (if (r in hounds) 1.0 else 0.6)))
    }

    /** Whether a rival in a Tetherburn cuts it now: at the last moment if they are good, or sooner next to someone they are after. */
    private fun snaps(r: Racer, dt: Double): Boolean {
        val p = r.prey; if (p != null && abs(p.s - r.s) < 9 && abs(p.d - r.d) < 10) return random() < dt * 1.5
        return r.tetherburn < SNAP && random() < dt * (r.skill - 0.78) * 18
    }

    /**
     * Who [r] is out to ram, if anyone. The keen ones pick on whoever is just ahead for a few seconds and then leave off
     * for a while. Nobody has two after them at once, or is gone for while still [Racer.shaken].
     */
    private fun hunt(r: Racer, dt: Double): Racer? {
        if (!rules.fights || r.aggro <= 0 || !go) return null
        fun fair(o: Racer) = o !== r && o.respawn <= 0 && !o.finished && !o.out && !o.gone && !o.mate(r) && o.shaken <= 0 && o.shield <= 0 && o.s - r.s in -6.0..34.0
        r.calm -= dt; r.huntT -= dt; r.prey?.let { if (r.huntT > 0 && fair(it)) return it; r.prey = null; r.calm = lerp(16.0, 5.0, r.aggro) * (if (rules.pack) 2.2 else 1.0) * (0.7 + 0.6 * random()) }
        if (r.calm > 0 || t < 5) return null
        r.prey = racers.filter { o -> fair(o) && racers.none { it !== r && it.prey === o } }.minByOrNull { abs(it.s - r.s) + abs(it.d - r.d) }; r.huntT = 2.0 + 2 * r.aggro; return r.prey
    }

    /** How far apart [r] likes to pass [o], middle to middle. People get more room, since they might do anything. */
    private fun berth(r: Racer, o: Racer) = (r.stats.halfWidth + o.stats.halfWidth) * 0.92 + (if (o.human) 3.2 else 0.7)

    /** [target], moved so that [r] goes round a pod it is catching and doesn't lean on one beside it. Stuck behind, it waits. */
    private fun roomFor(r: Racer, target: Double, edge: Double, dodging: Boolean): Double {
        var to = target; var ahead: Racer? = null; var near = 1e9
        for (o in racers) {
            if (o === r || o === r.prey || o.respawn > 0 || o.gone || o.out) continue
            val ds = o.s - r.s; val gap = berth(r, o); val side = if (r.d >= o.d) 1 else -1
            if (abs(ds) < 9) { if ((to - o.d) * side < gap) to = o.d + side * gap }
            else if (ds > 0 && ds < near && ds < 14 + (r.v - o.v) * 2.0 && abs(to - o.d) < gap && abs(r.d - o.d) < gap + 4) { ahead = o; near = ds }
        }
        val o = ahead ?: return if (abs(to) > edge) clamp(to, -edge, edge) else to
        val gap = berth(r, o); var side = if (r.d >= o.d) 1 else -1
        if (abs(o.d + side * gap) > edge || racers.any { it !== r && it !== o && abs(it.s - r.s) < 12 && abs(it.d - (o.d + side * gap)) < gap }) side = -side
        if (abs(o.d + side * gap) <= edge && !dodging) return o.d + side * gap
        if (near < 16) r.v = min(r.v, o.v + near * 0.25); return to
    }

    /** The clearest way between things that move, or null if there are none ahead. Tries places across the road and picks the one with least in the way. */
    private fun wayThrough(r: Racer, w: Double, target: Double, edge: Double): Double? {
        val see = r.v * (0.6 + r.skill) + 20; val near = ArrayList<Obstacle>(); var moving = false
        obstacles(w, 1, 5) { o -> val ds = track.ahead(o.sAt(t), w); if (ds > -o.len - 3 && ds < see * (if (o.along < 0) 1.35 else 1.0)) { near += o; if (o.kind > Obstacle.Kind.GEYSER) moving = true } }
        if (!moving) return null
        var best = target; var least = 1e9
        for (q in -6..6) {
            val d = if (q == 0) target else q / 6.0 * edge; var cost = abs(d - target) * 0.12 + abs(d - r.d) * 0.22
            for (o in near) {
                val ds = track.ahead(o.sAt(t), w); val eta = max(0.0, ds - o.len) / max(if (o.along == 0.0) 30.0 else 6.0, r.v - o.along); val out = eta + 2 * o.len / max(20.0, r.v - o.along)
                if (o.along > 0 && eta > 2.2 || o.timed && !(o.solid(t + eta - 0.08) || o.solid(t + (eta + out) / 2) || o.solid(t + out + 0.12))) continue
                val gap = o.r + r.stats.halfWidth + 1.0 + (1 - r.skill) * 4; 
                // where it would have got to by then
                val far = REACH * speed * max(0.0, eta - 0.12); val here = r.d + r.slideV * min(eta, 0.2); val at = here + clamp(d - here, -far, far)
                val off = min(abs(at - o.dAt(t + eta)), abs(at - o.dAt(t + out)))
                if (off < gap) cost += (8 + 26 * (1 - off / gap)) * (1.25 - min(1.0, max(0.0, ds) / see))
            }
            if (cost < least) { least = cost; best = d }
        }
        return best
    }

    /** Where to fly when it isn't the same all over: clear of lava, deep water and gas they can't light, and with anything that pulls the right way. */
    private fun bestGround(r: Racer, w: Double, target: Double, edge: Double): Double {
        val s = w + max(20.0, r.v * 0.55); val at = t + 0.55; var here = false
        fun worth(d: Double): Double { var x = 0.0; for (z in track.zones) if (z.from - 25 < s && z.to > s - r.v * 0.3 && z.kind != Zone.Kind.WIND && z.kind != Zone.Kind.AURORA) { here = true; x += min(worth(z.field(d, at, z.middle, false), r), if (z.tidal) worth(z.field(d, at + 0.5, z.middle, false), r) else 99.0) }; return x }
        var best = target; var most = worth(target) + 4; if (!here) return target
        for (q in -4..4) { val d = q / 4.0 * edge; val v = worth(d) - abs(d - target) * 0.25 - abs(d - r.d) * 0.3; if (v > most) { most = v; best = d } }
        return best
    }
    private fun worth(f: Field, r: Racer) = when (f) { Field.HEAT -> -60.0; Field.DEEP -> -26.0; Field.GAS -> if (r.burn > 0.3) 12 * r.skill else -24.0; else -> f.carry * 0.7 * r.skill }

    // --- one racer, one step ---

    /**
     * How far [r] is behind the leader, from 0 to 1 at about six seconds. The further back, the faster Burn fills, the
     * further and harder a slipstream pulls, and the quicker you are back from a wreck. Everyone in a room gets it;
     * racing alone it is only for the player, because rivals have [RaceRules.rubberBand].
     */
    fun behind(r: Racer): Double {
        if (!rules.comebacks || !go || r.finished || r.ai && rules.rubberBand) return 0.0
        var lead = r.s; for (o in racers) if (!o.gone && !o.out && o.s > lead) lead = o.s
        return clamp((lead - r.s - 40) / (BEHIND * speed), 0.0, 1.0)
    }

    internal fun gain(r: Racer, x: Double) {
        if (r.tetherburn > 0) { if (rules.finesse) feed(r, x * FEED) } else if (!r.finished) r.burn = min(1.0, r.burn + x * r.stats.burnGain * (1 + BURN_BACK * behind(r)))
    }
    /** Keeps a Tetherburn going for [seconds] more, though never longer than a full one, and only so much in all. */
    private fun feed(r: Racer, seconds: Double) { val x = min(seconds, min(FED_MOST - r.fed, r.tetherburnFull - r.tetherburn)); if (x > 0) { r.fed += x; r.tetherburn += x } }

    /**
     * Cuts the tether. What is left of a Tetherburn goes off as a blast that throws rivals aside, and flings [r] on. Right
     * at the end there is hardly any blast left in it, but the fling is the best there is.
     */
    private fun snap(r: Racer) {
        val left = r.tetherburn / r.tetherburnFull; val timed = r.tetherburn < SNAP
        r.tetherburn = 0.0; r.burn = 0.0; r.boosting = false; r.outAt = -9.0; kick(r, if (timed) 1.7 else 0.6 + 1.3 * left, 0.3)
        if (rules.fights && !rules.remote) for (o in racers) {
            val ds = o.s - r.s; val dd = o.d - r.d
            if (o === r || o.mate(r) || o.gone || o.out || o.finished || o.respawn > 0 || o.shield > 0 || o.tetherburn > 0 || abs(ds) > BLAST || abs(dd) > BLAST || abs(o.y - r.y) > 8 || spared(r, o)) continue
            val k = if (r.ai && o.human) 0.5 else 1.0
            o.v *= 1 - 0.3 * k; o.drive += (if (dd >= 0) 1 else -1) * 0.3 * k; endDrift(o, false); hurt(o, (0.12 + 0.4 * left) * k * o.stats.armorMul, r); tell(Event.RAM, r, other = o)
        }
        tell(Event.SNAP, r, if (timed) 1.0 else 0.0)
    }
    private fun link(r: Racer) { r.chain++; r.chainT = 3.2; r.maxChain = max(r.maxChain, r.chain) }

    fun stepRacer(r: Racer, dt: Double = STEP) {
        val st = r.stats; val hands = r.input
        if (r.gone || r.out) return
        if (r.respawn > 0) { r.respawn -= dt; if (r.respawn <= 0) comeBack(r); return }
        if (!go) {
            // boosting before the last moment of the countdown spoils the launch
            if (hands.boost && r.human && t < -0.3) r.launchReady = false else if (!hands.boost) r.launchReady = true
            settle(r, dt, 0.0); return
        }
        val bend = track.bendAt(r.s); val pressed = hands.boost && !r.held; r.held = hands.boost
        r.shield = max(0.0, r.shield - dt); r.hitT = max(0.0, r.hitT - dt); r.ramT = max(0.0, r.ramT - dt); r.wallT = max(0.0, r.wallT - dt); r.safeT += dt; r.shaken = max(0.0, r.shaken - dt)
        if (r.chainT > 0) { r.chainT -= dt; if (r.chainT <= 0) r.chain = 0 }

        val back = behind(r)

        // --- boost and Tetherburn ---
        if (pressed && r.burn >= FULL && !r.finished && r.tetherburn <= 0) {
            r.tetherburn = TETHERBURN_TIME * (0.85 + st[Stat.BOOST] * 0.003); r.tetherburnFull = r.tetherburn; r.fed = 0.0; r.litAt = t; r.stall = 0.0; r.tetherburns++; tell(Event.TETHERBURN, r)
        } else if (rules.finesse && pressed && (r.tetherburn > 0 && t - r.litAt > 0.5 || t - r.outAt < GRACE)) snap(r)
        if (r.tetherburn > 0) {
            r.tetherburn -= dt; r.burn = max(0.0, r.tetherburn / r.tetherburnFull) * 0.98; r.boosting = true
            if (r.tetherburn <= 0) { r.burn = 0.0; r.boosting = false; r.outAt = t; tell(Event.TETHERBURN_END, r) }
        } else {
            val want = hands.boost && r.stall <= 0 && r.burn > 0 && !r.finished && (r.boosting || pressed || r.burn > 0.08)
            if (want && !r.boosting) tell(Event.BOOST, r)
            r.boosting = want
            r.burn = if (want) max(0.0, r.burn - st.burnRate * dt) else max(r.burn, min(0.6, r.burn + 0.012 * (1 + 1.5 * back) * dt))
        }

        feel(r, dt)

        // --- speed ---
        var top = st.top * speed * (0.86 + 0.14 * r.hp) * (if (r.ai) r.aiSpeed else 1.0)
        if (r.tetherburn > 0) top *= 1.5 + st.boostGain * 0.5 else if (r.boosting) top *= 1.18 + st.boostGain
        if (r.kick > 0) { r.kick -= dt; top *= 1 + r.kickBy } else r.kickBy = 0.2
        if (r.pad > 0) { r.pad -= dt; top *= 1.24 }
        val reach = 44 + 56 * back
        r.drafting = racers.any { it !== r && it.respawn <= 0 && !it.gone && !it.out && it.s - r.s > 5 && it.s - r.s < reach && abs(it.d - r.d) < 4.5 }
        if (r.drafting) { top *= 1.05 + 0.05 * back; gain(r, 0.05 * dt) }
        top *= 1 + 0.012 * back
        if (powers != null) { if (r.hook != null) top *= 1.3; if (powers.hookedBy(r) != null) top *= 0.88; if (r.stall > 0) { r.stall -= dt; if (r.tetherburn <= 0) top *= 0.68 } }
        if (r.field.choke > 0) top *= 1 - r.field.choke * (if (r.tetherburn > 0) 0.0 else if (r.boosting || r.pad > 0) 0.4 else 1.0)
        if (r.finished) top = st.top * speed * 0.7
        if (rules.finesse) slingshot(r, reach, dt)
        val pull = st.accel * speed * (if (r.tetherburn > 0) 3.0 else if (r.boosting || r.kick > 0 || r.pad > 0) 2.1 else if (r.hook != null) 1.8 else 1.0)
        if (r.v < top) r.v += pull * min(1.0, 1.25 - r.v / top) * dt else r.v -= (r.v - top) * (0.95 + r.field.choke * 4) * dt

        // --- steering and drifting ---
        r.steer += (clamp(hands.steer, -1.2, 1.2) - r.steer) * min(1.0, dt * 13)
        val ds = r.v * cos(r.drive) / max(0.4, 1 - bend * r.d); val grounded = r.air < 0.12
        if (r.drift == 0.0 && hands.drift && grounded && abs(hands.steer) > 0.22 && r.v > 34 * speed && !r.finished) { r.drift = sgn(hands.steer); r.charge = 0.0; r.tier = 0; tell(Event.DRIFT, r) }
        if (r.drift != 0.0 && !hands.drift && hands.tier > r.tier && r.charge > DRIFT_AT[r.tier] * 0.9) { r.tier++; r.tierT = 0.0 } // a guest saw the next colour a moment before it came up here
        if (r.drift != 0.0 && (!hands.drift || r.v < 26 * speed || r.finished)) endDrift(r, true)
        if (hands.drift && r.drift == 0.0 && !r.finished && r.v > 28 * speed) r.v -= st.brake * dt * 0.8 // without steering it is just the brake
        if (rules.finesse) trick(r, dt)
        if (r.drift != 0.0) {
            // sparks need a bend to build in: weaving down a straight hardly makes any
            val bite = if (rules.finesse) clamp(0.35 + bend * r.drift * r.v / speed, 0.35, 1.0) else 1.0; r.tierT += dt
            r.charge += dt * bite * (0.7 + 0.5 * max(0.0, r.steer * r.drift)) * (if (grounded) 1.0 else 0.3)
            val tier = DRIFT_AT.count { r.charge > it }; if (tier > r.tier) { r.tier = tier; r.tierT = 0.0; tell(Event.TIER, r, tier.toDouble()) }
            r.v -= r.v * 0.03 * dt
        } else r.v -= r.v * min(0.16, abs(bend) * r.v * max(0.0, r.steer * sgn(bend)) * 0.09) * dt // hard cornering without a drift scrubs speed
        val heading = asin(clamp((slide(r, r.steer) - push(r, bend)) / max(30.0, r.v), -0.6, 0.6))
        r.drive += (heading - r.drive) * min(1.0, dt * (if (r.drift != 0.0) 6.2 else 7.2) * (if (rules.finesse) 1.0 else GRIP.getValue(track.biome)) * r.field.grip * (if (grounded) 1.0 else 0.5))
        if (assist(r) > 0 && !r.ai && !r.finished) cushion(r, dt)
        val lean = if (r.drift != 0.0) r.drift * (0.34 + 0.2 * r.steer * r.drift) else clamp(r.steer * 0.2, -0.22, 0.22)
        r.yaw += (r.drive + lean - r.yaw) * min(1.0, dt * (if (r.drift != 0.0) 7 else 11))
        if (r.fly > 0) { r.v = r.flyV; r.fly -= r.v * dt; r.s += r.v * dt } else r.s += (ds + r.field.carry * speed) * dt
        val dd = r.v * sin(r.drive); r.d += (dd + r.shove) * dt; r.slideV = dd; if (track.caps.isNotEmpty() || track.launchers.isNotEmpty()) leap(r)

        walls(r); floor(r); powers?.step(r, dt)
        if (r.safeT > 3.2 && r.hp < 1) r.hp = min(1.0, r.hp + st.repairRate * dt)
        settle(r, dt, ds)
        if (!rules.remote) countLap(r)
        if (!(r.s + r.d + r.v + r.drive + r.y).isFinite()) { r.d = 0.0; r.yaw = 0.0; r.drive = 0.0; r.v = 40.0; r.y = track.at(r.s, 0.0, 2.0).y }
    }

    /** What [r] is flying through and what that does to it, apart from the parts that [Field] has as numbers. */
    private fun feel(r: Racer, dt: Double) {
        r.shove = 0.0; val low = r.air < 0.12; val steep = track.steep(r.s); if (steep != 0.0 && low) r.shove -= steep * r.d * 26
        if (track.zones.isEmpty()) return
        if (r.fly <= 0) { val w = track.wrap(r.s); for (z in track.zones) if (z.kind == Zone.Kind.WIND && w >= z.from && w <= z.to) r.shove += z.push * z.gust(t) }
        val f = if (low) track.fieldAt(r.s, r.d, t, r.boosting) else Field.NONE
        if (f != r.field) { r.field = f; if (f != Field.NONE) tell(Event.FIELD, r, f.ordinal.toDouble()) }
        r.lift += (f.lift - r.lift) * dt * (if (f.lift > r.lift) 6.0 else 2.5)
        if (f == Field.FIRE) kick(r, 0.45, 0.25)
        if (f == Field.HEAT) { gain(r, 0.35 * dt); if (t - r.burnedAt > 0.45) { r.burnedAt = t; hurt(r, 0.11 * r.stats.armorMul); tell(Event.SIZZLE, r) } }
    }

    /** Off a repulsor, or out of a mass driver. Either way the arc is worked out to come down in the right place at any speed. */
    private fun leap(r: Racer) {
        val w = track.wrap(r.s); val g = GRAVITY * speed * speed; val h = r.y - track.heightAt(r.s, r.d)
        for (c in track.caps) {
            val x = track.ahead(c.s, w); if (r.fly > 6 || abs(x) > (if (c.r > 20) 6.0 else c.r + 7) || abs(r.d - c.d) > c.r + 1.8 || h > (if (c.r > 20) 9.0 else 1.8) || h < -5) continue
            r.v = max(r.v, 52 * speed); r.fly = c.far + x; r.flyV = r.v; val time = r.fly / r.v; r.vy = (track.heightAt(c.s + c.far, c.next) - track.heightAt(r.s, r.d)) / time + g * time / 2; r.y = max(r.y, track.heightAt(r.s, r.d) + 1.7); r.air = 0.01; r.kick = max(r.kick, 0.25); gain(r, 0.03); tell(Event.BOUNCE, r); return
        }
        // people get a little help towards the next one
        if (!r.ai && r.air > 0.1) for (c in track.caps) { val x = track.ahead(c.s, w); if (x > 0 && x < HOP) { r.d += clamp(c.d - r.d, -1.0, 1.0) * assist(r) * 7 * STEP; break } }
        for (c in track.launchers) {
            val x = track.ahead(c.s, w); if (r.fly > 0 || x > 0 || x < -8 || h > 11) continue
            val far = c.to - c.s + x; r.flyV = max(r.v, r.stats.top * speed * 1.35); r.fly = far; val time = far / r.flyV
            r.vy = (track.heightAt(c.to, 0.0) - track.heightAt(c.s, 0.0)) / time + g * time / 2; r.air = 0.01; endDrift(r, true); link(r); tell(Event.LAUNCH, r)
        }
    }

    private fun countLap(r: Racer) {
        val n = floor(r.s / track.length).toInt(); if (n <= r.lap) return
        val time = t - r.lapStart; r.lapTimes += time; r.bestLap = min(r.bestLap, time); r.lapStart = t; r.lap = n; tell(Event.LAP, r)
        if (rules.kind != RaceKind.KNOCKOUT && n >= rules.laps && !r.finished) {
            r.finished = true; r.finishTime = t; r.finishPlace = ++finishers; if (r.human && firstHumanT < 0) firstHumanT = t
            tell(Event.FINISH, r)
        }
    }

    /** Back on the road after a wreck, past any gap and to the wide side of a fork. */
    private fun comeBack(r: Racer) {
        var s = r.s - 6; val gap = track.gapAt(s) ?: track.gapAt(s + 20)
        if (gap != null) s = r.s + track.ahead(gap.to + 8, track.wrap(r.s))
        val q = track.island(s); r.s = s; r.d = if (q != null) q.c - q.side * (track.islandWidth(q, s) + 7) else track.lineAt(s) * 0.3
        r.yaw = 0.0; r.drive = 0.0; r.v = r.stats.top * speed * (0.55 + 0.3 * behind(r)); r.hp = 0.6; r.kick = 0.5; r.drift = 0.0; r.shield = 1.6; r.air = 0.0; r.vy = 0.0; r.fly = 0.0; r.lift = 0.0
        // a guest's own pod was never wrecked here, only told to wait, so whatever it was in the middle of ends now
        if (rules.finesse) { r.charge = 0.0; r.tier = 0; r.trick = 0.0; r.tricks = 0; r.crisp = false; r.sling = 0.0; r.boosting = false; r.tetherburn = 0.0; r.chain = 0; r.pad = 0.0; r.kickBy = 0.2 }
        r.y = track.heightAt(r.s, r.d) + 2; tell(Event.RESPAWN, r)
    }

    internal fun endDrift(r: Racer, reward: Boolean) {
        val tier = r.tier; r.drift = 0.0; r.charge = 0.0; r.tier = 0
        if (!reward || tier == 0) return
        val timed = rules.finesse && if (r.ai) random() < (r.skill - 0.8) * 3 else r.tierT < TIMED; val more = if (timed) 1.4 else 1.0
        kick(r, (if (rules.finesse) DRIFT_KICK else OLD_KICK)[tier - 1] * more, if (rules.finesse) DRIFT_BY[tier - 1] else 0.2); gain(r, (if (rules.finesse) DRIFT_BURN else OLD_BURN)[tier - 1] * more); r.drifts++; if (timed) r.timed++; link(r); tell(Event.KICK, r, tier + (if (timed) 0.5 else 0.0))
    }

    /** Makes [r] go [by] faster for [seconds]. The better of two counts. */
    private fun kick(r: Racer, seconds: Double, by: Double) { r.kickBy = if (r.kick > 0) max(r.kickBy, by) else by; r.kick = max(r.kick, seconds) }

    /** Pulling out from behind someone after a second in their slipstream flings [r] past. [reach] is how far back one works. */
    private fun slingshot(r: Racer, reach: Double, dt: Double) {
        if (r.drafting) { r.sling = min(SLING, r.sling + dt); return }
        if (r.sling >= SLING && racers.any { it !== r && it.respawn <= 0 && !it.gone && !it.out && it.s - r.s > -2 && it.s - r.s < reach && abs(it.d - r.d) < 16 }) { kick(r, 1.0, 0.25); gain(r, 0.04); link(r); r.sling = 0.0; tell(Event.SLING, r) }
        r.sling = if (r.sling >= SLING) 0.0 else max(0.0, r.sling - dt * 2)
    }

    /** Seconds until [r] comes down. */
    fun airLeft(r: Racer): Double {
        val g = GRAVITY * speed * speed; var time = 0.0
        while (time < 4) { time += 0.05; if (r.y + r.vy * time - g * time * time / 2 < track.heightAt(r.s + r.v * time, r.d) + 1.3) return time - 0.025 }
        return time
    }

    /** Pressing Drift off the ground starts a trick, if there's time for most of one. Landing it is in [touchDown]. */
    private fun trick(r: Racer, dt: Double) {
        val tap = r.input.drift && !r.driftHeld; r.driftHeld = r.input.drift
        if (r.trick > 0) { r.trick -= dt; if (r.trick <= 0) { r.trick = 0.0; r.tricks++ } }
        if (tap && r.air > 0 && r.trick <= 0 && !r.finished && airLeft(r) > TRICK * 0.8) {
            if (r.tricks == 0) r.crisp = r.air < 0.25
            r.trick = TRICK; tell(Event.TRICK, r, if (r.steer < -0.15 || r.steer < 0.15 && r.tricks % 2 == 1) -1.0 else 1.0)
        }
    }

    private fun touchDown(r: Racer) {
        val n = r.tricks + (if (r.trick in 1e-9..0.08) 1 else 0); val flub = r.trick > 0.08; val crisp = r.crisp; r.trick = 0.0; r.tricks = 0; r.crisp = false
        if (flub) { r.v *= 0.88; r.chain = 0; tell(Event.FLUB, r) }
        else if (n > 0) { kick(r, min(2.0, 0.5 + 0.3 * n + (if (crisp) 0.3 else 0.0)), 0.25); gain(r, 0.04 * n + (if (crisp) 0.05 else 0.0)); r.landed += n; link(r); tell(Event.TRICKED, r, n + (if (crisp) 0.5 else 0.0)) }
    }

    /** Assist for people: ease off the wall, and lean away from a rock dead ahead. */
    private fun cushion(r: Racer, dt: Double) {
        val st = r.stats; val assist = assist(r); val side = sgn(r.d); val room = track.halfAt(r.s) - st.halfWidth - abs(r.d)
        if (room < 4.5 && r.drive * side > 0) r.drive *= 1 - min(1.0, dt * assist * 22 * (1 - room / 4.5))
        if (r.drift != 0.0) return
        var nudge = 0.0; val w = track.wrap(r.s)
        obstacles(w, 0, 2) { o ->
            val ds = track.ahead(o.sAt(t), w); val eta = ds / max(1.0, r.v - o.along)
            if (ds >= 4 && ds <= (r.v - o.along) * 0.62 && o.kind != Obstacle.Kind.TWISTER && !(o.timed && o.erupting(t + eta) == 0.0)) {
                val x = r.d + r.v * sin(r.drive) * eta - o.dAt(t + eta); val gap = o.r + st.halfWidth * 0.62 + 0.7
                if (abs(x) < gap) nudge = (if (x >= 0) 1 else -1) * (1 - abs(x) / gap * 0.5)
            }
        }
        if (nudge != 0.0) r.drive += nudge * assist * (if (nudge * r.steer < -0.4) 0.35 else 1.0) * dt * 1.5
    }

    private fun walls(r: Racer) {
        val st = r.stats; val limit = track.halfAt(r.s) - st.halfWidth; var side = 0.0; var to = 0.0
        if (abs(r.d) > limit && !(track.open && track.turning(r.s) == null && !track.inTunnel(r.s))) { side = sgn(r.d); to = side * limit }
        val q = track.island(r.s)
        if (q != null) {
            val wide = track.islandWidth(q, r.s); val gap = wide + st.halfWidth * 0.9; val x = r.d - q.c
            if (wide > 0.4 && abs(x) < gap) { val s2 = if (x >= 0) 1.0 else -1.0; side = -s2; to = q.c + s2 * gap }
        }
        if (side == 0.0) return
        val force = max(0.0, r.v * sin(r.drive) * side); r.d = to; r.drive = -r.drive * 0.25 - side * 0.02
        if (r.drift != 0.0 && r.drift == side) endDrift(r, false)
        r.v *= 1 - min(0.3, force / 150)
        if (force > 15 && r.wallT <= 0) {
            r.wallT = 0.4; if (r.tetherburn <= 0) { hurt(r, min(0.3, (force - 9) * 0.0075) * st.armorMul); r.chain = 0 }
            tell(Event.WALL, r, force)
        } else if (force > 0.6 && r.wallT <= 0) { r.v -= r.v * 0.0025; tell(Event.SCRAPE, r, force) }
    }

    /** True the first time this lap that [r] touches [o]. */
    internal fun fresh(r: Racer, o: Item) = r.touched[o.id] != lapNow(r)
    private fun touch(r: Racer, o: Item) { r.touched[o.id] = lapNow(r) }
    private fun lapNow(r: Racer) = floor(r.s / track.length).toInt() + 1

    /** Everything standing or lying on the course. */
    private fun floor(r: Racer) {
        val w = track.wrap(r.s); val st = r.stats; val low = r.y - track.heightAt(r.s, r.d) < 5
        obstacles(w, 1, 1) { o -> meet(r, o, track.ahead(o.sAt(t), w), low) }
        track.padsNear(w) { p ->
            if (abs(track.ahead(p.s, w)) < 5 && abs(p.d - r.d) < p.w + 1.2 && fresh(r, p) && r.air < 0.2) {
                touch(r, p)
                if (p.boost) { r.pad = 1.0; r.v = max(r.v, st.top * speed * 0.95); tell(Event.PAD, r) } else { r.hp = min(1.0, r.hp + 0.5); tell(Event.FIX, r) }
            }
        }
        val h = r.y - track.heightAt(r.s, r.d)
        track.cellsNear(w, 0, 0) { c ->
            if (abs(track.ahead(c.s, w)) < 3.4 && abs(c.d - r.d) < st.halfWidth + 1.5 && abs(c.h - h) < 4.2 && fresh(r, c)) { touch(r, c); gain(r, 0.045); tell(Event.CELL, r, item = c) }
        }
        track.cratesNear(w) { c ->
            if (abs(track.ahead(c.s, w)) < 2.6 && abs(c.d - r.d) < st.halfWidth + 1.1 && h < 4 && fresh(r, c)) { touch(r, c); gain(r, 0.03); tell(Event.CRATE, r, item = c) }
        }
        if (powers != null && h < 5) for (b in track.boxes) if (abs(track.ahead(b.s, w)) < 3 && abs(b.d - r.d) < st.halfWidth + 1.9 && fresh(r, b)) { touch(r, b); powers.open(r, b) }
    }

    /** When each thing that broke did, and when it is back, by its id. */
    private val broke = DoubleArray(track.items.size) { -NONE }
    private val mended = DoubleArray(track.items.size) { -NONE }
    /** Breaks [o] for everyone, if it is something that breaks. */
    internal fun smash(o: Obstacle) { if (rules.finesse && o.breaks) { broke[o.id] = t; mended[o.id] = if (o.along != 0.0) o.nextRound(t) else t + MEND } }
    /** How much of [o] is there: 1 is all of it, 0 none, and in between it is growing back. */
    fun whole(o: Obstacle) = if (o.along != 0.0) (if (t < mended[o.id]) 0.0 else 1.0) else clamp(1 + (t - mended[o.id]) / 1.5, 0.0, 1.0)
    /** Seconds since [o] broke. */
    fun brokenFor(o: Obstacle) = t - broke[o.id]
    /** The obstacles near [s] that are there. */
    private inline fun obstacles(s: Double, back: Int, ahead: Int, crossinline visit: (Obstacle) -> Unit) = track.obstaclesNear(s, back, ahead) { if (whole(it) >= 1) visit(it) }

    /** [r] is [ds] metres short of [o]: hit it, smash it, or shave past it. */
    private fun meet(r: Racer, o: Obstacle, ds: Double, low: Boolean) {
        val st = r.stats; val x = r.d - o.dAt(t); val reach = o.r + st.halfWidth * (if (r.ai) 0.8 else 0.6); val geyser = o.kind == Obstacle.Kind.GEYSER
        if (abs(ds) < o.len + 1.6 && abs(x) < reach && (low || o.h > 12)) {
            if (!o.solid(t)) return
            if (o.kind == Obstacle.Kind.TWISTER) { if (r.hitT <= 0 && r.air < 0.3) { r.hitT = 1.2; touch(r, o); r.vy = 24.0 * speed; r.air = 0.01; r.drive += (if (x >= 0) 0.2 else -0.2); tell(Event.TOSS, r, item = o) }; return }
            if (r.tetherburn > 0 || r.shield > 0) {
                if (r.tetherburn > 0 && fresh(r, o)) { touch(r, o); r.tetherburn = min(r.tetherburnFull, r.tetherburn + 0.12); smash(o); tell(Event.SMASH, r, item = o) }
                return
            }
            if (r.hitT > 0) return
            r.hitT = 0.7; touch(r, o)
            if (geyser) { hurt(r, 0.16 * st.armorMul); r.vy = 16.0 * speed; r.air = 0.01; r.v *= 0.86; tell(Event.HIT, r, item = o); return }
            if (o.kind == Obstacle.Kind.BOLT) { hurt(r, 0.18 * st.armorMul); r.v *= 0.7; r.chain = 0; tell(Event.HIT, r, item = o); return }
            val side = if (x >= 0) 1 else -1; val square = abs(x) < reach * 0.55
            r.v *= if (square) 0.42 else 0.68; r.d += side * 1.2; r.drive = side * 0.24; r.chain = 0; endDrift(r, false)
            hurt(r, (if (square) 0.34 else 0.18) * st.armorMul); tell(Event.HIT, r, item = o)
        } else if (ds < -o.len && ds > -o.len - 8 && fresh(r, o) && r.v > 45 * speed) {
            touch(r, o); if (abs(x) < reach + NEAR && (!o.timed || o.erupting(t) > 0.2)) nearMiss(r)
        }
    }

    private fun nearMiss(r: Racer) { link(r); r.nears++; gain(r, 0.045 + 0.012 * min(6, r.chain - 1)); tell(Event.NEAR, r, r.chain.toDouble()) }

    /** Ride the surface, leave it when it drops away, and fall if there is no floor. */
    private fun settle(r: Racer, dt: Double, ds: Double) {
        val surface = track.heightAt(r.s, r.d) + 1.05 + 0.55 * r.ride + r.lift - clamp(r.stall, 0.0, 0.5) + 0.05 * sin(t * 6 + r.id); val off = track.open && abs(r.d) > track.halfAt(r.s) + 0.4 && track.turning(r.s) == null; val gap = track.gapAt(r.s) != null || off; val climb = track.ty[track.index(r.s)] * ds
        r.vy -= GRAVITY * speed * speed * dt; r.y += r.vy * dt
        if (gap && r.y < surface - 9) { if (!rules.remote) { r.hp = 0.0; wreck(r) }; return }
        val stuck = r.air < 0.3 && r.vy <= climb + 1 && r.y < surface + 4 && track.steep(r.s) != 0.0
        if (!gap && (r.y <= surface || stuck)) {
            if (r.air > 0.38) { gain(r, min(0.2, 0.1 * r.air + 0.04)); r.airTotal += r.air; tell(Event.LAND, r, r.air); if (r.air > 0.6) link(r) }
            if (r.trick > 0 || r.tricks > 0) touchDown(r)
            r.y = surface; if (r.vy < climb) r.vy = climb; r.air = 0.0
        } else { if (r.air == 0.0 && r.y - surface > 0.5) tell(Event.JUMP, r); r.air += dt }
    }

    // --- damage ---

    internal fun hurt(r: Racer, amount: Double, by: Racer? = null) {
        if (rules.remote || r.respawn > 0 || r.shield > 0 || r.tetherburn > 0 || r.finished || r.out) return
        r.damageTaken += amount; r.safeT = 0.0; if (by != null) { r.attacker = by; r.attackedAt = t }
        r.hp -= amount; if (r.hp <= 0) wreck(r)
    }

    private fun wreck(r: Racer) {
        if (r.respawn > 0) return
        r.hp = 0.0; r.hook = null; r.stall = 0.0; r.respawn = 1.7 - 0.6 * behind(r); r.blowups++; r.boosting = false; r.tetherburn = 0.0; r.v = 0.0; r.drift = 0.0; r.kick = 0.0; r.chain = 0; r.trick = 0.0; r.tricks = 0; r.sling = 0.0; r.burn = max(0.15 + 0.35 * behind(r), r.burn * 0.6); tell(Event.BLOWUP, r)
        val by = r.attacker; if (by != null && t - r.attackedAt < 3.5) { by.takedowns++; gain(by, 0.35); link(by); wrecks += by to r; tell(Event.TAKEDOWN, by, other = r) }
    }

    private fun collide() { for (i in racers.indices) for (j in i + 1 until racers.size) touch(racers[i], racers[j]) }

    /** Whether [y] has only just been hit, so that [x], a rival, can't hurt them yet. If not, this is that hit. People can hit each other all they like. */
    private fun spared(x: Racer, y: Racer): Boolean { if (!rules.finesse || !x.ai || !y.human) return false; if (y.shaken > 0) return true; y.shaken = if (x.aggro >= VILLAIN) SHAKEN / 2 else SHAKEN; return false }

    /** Whether [x] is a rival that only got in the way of [y], and never meant to ram them. */
    private fun stray(x: Racer, y: Racer) = rules.finesse && x.ai && y.human && x.prey !== y

    /**
     * How much of a knock [a] takes and not [b], which is [fair] by their weight. A rival who drifts into somebody holding
     * their line bounces off and leaves them on it, unless it meant to ram them.
     */
    private fun give(a: Racer, b: Racer, side: Double, fair: Double): Double {
        if (!rules.finesse || a.human == b.human) return fair
        val p = if (a.human) a else b; val q = if (a.human) b else a; val way = if (a.human) side else -side
        return if (q.prey === p || -p.slideV * way > q.slideV * way + 1) fair else if (a.human) 0.08 else 0.92
    }

    /** One step of [r] and whoever it runs into, for a guest's own pod. The host does the same, and has the last word. */
    fun stepGuest(r: Racer) {
        stepRacer(r); if (r.respawn > 0) return
        for (o in racers) if (o !== r) { o.ramT = max(0.0, o.ramT - STEP); if (o.id < r.id) touch(o, r) else touch(r, o) }
    }

    private fun touch(a: Racer, b: Racer) {
        if (a.respawn > 0 || a.gone || a.out || b.respawn > 0 || b.gone || b.out) return
        val ds = a.s - b.s; if (abs(ds) > 7 || abs(a.y - b.y) > 5) return
        val dd = a.d - b.d; val reach = (a.stats.halfWidth + b.stats.halfWidth) * 0.92; val side = if (dd >= 0) 1.0 else -1.0
        if (abs(dd) < reach) {
            // push them apart, the lighter one further
            val ma = a.stats.mass * (if (a.tetherburn > 0) 4 else 1); val mb = b.stats.mass * (if (b.tetherburn > 0) 4 else 1)
            val shareA = give(a, b, side, mb / (ma + mb)); val shareB = 1 - shareA; val overlap = reach - abs(dd); a.d += overlap * shareA * side; b.d -= overlap * shareB * side
            val closing = (b.slideV - a.slideV) * side; val rel = abs(a.v - b.v)
            val fights = rules.fights && go && !a.mate(b)
            if ((a.tetherburn > 0) != (b.tetherburn > 0) && fights) {
                val x = if (a.tetherburn > 0) a else b; val y = if (x === a) b else a
                if (stray(x, y)) bounce(a, b, side, max(0.0, closing), shareA) else if (x.ramT <= 0 && !spared(x, y)) { x.ramT = 0.4; val soft = rules.finesse && x.ai && y.human; hurt(y, (if (soft) 0.4 else 0.75) * y.stats.armorMul, x); y.drive += (if (y === a) side else -side) * (if (soft) 0.2 else 0.35); tell(Event.RAM, x, other = y) }
                return
            }
            a.drive += side * 0.035 * shareA * 2; b.drive -= side * 0.035 * shareB * 2
            // nobody can push through the one in front, but brushing past someone costs no speed, and a rival who cuts in gets shoved along
            val front = if (ds > 0) a else b; val back = if (ds > 0) b else a
            if (rules.finesse && back.human && !front.human && (if (front === a) shareA else shareB) > 0.9) front.v = max(front.v, back.v)
            else if (!rules.finesse || abs(dd) < reach * 0.6) back.v = min(back.v, front.v + 3)
            if (closing > RAM_SPEED && fights) {
                val x = if (-a.slideV * side >= b.slideV * side) a else b; val y = if (x === a) b else a
                if (rules.finesse && x.ai && x.prey !== y) bounce(a, b, side, closing, shareA) else if (x.ramT <= 0 && !spared(x, y)) { x.ramT = 0.4; ram(x, y, closing, if (x === a) -side else side) }
            } else if (rules.finesse) bounce(a, b, side, max(0.0, closing), shareA) else if (rel > 5 && t - a.bumpedAt > 0.5) { a.bumpedAt = t; tell(Event.BUMP, a, other = b) }
        } else if (abs(dd) < reach + 2.6 && abs(ds) < 3 && abs(a.v - b.v) > 7) {
            val x = if (a.v > b.v) a else b; val y = if (x === a) b else a
            if (x.passedAt < t - 3 || x.passed !== y) { x.passedAt = t; x.passed = y; nearMiss(x) }
        }
    }

    /** [a] and [b] spring apart, harder the faster they came together, and the lighter one further. [side] is which way [a] goes. */
    private fun bounce(a: Racer, b: Racer, side: Double, closing: Double, shareA: Double) {
        if (min(t - a.bumpedAt, t - b.bumpedAt) < 0.3) return
        a.bumpedAt = t; b.bumpedAt = t; val k = (13 + closing * 1.4) * (if (track.caps.any { track.ahead(it.s, track.wrap(a.s)) in -20.0..90.0 }) 0.25 else 1.0) // gently where there's a gap to fall in
        a.drive += side * k * 2 * shareA / max(40.0, a.v); b.drive -= side * k * 2 * (1 - shareA) / max(40.0, b.v); tell(Event.BUMP, a, clamp(closing / RAM_SPEED, 0.0, 1.0), b)
    }

    /** [x] slams into [y] at [closing] metres a second, pushing it towards [dir]. */
    private fun ram(x: Racer, y: Racer, closing: Double, dir: Double) {
        val weight = sqrt(x.stats.mass / y.stats.mass)
        val damage = min(0.42, (closing - RAM_SPEED + 4) * 0.0135 * (x.stats.slamPower / 0.15) * weight * y.stats.armorMul) * (if (x.ai) (if (y.ai) 0.4 else 0.7) else 1.0)
        hurt(y, damage, x); y.d += dir * min(2.4, closing * 0.09) * weight; y.drive += dir * clamp(closing * 0.016, 0.0, 0.36) * clamp(weight, 0.6, 1.5)
        x.drive -= dir * 0.05; y.v *= 0.94; y.drift = 0.0; if (x.stats.shock) y.burn = max(0.0, y.burn - 0.25)
        gain(x, 0.06); tell(Event.RAM, x, other = y)
    }

    companion object {
        const val GRAVITY = 46.0
        /** Burn this high counts as full. */
        const val FULL = 0.995
        const val KNOCKOUT_EVERY = 13.0
        /** Sideways speed that turns a bump into a ram, and how close a near miss is. */
        private const val RAM_SPEED = 9.0
        /** Seconds rivals leave someone alone after hitting them. The story's villains, who are at least this keen, come back in half the time. */
        private const val SHAKEN = 5.0
        private const val VILLAIN = 0.9
        private const val NEAR = 3.4
        /** Seconds of Tetherburn for what would have filled the bar, and the most that can add. */
        private const val FEED = 1.4
        private const val FED_MOST = 1.8
        /** Seconds left of a Tetherburn when snapping it counts as the last moment, and how many metres the blast reaches. */
        const val SNAP = 0.45
        /** Seconds after it has burned out that are still in time, since a press in a room takes a moment to arrive. */
        private const val GRACE = 0.12
        private const val BLAST = 15.0
        private const val TETHERBURN_TIME = 3.4
        private const val NONE = 1e9
        /** Seconds until something smashed is back. */
        private const val MEND = 30.0
        /** How many rivals hound the player, and in what last part of a race they can no longer make up as much. */
        private const val HOUNDS = 3
        private const val HOME = 0.4
        /** Metres behind the leader that counts as all the way back, and how much more Burn that is worth. */
        private const val BEHIND = 480.0
        private const val BURN_BACK = 0.6
        /** Metres a second rivals count on being able to move across. */
        private const val REACH = 17.0
        /** Seconds of drift for each tier, and the seconds of speed and the Burn it pays. */
        private val DRIFT_AT = doubleArrayOf(0.45, 1.05, 1.8)
        private val DRIFT_KICK = doubleArrayOf(0.35, 0.9, 1.7)
        private val DRIFT_BURN = doubleArrayOf(0.05, 0.14, 0.3)
        private val DRIFT_BY = doubleArrayOf(0.18, 0.24, 0.32)
        private val OLD_KICK = doubleArrayOf(0.45, 0.8, 1.25)
        private val OLD_BURN = doubleArrayOf(0.07, 0.14, 0.24)
        /** Seconds after a change of colour that still count as letting go right on it. */
        private const val TIMED = 0.22
        /** Seconds a trick takes, and seconds in a slipstream before it can fling you. */
        const val TRICK = 0.5
        private const val SLING = 1.0
        /** How well steering bit in version 4, when that depended on the place. */
        private val GRIP = mapOf(
            Biome.DESERT to 0.95, Biome.SALT to 1.0, Biome.VOLCANO to 0.95, Biome.ICE to 0.78, Biome.JUNGLE to 0.95, Biome.CITY to 1.05,
            Biome.SWAMP to 0.9, Biome.SKY to 1.0, Biome.CRYSTAL to 0.92, Biome.ASH to 0.88, Biome.SCRAP to 0.97, Biome.MESA to 1.0,
            Biome.ARENA to 1.05, Biome.COAST to 0.95, Biome.MAPLE to 0.95, Biome.FACTORY to 1.0, Biome.PEAK to 0.88, Biome.NIGHT to 0.92, Biome.CANYON to 1.0, Biome.FORGE to 0.97, Biome.BLIZZARD to 0.82, Biome.SUNSET to 1.05, Biome.REEF to 0.95, Biome.SPACE to 1.0,
        )
    }
}
