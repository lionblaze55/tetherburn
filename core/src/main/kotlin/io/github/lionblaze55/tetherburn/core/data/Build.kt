/*
 * A pod as the workshop sees it: the parts bolted on, its shape, tuning, paint and the way it looks.
 */
package io.github.lionblaze55.tetherburn.core.data

import io.github.lionblaze55.tetherburn.core.util.Colour
import io.github.lionblaze55.tetherburn.core.util.Rng
import io.github.lionblaze55.tetherburn.core.util.clamp

/** Rating points out of 100 that parts add to. COOL is shown as "Burn", BOOST as "Boost". */
enum class Stat(val label: String, val short: String = label) {
    SPEED("Top speed", "Speed"), THRUST("Thrust"), TURN("Turning", "Turn"), GRIP("Grip"), COOL("Burn"), BOOST("Boost"), ARMOR("Armor"), REPAIR("Mending", "Mend"), RAM("Ramming", "Ram")
}

/** The colours of a pod. [key] is the name in save files. */
enum class Paint(val key: String, val label: String, val usual: Int) {
    MAIN("c1", "Main", 0xD7261E), SECOND("c2", "Second", 0xF3EEDF), TRIM("c3", "Trim", 0xFFB400), HELMET("helmet", "Details", 0xF3EEDF),
    CANOPY("canopy", "Canopy", 0x21C7FF), GLOW("glow", "Lights", 0x21C7FF), FLAME("flameC", "Flame", 0xFF8A2A), TETHER("tetherC", "Tether", 0x7FF0FF),
    TRAIL("trailC", "Trail", 0x9FE8FF), COCKPIT("k1", "Cockpit main", 0xF3EEDF), COCKPIT_SECOND("k2", "Cockpit second", 0xD7261E),
    DECAL("decalC", "Decal", 0xF3EEDF), UNDERGLOW("underC", "Underglow", 0x21C7FF),
}

/** Choices that change the way a pod looks and sounds. A few add a little to its stats (Stats.kt). */
enum class Look(val key: String, val label: String, val usual: String, vararg val options: Pair<String, String>) {
    NOSE(
        "nose", "Engine nose", "none",
        "none" to "Bare", "spike" to "Lance", "ram" to "Ram plate", "fork" to "Twin fork", "bull" to "Bull bar", "cone" to "Long cone", "teeth" to "Shark jaw",
        "drill" to "Drill", "visor" to "Visor",
    ),
    GREEBLE(
        "greeble", "Engine add-ons", "pipes",
        "none" to "Clean", "pipes" to "Side pipes", "antenna" to "Antennas", "tanks" to "Saddle tanks", "strakes" to "Strakes", "vents" to "Vent banks",
        "rivets" to "Bolt rings", "lights" to "Running lights", "cables" to "Loose cables",
    ),
    SPOILER(
        "spoiler", "Cockpit extras", "none",
        "none" to "None", "lip" to "Lip", "wing" to "Wing", "tall" to "Tall wing", "twin" to "Twin fins", "dorsal" to "Shark fin", "roll" to "Roll hoop",
        "canard" to "Canards",
    ),
    FINISH(
        "finish", "Finish", "gloss",
        "gloss" to "Gloss", "metal" to "Metallic", "matte" to "Matte", "chrome" to "Chrome", "pearl" to "Pearl shift", "candy" to "Candy",
        "raw" to "Raw steel",
    ),
    PATTERN(
        "pattern", "Engine pattern", "stripe",
        "solid" to "Solid", "stripe" to "Center stripe", "twin" to "Twin stripes", "check" to "Checker", "flame" to "Flames", "chev" to "Chevrons",
        "hazard" to "Hazard", "camo" to "Camo", "digital" to "Digital", "splinter" to "Splinter", "fade" to "Fade", "rings" to "Rings", "scales" to "Scales",
        "teeth" to "Shark teeth", "bolt" to "Lightning", "dots" to "Dots", "tiger" to "Tiger", "circuit" to "Circuit", "waves" to "Waves", "hex" to "Hex grid",
    ),
    TRAIL(
        "trail", "Trail", "ion",
        "ion" to "Ion wake", "ember" to "Ember sparks", "smoke" to "Dirty smoke", "plasma" to "Plasma bubbles", "rainbow" to "Spectrum",
        "ghost" to "Ghost mist", "stars" to "Starfall", "none" to "No trail",
    ),
    FLAME(
        "flame", "Flame shape", "jet",
        "jet" to "Jet", "long" to "Long lance", "pulse" to "Pulse", "wide" to "Wide burner", "twin" to "Twin tongue", "ring" to "Shock rings",
    ),
    VOICE(
        "voice", "Engine sound", "turbine",
        "turbine" to "Turbine whine", "rattle" to "Rattling two-stroke", "growl" to "Deep growl", "scream" to "Screamer", "hum" to "Electric hum",
        "wail" to "Siren wail",
    ),
    FONT(
        "font", "Number lettering", "bold",
        "bold" to "Race block", "serif" to "Slab", "italic" to "Speed italic", "mono" to "Stencil",
    ),
    DECAL(
        "decal", "Side decal", "none",
        "none" to "None", "star" to "Star", "bolt" to "Bolt", "flame" to "Flame", "wing" to "Wings", "eye" to "Eye", "sun" to "Sun", "claw" to "Claw marks",
        "crown" to "Crown", "diamond" to "Diamond", "spiral" to "Spiral", "skull" to "Skull", "heart" to "Heart",
    ),
    ;

    fun index(id: String) = options.indexOfFirst { it.first == id }.coerceAtLeast(0)
    fun has(id: String?) = options.any { it.first == id }
}

/** Everything set with a slider. */
enum class Dial(val key: String, val lo: Double, val hi: Double, val usual: Double) {
    ENGINE_SIZE("engScale", 0.75, 1.35, 1.0), ENGINE_LENGTH("engLen", 0.75, 1.4, 1.0), SPACING("spacing", 0.7, 1.5, 1.0), TETHER("tether", 0.6, 1.5, 1.0),
    COCKPIT_SIZE("cockScale", 0.75, 1.35, 1.0), RIDE("ride", 0.6, 1.6, 1.0), FINS("finSize", 0.6, 1.6, 1.0),
    MIX("tMix", -1.0, 1.0, 0.0), GEARING("tGear", -1.0, 1.0, 0.0), STEERING("tSteer", -1.0, 1.0, 0.0), PRESSURE("tBoost", -1.0, 1.0, 0.0),
    STIFFNESS("tRide", -1.0, 1.0, 0.0), BIAS("tBias", -1.0, 1.0, 0.0),
    PATTERN_SIZE("patScale", 0.4, 2.5, 1.0), PATTERN_ANGLE("patAngle", -90.0, 90.0, 0.0), WEAR("wear", 0.0, 1.0, 0.25), GRIME("grime", 0.0, 1.0, 0.15),
    DECAL_PLACE("decalPos", -2.0, 2.0, 0.0), DECAL_SIZE("decalSize", 0.6, 1.6, 1.0), FLAME_LENGTH("flameLen", 0.5, 1.8, 1.0), PITCH("pitch", 0.6, 1.6, 1.0),
}

/**
 * One pod. Anything missing from a map is at its usual setting. [splitPaint] gives the cockpit its
 * own colours and pattern.
 */
data class Build(
    val name: String = "First Pod", val number: Int = 7,
    val parts: Map<Slot, String> = emptyMap(), val looks: Map<Look, String> = emptyMap(),
    val paints: Map<Paint, Int> = emptyMap(), val dials: Map<Dial, Double> = emptyMap(),
    val splitPaint: Boolean = false, val cockpitPattern: String = "solid", val underglow: Boolean = false,
) {
    operator fun get(s: Slot): String = parts[s] ?: s.starter.id
    operator fun get(l: Look): String = looks[l] ?: l.usual
    operator fun get(p: Paint): Int = paints[p] ?: p.usual
    operator fun get(d: Dial): Double = dials[d] ?: d.usual
    fun part(s: Slot): Part = s.part(get(s))

    fun with(s: Slot, id: String) = copy(parts = parts + (s to id))
    fun with(l: Look, id: String) = copy(looks = looks + (l to id))
    fun with(p: Paint, colour: Int) = copy(paints = paints + (p to colour))
    fun with(d: Dial, v: Double) = copy(dials = dials + (d to clamp(v, d.lo, d.hi)))
    fun with(l: Livery) = copy(paints = paints + l.paints, looks = looks + l.looks, dials = dials + (Dial.WEAR to l.wear) + (Dial.GRIME to l.grime))
}

/** Who drives. The two shape sliders, [feature] and [build], run from 0 to 1. */
data class Pilot(
    val name: String = "Rook", val species: String = "human",
    val skin: Int = 0xD9A27C, val eyes: Int = 0x4A3424, val hair: Int = 0x3A2A1C, val suit: Int = 0x2A2FB0, val trim: Int = 0xFFB400,
    val headgear: String = "cap", val feature: Double = 0.5, val build: Double = 0.5,
) {
    companion object {
        val HEADGEAR = listOf("none" to "No helmet", "cap" to "Open cap", "full" to "Full helmet", "goggles" to "Goggles", "crest" to "Crested helmet")
    }
}

/** A ready-made paint scheme. */
class Livery(val name: String, val paints: Map<Paint, Int>, val looks: Map<Look, String>, val wear: Double, val grime: Double)

object Liveries {
    /** [b] in colours that go together, by luck. */
    fun surprise(b: Build, r: Rng = Rng((Math.random() * 1e9).toInt())): Build {
        val h = r.next() * 360
        fun hue(from: Double, s: Double, l: Double) = Colour.fromHsl(from % 360, s, l)
        val paints = mapOf(
            Paint.MAIN to hue(h, 0.55 + r.next() * 0.45, 0.3 + r.next() * 0.3), Paint.SECOND to if (r.chance(0.4)) r.pick(listOf(0xF3EEDF, 0x14161C)) else hue(h + 150 + r.next() * 80, 0.75, 0.55), Paint.TRIM to hue(h + 35, 0.9, 0.55),
            Paint.GLOW to hue(h + r.next() * 90, 0.9, 0.62), Paint.TETHER to hue(h + r.next() * 90, 0.95, 0.65), Paint.TRAIL to hue(h + r.next() * 90, 0.9, 0.65), Paint.FLAME to hue(r.range(5.0, 48.0), 1.0, 0.55),
            Paint.HELMET to r.pick(SWATCHES), Paint.CANOPY to hue(r.next() * 360, 0.7, 0.55), Paint.COCKPIT to hue(h + 180, 0.6, 0.5), Paint.COCKPIT_SECOND to hue(h, 0.7, 0.5),
        )
        val dials = mapOf(Dial.PATTERN_SIZE to r.range(0.6, 1.8), Dial.PATTERN_ANGLE to if (r.chance(0.5)) r.int(-45, 45).toDouble() else 0.0, Dial.WEAR to r.next() * r.next(), Dial.GRIME to r.next() * r.next())
        fun any(l: Look) = r.pick(l.options.toList()).first
        return b.copy(paints = b.paints + paints, dials = b.dials + dials, looks = b.looks + (Look.PATTERN to any(Look.PATTERN)) + (Look.FINISH to any(Look.FINISH)), cockpitPattern = any(Look.PATTERN))
    }

    /** The colours offered everywhere a colour is picked. */
    val SWATCHES = listOf(
        0xF3EEDF, 0xC8C9C4, 0x5B6168, 0x14161C, 0xD7261E, 0xFF5A1F, 0xFFB400, 0xF3E23A, 0x8CCB2C, 0x178A4A,
        0x12B7A6, 0x21C7FF, 0x1F6FE0, 0x2A2FB0, 0x7F3FE0, 0xE23FA8, 0xFF8FB2, 0xA56A3A, 0x6B3D1E, 0x2B4A3A,
    )

    val ALL = listOf(
        Livery(
            "Ochre Wasp",
            mapOf(Paint.MAIN to 0xFFB400, Paint.SECOND to 0x14161C, Paint.TRIM to 0xD7261E, Paint.GLOW to 0xFFB400, Paint.FLAME to 0xFF5A1F, Paint.TETHER to 0xFFD96A, Paint.TRAIL to 0xFFB400),
            mapOf(Look.PATTERN to "hazard", Look.FINISH to "gloss", Look.TRAIL to "ember"), wear = 0.4, grime = 0.3,
        ),
        Livery(
            "Cold Chrome",
            mapOf(Paint.MAIN to 0xC8C9C4, Paint.SECOND to 0x1F6FE0, Paint.TRIM to 0x21C7FF, Paint.GLOW to 0x21C7FF, Paint.FLAME to 0x58A8FF, Paint.TETHER to 0x7FF0FF, Paint.TRAIL to 0x9FE8FF),
            mapOf(Look.PATTERN to "fade", Look.FINISH to "chrome", Look.TRAIL to "ghost"), wear = 0.05, grime = 0.0,
        ),
        Livery(
            "Hot Rod",
            mapOf(Paint.MAIN to 0x14161C, Paint.SECOND to 0xFF5A1F, Paint.TRIM to 0xFFB400, Paint.GLOW to 0xFF5A1F, Paint.FLAME to 0xFF8A2A, Paint.TETHER to 0xFF8A2A, Paint.TRAIL to 0xFF5A1F),
            mapOf(Look.PATTERN to "flame", Look.FINISH to "candy", Look.TRAIL to "ember"), wear = 0.1, grime = 0.05,
        ),
        Livery(
            "Junk Runner",
            mapOf(Paint.MAIN to 0xA56A3A, Paint.SECOND to 0x5B6168, Paint.TRIM to 0x8CCB2C, Paint.GLOW to 0x8CCB2C, Paint.FLAME to 0xFFB400, Paint.TETHER to 0x8CCB2C, Paint.TRAIL to 0x5B6168),
            mapOf(Look.PATTERN to "splinter", Look.FINISH to "raw", Look.TRAIL to "smoke"), wear = 0.9, grime = 0.7,
        ),
        Livery(
            "Reef Shark",
            mapOf(Paint.MAIN to 0x12B7A6, Paint.SECOND to 0xF3EEDF, Paint.TRIM to 0x14161C, Paint.GLOW to 0x12B7A6, Paint.FLAME to 0x12B7A6, Paint.TETHER to 0x7FF0FF, Paint.TRAIL to 0x12B7A6),
            mapOf(Look.PATTERN to "teeth", Look.FINISH to "pearl", Look.TRAIL to "plasma"), wear = 0.1, grime = 0.05,
        ),
        Livery(
            "Royal Check",
            mapOf(Paint.MAIN to 0x2A2FB0, Paint.SECOND to 0xF3EEDF, Paint.TRIM to 0xFFB400, Paint.GLOW to 0xF3EEDF, Paint.FLAME to 0x7F3FE0, Paint.TETHER to 0xE23FA8, Paint.TRAIL to 0xFFFFFF),
            mapOf(Look.PATTERN to "check", Look.FINISH to "gloss", Look.TRAIL to "rainbow"), wear = 0.05, grime = 0.0,
        ),
        Livery(
            "Night Ops",
            mapOf(Paint.MAIN to 0x14161C, Paint.SECOND to 0x2B4A3A, Paint.TRIM to 0x5B6168, Paint.GLOW to 0xD7261E, Paint.FLAME to 0xD7261E, Paint.TETHER to 0xD7261E, Paint.TRAIL to 0xD7261E),
            mapOf(Look.PATTERN to "digital", Look.FINISH to "matte", Look.TRAIL to "none"), wear = 0.2, grime = 0.2,
        ),
        Livery(
            "Candy Storm",
            mapOf(Paint.MAIN to 0xE23FA8, Paint.SECOND to 0x7F3FE0, Paint.TRIM to 0xF3E23A, Paint.GLOW to 0xF3E23A, Paint.FLAME to 0xE23FA8, Paint.TETHER to 0xF3E23A, Paint.TRAIL to 0xE23FA8),
            mapOf(Look.PATTERN to "bolt", Look.FINISH to "candy", Look.TRAIL to "plasma"), wear = 0.05, grime = 0.0,
        ),
        Livery(
            "Tiger Lily",
            mapOf(Paint.MAIN to 0xFF5A1F, Paint.SECOND to 0x14161C, Paint.TRIM to 0xF3EEDF, Paint.GLOW to 0xFFB400, Paint.FLAME to 0xFF5A1F, Paint.TETHER to 0xFFB400, Paint.TRAIL to 0xFF8A2A),
            mapOf(Look.PATTERN to "tiger", Look.FINISH to "metal", Look.TRAIL to "ember"), wear = 0.15, grime = 0.1,
        ),
        Livery(
            "Mainframe",
            mapOf(Paint.MAIN to 0x178A4A, Paint.SECOND to 0x14161C, Paint.TRIM to 0x8CCB2C, Paint.GLOW to 0x8CCB2C, Paint.FLAME to 0x8CCB2C, Paint.TETHER to 0x8CCB2C, Paint.TRAIL to 0x8CCB2C),
            mapOf(Look.PATTERN to "circuit", Look.FINISH to "matte", Look.TRAIL to "stars"), wear = 0.05, grime = 0.05,
        ),
    )
}
