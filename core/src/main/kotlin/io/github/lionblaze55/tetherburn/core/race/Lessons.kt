/*
 * What flight school teaches, and the practice courses it happens on. School.kt runs these.
 */
package io.github.lionblaze55.tetherburn.core.race

import io.github.lionblaze55.tetherburn.core.data.Biome
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Feature
import io.github.lionblaze55.tetherburn.core.race.Control.BOOST
import io.github.lionblaze55.tetherburn.core.race.Control.DRIFT
import io.github.lionblaze55.tetherburn.core.race.Control.ITEM
import io.github.lionblaze55.tetherburn.core.race.Control.STEER
import io.github.lionblaze55.tetherburn.core.sim.Box
import io.github.lionblaze55.tetherburn.core.sim.Cell
import io.github.lionblaze55.tetherburn.core.sim.Event
import io.github.lionblaze55.tetherburn.core.sim.Input
import io.github.lionblaze55.tetherburn.core.sim.Item
import io.github.lionblaze55.tetherburn.core.sim.Pad
import io.github.lionblaze55.tetherburn.core.sim.Power
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.STEP
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.TAU
import io.github.lionblaze55.tetherburn.core.util.sgn
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// --- where it happens ---

/** A loop of [n] corners, [across] and [deep] metres from the middle, pushed in and out [lobes] times by [wave]. */
private fun ring(across: Double, deep: Double, n: Int = 12, lobes: Int = 0, wave: Double = 0.0) = List(n) { val a = it * TAU / n - PI / 2; val k = 1 + wave * cos(lobes * (a + PI / 2)); cos(a) * across * k to sin(a) * deep * k }
private fun practice(id: String, name: String, biome: Biome, half: Double, points: List<Pair<Double, Double>>, pieces: List<Feature> = emptyList(), lay: Track.() -> Unit = {}) =
    Course("school-$id", name, "Flight school", biome, seed = 5, halfWidth = half, pieces, rocks = 0.0, height = 6.0, hills = 3.0, points = points, lay = lay)
/** From just past the line to just before it, every [gap] metres. */
private fun Track.along(gap: Double, f: (n: Int, s: Double) -> Unit) { var n = 0; var s = 170.0; while (s < length - 60) { f(n++, s); s += gap } }

private val FIELD = practice("field", "East Field", Biome.ARENA, 19.0, ring(560.0, 400.0)) {
    along(17.0) { n, s -> if (n % 12 < 10) cells += Cell(s, sin(n * TAU / 24) * 9, 1.6) }; along(330.0) { n, s -> pads += Pad(s + 190, if (n % 2 == 0) 5.0 else -5.0, 5.0, true) }
}
private val BENDS = practice("bends", "The Bends", Biome.MAPLE, 19.0, ring(360.0, 360.0, 18, 3, 0.27))
private val FLATS = practice("flats", "The Flats", Biome.SALT, 20.0, ring(800.0, 420.0)) {
    along(95.0) { n, s -> rock(s, listOf(-7.0, 6.0, 0.0, 8.0, -4.0)[n % 5], 2.6); for (q in 0..2) cells += Cell(s + 32 + q * 12, listOf(-7.0, 6.0, 0.0, 8.0, -4.0)[n % 5] + 7.5 * (if (n % 2 == 0) 1 else -1), 1.6) }
}
private val HOPS = practice("hops", "The Hops", Biome.MESA, 17.0, ring(820.0, 330.0), List(5) { Feature.JUMP })
private val RING = practice("ring", "The Ring", Biome.SUNSET, 19.0, ring(700.0, 420.0)) { along(150.0) { _, s -> for (x in listOf(-9.0, 0.0, 9.0)) boxes += Box(s, x, false) } }

// --- showing how ---

/** Steers to the next of [items] that is at least [from] metres on. */
private fun School.seek(i: Input, items: List<Item>, from: Double = 6.0, aim: (Item) -> Double = { it.d }) { val w = race.track.wrap(me.s); items.minByOrNull { race.track.ahead(it.s, w).let { ds -> if (ds < from) 1e6 else ds } }?.let { i.steer = race.steerTo(me, aim(it)) } }
/** Drifts the next bend until the sparks reach [tier], and lets go. */
private fun School.slideTo(i: Input, tier: Int) { val k = bend(); if (me.drift == 0.0) { i.drift = k != 0.0; if (i.drift) i.steer = k * max(0.5, abs(i.steer)) } else i.drift = me.tier < tier }
/** Swings out wide of the rival and then into them. */
private fun School.barge(i: Input) { val r = rival ?: return; a += STEP; val beat = a % 2.2; i.steer = if (beat < 1.0) race.steerTo(me, if (r.d > 0) r.d - 10 else r.d + 10) else sgn(r.d - me.d) * 1.0; i.drift = false }
private fun Input.pulse(s: School) { boost = (s.now * 4).toInt() % 2 == 0 }

val LESSONS = listOf(
    Lesson("steer", "Steering", "Steer, brake, and stay off the walls", FIELD, setOf(STEER, DRIFT), steps = listOf(
        Step("Your pod speeds up by itself. All the way left, then all the way right", setOf(STEER), 2.0, ask = "{steer}. Try going left, then right", stop = { true }, go = { abs(it.steer) > 0.35 },
            each = { if (me.input.steer < -0.35) a += STEP; if (me.input.steer > 0.35) b += STEP; reach(min(1.0, a / 0.5) + min(1.0, b / 0.5)) }, show = { it.steer = if (now % 2 < 1) -0.9 else 0.9; it.drift = false }),
        Step("Fly through the floating Burn cells", setOf(STEER), 10.0, on = { e, r, _, _ -> if (e == Event.CELL && r === me) score() }, show = { seek(it, race.track.cells); it.drift = false }),
        Step("Cross a boost strip for a burst of speed", setOf(STEER), 2.0, on = { e, r, _, _ -> if (e == Event.PAD && r === me) score() }, show = { seek(it, race.track.pads); it.drift = false }),
        Step("Hold {drift} without steering to brake", setOf(DRIFT), ask = "Hold {drift}, without steering. That's your brake", stop = { bend() == 0.0 }, go = { it.drift },
            each = { if (me.input.drift && me.drift == 0.0) { a += STEP; reach(a / 1.2) } }, on = { e, r, _, _ -> if (e == Event.DRIFT && r === me) say("You were steering, so that was a drift. Hold straight on") }, show = { it.drift = true; it.steer = 0.0 }),
        Step("Walls cost you speed and hull. Stay off them for 8 seconds", setOf(STEER), 8.0, each = { a += STEP; reach(a) }, on = { e, r, _, _ -> if ((e == Event.WALL || e == Event.SCRAPE) && r === me && a > 0.3) { a = 0.0; say("You touched the wall. From the top") } }, show = { it.drift = false }),
    )),
    Lesson("drift", "Drifting", "Slide round bends and time the push out", BENDS, setOf(STEER, DRIFT), steps = listOf(
        Step("Keep steering into the bend and keep holding {drift} until the sparks change colour", setOf(STEER, DRIFT), ask = "Here comes a bend. Steer {side} and hold {drift}", stop = { me.drift == 0.0 && bend() != 0.0 && me.v > 36 * race.rules.speed }, go = { it.drift && it.steer * bend() > 0.25 }, again = true, rest = 0.0,
            on = { e, r, _, _ -> if (e == Event.TIER && r === me) score() }, each = { if (me.drift != 0.0) a = 1.0 else if (a > 0) { a = 0.0; say("You let go too soon. Hold on until they change") } }, show = { slideTo(it, 3) }),
        Step("Let go of {drift} once the sparks have changed", setOf(DRIFT), ask = "The sparks turned teal. Let go of {drift}!", stop = { me.drift != 0.0 && me.tier > 0 }, go = { !it.drift },
            on = { e, r, _, _ -> if (e == Event.KICK && r === me) score() }, show = { slideTo(it, 1) }),
        Step("The longer you hold, the bigger the push: teal, orange, pink. Let go on orange or pink", setOf(STEER, DRIFT), 2.0, on = { e, r, _, x -> if (e == Event.KICK && r === me) { if (x >= 2) score() else say("That was teal. Hold on until orange") } }, show = { slideTo(it, 2) }),
        Step("Let go right as the colour changes for the biggest push of all", setOf(STEER, DRIFT), 2.0, on = { e, r, _, x -> if (e == Event.KICK && r === me) { if (x > floor(x)) score() else say("Too late. Let go the moment it changes") } },
            pace = { if (progress < 1 && me.drift != 0.0 && me.tier > 0 && me.tierT < 0.22) 0.3 else 1.0 }, each = { if (pace() < 1) say("Now!", true) }, show = { slideTo(it, 1) }),
    )),
    Lesson("burn", "Burn", "Fill the bar, boost, and set off a Tetherburn", FLATS, steps = listOf(
        Step("Skim past a rock: close, but without touching. Near misses fill Burn", setOf(STEER), 3.0, on = { e, r, _, _ -> if (r === me) { if (e == Event.NEAR) score() else if (e == Event.HIT) say("Too close. Leave it a bit more room") } },
            show = { seek(it, race.track.obstacles, -2.0) { o -> o.d + 7.2 * (if (me.d > o.d) 1 else -1) }; it.drift = false }),
        Step("Hold {boost} to spend Burn on speed", setOf(BOOST), ask = "Your bar has Burn in it now. Hold {boost} to spend it", stop = { true }, go = { it.boost }, begin = { me.burn = max(me.burn, 0.7) },
            each = { if (me.boosting) { a += STEP; reach(a / 1.5) } else if (me.burn < 0.15) me.burn = 0.6 }, show = { it.boost = true }),
        Step("Now save it up. Cells, near misses and drifts fill the bar right to the top", setOf(STEER, DRIFT), begin = { me.burn = 0.6 }, each = { if (me.boosting) say("Let go of {boost} to save it up"); reach(if (me.burn >= Race.FULL) 1.0 else me.burn * 0.99) }, rest = 0.0,
            show = { seek(it, race.track.cells); it.drift = false }),
        Step("Press {boost} while the bar is full", setOf(BOOST), ask = "The bar is full. Press {boost} for a Tetherburn!", stop = { true }, go = { it.boost }, begin = { me.burn = 1.0 }, each = { if (me.tetherburn <= 0) me.burn = 1.0 }, rest = 0.0,
            on = { e, r, _, _ -> if (e == Event.TETHERBURN && r === me) score() }, show = { it.pulse(this) }),
        Step("Nothing can hurt you in a Tetherburn. Smash straight through the rocks", setOf(STEER, BOOST), 2.0, each = { if (me.tetherburn <= 0) { a += STEP; if (a > 0.8) { if (me.burn < 1) say("Filled up again. Press {boost} for another"); me.burn = 1.0 } } else a = 0.0 },
            on = { e, r, _, _ -> if (e == Event.SMASH && r === me) score() else if (e == Event.HIT && r === me) say("Press {boost} first, then hit it") }, show = { seek(it, race.track.obstacles); it.drift = false; if (me.tetherburn <= 0) it.pulse(this) }),
        Step("As a Tetherburn runs out, press {boost} once more to snap the tether. The later, the further it throws you", setOf(BOOST), 2.0, each = { if (me.tetherburn > 0) { a = 0.0; if (pace() < 1) say("Now!", true) } else { a += STEP; if (a > 1.2) me.burn = 1.0 } },
            pace = { if (progress < 1 && me.tetherburn > 0 && me.tetherburn < Race.SNAP) 0.3 else 1.0 }, on = { e, r, _, x -> if (r === me) { if (e == Event.SNAP) { if (x > 0) score() else say("A bit early. Wait for the bar to flash at the very end") } else if (e == Event.TETHERBURN_END) say("It burned out. Press {boost} just before that") } },
            show = { it.boost = if (me.tetherburn > 0) me.tetherburn < 0.3 else now % 0.5 < 0.25 }),
    )),
    Lesson("air", "Tricks", "Get some air and land a trick", HOPS, steps = listOf(
        Step("There's a jump ahead. Fly straight over it: time in the air fills Burn", setOf(STEER), on = { e, r, _, x -> if (e == Event.LAND && r === me && x > 0.5) score() }, show = { it.steer = race.steerTo(me, 0.0); it.drift = false }),
        Step("Tap {drift} in the air for a trick, and land it for a push", setOf(DRIFT), 2.0, ask = "You're in the air. Tap {drift} for a trick!", stop = { me.air > 0.08 && me.trick <= 0 && race.airLeft(me) > Race.TRICK * 1.15 }, go = { it.drift },
            on = { e, r, _, _ -> if (r === me) { if (e == Event.TRICKED) score() else if (e == Event.FLUB) say("You came down in the middle of it. Tap sooner") else if (e == Event.LAND) say("Tap {drift} while you're up there") } }, show = { it.steer = race.steerTo(me, 0.0); it.drift = stopped || me.air > 0.08 && me.trick <= 0 && me.tricks == 0 }),
        Step("Tap {drift} just as you leave the ramp for a perfect trick", setOf(DRIFT), pace = { if (me.air > 0 && me.air < 0.25 && me.trick <= 0 && race.airLeft(me) > Race.TRICK) 0.3 else 1.0 }, each = { if (pace() < 1) say("Now!", true) },
            on = { e, r, _, x -> if (r === me) { if (e == Event.TRICKED) { if (x > floor(x)) score() else say("A bit late. Tap right as the road drops away") } else if (e == Event.FLUB) say("Too late, you came down in the middle of it") } }, show = { it.steer = race.steerTo(me, 0.0); it.drift = me.air > 0 && me.trick <= 0 && me.tricks == 0 }),
    )),
    Lesson("rivals", "Rivals", "Slipstreams, slingshots and ramming", RING, rivals = 1, steps = listOf(
        Step("{rival} is flying just ahead. Tuck in right behind: you go faster in a slipstream", setOf(STEER), each = { keep(26.0); reach(min(1.0, me.sling)) }, rest = 0.0, show = { it.steer = race.steerTo(me, rival!!.d); it.drift = false }),
        Step("After a second in the slipstream, pull out to the side for a slingshot", setOf(STEER), 2.0, ask = "You've built up speed. Steer out to the side!", stop = { me.sling >= 1 }, go = { abs(it.steer) > 0.35 }, each = { if (me.kick <= 0) keep(26.0); if (me.sling >= 1) say("Now pull out!", true) },
            on = { e, r, _, _ -> if (e == Event.SLING && r === me) score() }, show = { it.steer = if (me.sling >= 1 || me.kick > 0) (if (rival!!.d > 0) -1.0 else 1.0) else race.steerTo(me, rival!!.d); it.drift = false }),
        Step("Now get alongside {rival}, and swerve hard into them", setOf(STEER), 2.0, each = { keep(0.0) }, on = { e, r, o, _ -> if (e == Event.RAM && r === me) score() else if (e == Event.BUMP && (r === me || o === me)) say("Only a nudge. Start further over and swerve harder") }, show = { barge(it) }),
        Step("Their hull is nearly gone. Keep ramming until you wreck them", setOf(STEER), begin = { rival!!.hp = 0.3 }, each = { keep(0.0); rival!!.hp = min(rival.hp, 0.3) }, on = { e, r, _, _ -> if (e == Event.TAKEDOWN && r === me) score() else if (e == Event.RAM && r === me) { if (rival!!.respawn <= 0) say("Again!", true) } }, show = { barge(it) }),
    )),
    Lesson("items", "Items", "Harpoons, mines, and shaking them off", RING, Control.entries.toSet(), rivals = 1, items = true, steps = listOf(
        Step("Some races have item boxes. Fly into one", setOf(STEER), begin = { me.power = null }, each = { keep(45.0); if (me.power != null) { me.power = Power.HARPOON; score() } }, rest = 0.4, show = { seek(it, race.track.boxes); it.drift = false }),
        Step("The harpoon pulls you along and holds {rival} back. Hook them and fly past", setOf(ITEM), ask = "You got a harpoon. {item} to hook {rival}", stop = { me.power != null && race.powers!!.target(me) != null }, go = { it.item },
            each = { if (me.power != null) me.power = Power.HARPOON; if (me.hook == null) { keep(45.0); if (me.power == null) { a += STEP; if (a > 1.5) { a = 0.0; me.power = Power.HARPOON } } } }, on = { e, _, o, x -> if (e == Event.UNHOOKED && o === me) { if (x == 0.0) score() else say("They shook it off. Have another go") } }, show = { it.item = now % 0.5 < 0.25 }),
        Step("A mine this time. {rival} is right behind you, so drop it in front of them", setOf(ITEM), ask = "You got a mine. {item} to drop it behind you", stop = { me.power != null && rival!!.s - me.s > -34 && rival.s < me.s - 14 && abs(rival.d - me.d) < 2.5 }, go = { it.item }, begin = { me.power = Power.MINE; rival!!.itemT = 0.0 },
            each = { if (me.power != null) me.power = Power.MINE; if (rival!!.itemT <= 0) keep(-26.0, true); if (me.power == null) { a += STEP; if (a > 2.5) { a = 0.0; me.power = Power.MINE; say("Missed. Here's another") } } }, on = { e, r, _, _ -> if (e == Event.MINED && r === rival) score() }, show = { it.item = now % 0.5 < 0.25 && (stopped || rival!!.s < me.s - 14 && abs(rival.d - me.d) < 2.0) }),
        Step("They can hook you too. When they do, swerve hard to shake it off", setOf(STEER), ask = "{rival} has hooked you! Swerve from side to side", stop = { race.powers!!.hookedBy(me) != null }, go = { abs(it.steer) > 0.35 }, begin = { me.power = null },
            each = { val r = rival!!; if (r.hook == null) { keep(-34.0); if (me.itemT <= 0 && r.s < me.s - 24) { r.power = Power.HARPOON; r.aiUseAt = 0.0; r.aiHold = 1.0 } else r.power = null } },
            on = { e, r, _, x -> if (e == Event.UNHOOKED && r === me) { if (x > 0) score() else say("They let go by themselves. Swerve harder next time") } }, show = { it.steer = if (now * 1.3 % 2 < 1) 1.0 else -1.0; it.drift = false }),
    )),
    Lesson("race", "Race day", "A perfect launch, and your first real race", Course.of("bantam")!!, rivals = 5, laps = 3, reward = 400, steps = listOf(
        Step("Press {boost} in the last moment before Go, and not any sooner", setOf(BOOST), rest = 0.0,
            each = { if (!race.go) { if (!me.launchReady) { a += STEP; if (a > 0.3) say("Too early. Let go, and press it as the 1 fades") } else a = 0.0 } else { b += STEP; if (b > 0.9) { b = 0.0; if (!tip.startsWith("Too early")) say("Too late. Press it just before Go"); race.lineUp() } } },
            on = { e, r, _, _ -> if (e == Event.PERFECT && r === me) score() }, pace = { if (race.t > -0.6 && race.t < 0) 0.5 else 1.0 }, show = { it.boost = race.t > -0.15 }),
        Step("Now race. Three laps and five rivals: use everything you've got", emptySet(), on = { e, r, _, _ -> if (e == Event.FINISH && r === me) score() }, rest = 0.0),
    )),
)
