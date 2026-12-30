/*
 * How each kind of place looks: its colours, light, sky and what stands beside the road.
 */
package io.github.lionblaze55.tetherburn.core.gfx.world

import io.github.lionblaze55.tetherburn.core.data.Biome
import io.github.lionblaze55.tetherburn.core.gfx.world.Prop.*
import io.github.lionblaze55.tetherburn.core.util.Colour
import io.github.lionblaze55.tetherburn.core.util.V3

/** What lies beside the road: canyon walls, open dunes, city towers, or nothing at all. */
enum class Style { CANYON, DUNE, CITY, VOID }

/** A planet in the sky. [turn] and [up] are where, [size] its radius, all in radians. */
class Planet(val turn: Double, val up: Double, val size: Double, colour: Int, val ringed: Boolean = false) { val colour = Colour.rgb(colour) }

/** Something flat and endless below the course, [y] metres from its lowest point. */
class Liquid(val kind: Kind, val y: Double, colour: Int, colour2: Int) {
    enum class Kind { WATER, LAVA, CLOUD }
    val colour = Colour.rgb(colour); val colour2 = Colour.rgb(colour2)
}

/** [sky] runs from straight up to the horizon. [curb], [cloth], [leaf], [gem] and [lights] are colours things pick from. */
class Scenery(
    sky: List<V3>, val sun: V3, val shade: V3, sunDir: V3, val fog: Double, ink: Int,
    ground: Int, ground2: Int, wall: Int, wall2: Int, cap: Int, road: Int, road2: Int, metal: Int,
    val curb: List<V3>, val cloth: List<V3>, val leaf: List<V3> = emptyList(), val gem: List<V3> = emptyList(), val lights: List<V3> = emptyList(),
    /** How tall the walls are, in metres. */
    val height: Double, val style: Style, val props: List<Prop>, val planks: Boolean = false,
    /** Which row of far hills is drawn, 0 for none. */
    val skyline: Int, skylineColour: Int, val clouds: Double, val stars: Double = 0.0, val aurora: Double = 0.0, val sunSize: Double = 0.0, sunColour: Int? = null,
    val planets: List<Planet> = emptyList(), val liquid: Liquid? = null,
    /** Made of metal rather than rock. */
    val scrap: Boolean = false,
) {
    val zenith = sky[0]; val middle = sky[1]; val horizon = sky[2]; val sunDir = sunDir.norm(); val ink = Colour.rgb(ink)
    val ground = Colour.rgb(ground); val ground2 = Colour.rgb(ground2); val wall = Colour.rgb(wall); val wall2 = Colour.rgb(wall2); val cap = Colour.rgb(cap)
    val road = Colour.rgb(road); val road2 = Colour.rgb(road2); val metal = Colour.rgb(metal); val skylineColour = Colour.rgb(skylineColour); val sunColour = sunColour?.let(Colour::rgb) ?: V3(1.0, 0.99, 0.92)
    val walled get() = style == Style.CANYON
    /** A road in the air, with nothing under it. */
    val floating get() = style == Style.CITY || style == Style.VOID
    val builtUp get() = floating || scrap

    companion object {
        fun of(b: Biome) = ALL.getValue(b)
        private fun colours(vararg c: Int) = c.map(Colour::rgb)

        /** The desert the menus are set in. */
        val PADDOCK = Scenery(
            sky = colours(0x1A7F9F, 0x63C6C0, 0xFFE6B4), sun = V3(1.07, 1.01, 0.93), shade = V3(0.62, 0.44, 0.72), sunDir = V3(-0.55, 0.8, 0.62), fog = 1.0 / 900, ink = 0x2B1030,
            ground = 0xF3B570, ground2 = 0xE79A58, wall = 0xE8764C, wall2 = 0xF6A469, cap = 0xFFCF90, road = 0xDC9A63, road2 = 0xCC8450, metal = 0x5B6B8C,
            curb = colours(0xFFF3DA, 0xE2443A), cloth = colours(0xFFD23F, 0x2FB8B0), height = 23.0, style = Style.CANYON, props = emptyList(), skyline = 1, skylineColour = 0xD9826C, clouds = 0.8,
            planets = listOf(Planet(2.7, 0.36, 0.17, 0xFFD9A8, ringed = true), Planet(3.5, 0.3, 0.05, 0xFFF0D8)),
        )

        private val ALL = mapOf(
            Biome.DESERT to Scenery(
                sky = colours(0x1A7F9F, 0x63C6C0, 0xFFE6B4), sun = V3(1.07, 1.01, 0.93), shade = V3(0.62, 0.44, 0.72), sunDir = V3(0.5, 0.95, -0.35), fog = 1.0 / 900, ink = 0x2B1030,
                ground = 0xF3B570, ground2 = 0xE79A58, wall = 0xE8764C, wall2 = 0xF6A469, cap = 0xFFCF90, road = 0xDC9A63, road2 = 0xCC8450, metal = 0x5B6B8C,
                curb = colours(0xFFF3DA, 0xE2443A), cloth = colours(0xFFD23F, 0x2FB8B0),
                height = 23.0, style = Style.CANYON, props = listOf(STACK, STACK, HOODOO, FLAGS, SKELETON, DOME, MAST, HULL),
                skyline = 1, skylineColour = 0xD9826C, clouds = 0.6, sunSize = 0.05,
                planets = listOf(Planet(0.9, 0.34, 0.12, 0xFFD9A8), Planet(1.35, 0.2, 0.045, 0xFFF0D8)),
            ),
            Biome.SALT to Scenery(
                sky = colours(0x5A8DF0, 0xFFC0D6, 0xFFF3E6), sun = V3(1.03, 1.0, 1.0), shade = V3(0.72, 0.66, 0.96), sunDir = V3(-0.55, 0.85, -0.5), fog = 1.0 / 1500, ink = 0x2D2456,
                ground = 0xFDF1F1, ground2 = 0xF5DDE4, wall = 0xDC86AE, wall2 = 0xF5B7C9, cap = 0xFFF0F0, road = 0xF1DBE5, road2 = 0xE6C9D9, metal = 0x6A6FB0,
                curb = colours(0xFFFFFF, 0x2F6BD8), cloth = colours(0x2F6BD8, 0xFF7A59),
                height = 5.0, style = Style.DUNE, props = listOf(MONOLITH, FLAGS, SALTPILE, SALTPILE, HULL, DISH, MAST),
                skyline = 2, skylineColour = 0xD9A3CF, clouds = 0.5, sunSize = 0.045,
                planets = listOf(Planet(-0.5, 0.3, 0.2, 0xFFB0A0, ringed = true)),
            ),
            Biome.VOLCANO to Scenery(
                sky = colours(0x2A0F30, 0x93203C, 0xFF8233), sun = V3(1.18, 0.98, 0.84), shade = V3(0.6, 0.42, 0.74), sunDir = V3(0.45, 0.8, 0.55), fog = 1.0 / 800, ink = 0x13050F,
                ground = 0x7A4356, ground2 = 0x643349, wall = 0x613857, wall2 = 0x8A4660, cap = 0xA45A62, road = 0x8B6169, road2 = 0x74505C, metal = 0x5C4A62,
                curb = colours(0xFFD23F, 0x2C1628), cloth = colours(0xFFD23F, 0xFF5D3A),
                height = 20.0, style = Style.CANYON, props = listOf(SPIRE, SPIRE, LAVAFALL, STACK, FLAGS),
                skyline = 3, skylineColour = 0x4A1A38, clouds = 0.5, sunSize = 0.0,
                liquid = Liquid(Liquid.Kind.LAVA, -9.0, 0xFF5A1C, 0xFFC83A),
            ),
            Biome.ICE to Scenery(
                sky = colours(0x1B4DB6, 0x6FB9F0, 0xE9FCFF), sun = V3(1.04, 1.03, 1.0), shade = V3(0.55, 0.62, 0.96), sunDir = V3(-0.4, 0.85, 0.6), fog = 1.0 / 950, ink = 0x0F2150,
                ground = 0xF6FCFF, ground2 = 0xDFF2FB, wall = 0x86D0F0, wall2 = 0xBFEBFA, cap = 0xFFFFFF, road = 0xB4DBF0, road2 = 0x9BCBE6, metal = 0x4A6AA0,
                curb = colours(0xFFFFFF, 0xFF5470), cloth = colours(0xFF5470, 0xFFD23F),
                height = 22.0, style = Style.CANYON, props = listOf(SHARD, SHARD, SPIRE, PINE, FLAGS),
                skyline = 3, skylineColour = 0x8FC4EC, clouds = 0.3, aurora = 0.8, sunSize = 0.04,
                planets = listOf(Planet(0.7, 0.42, 0.07, 0xE8F4FF)),
            ),
            Biome.JUNGLE to Scenery(
                sky = colours(0x1F9F9C, 0x9CE2B4, 0xFFF8C8), sun = V3(1.06, 1.04, 0.92), shade = V3(0.44, 0.6, 0.66), sunDir = V3(0.5, 0.95, 0.4), fog = 1.0 / 750, ink = 0x10302B,
                ground = 0xA3D14A, ground2 = 0x86BD3E, wall = 0xC98A58, wall2 = 0xDDA66C, cap = 0x8FCB45, road = 0xCFA068, road2 = 0xBD8A54, metal = 0x7A6A50,
                curb = colours(0xFFF5CC, 0xE8588F), cloth = colours(0xE8588F, 0xFFD23F), leaf = colours(0x3F9F4C, 0x62BB45, 0x94D23F, 0xEA6AA2),
                height = 12.0, style = Style.CANYON, props = listOf(TREE, TREE, TREE, TREE, STACK, BUSH, BUSH, DOME, MAST, HULL),
                skyline = 3, skylineColour = 0x6FB890, clouds = 0.9, sunSize = 0.045,
                liquid = Liquid(Liquid.Kind.WATER, -13.0, 0x2F9A98, 0x6FD6C0),
            ),
            Biome.CITY to Scenery(
                sky = colours(0x0A1140, 0x1F4790, 0x36C6BA), sun = V3(1.05, 1.12, 1.25), shade = V3(0.55, 0.58, 0.92), sunDir = V3(-0.45, 0.8, -0.5), fog = 1.0 / 800, ink = 0x050822,
                ground = 0x22356E, ground2 = 0x1B2C60, wall = 0x2B4B90, wall2 = 0x3A68B4, cap = 0x4D86CC, road = 0x4A5C92, road2 = 0x3F4F84, metal = 0x33508E,
                curb = colours(0xFF8F3C, 0x1B2452), cloth = colours(0xFF8F3C, 0x4FF0E0), lights = colours(0xFFD76A, 0xFF8F3C, 0x55F0E2),
                height = 30.0, style = Style.CITY, props = listOf(TOWER, TOWER, TOWER, SIGN),
                skyline = 4, skylineColour = 0x1D5A94, clouds = 0.0, stars = 0.6, sunSize = 0.0,
                planets = listOf(Planet(0.5, 0.4, 0.09, 0xFFE9B8)),
            ),
            Biome.SWAMP to Scenery(
                sky = colours(0x438A84, 0xA8D2A4, 0xF0F5CA), sun = V3(1.05, 1.05, 0.95), shade = V3(0.5, 0.6, 0.7), sunDir = V3(0.5, 0.85, 0.55), fog = 1.0 / 480, ink = 0x13271F,
                ground = 0x8AA650, ground2 = 0x728F43, wall = 0x8A7A54, wall2 = 0xA4935F, cap = 0x8FB052, road = 0xB89766, road2 = 0xA38355, metal = 0x7A6448,
                curb = colours(0xF5EECB, 0x4D8F6A), cloth = colours(0xFF8F3C, 0xF5EECB), leaf = colours(0x4D8A55, 0x6DA353, 0x93B84C, 0xC9A04C),
                height = 3.0, style = Style.DUNE, props = listOf(MANGROVE, MANGROVE, MANGROVE, HUT, BUSH, HULL, MAST), planks = true,
                skyline = 3, skylineColour = 0x8FBB9C, clouds = 0.4, sunSize = 0.05,
                liquid = Liquid(Liquid.Kind.WATER, -2.2, 0x3C8076, 0x7FBF9C),
            ),
            Biome.SKY to Scenery(
                sky = colours(0x2A74DE, 0x88CAFF, 0xFFF6E0), sun = V3(1.05, 1.03, 0.98), shade = V3(0.62, 0.67, 0.97), sunDir = V3(0.5, 0.9, -0.4), fog = 1.0 / 1700, ink = 0x1C2A60,
                ground = 0x86CF6C, ground2 = 0x6FBB5C, wall = 0xCB9C78, wall2 = 0xE0B88F, cap = 0x8ED470, road = 0xECE4D4, road2 = 0xDCD2C0, metal = 0x8FA0C8,
                curb = colours(0xFFFFFF, 0xFF9A1C), cloth = colours(0xFF5D5D, 0xFF9A1C), leaf = colours(0x4FAE5A, 0x78C955, 0xA8DC58, 0xFF8FB0),
                height = 0.0, style = Style.VOID, props = listOf(ISLE, ISLE, SKYDOCK, SKYDOCK),
                skyline = 0, skylineColour = 0xB9DCFF, clouds = 1.0, sunSize = 0.05,
                planets = listOf(Planet(-0.8, 0.45, 0.1, 0xFFFFFF, ringed = true)),
                liquid = Liquid(Liquid.Kind.CLOUD, -75.0, 0xDFEEFF, 0xFFFFFF),
            ),
            Biome.CRYSTAL to Scenery(
                sky = colours(0x241F5C, 0xB8467F, 0xFFB880), sun = V3(1.12, 1.0, 0.98), shade = V3(0.54, 0.44, 0.84), sunDir = V3(-0.55, 0.75, 0.45), fog = 1.0 / 800, ink = 0x140B30,
                ground = 0x6B569A, ground2 = 0x5B4787, wall = 0x75599F, wall2 = 0x9A6FB4, cap = 0xB98AC0, road = 0x8A78AE, road2 = 0x79679E, metal = 0x5A4F8C,
                curb = colours(0x52E6DA, 0x2A1D56), cloth = colours(0x52E6DA, 0xFFE27A), gem = colours(0x52E6DA, 0xFF7AB8, 0xFFE27A),
                height = 15.0, style = Style.CANYON, props = listOf(GEM, GEM, GEM, SHARD, STACK),
                skyline = 3, skylineColour = 0x5A2F74, clouds = 0.35, stars = 0.8, sunSize = 0.0,
                planets = listOf(Planet(0.6, 0.36, 0.15, 0xFFD0B0, ringed = true)),
            ),
            Biome.ASH to Scenery(
                sky = colours(0x8B8A94, 0xCBC6C2, 0xF6EFE4), sun = V3(1.04, 1.02, 1.0), shade = V3(0.54, 0.51, 0.6), sunDir = V3(0.6, 0.75, 0.35), fog = 1.0 / 850, ink = 0x151318,
                ground = 0xC5BEB6, ground2 = 0xB0A8A1, wall = 0x8F8882, wall2 = 0xAAA29A, cap = 0xCFC8BF, road = 0xAAA29B, road2 = 0x98908A, metal = 0x5D5A62,
                curb = colours(0xF6EFE4, 0xE0352B), cloth = colours(0xE0352B, 0xE0352B),
                height = 6.0, style = Style.DUNE, props = listOf(MONOLITH, RUIN, RUIN, HOODOO, FLAGS, HULL, HULL),
                skyline = 2, skylineColour = 0xA49D9A, clouds = 0.5, sunSize = 0.11, sunColour = 0xE0352B,
            ),
            Biome.SCRAP to Scenery(
                scrap = true,
                sky = colours(0xD9862A, 0xF5C04C, 0xFFF3BA), sun = V3(1.06, 1.01, 0.92), shade = V3(0.58, 0.46, 0.68), sunDir = V3(-0.5, 0.85, 0.5), fog = 1.0 / 700, ink = 0x291311,
                ground = 0xCF9455, ground2 = 0xBB8047, wall = 0xB5532F, wall2 = 0x3F8A92, cap = 0xDCB13C, road = 0xA88562, road2 = 0x957352, metal = 0x8A5A44,
                curb = colours(0xFFD23F, 0x2A1A1C), cloth = colours(0x2FB8B0, 0xE2443A),
                height = 9.0, style = Style.DUNE, props = listOf(CONTAINERS, CONTAINERS, CRANE, JUNK, JUNK, PIPE),
                skyline = 4, skylineColour = 0xD99A4A, clouds = 0.6, sunSize = 0.06,
            ),
            Biome.MESA to Scenery(
                sky = colours(0x3B3DA0, 0xFF8270, 0xFFE596), sun = V3(1.08, 1.0, 0.94), shade = V3(0.62, 0.43, 0.78), sunDir = V3(0.55, 0.8, 0.45), fog = 1.0 / 950, ink = 0x24103C,
                ground = 0xEC9F5E, ground2 = 0xDD874C, wall = 0xD9543E, wall2 = 0xF38E54, cap = 0xFFC57E, road = 0xCF7D55, road2 = 0xBD6846, metal = 0x5D5690,
                curb = colours(0xFFFFFF, 0x22A59F), cloth = colours(0x2FD0C4, 0xFFD23F),
                height = 21.0, style = Style.CANYON, props = listOf(STANDS, STANDS, HOODOO, FLAGS, STACK),
                skyline = 1, skylineColour = 0xB8527A, clouds = 0.7, sunSize = 0.07,
                planets = listOf(Planet(-0.7, 0.3, 0.14, 0xFFD9B0), Planet(-1.05, 0.2, 0.05, 0xFFFFFF)),
            ),
            Biome.ARENA to Scenery(
                sky = colours(0x3A5FA8, 0xE8B8A0, 0xFFF0CC), sun = V3(1.08, 1.02, 0.92), shade = V3(0.58, 0.5, 0.78), sunDir = V3(0.45, 0.95, 0.4), fog = 1.0 / 1300, ink = 0x1B2450,
                ground = 0xD8B878, ground2 = 0xC8A464, wall = 0xD8A878, wall2 = 0xEEC898, cap = 0xE8CC90, road = 0xC4A078, road2 = 0xB49068, metal = 0x5E6A88,
                curb = colours(0xF4EAD4, 0x2F7F9C), cloth = colours(0x2F7F9C, 0xE8803C),
                height = 2.5, style = Style.DUNE, props = listOf(DOME, DOME, DOME, MAST, DISH, FLAGS, CONTAINERS, STANDS),
                skyline = 1, skylineColour = 0xB88A78, clouds = 0.5, sunSize = 0.05, planets = listOf(Planet(0.7, 0.32, 0.17, 0xF0C8A8, ringed = true), Planet(1.3, 0.2, 0.05, 0xFFF0DC)),
            ),
            Biome.COAST to Scenery(
                sky = colours(0x0F7FD8, 0x6FD8EE, 0xFFF7D6), sun = V3(1.08, 1.04, 0.94), shade = V3(0.5, 0.58, 0.86), sunDir = V3(-0.5, 0.9, 0.45), fog = 1.0 / 1300, ink = 0x123050,
                ground = 0xFBE7AE, ground2 = 0xF0D48F, wall = 0xE2A878, wall2 = 0xF2C796, cap = 0xFFF0C0, road = 0xE8C68C, road2 = 0xDAB477, metal = 0x4C86A8,
                curb = colours(0xFFFFFF, 0x18A7B5), cloth = colours(0xFF6B5E, 0x18A7B5), leaf = colours(0x2FA35A, 0x55BE4C, 0x8FD54B, 0xFFB03C),
                height = 3.0, style = Style.DUNE, props = listOf(PALM, PALM, DOME, HUT, MAST, FLAGS, HULL),
                skyline = 2, skylineColour = 0x7CCFC4, clouds = 0.8, sunSize = 0.055, planets = listOf(Planet(0.8, 0.3, 0.2, 0xE4F4F8, ringed = true)),
                liquid = Liquid(Liquid.Kind.WATER, -2.4, 0x17A6BE, 0xD8FFF4),
            ),
            Biome.MAPLE to Scenery(
                sky = colours(0x4F86C6, 0xFFC78F, 0xFFF0CF), sun = V3(1.1, 1.0, 0.9), shade = V3(0.6, 0.45, 0.62), sunDir = V3(0.55, 0.8, -0.4), fog = 1.0 / 800, ink = 0x331326,
                ground = 0xE9A93F, ground2 = 0xD98F2F, wall = 0x9A6A58, wall2 = 0xB98268, cap = 0xE6B24A, road = 0xC78F63, road2 = 0xB57D52, metal = 0x7A5546,
                curb = colours(0xFFF1D2, 0xB8322C), cloth = colours(0xB8322C, 0xFFF1D2), leaf = colours(0xE4572E, 0xF28F2B, 0xF7C22F, 0xB8322C),
                height = 11.0, style = Style.CANYON, props = listOf(TREE, TREE, TREE, TREE, STACK, BUSH, MAST, HULL),
                skyline = 3, skylineColour = 0xC97A5C, clouds = 0.6, sunSize = 0.06,
                liquid = Liquid(Liquid.Kind.WATER, -11.0, 0x2C7F93, 0xBCE9E0),
            ),
            Biome.FACTORY to Scenery(
                scrap = true,
                sky = colours(0x2B5B5E, 0x7FA88A, 0xF4E3A6), sun = V3(1.08, 1.03, 0.9), shade = V3(0.48, 0.5, 0.66), sunDir = V3(0.4, 0.9, 0.5), fog = 1.0 / 650, ink = 0x14201F,
                ground = 0x8E9C86, ground2 = 0x7A8975, wall = 0xB0803C, wall2 = 0x4E7F7C, cap = 0xE0AC44, road = 0x7E8C8C, road2 = 0x6D7B7D, metal = 0x55686E,
                curb = colours(0xFFD23F, 0x22302F), cloth = colours(0xFFD23F, 0xE2443A), lights = colours(0xFFE07A, 0xFF9A3C, 0x9CF2D0),
                height = 8.0, style = Style.DUNE, props = listOf(ARM, ARM, CHIMNEY, CHIMNEY, PIPE, CONTAINERS, DISH),
                skyline = 4, skylineColour = 0x6D917F, clouds = 0.7, sunSize = 0.05,
            ),
            Biome.PEAK to Scenery(
                sky = colours(0x3A3A9E, 0xE77BA8, 0xFFD79A), sun = V3(1.14, 1.0, 0.92), shade = V3(0.54, 0.5, 0.92), sunDir = V3(-0.6, 0.7, 0.4), fog = 1.0 / 1100, ink = 0x1C1648,
                ground = 0xFFF1F4, ground2 = 0xF6D9E6, wall = 0x7A6DB8, wall2 = 0x9E8ACB, cap = 0xFFFFFF, road = 0xD8C4E2, road2 = 0xC6AED6, metal = 0x5C569A,
                curb = colours(0xFFFFFF, 0xFF7A3C), cloth = colours(0xFF7A3C, 0x2FC4C4),
                height = 24.0, style = Style.CANYON, props = listOf(PINE, PINE, PINE, SPIRE, SHARD, FLAGS, DISH, DOME),
                skyline = 3, skylineColour = 0xA86FB0, clouds = 0.8, stars = 0.25, sunSize = 0.07, planets = listOf(Planet(0.9, 0.42, 0.06, 0xFFF3E0)),
            ),
            Biome.NIGHT to Scenery(
                sky = colours(0x0B1440, 0x234A8C, 0x6FA6C8), sun = V3(0.95, 1.05, 1.25), shade = V3(0.42, 0.44, 0.82), sunDir = V3(0.5, 0.85, -0.45), fog = 1.0 / 900, ink = 0x070B26,
                ground = 0x8E92C4, ground2 = 0x7A7DB2, wall = 0x6C62A0, wall2 = 0x877BB8, cap = 0xA9ACDA, road = 0x7E7CAE, road2 = 0x6E6B9D, metal = 0x47528C,
                curb = colours(0xF3E9C8, 0xE2643A), cloth = colours(0xE2643A, 0x55F0E2),
                height = 5.0, style = Style.DUNE, props = listOf(CACTUS, CACTUS, SKELETON, SKELETON, HULL, DOME, MAST),
                skyline = 1, skylineColour = 0x3A3F78, clouds = 0.2, stars = 1.0, sunSize = 0.0, planets = listOf(Planet(0.5, 0.36, 0.16, 0xF4F0D8), Planet(1.1, 0.5, 0.04, 0xFFB890)),
            ),
            Biome.CANYON to Scenery(
                sky = colours(0x0E8C9C, 0x7BE0D0, 0xFFF2D8), sun = V3(1.08, 1.02, 0.95), shade = V3(0.55, 0.45, 0.8), sunDir = V3(-0.45, 0.95, 0.3), fog = 1.0 / 950, ink = 0x2A1040,
                ground = 0xF3C6A4, ground2 = 0xE6AC8A, wall = 0xC4456E, wall2 = 0xF7D9B0, cap = 0xF8D8B4, road = 0xD99C8A, road2 = 0xC98775, metal = 0x4E5AA0,
                curb = colours(0xFFFFFF, 0x7A3CC0), cloth = colours(0x7A3CC0, 0xFFD23F),
                height = 27.0, style = Style.CANYON, props = listOf(HOODOO, HOODOO, STACK, STACK, DOME, MAST, FLAGS),
                skyline = 1, skylineColour = 0xC77C9C, clouds = 0.9, sunSize = 0.05, planets = listOf(Planet(-0.6, 0.35, 0.1, 0xFFF0E0, ringed = true)),
            ),
            Biome.FORGE to Scenery(
                scrap = true,
                sky = colours(0x160A18, 0x5A1A24, 0xFF6A24), sun = V3(1.2, 0.96, 0.8), shade = V3(0.5, 0.36, 0.56), sunDir = V3(-0.45, 0.85, -0.45), fog = 1.0 / 700, ink = 0x0C0509,
                ground = 0x5A4650, ground2 = 0x4A3843, wall = 0x6B4A46, wall2 = 0x3F4656, cap = 0xC98A3A, road = 0x6E6670, road2 = 0x5E5661, metal = 0x4A4F60,
                curb = colours(0xFFB02E, 0x1C1218), cloth = colours(0xFFB02E, 0xFF5A2C), lights = colours(0xFFB02E, 0xFF6A2C, 0xFFE07A),
                height = 8.0, style = Style.DUNE, props = listOf(CHIMNEY, CHIMNEY, ARM, PIPE, CRANE, JUNK),
                skyline = 4, skylineColour = 0x3A1418, clouds = 0.6, sunSize = 0.0,
                liquid = Liquid(Liquid.Kind.LAVA, -4.5, 0xFF5A1C, 0xFFC83A),
            ),
            Biome.BLIZZARD to Scenery(
                sky = colours(0x6E86A8, 0xB4C6D8, 0xE8F0F4), sun = V3(1.0, 1.02, 1.05), shade = V3(0.6, 0.66, 0.84), sunDir = V3(0.4, 0.95, -0.3), fog = 1.0 / 430, ink = 0x1C2A40,
                ground = 0xEEF4F8, ground2 = 0xDCE6EE, wall = 0x7E92A8, wall2 = 0x9FB2C4, cap = 0xFFFFFF, road = 0xC4D2DE, road2 = 0xB2C2D0, metal = 0x4C5C74,
                curb = colours(0xFFD23F, 0x24303E), cloth = colours(0xFF5A3C, 0xFFD23F),
                height = 18.0, style = Style.CANYON, props = listOf(PINE, SPIRE, SPIRE, SHARD, HULL, DISH),
                skyline = 3, skylineColour = 0xA9BACB, clouds = 1.0, sunSize = 0.0,
            ),
            Biome.SUNSET to Scenery(
                sky = colours(0x4A2A86, 0xF0618A, 0xFFC46A), sun = V3(1.16, 1.0, 0.9), shade = V3(0.62, 0.42, 0.78), sunDir = V3(-0.55, 0.75, 0.45), fog = 1.0 / 1000, ink = 0x220A36,
                ground = 0x6A3A78, ground2 = 0x5A2F6A, wall = 0x8A4A8C, wall2 = 0xC86A8E, cap = 0xFFB07A, road = 0x9C7A9E, road2 = 0x8A698E, metal = 0x6A4688,
                curb = colours(0xFFF0D0, 0x5AD0E0), cloth = colours(0x5AD0E0, 0xFFD23F), lights = colours(0xFFE07A, 0xFF7AB0, 0x5AD0E0),
                height = 30.0, style = Style.CITY, props = listOf(TOWER, TOWER, TOWER, SIGN, SKYDOCK),
                skyline = 4, skylineColour = 0xA04A80, clouds = 0.7, stars = 0.2, sunSize = 0.1, sunColour = 0xFFE9A0,
            ),
            Biome.REEF to Scenery(
                sky = colours(0x10313C, 0x2E7C7C, 0xE8D88A), sun = V3(1.05, 1.05, 0.95), shade = V3(0.42, 0.5, 0.7), sunDir = V3(0.55, 0.75, 0.4), fog = 1.0 / 700, ink = 0x0A1C26,
                ground = 0xD8C08C, ground2 = 0xC4A974, wall = 0x5C7480, wall2 = 0x7C94A0, cap = 0xB4C490, road = 0xA8A08C, road2 = 0x968E7C, metal = 0x3E6470,
                curb = colours(0xFFF3DA, 0xE8506A), cloth = colours(0xE8506A, 0xFFD23F), gem = colours(0xFF6A7E, 0xFF9E5A, 0xC06AD8), leaf = colours(0x2F7F5A, 0x4C9A5A, 0x86B04C, 0xE0A040),
                height = 4.0, style = Style.DUNE, props = listOf(CORAL, CORAL, CORAL, MAST, HULL, SKELETON),
                skyline = 3, skylineColour = 0x2C5C60, clouds = 1.0, sunSize = 0.0,
                liquid = Liquid(Liquid.Kind.WATER, -2.2, 0x1C6070, 0xA8E0D0),
            ),
            Biome.SPACE to Scenery(
                sky = colours(0x05040F, 0x1C1048, 0x5A2480), sun = V3(1.12, 1.06, 1.1), shade = V3(0.5, 0.46, 0.9), sunDir = V3(-0.5, 0.8, 0.5), fog = 1.0 / 2600, ink = 0x05030F,
                ground = 0x7C6AB0, ground2 = 0x6C5AA0, wall = 0x5E5490, wall2 = 0x8274B4, cap = 0xB4A4E0, road = 0x5A52A8, road2 = 0x4C4496, metal = 0x6E66C0,
                curb = colours(0xFF6AD0, 0x5AF0F0), cloth = colours(0xFFD23F, 0xFF6AD0), lights = colours(0xFF6AD0, 0x5AF0F0, 0xFFE07A), gem = colours(0xFF6AD0, 0x5AF0F0, 0xFFE07A),
                height = 0.0, style = Style.VOID, props = listOf(ASTEROID, ASTEROID, ASTEROID, SATELLITE, SKYDOCK),
                skyline = 0, skylineColour = 0x2A1858, clouds = 0.0, stars = 1.0, aurora = 0.7, sunSize = 0.0, planets = listOf(Planet(0.4, 0.3, 0.3, 0xFF9E6A, ringed = true), Planet(2.6, 0.35, 0.12, 0x7AD0FF)),
            ),
        )
    }
}
