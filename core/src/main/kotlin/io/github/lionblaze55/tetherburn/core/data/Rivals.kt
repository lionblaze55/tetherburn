/*
 * The other racers: their names, and how a random one is put together.
 */
package io.github.lionblaze55.tetherburn.core.data

import io.github.lionblaze55.tetherburn.core.util.Colour
import io.github.lionblaze55.tetherburn.core.util.Rng
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

object Rivals {
    val NAMES = listOf(
        "Marlo Vex", "Ida Quench", "Tobin Rusk", "Sable Orr", "Kesh Dunmore", "Nell Harrow", "Jax Oriel", "Pim Tallow", "Greta Sunder",
        "Oskar Ve", "Fen Calloway", "Bruna Tace", "Dex Morrow", "Lio Ashgrove", "Wren Kaddo", "Uzzo Prell", "Tavi Mook", "Corra Lisk",
    )

    fun pilot(rng: Rng, name: String): Pilot {
        val sp = rng.pick(Species.ALL)
        return Pilot(
            name, sp.id, skin = rng.pick(sp.skins), eyes = rng.pick(sp.eyes), hair = rng.pick(sp.hair), suit = rng.pick(Liveries.SWATCHES),
            trim = rng.pick(Liveries.SWATCHES), headgear = rng.pick(Pilot.HEADGEAR).first, feature = rng.next(), build = rng.next(),
        )
    }

    /** A random pod with parts to suit [tier] (0 the cheapest, 3 the best). */
    fun build(rng: Rng, tier: Int, name: String): Build {
        val parts = LinkedHashMap<Slot, String>()
        for (s in Slot.entries) {
            val last = s.parts.size - 1
            val lo = floor(last * max(0.0, tier * 0.34 - 0.1)).toInt(); val hi = ceil(last * min(1.0, 0.14 + tier * 0.32)).toInt()
            // any style, with one of the free engines at the bottom and a bought one at the top
            parts[s] = s.parts[if (s == Slot.ENGINE) rng.int(if (tier < 2) 0 else 4, if (tier < 1) 3 else 7) else rng.int(lo, hi)].id
        }
        if (rng.chance(0.55)) parts[Slot.FRAME] = "twin"
        val looks = LinkedHashMap<Look, String>()
        for (l in listOf(Look.NOSE, Look.GREEBLE, Look.SPOILER, Look.FINISH, Look.PATTERN, Look.TRAIL, Look.FLAME, Look.VOICE, Look.DECAL)) looks[l] = rng.pick(l.options.asList()).first
        val hue = rng.next() * 360
        val main = Colour.fromHsl(hue, 0.45 + rng.next() * 0.5, 0.3 + rng.next() * 0.3)
        val second = if (rng.chance(0.5)) Colour.fromHsl((hue + 180 + rng.next() * 60) % 360, 0.7, 0.55) else rng.pick(listOf(0xF3EEDF, 0x14161C, 0xC8C9C4))
        val glow = Colour.fromHsl((hue + rng.next() * 80) % 360, 0.9, 0.65)
        val paints = mapOf(
            Paint.MAIN to main, Paint.SECOND to second, Paint.TRIM to Colour.fromHsl((hue + 40) % 360, 0.9, 0.55), Paint.GLOW to glow, Paint.TETHER to glow,
            Paint.FLAME to Colour.fromHsl(rng.range(8.0, 40.0), 1.0, 0.55), Paint.TRAIL to glow, Paint.HELMET to rng.pick(Liveries.SWATCHES), Paint.DECAL to second,
        )
        val wear = rng.next() * 0.7; val grime = rng.next() * 0.5; val number = rng.int(1, 99)
        val dials = mapOf(
            Dial.WEAR to wear, Dial.GRIME to grime, Dial.PATTERN_SIZE to rng.range(0.7, 1.5), Dial.ENGINE_SIZE to rng.range(0.9, 1.15), Dial.ENGINE_LENGTH to rng.range(0.9, 1.2),
            Dial.SPACING to rng.range(0.85, 1.25), Dial.TETHER to rng.range(0.8, 1.3), Dial.COCKPIT_SIZE to rng.range(0.9, 1.15),
        )
        return Build(name, number, parts, looks, paints, dials)
    }
}
