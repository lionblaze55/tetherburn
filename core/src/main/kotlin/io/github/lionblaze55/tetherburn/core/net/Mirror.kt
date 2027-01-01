/*
 * A race in someone else's room. The host says where everyone is 20 times a second. The others are
 * shown a moment in the past, moving smoothly between two of those. Your own pod runs here straight
 * away, so steering feels immediate, and is eased towards where the host has it.
 */
package io.github.lionblaze55.tetherburn.core.net

import io.github.lionblaze55.tetherburn.core.save.int
import io.github.lionblaze55.tetherburn.core.save.list
import io.github.lionblaze55.tetherburn.core.save.num
import io.github.lionblaze55.tetherburn.core.save.text
import io.github.lionblaze55.tetherburn.core.sim.Event
import io.github.lionblaze55.tetherburn.core.sim.Item
import io.github.lionblaze55.tetherburn.core.sim.Mine
import io.github.lionblaze55.tetherburn.core.sim.Obstacle
import io.github.lionblaze55.tetherburn.core.sim.Power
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
import kotlin.math.max
import kotlin.math.min

class Mirror(private val race: Race, private val listener: RaceListener) {
    /** One snapshot, and when it came. Each row is one racer's numbers, in the order [snapshot] writes them. */
    private class Shot(val t: Double, val at: Double, val rows: List<DoubleArray>)
    private val shots = ArrayList<Shot>()
    private val me = race.player!!
    /** The race time my own pod has been run to. */
    private var ranTo = Double.NaN

    init { race.listener = RaceListener { e, r, other, item, value -> if (r === me && e in MINE) listener.on(e, r, other, item, value) } }

    /** Takes in a snapshot that arrived at [now], in seconds. */
    fun hear(o: JsonObject, now: Double) {
        val rows = o["r"].list.map { r -> r.list.map { it.num ?: 0.0 }.toDoubleArray() }; if (rows.size != race.racers.size || rows.any { it.size < ROW }) return
        shots += Shot(o["t"].num ?: return, now, rows); if (shots.size > 30) shots.removeAt(0); o["e"].list.forEach(::replay)
        race.powers?.mines?.let { l -> l.clear(); o["m"].list.forEach { m -> l += Mine(m.list.getOrNull(0).num ?: 0.0, m.list.getOrNull(1).num ?: 0.0, null, race.t) } }
        race.powers?.let { p -> val k = o["k"].list; p.seeker = race.racers.getOrNull(k.getOrNull(2).int ?: -1)?.let { prey -> Seeker(k[0].num ?: 0.0, k[1].num ?: 0.0, prey, null).apply { over = k.getOrNull(3).num ?: 0.0 } } }
    }

    private fun replay(o: JsonElement) {
        val l = o.list; val e = Event.entries.firstOrNull { it.name == l.getOrNull(0).text } ?: return; val r = race.racers.getOrNull(l.getOrNull(1).int ?: -1); if (r === me && e in MINE) return
        if (e == Event.SMASH) (race.track.items.getOrNull(l.getOrNull(3).int ?: -1) as? Obstacle)?.let(race::smash)
        val x = l.getOrNull(4).num ?: 0.0; if (r === me) race.powers?.let { p -> if (e == Event.USE) p.feel(r, Power.entries[x.toInt()]) else if (e == Event.MINED && x > 0) p.jolt(r) else if (e == Event.STRUCK && x > 0) p.struck(r) else if (e == Event.STALLED && x > 0) p.stall(r, x) }
        listener.on(e, r, race.racers.getOrNull(l.getOrNull(2).int ?: -1), race.track.items.getOrNull(l.getOrNull(3).int ?: -1), x)
    }

    /** Moves everyone [dt] on. [trip] is how long a message takes to get there and back. */
    fun frame(dt: Double, now: Double, trip: Double) {
        val last = shots.lastOrNull(); if (last == null) { race.t = -3.6; return }
        val late = now - last.at + trip / 2; val before = race.go; race.t = last.t + late; race.go = race.t >= 0; if (race.go && !before) listener.on(Event.GO, null, null, null, 0.0)
        val then = now - BEHIND; val i = shots.indexOfLast { it.at <= then }.coerceAtLeast(0); val a = shots[i]; val b = shots.getOrElse(i + 1) { a }; val k = if (a === b) 0.0 else clamp((then - a.at) / (b.at - a.at), 0.0, 1.0)
        race.racers.forEachIndexed { n, r -> if (r !== me) follow(r, a.rows[n], b.rows[n], k, last.rows[n]); keepUp(r, last.rows[n]) }
        drive(last.rows[me.id], late, dt); race.order.sortBy { it.place }; race.powers?.fly(dt)
    }

    private fun follow(r: Racer, a: DoubleArray, b: DoubleArray, k: Double, now: DoubleArray) {
        fun at(i: Int) = lerp(a[i], b[i], k)
        val f = now[10].toInt()
        r.s = at(0); r.d = at(1); r.yaw = at(2); r.drive = at(3); r.v = at(4); r.y = at(5); r.steer = now[6]; r.drift = sgn(now[8]); r.tier = max(0, abs(now[8]).toInt() - 1); r.burn = now[9]; r.respawn = now[14]; r.air = now[18]
        r.boosting = Flag.BOOSTING on f; r.tetherburn = if (Flag.TETHERBURN on f) 1.0 else 0.0; r.kick = if (Flag.KICK on f) 0.1 else 0.0; r.pad = if (Flag.PAD on f) 0.1 else 0.0; r.shield = if (Flag.SHIELD on f) 0.1 else 0.0
    }

    /** What only the host decides. */
    private fun keepUp(r: Racer, now: DoubleArray) {
        val f = now[10].toInt(); r.hp = now[7]; r.lap = now[11].toInt(); r.place = now[12].toInt(); r.takedowns = now[13].toInt(); r.finishPlace = now[15].toInt(); r.finishTime = now[16]; r.blowups = now[17].toInt(); r.finished = Flag.FINISHED on f; r.gone = Flag.GONE on f
        r.power = Power.entries.getOrNull(now[19].toInt() - 1); r.hook = race.racers.getOrNull(now[20].toInt() - 1)
    }

    private fun drive(host: DoubleArray, late: Double, dt: Double) {
        if (host[14] > 0 && me.respawn <= 0) me.respawn = host[14]
        if (me.tetherburn <= 0 && !(Flag.TETHERBURN on host[10].toInt())) me.burn += (host[9] - me.burn) * min(1.0, dt * 1.5)
        if (me.respawn > 0) { me.respawn -= dt; me.s = host[0]; me.d = host[1]; me.v = host[4]; me.y = host[5]; return }
        if (ranTo.isNaN() || ranTo !in race.t - 0.5..race.t + 0.3) ranTo = race.t
        var n = 0; while (ranTo + STEP <= race.t && n < 8) { race.stepRacer(me, STEP); ranTo += STEP; n++ }
        val s = host[0] + host[4] * late; val off = s - me.s
        if (abs(off) > 35 || abs(host[1] - me.d) > 14) { me.s = s; me.d = host[1]; me.v = host[4] } else { val q = min(1.0, dt * 2.5); me.s += off * q; me.d += (host[1] - me.d) * q * 1.4; me.v += (host[4] - me.v) * q * 0.5 }
    }

    companion object {
        /** How far in the past the others are shown, in seconds. */
        private const val BEHIND = 0.11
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
