/*
 * The twelve courses. Each is a loop of corner points and a list of set pieces to lay out around it;
 * sim/Track.kt turns that into a road, and gfx/world builds the scenery for its kind of place.
 */
package io.github.lionblaze55.tetherburn.core.data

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
}

/** What kind of place a course is in. It sets the grip, the scenery and the colours. */
enum class Biome { DESERT, SALT, VOLCANO, ICE, JUNGLE, CITY, SWAMP, SKY, CRYSTAL, ASH, SCRAP, MESA }

/**
 * [halfWidth] is the usual distance from the middle of the road to its edge, in metres. [rocks] is how
 * likely loose rocks are between the set pieces, [height] and [hills] lift the road. [points] are x and z.
 */
class Course(
    val id: String, val name: String, val place: String, val biome: Biome, val seed: Int, val halfWidth: Double,
    val features: List<Feature>, val rocks: Double, val height: Double, val hills: Double, val points: List<Pair<Double, Double>>,
    /** Shrinks or stretches the whole loop. */
    val scale: Double = 1.0,
) {
    companion object {
        fun of(id: String?) = ALL.firstOrNull { it.id == id }
        val ALL = listOf(
            Course(
                "ochre", "Ochre Gorge", "Red canyon", Biome.DESERT, seed = 11, halfWidth = 14.0,
                listOf(Feature.SLOT, Feature.JUMP, Feature.FORK, Feature.PILLARS, Feature.CRATES, Feature.BASIN, Feature.TUNNEL, Feature.MOVER),
                rocks = 0.5, height = 0.0, hills = 30.0,
                points = listOf(
                    0.0 to 0.0, 400.0 to -60.0, 800.0 to -40.0, 1100.0 to 100.0, 1180.0 to 380.0, 1000.0 to 560.0,
                    720.0 to 480.0, 560.0 to 300.0, 340.0 to 320.0, 320.0 to 560.0, 560.0 to 720.0, 800.0 to 760.0,
                    880.0 to 980.0, 640.0 to 1120.0, 300.0 to 1060.0, 60.0 to 860.0, -60.0 to 560.0, -300.0 to 480.0,
                    -480.0 to 660.0, -720.0 to 560.0, -700.0 to 240.0, -440.0 to 40.0,
                ),
            ),
            Course(
                "salt", "Salt Mirror", "White salt flat", Biome.SALT, seed = 23, halfWidth = 19.0,
                listOf(Feature.BASIN, Feature.PILLARS, Feature.JUMP, Feature.CRATES, Feature.FORK, Feature.MOVER, Feature.BASIN, Feature.JUMP, Feature.CRATES, Feature.PILLARS),
                rocks = 0.45, height = 0.0, hills = 3.0, scale = 0.8,
                points = listOf(
                    0.0 to 0.0, 600.0 to -40.0, 1200.0 to -60.0, 1700.0 to 40.0, 1900.0 to 320.0, 1700.0 to 560.0,
                    1240.0 to 500.0, 900.0 to 420.0, 660.0 to 520.0, 900.0 to 700.0, 1300.0 to 760.0, 1500.0 to 960.0,
                    1200.0 to 1140.0, 700.0 to 1060.0, 260.0 to 900.0, 60.0 to 560.0, -200.0 to 640.0, -480.0 to 880.0,
                    -820.0 to 760.0, -900.0 to 400.0, -620.0 to 120.0, -300.0 to 30.0,
                ),
            ),
            Course(
                "cinder", "Cinder Maw", "Lava fields", Biome.VOLCANO, seed = 37, halfWidth = 14.0,
                listOf(Feature.GEYSER, Feature.SLOT, Feature.JUMP, Feature.TUNNEL, Feature.FORK, Feature.GEYSER, Feature.JUMP, Feature.PILLARS),
                rocks = 0.7, height = 40.0, hills = 32.0,
                points = listOf(
                    0.0 to 0.0, 300.0 to -80.0, 600.0 to -20.0, 760.0 to 200.0, 640.0 to 420.0, 380.0 to 420.0,
                    280.0 to 260.0, 120.0 to 300.0, 140.0 to 560.0, 400.0 to 660.0, 700.0 to 620.0, 940.0 to 700.0,
                    980.0 to 980.0, 720.0 to 1100.0, 420.0 to 960.0, 180.0 to 1040.0, -60.0 to 900.0, -260.0 to 640.0,
                    -220.0 to 360.0, -420.0 to 200.0, -640.0 to 340.0, -820.0 to 180.0, -680.0 to -60.0, -340.0 to -60.0,
                ),
            ),
            Course(
                "frost", "Hollowfrost", "Glacier gorge", Biome.ICE, seed = 51, halfWidth = 13.0,
                listOf(Feature.TUNNEL, Feature.JUMP, Feature.SLOT, Feature.FORK, Feature.MOVER, Feature.PILLARS, Feature.TUNNEL, Feature.JUMP),
                rocks = 0.6, height = 10.0, hills = 26.0,
                points = listOf(
                    0.0 to 0.0, 320.0 to 60.0, 620.0 to -40.0, 860.0 to -220.0, 1160.0 to -180.0, 1280.0 to 100.0,
                    1060.0 to 280.0, 760.0 to 220.0, 560.0 to 340.0, 760.0 to 520.0, 1080.0 to 520.0, 1240.0 to 740.0,
                    1040.0 to 960.0, 720.0 to 900.0, 480.0 to 720.0, 260.0 to 800.0, 280.0 to 1060.0, 20.0 to 1180.0,
                    -220.0 to 980.0, -160.0 to 660.0, -60.0 to 400.0, -300.0 to 280.0, -420.0 to 60.0, -220.0 to -60.0,
                ),
            ),
            Course(
                "verdance", "Verdance Run", "Green hills", Biome.JUNGLE, seed = 67, halfWidth = 14.0,
                listOf(Feature.PILLARS, Feature.FORK, Feature.JUMP, Feature.CRATES, Feature.TUNNEL, Feature.SLOT, Feature.PILLARS, Feature.JUMP),
                rocks = 0.55, height = 26.0, hills = 24.0,
                points = listOf(
                    0.0 to 0.0, 280.0 to 90.0, 560.0 to 30.0, 700.0 to -200.0, 1000.0 to -300.0, 1300.0 to -140.0,
                    1240.0 to 160.0, 960.0 to 180.0, 860.0 to 420.0, 1120.0 to 560.0, 1160.0 to 840.0, 880.0 to 960.0,
                    640.0 to 780.0, 400.0 to 860.0, 420.0 to 1120.0, 140.0 to 1220.0, -120.0 to 1040.0, -40.0 to 760.0,
                    -300.0 to 640.0, -560.0 to 760.0, -760.0 to 540.0, -560.0 to 300.0, -300.0 to 300.0, -280.0 to 40.0,
                ),
            ),
            Course(
                "neon", "Undercity Loop", "Neon city at night", Biome.CITY, seed = 83, halfWidth = 14.0,
                listOf(Feature.MOVER, Feature.JUMP, Feature.TUNNEL, Feature.SLOT, Feature.FORK, Feature.CRATES, Feature.JUMP),
                rocks = 0.65, height = 56.0, hills = 16.0,
                points = listOf(
                    0.0 to 0.0, 500.0 to 0.0, 1000.0 to 0.0, 1140.0 to 140.0, 1140.0 to 500.0, 1000.0 to 640.0,
                    700.0 to 640.0, 560.0 to 760.0, 560.0 to 1040.0, 420.0 to 1180.0, 60.0 to 1180.0, -80.0 to 1040.0,
                    -80.0 to 800.0, -220.0 to 660.0, -560.0 to 660.0, -700.0 to 520.0, -700.0 to 140.0, -560.0 to 0.0,
                    -280.0 to 0.0,
                ),
            ),
            Course(
                "sink", "Sinkmire", "Fog swamp on stilts", Biome.SWAMP, seed = 97, halfWidth = 14.0,
                listOf(Feature.FORK, Feature.PILLARS, Feature.JUMP, Feature.GEYSER, Feature.CRATES, Feature.PILLARS, Feature.MOVER),
                rocks = 0.6, height = 8.0, hills = 10.0,
                points = listOf(
                    0.0 to 0.0, 340.0 to 40.0, 640.0 to -60.0, 900.0 to -20.0, 1100.0 to 180.0, 960.0 to 420.0,
                    700.0 to 380.0, 520.0 to 520.0, 620.0 to 760.0, 900.0 to 820.0, 1060.0 to 1020.0, 840.0 to 1200.0,
                    520.0 to 1120.0, 300.0 to 940.0, 60.0 to 1040.0, -200.0 to 980.0, -320.0 to 720.0, -160.0 to 480.0,
                    -380.0 to 300.0, -600.0 to 420.0, -760.0 to 200.0, -560.0 to -40.0, -260.0 to -40.0,
                ),
            ),
            Course(
                "storm", "Stormspire", "Roads above the clouds", Biome.SKY, seed = 113, halfWidth = 14.0,
                listOf(Feature.JUMP, Feature.SLOT, Feature.MOVER, Feature.JUMP, Feature.FORK, Feature.CRATES, Feature.JUMP),
                rocks = 0.5, height = 120.0, hills = 40.0,
                points = listOf(
                    0.0 to 0.0, 460.0 to -40.0, 860.0 to 20.0, 1160.0 to 200.0, 1240.0 to 520.0, 1020.0 to 760.0,
                    700.0 to 700.0, 480.0 to 820.0, 560.0 to 1080.0, 300.0 to 1260.0, -40.0 to 1180.0, -160.0 to 900.0,
                    -460.0 to 860.0, -700.0 to 1000.0, -940.0 to 820.0, -900.0 to 480.0, -640.0 to 300.0, -660.0 to 40.0,
                    -380.0 to -60.0,
                ),
            ),
            Course(
                "glass", "Glasswake", "Crystal fields at dusk", Biome.CRYSTAL, seed = 131, halfWidth = 13.0,
                listOf(Feature.PILLARS, Feature.TUNNEL, Feature.JUMP, Feature.FORK, Feature.GEYSER, Feature.SLOT, Feature.PILLARS, Feature.JUMP),
                rocks = 0.65, height = 20.0, hills = 28.0,
                points = listOf(
                    0.0 to 0.0, 300.0 to 80.0, 600.0 to 0.0, 820.0 to -180.0, 1100.0 to -120.0, 1180.0 to 160.0,
                    960.0 to 320.0, 700.0 to 260.0, 520.0 to 420.0, 700.0 to 640.0, 1000.0 to 700.0, 1080.0 to 960.0,
                    820.0 to 1120.0, 540.0 to 1000.0, 320.0 to 1120.0, 60.0 to 1040.0, 40.0 to 760.0, -220.0 to 640.0,
                    -460.0 to 780.0, -700.0 to 620.0, -640.0 to 340.0, -420.0 to 200.0, -320.0 to -20.0,
                ),
            ),
            Course(
                "ash", "Ashveil Dunes", "Grey dunes and ruins", Biome.ASH, seed = 149, halfWidth = 18.0,
                listOf(Feature.JUMP, Feature.PILLARS, Feature.BASIN, Feature.JUMP, Feature.FORK, Feature.CRATES, Feature.MOVER, Feature.JUMP),
                rocks = 0.5, height = 6.0, hills = 22.0,
                points = listOf(
                    0.0 to 0.0, 500.0 to -20.0, 960.0 to 60.0, 1260.0 to 280.0, 1200.0 to 600.0, 900.0 to 700.0,
                    600.0 to 600.0, 420.0 to 760.0, 560.0 to 1000.0, 880.0 to 1100.0, 1100.0 to 1300.0, 800.0 to 1480.0,
                    400.0 to 1400.0, 120.0 to 1180.0, -140.0 to 1300.0, -460.0 to 1200.0, -560.0 to 900.0, -360.0 to 660.0,
                    -600.0 to 480.0, -760.0 to 220.0, -500.0 to 20.0,
                ),
            ),
            Course(
                "scrap", "Rustbelt Yards", "Scrapyard under cranes", Biome.SCRAP, seed = 167, halfWidth = 13.0,
                listOf(Feature.MOVER, Feature.SLOT, Feature.CRATES, Feature.JUMP, Feature.TUNNEL, Feature.MOVER, Feature.FORK),
                rocks = 0.75, height = 10.0, hills = 14.0,
                points = listOf(
                    0.0 to 0.0, 360.0 to 0.0, 700.0 to -80.0, 960.0 to 40.0, 960.0 to 320.0, 760.0 to 460.0,
                    860.0 to 700.0, 1100.0 to 820.0, 1040.0 to 1080.0, 740.0 to 1140.0, 520.0 to 960.0, 300.0 to 1060.0,
                    60.0 to 960.0, -60.0 to 700.0, -300.0 to 620.0, -520.0 to 780.0, -760.0 to 620.0, -700.0 to 320.0,
                    -440.0 to 200.0, -400.0 to -40.0,
                ),
            ),
            Course(
                "crown", "Crown Ring", "Stadium in the mesas", Biome.MESA, seed = 181, halfWidth = 16.0,
                listOf(Feature.JUMP, Feature.FORK, Feature.PILLARS, Feature.TUNNEL, Feature.JUMP, Feature.GEYSER, Feature.SLOT, Feature.MOVER, Feature.JUMP),
                rocks = 0.45, height = 20.0, hills = 36.0,
                points = listOf(
                    0.0 to 0.0, 560.0 to 0.0, 1060.0 to 60.0, 1420.0 to 260.0, 1500.0 to 620.0, 1260.0 to 900.0,
                    920.0 to 860.0, 700.0 to 1000.0, 780.0 to 1300.0, 520.0 to 1520.0, 120.0 to 1480.0, -140.0 to 1240.0,
                    -460.0 to 1260.0, -780.0 to 1100.0, -860.0 to 760.0, -620.0 to 520.0, -760.0 to 260.0, -500.0 to 40.0,
                ),
            ),
        )
    }
}
