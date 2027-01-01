/*
 * Adds up a pod's parts, shape, tuning and pilot into how it drives.
 */
package io.github.lionblaze55.tetherburn.core.data

import io.github.lionblaze55.tetherburn.core.data.Stat.*
import io.github.lionblaze55.tetherburn.core.util.clamp
import io.github.lionblaze55.tetherburn.core.util.roundInt
import kotlin.math.abs
import kotlin.math.max

/** Metres a second to the number on the dial. */
const val DIAL_SPEED = 5.0

/**
 * How far parts have been upgraded (0 to 2) and how worn they are (100 is as new). Both go by [partKey]; what is missing is
 * as bought. With [even] none of that counts, and every pod is as good as the next: see [Stats.even].
 */
class Upkeep(val levels: Map<String, Int> = emptyMap(), val condition: Map<String, Double> = emptyMap(), val even: Boolean = false) { companion object { val EVEN = Upkeep(even = true) } }
fun partKey(s: Slot, id: String) = "${s.key}:$id"

/** A tuning slider: what turning it up adds to each stat. */
class Tuning(val dial: Dial, val label: String, val about: String, val effect: Map<Stat, Double>)

val TUNING = listOf(
    Tuning(Dial.MIX, "Fuel mix", "Rich makes more power and burns through your meter", mapOf(THRUST to 8.0, SPEED to 3.0, COOL to -10.0)),
    Tuning(Dial.GEARING, "Gearing", "Long gears trade launch for top speed", mapOf(SPEED to 8.0, THRUST to -10.0)),
    Tuning(Dial.STEERING, "Steering rate", "Quick steering costs hold", mapOf(TURN to 9.0, GRIP to -8.0)),
    Tuning(Dial.PRESSURE, "Boost pressure", "Harder kick, shorter burn", mapOf(BOOST to 12.0, COOL to -7.0)),
    Tuning(Dial.STIFFNESS, "Repulsor stiffness", "Stiff holds bends better but rides rough", mapOf(GRIP to 7.0, ARMOR to -4.0)),
    Tuning(Dial.BIAS, "Brake bias", "Tighter drifts, less hold outside them", mapOf(GRIP to -4.0)),
)

/** What the cosmetic noses, add-ons and cockpit extras do. */
private val EXTRAS: Map<Look, Map<String, Map<Stat, Double>>> = mapOf(
    Look.NOSE to mapOf(
        "ram" to mapOf(ARMOR to 3.0, SPEED to -1.0, RAM to 6.0), "spike" to mapOf(SPEED to 1.0, RAM to 3.0), "bull" to mapOf(ARMOR to 5.0, SPEED to -1.0, RAM to 8.0),
        "cone" to mapOf(SPEED to 2.0, ARMOR to -1.0), "fork" to mapOf(TURN to 1.0, RAM to 2.0), "teeth" to mapOf(ARMOR to 2.0, RAM to 4.0),
        "drill" to mapOf(RAM to 6.0, SPEED to -1.0), "visor" to mapOf(GRIP to 1.0),
    ),
    Look.SPOILER to mapOf(
        "wing" to mapOf(GRIP to 3.0, SPEED to -1.0), "tall" to mapOf(GRIP to 5.0, SPEED to -2.0), "lip" to mapOf(GRIP to 1.0), "twin" to mapOf(GRIP to 2.0),
        "dorsal" to mapOf(GRIP to 1.0), "roll" to mapOf(ARMOR to 2.0), "canard" to mapOf(TURN to 2.0),
    ),
    Look.GREEBLE to mapOf(
        "tanks" to mapOf(BOOST to 2.0), "vents" to mapOf(COOL to 3.0), "pipes" to mapOf(THRUST to 1.0), "strakes" to mapOf(GRIP to 1.0),
        "rivets" to mapOf(ARMOR to 1.0), "cables" to mapOf(REPAIR to 2.0),
    ),
)

/** Length and radius of each engine, in metres. */
val ENGINE_LENGTH = mapOf("scrapjet" to 4.6, "longbore" to 6.2, "stack" to 4.4, "ramscoop" to 4.6, "blade" to 5.8, "hammer" to 4.6, "vanguard" to 5.6, "sunspear" to 6.8)
val ENGINE_RADIUS = mapOf("scrapjet" to 1.02, "longbore" to 0.84, "stack" to 1.2, "ramscoop" to 1.1, "blade" to 1.08, "hammer" to 1.45, "vanguard" to 1.08, "sunspear" to 1.04)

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
    val rating: DoubleArray, val kg: Int, val mass: Double,
    @JvmField val top: Double, @JvmField val accel: Double,
    /** How fast it can slide across the road, and how well it holds a bend. */
    @JvmField val sideSpeed: Double, @JvmField val hold: Double,
    @JvmField val brake: Double,
    /** Burn spent each second of boost, and how much of what you earn goes in. */
    @JvmField val burnRate: Double, @JvmField val burnGain: Double,
    @JvmField val boostGain: Double,
    /** What damage is multiplied by, and hull mended each second. */
    @JvmField val armorMul: Double, @JvmField val repairRate: Double,
    @JvmField val slamPower: Double, @JvmField val halfWidth: Double,
    /** Its ram plate drains the victim's Burn. */
    @JvmField val shock: Boolean,
) {
    operator fun get(s: Stat) = rating[s.ordinal]

    companion object {
        /**
         * What a point of each stat is worth, in two lots: what makes a pod quick, measured over many laps, and the rest. An
         * even pod gets the same total in each, so its parts decide what it is good at, and not how good it is.
         */
        private val LOTS = listOf(mapOf(SPEED to 0.42, THRUST to 0.096, COOL to 0.087, BOOST to 0.066) to 27.0, mapOf(TURN to 1.0, GRIP to 1.0, ARMOR to 1.0, REPAIR to 1.0, RAM to 1.0) to 250.0)
        private fun even(s: DoubleArray) { for ((worth, total) in LOTS) repeat(6) { val k = total / worth.entries.sumOf { (i, w) -> s[i.ordinal] * w }; for (i in worth.keys) s[i.ordinal] = clamp(s[i.ordinal] * k, 8.0, 100.0) } }

        /** [pilot] null stands for someone of 80 kg with no gifts. */
        fun of(b: Build, pilot: Pilot? = null, upkeep: Upkeep? = null): Stats {
            val even = upkeep?.even == true; val kept = upkeep?.takeUnless { even }
            val s = DoubleArray(Stat.entries.size)
            fun add(k: Stat, v: Double) { s[k.ordinal] += v }
            fun addAll(m: Map<Stat, Double>, by: Double = 1.0) { for ((k, v) in m) s[k.ordinal] += v * by }
            var kg = 0.0; var brake = 22.0
            val frame = b.part(Slot.FRAME)
            for (slot in Slot.entries) {
                val p = b.part(slot); val level = kept?.levels?.get(partKey(slot, p.id)) ?: 0
                val worn = 0.55 + 0.45 * ((kept?.condition?.get(partKey(slot, p.id)) ?: 100.0) / 100)
                kg += if (slot == Slot.ENGINE) p.kg * frame.engineWeight else p.kg
                // upgrades and wear only change what a part is good at, never its drawbacks
                for ((k, v) in p.stats) add(k, if (v > 0) v * (1 + level * 0.12) * (if (slot == Slot.FRAME) 1.0 else worn) else v)
                if (p.brake != null) brake = p.brake * (1 + level * 0.12)
            }
            val size = b[Dial.ENGINE_SIZE] - 1; val length = b[Dial.ENGINE_LENGTH] - 1; val spacing = b[Dial.SPACING] - 1
            val tether = b[Dial.TETHER] - 1; val cockpit = b[Dial.COCKPIT_SIZE] - 1; val ride = b[Dial.RIDE] - 1; val fins = b[Dial.FINS] - 1
            add(GRIP, spacing * 24); add(TURN, -spacing * 16)
            add(TURN, -tether * 14); add(GRIP, tether * 6)
            add(SPEED, length * 10); add(THRUST, size * 22); add(TURN, -length * 8)
            kg += size * 260 + length * 120 + cockpit * 90
            add(ARMOR, cockpit * 16 + size * 12); add(RAM, size * 14)
            add(GRIP, -ride * 18); add(SPEED, ride * 3); add(GRIP, fins * 8); add(SPEED, -fins * 4)
            for (t in TUNING) { addAll(t.effect, b[t.dial]); if (t.dial == Dial.BIAS) brake *= 1 + 0.4 * b[t.dial] }
            for ((look, options) in EXTRAS) options[b[look]]?.let { addAll(it) }
            if (pilot != null) { val sp = Species.of(pilot.species); addAll(sp.stats); kg += sp.kg * (0.85 + 0.3 * pilot.build) } else kg += 80
            val weight = clamp((kg - 460) / 560, 0.0, 1.0)
            add(THRUST, -weight * 14); add(TURN, -weight * 10); add(RAM, weight * 14)
            for (i in s.indices) s[i] = clamp(s[i], 2.0, 100.0)
            if (even) even(s)
            var half = 0.0
            for (m in engineLayout(b)) half = max(half, abs(m.x) + ENGINE_RADIUS.getValue(b[Slot.ENGINE]) * b[Dial.ENGINE_SIZE] * m.size)
            if (b[Slot.FRAME] == "wing") half += 0.3
            if (b[Slot.RAM] != "none") half += 0.12
            fun r(k: Stat) = s[k.ordinal]
            return Stats(
                s, roundInt(kg), kg, top = 80 + r(SPEED) * 0.42, accel = 26 + r(THRUST) * 0.3,
                sideSpeed = 19 + r(TURN) * 0.13 + r(GRIP) * 0.03, hold = 0.86 + r(GRIP) * 0.0065 + (brake - 22) * 0.002, brake = brake,
                burnRate = 0.31 - r(COOL) * 0.0014, burnGain = 0.85 + r(COOL) * 0.003, boostGain = 0.06 + r(BOOST) * 0.0022,
                armorMul = 1.35 - r(ARMOR) * 0.009, repairRate = 0.03 + r(REPAIR) * 0.0016, slamPower = 0.09 + r(RAM) * 0.0022,
                halfWidth = max(1.2, half * 0.86), shock = b[Slot.RAM] == "shock",
            )
        }
    }
}
