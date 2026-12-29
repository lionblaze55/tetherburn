/*
 * The ten kinds of racer, what each is good at, and the colours they come in.
 */
package io.github.lionblaze55.tetherburn.core.data

import io.github.lionblaze55.tetherburn.core.data.Stat.*

/** [stats] and [kg] (their weight) change how the pod drives. The first colour of each list is the usual one. */
class Species(
    val id: String, val name: String, val blurb: String, val perk: String, val stats: Map<Stat, Double>, val kg: Double,
    val skins: List<Int>, val eyes: List<Int>, val hair: List<Int>,
    /** What "hair" is on them, and what the feature slider changes. */
    val hairName: String, val featureName: String,
) {
    companion object {
        fun of(id: String?) = ALL.firstOrNull { it.id == id } ?: ALL[0]

        val ALL = listOf(
            Species(
                "human", "Human", "Stubborn, adaptable and found on every world with a racetrack.",
                "Adaptable: +4 grip and +4 burn", mapOf(GRIP to 4.0, COOL to 4.0), 80.0,
                skins = listOf(0xF1C9A5, 0xD9A27C, 0xA86F4C, 0x6E4630, 0x3F281C), eyes = listOf(0x4A3424, 0x3A6A9A, 0x4F7A3C, 0x2A2A2A),
                hair = listOf(0x3A2A1C, 0x14100C, 0x8A5A2A, 0xD8B060, 0xA03020, 0xE0E0E0), hairName = "Hair", featureName = "Hair height",
            ),
            Species(
                "vaskari", "Vaskari", "Four-armed reptiles who can rewire an engine without letting go of the controls.",
                "Four hands: +18 mending", mapOf(REPAIR to 18.0), 95.0,
                skins = listOf(0x4F8A4A, 0x2F6F6A, 0x8A9A3C, 0x5A6B3A, 0x9A5A3A), eyes = listOf(0xF2C230, 0xE86A1C, 0xC8F040),
                hair = listOf(0xD84A2A, 0xE8B830, 0x3A8AD8, 0x8A3AD8), hairName = "Frill", featureName = "Frill size",
            ),
            Species(
                "ollo", "Ollo", "Amphibians with eyes on long stalks. Nothing sneaks up on an Ollo.",
                "Stalk eyes: +7 turning", mapOf(TURN to 7.0), 70.0,
                skins = listOf(0x4F9AD0, 0x7AC0A8, 0x6A7AD8, 0x3A8A8A, 0xA0C060), eyes = listOf(0x101010, 0xE8E030),
                hair = listOf(0xF0A0C0, 0xF0D060, 0x80E0E0), hairName = "Cheeks", featureName = "Eye stalk length",
            ),
            Species(
                "krinn", "Krinn", "Insectoids with compound eyes and reflexes faster than thought.",
                "Reflexes: +8 thrust, -3 armor", mapOf(THRUST to 8.0, ARMOR to -3.0), 60.0,
                skins = listOf(0x3A3020, 0x5A7A28, 0x7A2A20, 0x2A4A5A, 0x8A6A20), eyes = listOf(0xC02818, 0x30C0A0, 0xE8B020),
                hair = listOf(0xE8B020, 0xC02818, 0x30C0A0), hairName = "Antennae", featureName = "Antenna length",
            ),
            Species(
                "thrask", "Thrask", "Horned giants. They do not dodge walls, walls dodge them.",
                "Bulk: +12 armor, +8 ram, -4 turning, heavier", mapOf(ARMOR to 12.0, RAM to 8.0, TURN to -4.0), 150.0,
                skins = listOf(0x8A5A4A, 0x6A4A5A, 0x9A7A5A, 0x5A4A3A, 0x7A6A6A), eyes = listOf(0xE83020, 0xF0D040, 0x202020),
                hair = listOf(0xE8DCC0, 0x5A4A3A, 0xC0C0C8, 0x202020), hairName = "Horns", featureName = "Horn size",
            ),
            Species(
                "mireling", "Mireling", "Tiny folk with enormous ears who hear an engine misfire three laps early.",
                "Featherweight: much lighter pod, -4 armor", mapOf(ARMOR to -4.0), 35.0,
                skins = listOf(0xC8A8D0, 0xE0B080, 0xA8C8A0, 0xD09090, 0xB0B0C0), eyes = listOf(0x202060, 0x602020, 0x205020),
                hair = listOf(0xF0A8C0, 0xE8D0A0, 0xA0C0F0), hairName = "Inner ears and tuft", featureName = "Ear size",
            ),
            Species(
                "sereth", "Sereth", "Deep-sea dwellers with gill fans and a glowing lure. Their blood runs cold even in a boosting cockpit.",
                "Cold blood: +10 burn", mapOf(COOL to 10.0), 75.0,
                skins = listOf(0x2F6F8A, 0x3A7A7A, 0x4A5A9A, 0xA05A6A, 0x5A8A6A), eyes = listOf(0xF0F0A0, 0xA0F0F0, 0xF8C060),
                hair = listOf(0xE05A6A, 0xF0B040, 0x60E0C0), hairName = "Gill fans", featureName = "Lure length",
            ),
            Species(
                "quill", "Quill", "Feathered avians who read the wind on their crests.",
                "Wind sense: +6 top speed, -2 grip", mapOf(SPEED to 6.0, GRIP to -2.0), 55.0,
                skins = listOf(0xD84A2A, 0xE8B830, 0x3A8AD8, 0x2A2A3A, 0xE8E0D0), eyes = listOf(0x101010, 0xE8A020),
                hair = listOf(0xE8B830, 0xD84A2A, 0x3A8AD8, 0xF3EEDF), hairName = "Crest and beak", featureName = "Crest height",
            ),
            Species(
                "golvar", "Golvar", "Stone-skinned and slow to anger. Their pods are slow to break, too.",
                "Rock steady: +8 armor, +4 grip, -3 boost, heavier", mapOf(ARMOR to 8.0, GRIP to 4.0, BOOST to -3.0), 130.0,
                skins = listOf(0x7A7A7A, 0x8A7060, 0x5A6A7A, 0x9A9080, 0x4A4A4A), eyes = listOf(0x40E0FF, 0xFF8040, 0xA0FF60),
                hair = listOf(0x40E0FF, 0xFF8040, 0xA0FF60, 0xC080FF), hairName = "Crystals", featureName = "Crystal growth",
            ),
            Species(
                "nyx", "Nyx", "Pale nocturnal racers with huge black eyes and no fear of speed.",
                "Night eyes: +9 boost", mapOf(BOOST to 9.0), 65.0,
                skins = listOf(0xE8E4F0, 0xD8E0E8, 0xC0C8D8, 0xF0E0E0, 0xB8D0C8), eyes = listOf(0x080810, 0x200830),
                hair = listOf(0xF0F0F0, 0xC0C8E0, 0x202030, 0xE0A0C0), hairName = "Hair", featureName = "Brow",
            ),
        )
    }
}
