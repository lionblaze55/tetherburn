/*
 * Adds up a pod's parts and pilot into how it drives. Its shape and looks change nothing but looks.
 */
package io.github.lionblaze55.tetherburn.core.data

import io.github.lionblaze55.tetherburn.core.data.Stat.*
import io.github.lionblaze55.tetherburn.core.util.clamp

/** Metres a second to the number on the dial. */
const val DIAL_SPEED = 5.0

/**
 * How far parts have been upgraded (0 to 2) and how worn they are (100 is as new). Both go by [partKey]; what is missing is
 * as bought. With [even] only the pod's [PlayStyle] counts: see [Stats.EVEN].
 */
class Upkeep(val levels: Map<String, Int> = emptyMap(), val condition: Map<String, Double> = emptyMap(), val even: Boolean = false) { companion object { val EVEN = Upkeep(even = true) } }
fun partKey(s: Slot, id: String) = "${s.key}:$id"

/** Length and radius of each engine, in metres. */
val ENGINE_LENGTH = mapOf("scrapjet" to 4.6, "longbore" to 6.2, "stack" to 4.4, "ramscoop" to 4.6, "blade" to 5.8, "hammer" to 4.6, "vanguard" to 5.6, "sunspear" to 6.8)
val ENGINE_RADIUS = mapOf("scrapjet" to 1.02, "longbore" to 0.84, "stack" to 1.2, "ramscoop" to 1.1, "blade" to 1.08, "hammer" to 1.45, "vanguard" to 1.08, "sunspear" to 1.04)

/** How far a pod reaches to either side on the road, in metres. The same for all, however wide they look. */
const val HALF_WIDTH = 2.5

/** Where one engine sits: [x] to the side, [z] forward. [side] is -1 on the left, 1 on the right, 0 in the middle. */
class Mount(val x: Double, val z: Double, val side: Int, val size: Double)

/** Where the engines of a build sit. */
fun engineLayout(b: Build): List<Mount> {
    val radius = ENGINE_RADIUS.getValue(b[Slot.ENGINE])
    val gap = (1.02 * b[Dial.SPACING] + 0.72 * b[Dial.ENGINE_SIZE]) * (if (radius > 0.95) 1.18 else 1.0)
    val len = ENGINE_LENGTH.getValue(b[Slot.ENGINE]) * b[Dial.ENGINE_SIZE] * b[Dial.ENGINE_LENGTH]
    return when (b[Slot.FRAME]) {
        "tandem" -> listOf(Mount(0.0, len * 0.58, -1, 1.0), Mount(0.0, -len * 0.58, 1, 1.0))
        "mono" -> listOf(Mount(0.0, 0.0, 0, 1.45))
        "tri" -> listOf(Mount(-gap * 1.25, 0.0, -1, 0.9), Mount(0.0, len * 0.22, 0, 0.9), Mount(gap * 1.25, 0.0, 1, 0.9))
        "quad" -> listOf(
            Mount(-gap * 0.9, len * 0.56, -1, 0.82), Mount(gap * 0.9, len * 0.56, 1, 0.82),
            Mount(-gap * 0.9, -len * 0.56, -1, 0.82), Mount(gap * 0.9, -len * 0.56, 1, 0.82),
        )
        else -> listOf(Mount(-gap, 0.0, -1, 1.0), Mount(gap, 0.0, 1, 1.0))
    }
}

/** How a pod drives. Speeds are in metres a second; [rating] holds the bars the workshop shows. */
class Stats(
    val rating: DoubleArray, val style: PlayStyle,
    @JvmField val top: Double, @JvmField val accel: Double,
    /** How fast it can slide across the road, and how well it holds a bend. */
    @JvmField val sideSpeed: Double, @JvmField val hold: Double,
    @JvmField val brake: Double,
    /** Burn spent each second of boost, and how much of what you earn goes in. */
    @JvmField val burnRate: Double, @JvmField val burnGain: Double,
    @JvmField val boostGain: Double,
    /** What damage is multiplied by, and hull mended each second. */
    @JvmField val armorMul: Double, @JvmField val repairRate: Double,
    @JvmField val slamPower: Double,
    /** How hard it is to push about, and how fast a drift builds sparks. 1 is usual. */
    @JvmField val mass: Double, @JvmField val sparks: Double,
    /** Its ram plate drains the victim's Burn. */
    @JvmField val shock: Boolean,
) {
    operator fun get(s: Stat) = rating[s.ordinal]

    companion object {
        /** What every pod has before its style when pods are even: about what a well-kept one has in the middle of a career. */
        private val EVEN = mapOf(SPEED to 43.0, THRUST to 28.0, TURN to 46.0, GRIP to 76.0, COOL to 42.0, BOOST to 45.0, ARMOR to 47.0, REPAIR to 42.0, RAM to 40.0)
        private const val EVEN_BRAKE = 40.0

        /** [pilot] null stands for someone with no gifts. */
        fun of(b: Build, pilot: Pilot? = null, upkeep: Upkeep? = null): Stats {
            val even = upkeep?.even == true; val style = b.style; var brake = EVEN_BRAKE; val s = DoubleArray(Stat.entries.size)
            fun add(m: Map<Stat, Double>) { for ((k, v) in m) s[k.ordinal] += v }
            if (even) add(EVEN) else {
                for (slot in Slot.entries) {
                    val p = b.part(slot); val level = upkeep?.levels?.get(partKey(slot, p.id)) ?: 0
                    val worn = 0.55 + 0.45 * ((upkeep?.condition?.get(partKey(slot, p.id)) ?: 100.0) / 100)
                    // upgrades and wear only change what a part is good at, never its drawbacks
                    for ((k, v) in p.stats) s[k.ordinal] += if (v > 0) v * (1 + level * 0.12) * (if (slot == Slot.FRAME) 1.0 else worn) else v
                    if (p.brake != null) brake = p.brake * (1 + level * 0.12)
                }
                if (pilot != null) add(Species.of(pilot.species).stats)
            }
            add(style.stats); for (i in s.indices) s[i] = clamp(s[i], 2.0, 100.0)
            fun r(k: Stat) = s[k.ordinal]
            return Stats(
                s, style, top = 80 + r(SPEED) * 0.42, accel = 26 + r(THRUST) * 0.3,
                sideSpeed = 19 + r(TURN) * 0.13 + r(GRIP) * 0.03, hold = 0.86 + r(GRIP) * 0.0065 + (brake - 22) * 0.002, brake = brake,
                burnRate = 0.31 - r(COOL) * 0.0014, burnGain = 0.85 + r(COOL) * 0.003, boostGain = 0.06 + r(BOOST) * 0.0022,
                armorMul = 1.35 - r(ARMOR) * 0.009, repairRate = 0.03 + r(REPAIR) * 0.0016, slamPower = 0.09 + r(RAM) * 0.0022,
                mass = style.mass, sparks = style.sparks, shock = !even && b[Slot.RAM] == "shock",
            )
        }
    }
}
