/*
 * Items, for races that have them on: what the boxes hold, what each item does, and how rivals use
 * them. Race calls in here a few times a step and skips it all when items are off.
 *
 * Fair play: no item takes more than a third of a hull or stops anyone dead, nobody can be picked on
 * again for a moment after being hit, and a Tetherburn or a shield shrugs everything off. So does a
 * kick, from a drift, a trick or a slingshot, which makes good driving the way out of anything. Whoever
 * is behind gets what helps them catch up.
 */
package io.github.lionblaze55.tetherburn.core.sim

import io.github.lionblaze55.tetherburn.core.data.HALF_WIDTH
import io.github.lionblaze55.tetherburn.core.util.lerp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** An item. [about] is what the player is told the first time. [first] and [last] are how likely a box is to hold it for whoever is in first and last place; below 0 is never. */
enum class Power(val label: String, val about: String, internal val first: Double, internal val last: Double) {
    /** Fills half the Burn bar. */ CELL("Burn cell", "Fills half the Burn bar", 25.0, 15.0), /** Fills all of it, so it is a Tetherburn waiting to happen. */ OVERCHARGE("Overcharge", "Fills Burn to the top, ready for a Tetherburn", -20.0, 40.0),
    /** Mends some hull and shields for a moment. */ PATCH("Patch kit", "Mends your hull and shields you for a moment", 35.0, 5.0),
    /** Dropped behind for someone to hit. */ MINE("Mine", "Drops behind you, for someone to hit", 40.0, 5.0),
    /** Hooks the pod in front: it is held back, and you are pulled along and flung past it. */ HARPOON("Harpoon", "Hooks the pod ahead and flings you past it", 0.0, 30.0),
    /** Flies up the road and strikes whoever is leading, unless they get a kick just then. */ SEEKER("Seeker", "Flies off after whoever is leading", -25.0, 30.0),
    /** Knocks out the repulsors and boost of everyone in front for a moment, the leader longest. */ PULSE("Ion pulse", "Stalls everyone in front of you", -40.0, 20.0),
}

/** A mine lying at [s], [d], dropped by [owner] at race time [since]. */
class Mine(@JvmField val s: Double, @JvmField val d: Double, val owner: Racer?, @JvmField val since: Double)

/** A drone flying up the road after [prey], at [s] metres since the start. [over] is how many seconds it has hung above them. */
class Seeker(@JvmField var s: Double, @JvmField var d: Double, val prey: Racer, val owner: Racer?) { @JvmField var over = 0.0 }

class Powers(private val race: Race, private val random: () -> Double) {
    private val track = race.track
    val mines = ArrayList<Mine>()
    /** There is never more than one. */
    var seeker: Seeker? = null
    /** Who is charging an ion pulse, and when it goes off. */
    private var charging: Racer? = null
    var pulseAt = 0.0

    /** Who a harpoon fired by [r] would hook: the nearest racer in front, if anyone is close enough. */
    fun target(r: Racer): Racer? = race.racers.filter { it !== r && !it.mate(r) && fairGame(it) && !(r.ai && it.shaken > 0) && it.s - r.s > NEAR && it.s - r.s < REACH }.minByOrNull { it.s }
    /** Who a seeker let go by [r] would be after: whoever leads, if that isn't their own side, and nobody is being chased yet. */
    fun leader(r: Racer): Racer? = race.order.firstOrNull { playing(it) }?.takeIf { seeker == null && it !== r && !it.mate(r) && it.s > r.s }
    private fun inFront(r: Racer) = race.racers.filter { it !== r && !it.mate(r) && playing(it) && it.s > r.s }
    /** Whether [r] has any use for what it holds right now. */
    fun ready(r: Racer) = when (r.power) { null -> false; Power.HARPOON -> target(r) != null; Power.SEEKER -> leader(r) != null; Power.PULSE -> charging == null && inFront(r).isNotEmpty(); Power.CELL, Power.OVERCHARGE -> r.tetherburn <= 0; else -> true }
    private fun fairGame(r: Racer) = playing(r) && r.itemT <= 0 && !shrugs(r)
    /** Whether items bounce off [r] just now. */
    private fun shrugs(r: Racer) = r.kick > 0 || r.tetherburn > 0 || r.shield > 0
    private fun playing(r: Racer) = r.respawn <= 0 && !r.finished && !r.out && !r.gone

    /** [r] drove into [box]. With an item already in hand it is only worth a little Burn. */
    fun open(r: Racer, box: Box) {
        race.tell(Event.BOX, r, item = box); if (r.power != null) { race.gain(r, 0.05); return }
        if (race.rules.remote) return
        r.power = if (box.gold) Power.CELL else roll(r); r.lastPower = r.power; r.aiHold = 0.0; r.aiUseAt = 0.6 + random() * 2.5
    }

    /** Never the item [r] had last, and seldom a patch kit while there is nothing to patch. */
    private fun roll(r: Racer): Power {
        val back = (r.place - 1.0) / max(1, race.racers.count { !it.out && !it.gone } - 1)
        fun odds(p: Power) = if (p == r.lastPower) 0.0 else max(0.0, lerp(p.first, p.last, min(1.0, back))) * (if (p == Power.PATCH && r.hp > HEALTHY) 0.4 else 1.0)
        var x = random() * Power.entries.sumOf(::odds); return Power.entries.firstOrNull { x -= odds(it); x < 0 } ?: Power.CELL
    }

    /** One step for [r]: using what it holds, the pull of a harpoon, and mines. The host does all this in a room. */
    fun step(r: Racer, dt: Double) {
        r.itemT = max(0.0, r.itemT - dt); val pressed = r.input.item && !r.itemHeld; r.itemHeld = r.input.item
        if (race.rules.remote) return
        if (!playing(r)) { r.hook = null; if (r.finished) r.power = null; return }
        if (pressed) use(r); r.hook?.let { reel(r, it, dt) }
        val w = track.wrap(r.s); val low = r.y - track.heightAt(r.s, r.d) < 4
        if (low) mines.firstOrNull { abs(track.ahead(it.s, w)) < 2.6 && abs(it.d - r.d) < HALF_WIDTH * 0.7 + MINE_SIZE && r.itemT <= 0 && (if (it.owner === r) race.t - it.since > 2 else it.owner?.mate(r) != true) }?.let { mines -= it; hit(r, it) }
    }

    private fun use(r: Racer) {
        val p = r.power ?: return; var on: Racer? = null; if (!ready(r)) return
        when (p) {
            Power.MINE -> { if (track.gapAt(r.s - BEHIND) != null) return; mines += Mine(track.wrap(r.s - BEHIND), r.d, r, race.t); if (mines.size > MOST_MINES) mines.removeAt(0) }
            Power.HARPOON -> { on = target(r); r.hook = on; r.hookT = HOOK_TIME; r.strain = 0.0 }
            Power.SEEKER -> { on = leader(r)!!; seeker = Seeker(r.s + 4, r.d, on, r) }
            Power.PULSE -> { charging = r; pulseAt = race.t + CHARGE }
            Power.CELL, Power.OVERCHARGE, Power.PATCH -> {}
        }
        r.power = null; feel(r, p); race.tell(Event.USE, r, p.ordinal.toDouble(), on)
    }

    /** What an item does to the pod that uses it. A guest does this too when the host says it was used. */
    fun feel(r: Racer, p: Power) {
        if (p == Power.CELL) r.burn = min(1.0, r.burn + 0.5)
        if (p == Power.OVERCHARGE) r.burn = 1.0
        if (p == Power.PATCH) { r.hp = min(1.0, r.hp + 0.35); r.shield = max(r.shield, 2.0) }
    }

    /** [r] ran over [m]. */
    private fun hit(r: Racer, m: Mine) {
        val hurt = !shrugs(r); race.tell(Event.MINED, r, if (hurt) 1.0 else 0.0, m.owner); if (!hurt) return
        jolt(r); r.itemT = SAFE; if (race.rules.fights) race.hurt(r, min(0.33, 0.25 * r.stats.armorMul), m.owner.takeIf { it !== r })
    }

    /** One step for a pulse that is charging and for the seeker. The seeker hangs over its prey for a moment before it strikes, and a kick just then throws it off. */
    fun fly(dt: Double) {
        charging?.let { r -> if (race.t >= pulseAt) { charging = null; if (playing(r)) for (o in inFront(r)) { val x = if (fairGame(o)) lerp(2.2, 1.2, (o.place - 1) / 7.0) else 0.0; if (x > 0) { stall(o, x); o.itemT = SAFE }; race.tell(Event.STALLED, o, x, r) } } }
        val k = seeker ?: return; val o = k.prey; if (!playing(o)) { seeker = null; return }
        if (k.over <= 0 && o.s - k.s > 6) { k.s += max(SEEK * race.rules.speed, o.v + 45) * dt; k.d += (o.d - k.d) * min(1.0, dt * 1.5); return }
        k.over += dt; k.s = o.s; k.d += (o.d - k.d) * min(1.0, dt * 14); if (k.over < HANG || race.rules.remote) return
        seeker = null; val hurt = !shrugs(o); race.tell(Event.STRUCK, o, if (hurt) 1.0 else 0.0, k.owner); if (!hurt) return
        struck(o); o.itemT = SAFE; if (race.rules.fights) race.hurt(o, min(0.3, 0.2 * o.stats.armorMul), k.owner)
    }
    /** What a seeker does to how a pod drives, and what an ion pulse does for [seconds]. */
    fun struck(r: Racer) { jolt(r); r.burn *= 0.6 }
    fun stall(r: Racer, seconds: Double) { r.stall = seconds; r.chain = 0; race.endDrift(r, false) }

    /** What a mine does to how a pod drives. */
    fun jolt(r: Racer) { r.v *= 0.5; r.chain = 0; race.endDrift(r, false) }

    /** Keeps the line between [r] and [o] tight until time is up, [o] shakes it off, or [r] has caught up. */
    private fun reel(r: Racer, o: Racer, dt: Double) {
        r.hookT -= dt; if (o.drift != 0.0 || abs(o.slideV) > SWERVE) r.strain += dt
        val caught = o.s - r.s < NEAR; val snapped = r.strain > STRAIN || shrugs(o) || o.s - r.s > REACH * 1.4
        if (r.hookT > 0 && !caught && !snapped && playing(o)) return
        r.hook = null; o.itemT = SAFE; if (caught) r.kick = max(r.kick, 0.8); race.tell(Event.UNHOOKED, o, if (snapped) 1.0 else 0.0, r)
    }

    fun hookedBy(r: Racer): Racer? { for (i in race.racers.indices) if (race.racers[i].hook === r) return race.racers[i]; return null }

    // --- what rivals do ---

    /** Whether the driver of [r] uses what it holds now. They take a moment to react, and don't hold on for ever. */
    fun wants(r: Racer, dt: Double): Boolean {
        val p = r.power ?: return false; r.aiHold += dt; if (r.aiHold < r.aiUseAt) return false
        val tired = r.aiHold > 14
        return when (p) {
            Power.CELL -> r.tetherburn <= 0 && (r.burn < 0.6 || tired)
            Power.OVERCHARGE -> !r.boosting && (r.burn < 0.6 || tired)
            Power.PATCH -> r.hp < 0.6 || hookedBy(r) != null || tired
            Power.MINE -> tired || race.racers.any { it !== r && !it.mate(r) && playing(it) && r.s - it.s in 10.0..70.0 && abs(it.d - r.d) < 6 }
            Power.HARPOON -> target(r).let { it != null && it.s - r.s > 22 }
            Power.SEEKER, Power.PULSE -> ready(r)
        }
    }

    /** Where [r] would rather steer than [target], for a box or to shake off a harpoon. */
    fun steer(r: Racer, target: Double): Double {
        // a good driver swerves to and fro on the hook, once it notices
        val by = hookedBy(r); if (by != null && r.skill > 0.82 && by.hookT < HOOK_TIME - 0.5) return r.d + (if (race.t * 1.6 % 2 < 1) 9 else -9)
        if (r.power != null) return target
        val w = track.wrap(r.s); var at = r.v * 1.3; var d = target
        for (b in track.boxes) { val ds = track.ahead(b.s, w); if (ds > 4 && ds < at && race.fresh(r, b) && abs(b.d - r.d) < (if (b.gold) 4 else 9)) { at = ds; d = b.d } else if (ds > 4 && ds == at && race.fresh(r, b) && abs(b.d - r.d) < abs(d - r.d)) d = b.d }
        return lerp(target, d, 0.75)
    }

    companion object {
        /** Seconds a harpoon holds, how much swerving snaps it, and how fast across the road counts as one. */
        const val HOOK_TIME = 2.8
        private const val STRAIN = 0.6
        private const val SWERVE = 11.0
        /** How far in front a pod can be hooked, and how close is close enough, in metres. */
        const val REACH = 95.0
        private const val NEAR = 11.0
        /** Seconds nobody can use an item on you after being hit by one. */
        const val SAFE = 2.5
        private const val BEHIND = 9.0
        /** Metres a second a seeker does, and how many seconds it hangs over its prey. */
        private const val SEEK = 190.0
        const val HANG = 1.4
        /** Seconds of warning before an ion pulse. */
        const val CHARGE = 1.4
        const val MINE_SIZE = 1.5
        private const val MOST_MINES = 16
        /** A hull with more than this left has little to patch. */
        private const val HEALTHY = 0.8
    }
}
