/*
 * One racer in a race: where it is, how it is moving and how its race is going.
 */
package io.github.lionblaze55.tetherburn.core.sim

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Dial
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.data.Stats
import io.github.lionblaze55.tetherburn.core.data.Upkeep

/** What a racer's hands are doing. [steer] runs from -1 (left) to 1 (right), a little past at high sensitivity. */
class Input {
    @JvmField var steer = 0.0
    @JvmField var drift = false
    @JvmField var boost = false
    /** Using the item in hand. */
    @JvmField var item = false
    /** For a guest's pod at the host: the colour of its sparks on the guest's screen, 0 for none. */
    @JvmField var tier = 0
}

/**
 * [ai] is driven by the game, with [skill] from about 0.75 to 1 and [aggro] from 0 to 1 for how keen it
 * is to ram. [local] is the one this player drives. [castId] is their id in the story, [netId] in a room.
 */
class Racer(
    var name: String, val build: Build, val pilot: Pilot, @JvmField var ai: Boolean, @JvmField var skill: Double = 1.0, @JvmField val aggro: Double = 0.0,
    val local: Boolean = false, val castId: String? = null, val netId: String? = null, upkeep: Upkeep? = null, /** Null when it is everyone for themselves. */ val team: Team? = null,
) {
    /** On the same team as [o]. Teammates can bump, but not hurt each other. */
    fun mate(o: Racer) = team != null && team == o.team
    val stats = Stats.of(build, pilot, upkeep)
    /** How high it floats, from the build's ride height. */
    @JvmField val ride = build[Dial.RIDE]
    @JvmField val input = Input()
    @JvmField var id = 0
    /** How much steering help its driver has chosen, where that isn't the same for everyone ([RaceRules.assist]). */
    @JvmField var help: Double? = null
    /** A person drives it, here or on another machine. */
    @JvmField var human = !ai

    // --- movement ---
    /** Distance driven since the line (laps add up) and metres right of the middle of the road. */
    @JvmField var s = 0.0
    @JvmField var d = 0.0
    @JvmField var v = 0.0
    /** The way it points and the way it moves, in radians from straight along the road. */
    @JvmField var yaw = 0.0
    @JvmField var drive = 0.0
    /** Steering, smoothed. */
    @JvmField var steer = 0.0
    /** Height in the world, climbing speed, and seconds off the ground. */
    @JvmField var y = 0.0
    @JvmField var vy = 0.0
    @JvmField var air = 0.0
    /** Metres a second across the road. */
    @JvmField var slideV = 0.0

    /** What it is flying through, how many metres higher that has it floating, and how hard wind and slopes push it sideways. */
    @JvmField var field = Field.NONE
    @JvmField var lift = 0.0
    @JvmField var shove = 0.0
    /** Metres left to fly from a mass driver, and how fast. */
    @JvmField var fly = 0.0
    @JvmField var flyV = 0.0

    // --- hull and Burn ---
    @JvmField var hp = 1.0
    @JvmField var burn = 0.25
    @JvmField var boosting = false
    /** Seconds of Tetherburn left, and how many it started with. */
    @JvmField var tetherburn = 0.0
    @JvmField var tetherburnFull = 1.0
    /** How many seconds good driving has added to this one. */
    @JvmField var fed = 0.0
    /** Seconds of extra speed left from a drift or launch, and from a pad. */
    @JvmField var kick = 0.0
    /** How much faster the kick makes it: 0.2 is a fifth. */
    @JvmField var kickBy = 0.2
    @JvmField var pad = 0.0
    /** Seconds until back on the road after a wreck, and of being untouchable afterwards. */
    @JvmField var respawn = 0.0
    @JvmField var shield = 0.0

    // --- drifting and chains ---
    /** -1 or 1 while drifting that way, 0 when not. */
    @JvmField var drift = 0.0
    @JvmField var charge = 0.0
    @JvmField var tier = 0
    @JvmField var chain = 0
    @JvmField var chainT = 0.0
    @JvmField var drafting = false
    /** Seconds since the drift last changed colour, and how long it has been in a slipstream. */
    @JvmField var tierT = 0.0
    @JvmField var sling = 0.0
    /** Seconds left of a trick, how many it has done this jump, and whether the first was right off the lip. */
    @JvmField var trick = 0.0
    @JvmField var tricks = 0
    @JvmField var crisp = false

    // --- countdowns until something can happen again ---
    @JvmField var hitT = 0.0
    @JvmField var wallT = 0.0
    @JvmField var ramT = 0.0
    /** Seconds since last taking damage. */
    @JvmField var safeT = 0.0

    // --- items, in races that have them ---
    @JvmField var power: Power? = null
    /** The last one a box gave it. */
    internal var lastPower: Power? = null
    /** Who this racer has harpooned, for how many more seconds, and how much they have pulled at it. */
    @JvmField var hook: Racer? = null
    @JvmField var hookT = 0.0
    @JvmField var strain = 0.0
    /** Seconds its repulsors and boost are still out, after an ion pulse. */
    @JvmField var stall = 0.0
    /** Seconds until items can be used on this racer again. */
    @JvmField var itemT = 0.0

    // --- the race so far ---
    @JvmField var lap = 0
    @JvmField var place = 0
    @JvmField var finished = false
    /** Knocked out, or left the room. */
    @JvmField var out = false
    @JvmField var gone = false
    @JvmField var finishTime = 0.0
    @JvmField var finishPlace = 0
    @JvmField var lapStart = 0.0
    val lapTimes = ArrayList<Double>()
    @JvmField var bestLap = Double.POSITIVE_INFINITY
    @JvmField var takedowns = 0
    @JvmField var blowups = 0
    @JvmField var damageTaken = 0.0
    @JvmField var drifts = 0
    /** Drifts let go right on a change of colour, and tricks landed. */
    @JvmField var timed = 0
    @JvmField var landed = 0
    @JvmField var nears = 0
    @JvmField var tetherburns = 0
    @JvmField var maxChain = 0
    /** Seconds spent in the air, over every landing. */
    @JvmField var airTotal = 0.0

    /** Seconds until a rival can hurt this racer again, after one has. */
    internal var shaken = 0.0
    internal var attacker: Racer? = null
    internal var attackedAt = -9.0
    internal var passed: Racer? = null
    internal var passedAt = -9.0
    internal var bumpedAt = 0.0
    internal var burnedAt = -9.0
    /** When the last Tetherburn began, and when it burned out. */
    internal var litAt = -9.0
    internal var outAt = -9.0
    internal var held = false
    internal var driftHeld = false
    internal var itemHeld = false
    internal var launchReady = true
    /** The lap each item on the course was last touched on, by its id. */
    internal var touched = IntArray(0)

    // --- how the driver of an [ai] racer is feeling ---
    internal var aiTimer = 0.0
    /** Who it is out to ram, for how many more seconds, and how long until it goes after anyone again. */
    internal var prey: Racer? = null
    internal var huntT = 0.0
    internal var calm = 0.0
    internal var aiOffset = 0.0
    internal var aiError = 0.0
    internal var aiSpeed = 1.0
    internal var aiSaving = false
    internal var aiLane = 1
    /** Seconds it has had its item, and how long it waits before using one. */
    internal var aiHold = 0.0
    internal var aiUseAt = 0.0
}
