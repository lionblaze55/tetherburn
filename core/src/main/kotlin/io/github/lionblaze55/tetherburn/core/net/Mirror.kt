/*
 * A race in someone else's room. The host says where everyone is 20 times a second, and that is already a
 * moment old when it gets here. Everything you do takes another moment to get there. So a guest's race runs
 * ahead by both: what you see is how things will be when your steering arrives. Your own pod is driven here
 * straight away and everyone else is moved on from where they last were, and both are eased towards what
 * the host says. That way a gap, a bump or a kick is the same for a guest as it is for the host.
 */
package io.github.lionblaze55.tetherburn.core.net

import io.github.lionblaze55.tetherburn.core.data.HALF_WIDTH
import io.github.lionblaze55.tetherburn.core.save.int
import io.github.lionblaze55.tetherburn.core.save.list
import io.github.lionblaze55.tetherburn.core.save.num
import io.github.lionblaze55.tetherburn.core.save.text
import io.github.lionblaze55.tetherburn.core.sim.Event
import io.github.lionblaze55.tetherburn.core.sim.Item
import io.github.lionblaze55.tetherburn.core.sim.Mine
import io.github.lionblaze55.tetherburn.core.sim.Obstacle
import io.github.lionblaze55.tetherburn.core.sim.Power
import io.github.lionblaze55.tetherburn.core.sim.Powers
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceListener
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.STEP
import io.github.lionblaze55.tetherburn.core.sim.Seeker
import io.github.lionblaze55.tetherburn.core.util.clamp
import io.github.lionblaze55.tetherburn.core.util.lerp
import io.github.lionblaze55.tetherburn.core.util.sgn
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class Mirror(private val race: Race, private val listener: RaceListener) {
    /** One snapshot: the host's race time, and a row of numbers for each racer in the order [snapshot] writes them. */
    private class Shot(val t: Double, val rows: List<DoubleArray>)
    private var last: Shot? = null; private var before: Shot? = null
    private val me = race.player!!
    /** What to add to this device's clock for the race time it is when a message sent now arrives. */
    private var clock = Double.NaN
    /** How unsteady the connection is, in seconds. The worse it is, the further ahead we run, so that moves still get there in time. */
    private var shaky = 0.01
    /** The race time my own pod has been run to. */
    private var ranTo = Double.NaN

    /** How my own pod was at race time [t], to hold against what the host says about that time. */
    private class Was(val t: Double, var s: Double, var d: Double, var v: Double, var drive: Double, var burn: Double)
    private val been = ArrayDeque<Was>()
    /** How far off my own pod was, still to be put right. */
    private var off = Was(0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
    /** How many times I've been wrecked, as far as this side has dealt with it. */
    private var wrecks = 0
    /** Where another pod is drawn, less where it should be. It goes away by itself, so nobody jumps when a snapshot comes. */
    private class Slip { var s = 0.0; var d = 0.0; var y = 0.0; var yaw = 0.0 }
    private val slips = List(race.racers.size) { Slip() }

    init { race.listener = RaceListener { e, r, other, item, value -> if (r === me && e in MINE) listener.on(e, r, other, item, value) } }

    /** Takes in a snapshot that arrived at [now], in seconds. [trip] is how long a message takes to get there and back. */
    fun hear(o: JsonObject, now: Double, trip: Double) {
        val rows = o["r"].list.map { r -> r.list.map { it.num ?: 0.0 }.toDoubleArray() }; if (rows.size != race.racers.size || rows.any { it.size < ROW }) return
        val shot = Shot(o["t"].num ?: return, rows); val told = shot.t - now + min(trip, MOST_AHEAD)
        if (clock.isNaN() || abs(told - clock) > 0.25) clock = told else { shaky += (min(abs(told - clock), 0.05) - shaky) * 0.05; clock += (told - clock) * 0.1 }
        val first = last == null; before = last; last = shot
        if (!first) race.racers.forEachIndexed { n, r -> if (r !== me) { val sl = slips[n]; val s = r.s; val d = r.d; val y = r.y; val yaw = r.yaw; sl.s = 0.0; sl.d = 0.0; sl.y = 0.0; sl.yaw = 0.0; follow(r, n); if (abs(s - r.s) < 25 && r.respawn <= 0) { sl.s = s - r.s; sl.d = d - r.d; sl.y = y - r.y; sl.yaw = yaw - r.yaw } } }
        race.racers.forEachIndexed { n, r -> keepUp(r, rows[n]) } // first, so that whoever hears about a finish can already ask for the place
        val v = me.v; val burn = me.burn; o["e"].list.forEach { replay(it, shot.t) }; been.forEach { it.v += me.v - v; it.burn += me.burn - burn } // the host's numbers have this in them already
        check(shot.t, rows[me.id])
        race.powers?.mines?.let { l -> l.clear(); o["m"].list.forEach { m -> l += Mine(m.list.getOrNull(0).num ?: 0.0, m.list.getOrNull(1).num ?: 0.0, null, race.t) } }
        race.powers?.let { p -> val k = o["k"].list; p.seeker = race.racers.getOrNull(k.getOrNull(2).int ?: -1)?.let { prey -> Seeker(k[0].num ?: 0.0, k[1].num ?: 0.0, prey, null).apply { over = k.getOrNull(3).num ?: 0.0 } }; if (p.seeker != null) p.fly(max(0.0, race.t - shot.t)) }
    }

    /** Works out how far off my own pod was at race time [t], when the host had it at [host]. */
    private fun check(t: Double, host: DoubleArray) {
        if (host[14] > 0 || me.respawn > 0) return
        while (been.size > 1 && been[1].t <= t) been.removeFirst()
        val a = been.firstOrNull() ?: return; if (abs(a.t - t) > 0.1) return
        val b = been.getOrElse(1) { a }; val k = if (b === a) 0.0 else clamp((t - a.t) / (b.t - a.t), 0.0, 1.0)
        off = Was(t, host[0] - lerp(a.s, b.s, k), host[1] - lerp(a.d, b.d, k), host[4] - lerp(a.v, b.v, k), host[3] - lerp(a.drive, b.drive, k), if (me.tetherburn <= 0 && !(Flag.TETHERBURN on host[10].toInt())) host[9] - lerp(a.burn, b.burn, k) else 0.0)
        if (abs(off.s) > 35 || abs(off.d) > 14) mend(1.0)
    }
    /** Puts right [k] of what is off, now and in what I remember. */
    private fun mend(k: Double) {
        val s = off.s * k; val d = off.d * k; val v = off.v * k; val drive = off.drive * k; val burn = off.burn * k
        me.s += s; me.d += d; me.v += v; me.drive += drive; me.burn = clamp(me.burn + burn, 0.0, 1.0)
        for (w in been) { w.s += s; w.d += d; w.v += v; w.drive += drive; w.burn += burn }
        off = Was(off.t, off.s - s, off.d - d, off.v - v, off.drive - drive, off.burn - burn)
    }

    /** Something that happened at race time [t] or just before. */
    private fun replay(o: JsonElement, t: Double) {
        val l = o.list; val e = Event.entries.firstOrNull { it.name == l.getOrNull(0).text } ?: return; val r = race.racers.getOrNull(l.getOrNull(1).int ?: -1); if (r === me && e in MINE) return
        if (e == Event.SMASH) (race.track.items.getOrNull(l.getOrNull(3).int ?: -1) as? Obstacle)?.let(race::smash)
        val x = l.getOrNull(4).num ?: 0.0; if (e == Event.USE && x.toInt() == Power.PULSE.ordinal) race.powers?.pulseAt = t + Powers.CHARGE
        if (r === me) race.powers?.let { p -> if (e == Event.USE) p.feel(r, Power.entries[x.toInt()]) else if (e == Event.MINED && x > 0) p.jolt(r) else if (e == Event.STRUCK && x > 0) p.struck(r) else if (e == Event.STALLED && x > 0) p.stall(r, x) }
        listener.on(e, r, race.racers.getOrNull(l.getOrNull(2).int ?: -1), race.track.items.getOrNull(l.getOrNull(3).int ?: -1), x)
    }

    /** The race time that what the player does now is for. */
    val due get() = if (ranTo.isNaN()) race.t else ranTo

    /** Moves everyone [dt] on, to what will be the host's race time when a message sent at [now] gets there. */
    fun frame(dt: Double, now: Double) {
        val shot = last; if (shot == null) { race.t = -3.6; return }
        race.t = now + clock + shaky * 2 + STEP; if (!race.go && race.t >= 0) { race.go = true; listener.on(Event.GO, null, null, null, 0.0) }
        val fade = 1 - min(1.0, dt * 8); race.racers.forEachIndexed { n, r -> keepUp(r, shot.rows[n]); if (r !== me) { slips[n].run { s *= fade; d *= fade; y *= fade; yaw *= fade }; follow(r, n) } }
        drive(shot, dt); race.order.sortBy { it.place }; race.powers?.fly(dt)
    }

    /** Puts [r] where it will be by now, if it goes on as it did in the last snapshot. */
    private fun follow(r: Racer, n: Int) {
        val now = last!!.rows[n]; val then = before?.rows?.get(n) ?: now; val f = now[10].toInt(); val track = race.track; val slip = slips[n]
        r.respawn = now[14]; val on = if (r.respawn > 0 || race.t < 0) 0.0 else clamp(race.t - last!!.t, 0.0, 0.4); val gone = last!!.t - (before?.t ?: 0.0); val steady = before != null && then[14] <= 0 && gone in 0.01..0.3
        val v = now[4]; val gain = if (steady) clamp((v - then[4]) / gone, -60.0, 60.0) else 0.0; r.drive = now[3]; r.v = v + gain * on
        val s = now[0] + (v + gain * on / 2) * cos(r.drive) / max(0.4, 1 - track.bendAt(now[0]) * now[1]) * on; val room = track.halfAt(s) - HALF_WIDTH; val d = clamp(now[1] + v * sin(r.drive) * on, min(now[1], -room), max(now[1], room))
        val road = track.heightAt(s, d); val y = if (now[18] > 0.05 && steady) { val rise = (now[5] - then[5]) / gone - Race.GRAVITY * gone / 2; val to = now[5] + rise * on - Race.GRAVITY * on * on / 2; if (track.gapAt(s) != null) to else max(to, road + 0.8) } else road + now[5] - track.heightAt(now[0], now[1])
        r.s = s + slip.s; r.d = d + slip.d; r.y = y + slip.y; r.yaw = now[2] + slip.yaw; r.slideV = v * sin(r.drive); r.steer = now[6]; r.drift = sgn(now[8]); r.tier = max(0, abs(now[8]).toInt() - 1); r.burn = now[9]; r.air = now[18]
        r.boosting = Flag.BOOSTING on f; r.tetherburn = if (Flag.TETHERBURN on f) 1.0 else 0.0; r.kick = if (Flag.KICK on f) 0.1 else 0.0; r.pad = if (Flag.PAD on f) 0.1 else 0.0; r.shield = if (Flag.SHIELD on f) 0.1 else 0.0
    }

    /** What only the host decides. */
    private fun keepUp(r: Racer, now: DoubleArray) {
        val f = now[10].toInt(); r.hp = now[7]; r.lap = now[11].toInt(); r.place = now[12].toInt(); r.takedowns = now[13].toInt(); r.finishPlace = now[15].toInt(); r.finishTime = now[16]; r.blowups = now[17].toInt(); r.finished = Flag.FINISHED on f; r.gone = Flag.GONE on f
        r.power = Power.entries.getOrNull(now[19].toInt() - 1); r.hook = race.racers.getOrNull(now[20].toInt() - 1)
    }

    private fun drive(shot: Shot, dt: Double) {
        val host = shot.rows[me.id]
        if (host[17] > wrecks) { wrecks = host[17].toInt(); val left = host[14] - (race.t - shot.t); me.respawn = max(STEP, left); me.s = host[0]; me.d = host[1]; me.v = host[4]; me.y = host[5]; been.clear(); off = Was(0.0, 0.0, 0.0, 0.0, 0.0, 0.0) } // and from here on it comes back by itself, just as it does there
        else if (been.isNotEmpty() && shot.t > been.last().t + 0.5) { me.s = host[0]; me.d = host[1]; me.v = host[4]; been.clear() } // we were away for a while
        if (ranTo.isNaN() || ranTo !in race.t - 0.5..race.t + 0.3) { ranTo = race.t; been.clear() }
        val t = race.t; var n = 0; while (ranTo + STEP <= t && n < 8) { race.t = ranTo + STEP; race.stepGuest(me); ranTo += STEP; n++; if (me.respawn <= 0) been.addLast(Was(ranTo, me.s, me.d, me.v, me.drive, me.burn)) }; race.t = t
        while (been.size > 90) been.removeFirst(); if (me.respawn <= 0) mend(min(1.0, dt * 8))
    }

    companion object {
        /** The furthest ahead a guest's race runs, in seconds. With a slower connection than that, guessing does more harm than good. */
        private const val MOST_AHEAD = 0.4
        private const val ROW = 21
        /** What a guest feels at once on their own pod, without waiting for the host. */
        private val MINE = setOf(
            Event.WALL, Event.SCRAPE, Event.BOOST, Event.PAD, Event.LAND, Event.JUMP, Event.NEAR, Event.CELL, Event.CRATE, Event.DRIFT, Event.TIER, Event.KICK, Event.TETHERBURN, Event.TETHERBURN_END, Event.FIX, Event.SMASH, Event.PERFECT, Event.BOX, Event.BOUNCE, Event.LAUNCH, Event.FIELD, Event.SNAP, Event.TOSS, Event.TRICK, Event.TRICKED, Event.FLUB, Event.SLING,
        )
        /** Too small to be worth telling everyone about. */
        private val SMALL = setOf(Event.SCRAPE, Event.CELL, Event.CRATE, Event.NEAR, Event.TIER, Event.DRIFT, Event.TETHERBURN_END, Event.GO, Event.BOX, Event.BOUNCE, Event.FIELD)

        /** An event for the next [snapshot], or null if guests don't need it. */
        fun event(e: Event, r: Racer?, other: Racer?, item: Item?, value: Double): JsonArray? = if (e in SMALL) null else buildJsonArray { add(JsonPrimitive(e.name)); add(JsonPrimitive(r?.id ?: -1)); add(JsonPrimitive(other?.id ?: -1)); add(JsonPrimitive(item?.id ?: -1)); add(JsonPrimitive(value)) }
    }
}
