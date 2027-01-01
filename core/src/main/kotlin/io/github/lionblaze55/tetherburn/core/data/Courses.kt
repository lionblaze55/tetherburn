/*
 * The courses, and the cups they are raced in. Each course is a loop of corner points and a list of set
 * pieces to lay out around it; sim/Track.kt turns that into a road, sim/Pieces.kt fills in the set pieces and
 * gfx/world builds the scenery for its kind of place.
 */
package io.github.lionblaze55.tetherburn.core.data

import io.github.lionblaze55.tetherburn.core.data.Feature.*
import io.github.lionblaze55.tetherburn.core.sim.Track

/** A stretch of road with something to do on it. [length] is in metres. */
enum class Feature(val length: Double) {
    /** A narrow canyon. */ SLOT(130.0),
    /** The road splits round a rock fin: one tight, rich lane and one wide lane with rocks. */ FORK(210.0),
    /** A kicker over a gap. */ JUMP(150.0),
    /** Stone pillars to weave through. */ PILLARS(280.0),
    TUNNEL(210.0),
    /** A wide bowl scattered with rocks. */ BASIN(190.0),
    /** Spiked balls rolling from side to side. */ MOVER(170.0),
    /** Vents that erupt on a timer. */ GEYSER(170.0),
    /** Stacks of crates to smash. */ CRATES(120.0),
    /** Boost pads on alternating sides. */ ZIP(290.0),
    /** Rows of rounded bumps to fly between. */ WHOOPS(276.0),
    /** Twisters that wander across and throw you up. */ TWISTERS(260.0),
    /** A wide gap with floating repulsors to bounce on. */ BOUNCE(330.0),
    /** Water, or lava where it's hot, that washes over one side and then the other. */ TIDE(270.0),
    /** The road curls up at both sides. */ PIPE(280.0),
    /** The same with a river along the bottom, and a wind that races down it. */ JETSTREAM(320.0),
    /** Wrecking balls swinging across. */ WRECKERS(230.0),
    /** Charged air that lifts pods so high they hardly steer. */ AURORA(230.0),
    /** Marsh gas on alternating sides. It chokes engines, and burns if you boost. */ GAS(330.0),
    /** Boulders rolling towards you. */ BOULDERS(300.0),
    /** Magnets in the road, some pulling your way and some not. */ MAGLANES(260.0),
    /** Heavy presses that come down in turn. */ PRESSES(240.0),
    /** Trucks going your way, slower than you. */ TRAFFIC(400.0),
    /** Trucks going both ways. */ ONCOMING(400.0),
    /** Three forks in a row. */ BRAID(420.0),
    /** Worms arching over the road. */ WORMS(200.0),
    /** A mass driver that throws you over a wide gap. */ LAUNCHER(400.0),
    /** Gusts of wind from one side and then the other. */ GALE(300.0),
    /** Lightning that strikes where it glows. */ BOLTS(240.0),
    /** The road goes all the way over. */ LOOP(260.0),
}

/** What kind of place a course is in. It sets the scenery and the colours. */
enum class Biome { DESERT, SALT, VOLCANO, ICE, JUNGLE, CITY, SWAMP, SKY, CRYSTAL, ASH, SCRAP, MESA, ARENA, COAST, MAPLE, FACTORY, PEAK, NIGHT, CANYON, FORGE, BLIZZARD, SUNSET, REEF, SPACE }

/** How hard the courses in a cup are. */
enum class Grade(val label: String) { /** One idea to a course. */ BEGINNER("Beginner"), /** Ideas mixed together. */ SKILLED("Skilled"), /** Everything at once. */ EXPERT("Expert") }

/** Four courses raced one after the other. */
enum class Cup(val label: String, val grade: Grade, private vararg val ids: String) {
    FRONTIER("Frontier Cup", Grade.BEGINNER, "bantam", "ochre", "verdance", "salt"),
    DRIFTER("Drifter Cup", Grade.BEGINNER, "tide", "amber", "scrap", "ash"),
    TORRENT("Torrent Cup", Grade.SKILLED, "frost", "sink", "works", "cinder"),
    EMBER("Ember Cup", Grade.SKILLED, "neon", "skyhook", "glass", "gullet"),
    TEMPEST("Tempest Cup", Grade.EXPERT, "storm", "somer", "forge", "white"),
    ECLIPSE("Eclipse Cup", Grade.EXPERT, "rush", "reef", "crown", "aphelion");

    val courses by lazy { ids.map { Course.of(it)!! } }
    companion object { fun of(c: Course) = entries.first { c.id in it.ids } }
}

/**
 * [halfWidth] is the usual distance from the middle of the road to its edge, in metres. [rocks] is how
 * likely loose rocks are between the set pieces, [height] and [hills] lift the road. [points] are x and z.
 */
class Course(
    val id: String, val name: String, val place: String, val biome: Biome, val seed: Int, val halfWidth: Double,
    val features: List<Feature>, val rocks: Double, val height: Double, val hills: Double, val points: List<Pair<Double, Double>>,
    /** Shrinks or stretches the whole loop. */
    val scale: Double = 1.0,
    /** What to look out for, in a sentence. */
    val note: String = "",
    /** How many laps it is usually raced over. */
    val laps: Int = 3,
    /** How high the road is at each of [points], instead of rolling [hills]. */
    val climb: List<Double> = emptyList(),
    /** No walls to keep you on the road. */
    val open: Boolean = false,
    /** Goes up when the road or what is on it changes, so that best laps on the old one don't count. */
    val layout: Int = 1,
    /** Puts things on the road by hand, instead of scattering them between the set pieces. */
    val lay: (Track.() -> Unit)? = null,
) {
    companion object {
        fun of(id: String?) = ALL.firstOrNull { it.id == id }
        val ALL = listOf(
            // --- Frontier Cup ---
            Course(
                "bantam", "Bantam Bowl", "Frontier arena", Biome.ARENA, seed = 7, halfWidth = 20.0,
                listOf(ZIP, JUMP, ZIP),
                rocks = 0.25, height = 4.0, hills = 4.0, layout = 2, scale = 0.82, laps = 5,
                note = "A short oval with strips of boost to weave between.",
                points = listOf(
                    0.0 to 0.0, 440.0 to -40.0, 860.0 to -20.0, 1120.0 to 150.0, 1160.0 to 420.0, 940.0 to 620.0,
                    560.0 to 560.0, 220.0 to 640.0, -120.0 to 600.0, -280.0 to 380.0, -220.0 to 130.0,
                ),
            ),
            Course(
                "ochre", "Ochre Gorge", "Red canyon", Biome.DESERT, seed = 11, halfWidth = 14.0,
                listOf(SLOT, JUMP, SLOT, FORK, CRATES, TUNNEL, SLOT),
                rocks = 0.4, height = 0.0, hills = 30.0, layout = 4,
                note = "Narrow canyons, and a fork with a tight lane and a wide one.",
                points = listOf(
                    0.0 to 0.0, 400.0 to -60.0, 800.0 to -40.0, 1100.0 to 100.0, 1180.0 to 380.0, 1000.0 to 560.0,
                    720.0 to 480.0, 560.0 to 300.0, 340.0 to 320.0, 320.0 to 560.0, 560.0 to 720.0, 800.0 to 760.0,
                    880.0 to 980.0, 640.0 to 1120.0, 300.0 to 1060.0, 60.0 to 860.0, -60.0 to 560.0, -300.0 to 480.0,
                    -480.0 to 660.0, -720.0 to 560.0, -700.0 to 240.0, -440.0 to 40.0,
                ),
            ),
            Course(
                "verdance", "Verdance Run", "Green hills", Biome.JUNGLE, seed = 67, halfWidth = 15.0,
                listOf(BOUNCE, PILLARS, CRATES, BOUNCE, JUMP),
                rocks = 0.45, height = 26.0, hills = 18.0, layout = 4,
                note = "Bounce across the ravines on floating repulsors.",
                points = listOf(
                    0.0 to 0.0, 280.0 to 90.0, 560.0 to 30.0, 700.0 to -200.0, 1000.0 to -300.0, 1300.0 to -140.0,
                    1240.0 to 160.0, 960.0 to 180.0, 860.0 to 420.0, 1120.0 to 560.0, 1160.0 to 840.0, 880.0 to 960.0,
                    640.0 to 780.0, 400.0 to 860.0, 420.0 to 1120.0, 140.0 to 1220.0, -120.0 to 1040.0, -40.0 to 760.0,
                    -300.0 to 640.0, -560.0 to 760.0, -760.0 to 540.0, -560.0 to 300.0, -300.0 to 300.0, -280.0 to 40.0,
                ),
            ),
            Course(
                "salt", "Salt Mirror", "White salt flat", Biome.SALT, seed = 23, halfWidth = 23.0,
                listOf(TWISTERS, ZIP, BASIN, TWISTERS, JUMP, CRATES),
                rocks = 0.35, height = 0.0, hills = 3.0, scale = 0.8, layout = 4,
                note = "Wide and flat out. Twisters throw you in the air, which fills Burn.",
                points = listOf(
                    0.0 to 0.0, 700.0 to -30.0, 1400.0 to -20.0, 1900.0 to 70.0, 2060.0 to 320.0, 1840.0 to 580.0,
                    1380.0 to 820.0, 920.0 to 1060.0, 520.0 to 1240.0, 160.0 to 1200.0, -20.0 to 940.0, -100.0 to 620.0,
                    -240.0 to 340.0, -420.0 to 180.0, -340.0 to 20.0,
                ),
            ),
            // --- Drifter Cup ---
            Course(
                "tide", "Low Tide", "Shore of a drowned moon", Biome.COAST, seed = 211, halfWidth = 16.0,
                listOf(TIDE, JUMP, TIDE, CRATES, ZIP),
                rocks = 0.35, height = 5.0, hills = 5.0, layout = 4,
                note = "Waves wash over the road and draw back. Surf along the front of them, and keep out of the deep.",
                points = listOf(
                    0.0 to 0.0, 420.0 to -60.0, 840.0 to -20.0, 1240.0 to -100.0, 1640.0 to -40.0, 1920.0 to 140.0,
                    1940.0 to 400.0, 1680.0 to 520.0, 1300.0 to 430.0, 940.0 to 500.0, 620.0 to 390.0, 320.0 to 480.0,
                    80.0 to 660.0, -240.0 to 640.0, -420.0 to 410.0, -380.0 to 140.0, -200.0 to 10.0,
                ),
            ),
            Course(
                "amber", "Amber Falls", "Autumn river", Biome.MAPLE, seed = 223, halfWidth = 14.0,
                listOf(JETSTREAM, JUMP, JETSTREAM, CRATES, JETSTREAM),
                rocks = 0.35, height = 20.0, hills = 0.0, layout = 4,
                note = "Ride the wind that races down the river, or climb the sides.",
                points = listOf(
                    0.0 to 0.0, 380.0 to 40.0, 700.0 to -80.0, 1040.0 to -40.0, 1260.0 to 200.0, 1160.0 to 480.0,
                    860.0 to 560.0, 600.0 to 440.0, 340.0 to 520.0, 280.0 to 800.0, 500.0 to 1000.0, 460.0 to 1280.0,
                    160.0 to 1360.0, -120.0 to 1200.0, -100.0 to 900.0, -340.0 to 760.0, -600.0 to 860.0, -780.0 to 640.0,
                    -640.0 to 380.0, -380.0 to 300.0, -260.0 to 60.0,
                ),
                climb = listOf(50.0, 48.0, 42.0, 36.0, 28.0, 18.0, 12.0, 10.0, 6.0, 0.0, -6.0, -10.0, -8.0, 0.0, 6.0, 14.0, 20.0, 28.0, 38.0, 46.0, 52.0),
            ),
            Course(
                "scrap", "Rustbelt Yards", "Scrapyard under cranes", Biome.SCRAP, seed = 167, halfWidth = 13.0,
                listOf(WRECKERS, CRATES, SLOT, WRECKERS, JUMP, CRATES),
                rocks = 0.5, height = 10.0, hills = 12.0, layout = 4,
                note = "Wrecking balls swing across the road, and there are crates to smash everywhere.",
                points = listOf(
                    0.0 to 0.0, 360.0 to 0.0, 700.0 to -80.0, 960.0 to 40.0, 960.0 to 320.0, 760.0 to 460.0,
                    860.0 to 700.0, 1100.0 to 820.0, 1040.0 to 1080.0, 740.0 to 1140.0, 520.0 to 960.0, 300.0 to 1060.0,
                    60.0 to 960.0, -60.0 to 700.0, -300.0 to 620.0, -520.0 to 780.0, -760.0 to 620.0, -700.0 to 320.0,
                    -440.0 to 200.0, -400.0 to -40.0,
                ),
            ),
            Course(
                "ash", "Ashveil Dunes", "Grey dunes and ruins", Biome.ASH, seed = 149, halfWidth = 17.0,
                listOf(WHOOPS, JUMP, WHOOPS, BASIN, WHOOPS),
                rocks = 0.4, height = 6.0, hills = 14.0, laps = 2, layout = 4,
                note = "Rows of dunes to fly between. Time in the air fills Burn.",
                points = listOf(
                    0.0 to 0.0, 500.0 to -60.0, 980.0 to -40.0, 1400.0 to 120.0, 1500.0 to 440.0, 1260.0 to 640.0,
                    880.0 to 600.0, 520.0 to 640.0, 380.0 to 900.0, 620.0 to 1100.0, 1020.0 to 1120.0, 1220.0 to 1340.0,
                    1000.0 to 1580.0, 560.0 to 1560.0, 200.0 to 1400.0, -80.0 to 1160.0, -100.0 to 820.0, -340.0 to 600.0,
                    -620.0 to 460.0, -700.0 to 180.0, -440.0 to -10.0,
                ),
            ),
            // --- Torrent Cup ---
            Course(
                "frost", "Hollowfrost", "Glacier gorge", Biome.ICE, seed = 51, halfWidth = 14.0,
                listOf(AURORA, TUNNEL, JUMP, BOULDERS, SLOT, AURORA),
                rocks = 0.3, height = 10.0, hills = 22.0, layout = 6,
                note = "Aurora fields lift you high and loose over the glacier, with snowballs rolling at you.",
                points = listOf(
                    0.0 to 0.0, 320.0 to 60.0, 620.0 to -40.0, 860.0 to -220.0, 1160.0 to -180.0, 1280.0 to 100.0,
                    1060.0 to 280.0, 760.0 to 220.0, 560.0 to 340.0, 760.0 to 520.0, 1080.0 to 520.0, 1240.0 to 740.0,
                    1040.0 to 960.0, 720.0 to 900.0, 480.0 to 720.0, 260.0 to 800.0, 280.0 to 1060.0, 20.0 to 1180.0,
                    -220.0 to 980.0, -160.0 to 660.0, -60.0 to 400.0, -300.0 to 280.0, -420.0 to 60.0, -220.0 to -60.0,
                ),
            ),
            Course(
                "sink", "Sinkmire", "Fog swamp on stilts", Biome.SWAMP, seed = 97, halfWidth = 12.0,
                listOf(GAS, BOUNCE, FORK, GAS, PILLARS, GAS),
                rocks = 0.45, height = 8.0, hills = 8.0, scale = 1.12, layout = 5,
                note = "Marsh gas chokes your engines. Boost through it and it goes up like a rocket.",
                points = listOf(
                    0.0 to 0.0, 340.0 to 40.0, 640.0 to -60.0, 900.0 to -20.0, 1100.0 to 180.0, 960.0 to 420.0,
                    700.0 to 380.0, 520.0 to 520.0, 620.0 to 760.0, 900.0 to 820.0, 1060.0 to 1020.0, 840.0 to 1200.0,
                    520.0 to 1120.0, 300.0 to 940.0, 60.0 to 1040.0, -200.0 to 980.0, -320.0 to 720.0, -160.0 to 480.0,
                    -380.0 to 300.0, -600.0 to 420.0, -760.0 to 200.0, -560.0 to -40.0, -260.0 to -40.0,
                ),
            ),
            Course(
                "works", "Assembly Nine", "Engine factory", Biome.FACTORY, seed = 227, halfWidth = 14.0,
                listOf(MAGLANES, PRESSES, TUNNEL, MAGLANES, MOVER, PRESSES),
                rocks = 0.3, height = 14.0, hills = 8.0, layout = 3,
                note = "Magnets pull both ways and presses come down in turn. Pick your lane.",
                points = listOf(
                    0.0 to 0.0, 420.0 to 0.0, 820.0 to 0.0, 960.0 to 140.0, 960.0 to 420.0, 1100.0 to 560.0,
                    1420.0 to 560.0, 1560.0 to 700.0, 1560.0 to 980.0, 1420.0 to 1120.0, 1000.0 to 1120.0, 860.0 to 980.0,
                    720.0 to 840.0, 420.0 to 840.0, 280.0 to 980.0, 280.0 to 1240.0, 140.0 to 1380.0, -160.0 to 1380.0,
                    -300.0 to 1240.0, -300.0 to 840.0, -300.0 to 440.0, -300.0 to 140.0, -180.0 to 0.0,
                ),
            ),
            Course(
                "cinder", "Cinder Maw", "Lava fields", Biome.VOLCANO, seed = 37, halfWidth = 14.0,
                listOf(GEYSER, TIDE, SLOT, JUMP, TIDE, GEYSER),
                rocks = 0.55, height = 40.0, hills = 26.0, layout = 5,
                note = "Lava washes over the road. Its heat fills Burn and cooks your hull.",
                points = listOf(
                    0.0 to 0.0, 300.0 to -80.0, 600.0 to -20.0, 760.0 to 200.0, 640.0 to 420.0, 380.0 to 420.0,
                    280.0 to 260.0, 120.0 to 300.0, 140.0 to 560.0, 400.0 to 660.0, 700.0 to 620.0, 940.0 to 700.0,
                    980.0 to 980.0, 720.0 to 1100.0, 420.0 to 960.0, 180.0 to 1040.0, -60.0 to 900.0, -260.0 to 640.0,
                    -220.0 to 360.0, -420.0 to 200.0, -640.0 to 340.0, -820.0 to 180.0, -680.0 to -60.0, -340.0 to -60.0,
                ),
            ),
            // --- Ember Cup ---
            Course(
                "neon", "Undercity Loop", "Neon city at night", Biome.CITY, seed = 83, halfWidth = 14.0,
                listOf(TRAFFIC, TUNNEL, TRAFFIC, JUMP, FORK, TRAFFIC),
                rocks = 0.4, height = 56.0, hills = 12.0, scale = 1.15, layout = 4,
                note = "Weave through the freight haulers, high above the city.",
                points = listOf(
                    0.0 to 0.0, 500.0 to 0.0, 1000.0 to 0.0, 1140.0 to 140.0, 1140.0 to 500.0, 1000.0 to 640.0,
                    700.0 to 640.0, 560.0 to 760.0, 560.0 to 1040.0, 420.0 to 1180.0, 60.0 to 1180.0, -80.0 to 1040.0,
                    -80.0 to 800.0, -220.0 to 660.0, -560.0 to 660.0, -700.0 to 520.0, -700.0 to 140.0, -560.0 to 0.0,
                    -280.0 to 0.0,
                ),
            ),
            Course(
                "skyhook", "Skyhook Pass", "Mountain at dusk", Biome.PEAK, seed = 229, halfWidth = 15.0,
                listOf(LAUNCHER, PIPE, WHOOPS, PIPE, JUMP, CRATES),
                rocks = 0.4, height = 30.0, hills = 0.0, layout = 3,
                note = "A mass driver throws you up the mountain. Snowy half-pipes bring you back down.",
                points = listOf(
                    0.0 to 0.0, 400.0 to -40.0, 800.0 to -40.0, 1200.0 to 20.0, 1440.0 to 220.0, 1420.0 to 520.0,
                    1160.0 to 640.0, 1120.0 to 900.0, 1340.0 to 1100.0, 1240.0 to 1360.0, 940.0 to 1420.0, 700.0 to 1240.0,
                    660.0 to 940.0, 460.0 to 760.0, 180.0 to 820.0, 20.0 to 1060.0, -260.0 to 1080.0, -440.0 to 860.0,
                    -380.0 to 560.0, -460.0 to 280.0, -300.0 to 60.0,
                ),
                climb = listOf(0.0, 0.0, 20.0, 44.0, 60.0, 66.0, 60.0, 54.0, 46.0, 38.0, 30.0, 24.0, 20.0, 16.0, 14.0, 10.0, 8.0, 6.0, 4.0, 2.0, 0.0),
            ),
            Course(
                "glass", "Glasswake", "Crystal fields at dusk", Biome.CRYSTAL, seed = 131, halfWidth = 13.0,
                listOf(BRAID, GEYSER, BRAID, JUMP, PILLARS, BRAID),
                rocks = 0.45, height = 20.0, hills = 20.0, scale = 1.14, layout = 4,
                note = "Crystal fins split the road again and again. The tight side always has a boost.",
                points = listOf(
                    0.0 to 0.0, 300.0 to 80.0, 600.0 to 0.0, 820.0 to -180.0, 1100.0 to -120.0, 1180.0 to 160.0,
                    960.0 to 320.0, 700.0 to 260.0, 520.0 to 420.0, 700.0 to 640.0, 1000.0 to 700.0, 1080.0 to 960.0,
                    820.0 to 1120.0, 540.0 to 1000.0, 320.0 to 1120.0, 60.0 to 1040.0, 40.0 to 760.0, -220.0 to 640.0,
                    -460.0 to 780.0, -700.0 to 620.0, -640.0 to 340.0, -420.0 to 200.0, -320.0 to -20.0,
                ),
            ),
            Course(
                "gullet", "Gullet Sands", "Moonlit desert", Biome.NIGHT, seed = 233, halfWidth = 17.0,
                listOf(WORMS, WHOOPS, WORMS, BASIN, SLOT, WORMS),
                rocks = 0.45, height = 4.0, hills = 16.0, layout = 3,
                note = "Worms burst out and arch over the road. Go under the middle or round the outside.",
                points = listOf(
                    0.0 to 0.0, 460.0 to 20.0, 900.0 to -60.0, 1300.0 to 60.0, 1480.0 to 380.0, 1340.0 to 720.0,
                    1000.0 to 880.0, 640.0 to 820.0, 520.0 to 560.0, 760.0 to 400.0, 1000.0 to 420.0, 1060.0 to 240.0,
                    820.0 to 180.0, 480.0 to 260.0, 240.0 to 460.0, 260.0 to 800.0, 420.0 to 1080.0, 300.0 to 1340.0,
                    -40.0 to 1380.0, -280.0 to 1160.0, -300.0 to 820.0, -480.0 to 580.0, -500.0 to 260.0, -280.0 to 40.0,
                ),
            ),
            // --- Tempest Cup ---
            Course(
                "storm", "Stormspire", "Roads above the clouds", Biome.SKY, seed = 113, halfWidth = 13.0,
                listOf(GALE, JUMP, BOLTS, GALE, JUMP, BOLTS, GALE),
                rocks = 0.35, height = 120.0, hills = 30.0, layout = 4,
                note = "Gusts push you across the road while lightning picks its spots.",
                points = listOf(
                    0.0 to 0.0, 460.0 to -40.0, 860.0 to 20.0, 1160.0 to 200.0, 1240.0 to 520.0, 1020.0 to 760.0,
                    700.0 to 700.0, 480.0 to 820.0, 560.0 to 1080.0, 300.0 to 1260.0, -40.0 to 1180.0, -160.0 to 900.0,
                    -460.0 to 860.0, -700.0 to 1000.0, -940.0 to 820.0, -900.0 to 480.0, -640.0 to 300.0, -660.0 to 40.0,
                    -380.0 to -60.0,
                ),
            ),
            Course(
                "somer", "Somersault Canyon", "Painted canyon", Biome.CANYON, seed = 239, halfWidth = 13.0,
                listOf(LOOP, SLOT, LOOP, JUMP, WRECKERS, LOOP),
                rocks = 0.4, height = 14.0, hills = 14.0, laps = 2, layout = 3,
                note = "Three loops, with canyons and wrecking balls in between.",
                points = listOf(
                    0.0 to 0.0, 480.0 to -20.0, 960.0 to -20.0, 1300.0 to 120.0, 1340.0 to 420.0, 1080.0 to 600.0,
                    700.0 to 620.0, 300.0 to 640.0, 60.0 to 820.0, 140.0 to 1080.0, 500.0 to 1180.0, 900.0 to 1180.0,
                    1240.0 to 1300.0, 1200.0 to 1580.0, 840.0 to 1680.0, 400.0 to 1660.0, 0.0 to 1640.0, -340.0 to 1480.0,
                    -420.0 to 1120.0, -340.0 to 760.0, -480.0 to 460.0, -420.0 to 160.0, -220.0 to 20.0,
                ),
            ),
            Course(
                "forge", "The Foundry", "Steelworks over lava", Biome.FORGE, seed = 241, halfWidth = 13.0,
                listOf(MAGLANES, TIDE, PRESSES, LAUNCHER, GEYSER, PRESSES, MAGLANES),
                rocks = 0.4, height = 30.0, hills = 10.0, laps = 2, layout = 4,
                note = "Magnets, presses, lava and a mass driver, one after the other.",
                points = listOf(
                    0.0 to 0.0, 420.0 to 0.0, 840.0 to 0.0, 1100.0 to 120.0, 1120.0 to 420.0, 900.0 to 560.0,
                    520.0 to 560.0, 320.0 to 700.0, 340.0 to 960.0, 640.0 to 1060.0, 1040.0 to 1060.0, 1380.0 to 1120.0,
                    1480.0 to 1400.0, 1260.0 to 1600.0, 860.0 to 1620.0, 440.0 to 1600.0, 80.0 to 1500.0, -160.0 to 1260.0,
                    -180.0 to 900.0, -340.0 to 660.0, -560.0 to 500.0, -540.0 to 180.0, -300.0 to 20.0,
                ),
            ),
            Course(
                "white", "Whiteout", "Blizzard on the ridge", Biome.BLIZZARD, seed = 251, halfWidth = 12.0,
                listOf(BOULDERS, AURORA, PIPE, LAUNCHER, BOULDERS, AURORA),
                rocks = 0.5, height = 20.0, hills = 0.0, layout = 5,
                note = "Snowballs, aurora fields and a road that keeps falling away.",
                points = listOf(
                    0.0 to 0.0, 420.0 to 20.0, 840.0 to -40.0, 1200.0 to 60.0, 1300.0 to 320.0, 1040.0 to 460.0,
                    640.0 to 440.0, 280.0 to 480.0, 120.0 to 680.0, 340.0 to 860.0, 760.0 to 860.0, 1140.0 to 920.0,
                    1220.0 to 1180.0, 960.0 to 1320.0, 540.0 to 1300.0, 160.0 to 1320.0, -160.0 to 1200.0, -260.0 to 920.0,
                    -460.0 to 720.0, -640.0 to 460.0, -520.0 to 180.0, -260.0 to 20.0,
                ),
                climb = listOf(70.0, 64.0, 58.0, 50.0, 40.0, 32.0, 26.0, 20.0, 14.0, 8.0, 2.0, -4.0, -8.0, -10.0, -12.0, -10.0, 0.0, 20.0, 40.0, 56.0, 66.0, 72.0),
            ),
            // --- Eclipse Cup ---
            Course(
                "rush", "Rush Heights", "Skyway at sunset", Biome.SUNSET, seed = 257, halfWidth = 14.0,
                listOf(ONCOMING, BRAID, ONCOMING, JUMP, GALE, ONCOMING),
                rocks = 0.4, height = 60.0, hills = 0.0, scale = 1.1, layout = 3,
                note = "Half the traffic is coming the other way.",
                points = listOf(
                    0.0 to 0.0, 440.0 to 0.0, 880.0 to 0.0, 1240.0 to 100.0, 1380.0 to 400.0, 1200.0 to 680.0,
                    840.0 to 700.0, 560.0 to 560.0, 420.0 to 240.0, 340.0 to -160.0, 420.0 to -520.0, 720.0 to -700.0,
                    1000.0 to -560.0, 960.0 to -260.0, 620.0 to -180.0, 200.0 to -200.0, -200.0 to -260.0, -520.0 to -160.0,
                    -560.0 to 140.0, -300.0 to 60.0,
                ),
                climb = listOf(0.0, 0.0, 0.0, 6.0, 16.0, 30.0, 40.0, 44.0, 40.0, 34.0, 28.0, 22.0, 14.0, 6.0, 2.0, 0.0, 0.0, 0.0, 0.0, 0.0),
            ),
            Course(
                "reef", "Leviathan Reef", "Atoll in a storm", Biome.REEF, seed = 263, halfWidth = 13.0,
                listOf(TIDE, WORMS, JETSTREAM, BOUNCE, TIDE, WORMS),
                rocks = 0.4, height = 6.0, hills = 8.0, layout = 4,
                note = "The tide comes in and something big comes with it.",
                points = listOf(
                    0.0 to 0.0, 420.0 to -20.0, 800.0 to 60.0, 1120.0 to 260.0, 1300.0 to 580.0, 1240.0 to 920.0,
                    980.0 to 1080.0, 760.0 to 920.0, 860.0 to 640.0, 640.0 to 440.0, 360.0 to 520.0, 340.0 to 820.0,
                    480.0 to 1100.0, 320.0 to 1360.0, -40.0 to 1420.0, -380.0 to 1280.0, -560.0 to 980.0, -440.0 to 680.0,
                    -580.0 to 400.0, -420.0 to 120.0, -200.0 to 20.0,
                ),
            ),
            Course(
                "crown", "Crown Ring", "Stadium in the mesas", Biome.MESA, seed = 181, halfWidth = 15.0,
                listOf(ZIP, LOOP, PIPE, JUMP, PRESSES, FORK, LOOP),
                rocks = 0.35, height = 20.0, hills = 20.0, layout = 3,
                note = "A bit of everything in front of a full house.",
                points = listOf(
                    0.0 to 0.0, 560.0 to 0.0, 1060.0 to 60.0, 1420.0 to 260.0, 1500.0 to 620.0, 1260.0 to 900.0,
                    920.0 to 860.0, 700.0 to 1000.0, 780.0 to 1300.0, 520.0 to 1520.0, 120.0 to 1480.0, -140.0 to 1240.0,
                    -460.0 to 1260.0, -780.0 to 1100.0, -860.0 to 760.0, -620.0 to 520.0, -760.0 to 260.0, -500.0 to 40.0,
                ),
            ),
            Course(
                "aphelion", "Aphelion", "A road through space", Biome.SPACE, seed = 269, halfWidth = 14.0,
                listOf(LOOP, BOUNCE, GALE, LAUNCHER, WHOOPS, BOLTS, LOOP),
                rocks = 0.25, height = 100.0, hills = 0.0, layout = 2, scale = 1.1, laps = 2, open = true,
                note = "No walls. Stay on the road.",
                points = listOf(
                    0.0 to 0.0, 500.0 to -20.0, 1000.0 to 0.0, 1400.0 to 160.0, 1480.0 to 520.0, 1200.0 to 760.0,
                    760.0 to 760.0, 400.0 to 600.0, 300.0 to 240.0, 320.0 to -200.0, 420.0 to -560.0, 760.0 to -760.0,
                    1180.0 to -700.0, 1380.0 to -440.0, 1180.0 to -260.0, 760.0 to -240.0, 260.0 to -300.0, -240.0 to -320.0,
                    -600.0 to -180.0, -640.0 to 100.0, -340.0 to 60.0,
                ),
                climb = listOf(0.0, 0.0, 0.0, 6.0, 18.0, 32.0, 42.0, 46.0, 42.0, 34.0, 28.0, 20.0, 10.0, 4.0, 0.0, -2.0, -2.0, -2.0, -2.0, 0.0, 0.0),
            ),
        )
    }
}
