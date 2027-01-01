/*
 * Every sound effect and how it is made: a thump you feel, a body that says what was struck, crunch
 * on top, then debris falling away. Tuned ones are made in C and shifted into the key of the music.
 */
package io.github.lionblaze55.tetherburn.core.audio

private val METAL = listOf(Ring(187.0, 0.13, 1.0), Ring(312.0, 0.11, 0.9), Ring(498.0, 0.08, 0.7), Ring(741.0, 0.06, 0.55), Ring(1130.0, 0.04, 0.35), Ring(1710.0, 0.025, 0.2))
private val ROCK = listOf(Ring(96.0, 0.07, 1.0), Ring(158.0, 0.055, 0.9), Ring(243.0, 0.04, 0.7), Ring(391.0, 0.025, 0.45))
private val WOOD = listOf(Ring(214.0, 0.05, 1.0), Ring(388.0, 0.035, 0.8), Ring(620.0, 0.024, 0.55), Ring(940.0, 0.014, 0.3))
private const val C = 261.63
/** The notes above C most of these are built from: a third, a fifth and an octave. */
private const val THIRD = C * 1.26; private const val FIFTH = C * 1.498; private const val OCTAVE = C * 2

/** The same thing smaller ([pitch] above 1) or ringing for longer. */
private fun List<Ring>.of(pitch: Double, fade: Double = 1.0, loud: Double = 1.0) = map { Ring(it.pitch * pitch, it.fade * fade, it.loud * loud) }
/** The crack at the very start of an impact. */
private fun Clip.snap(g: Double, pitch: Double = 2600.0) = layer(g, highpass = 500.0) { noise(0.0, 0.022, pitch, pitch * 0.45, 0.9, 1.0, attack = 0.0004, shape = 1.2) }
/** Uneven flickering, like a fire. */
private fun Clip.crackle(): () -> Double { var v = 0.0; return { if (random() < 0.004) v = 1 + random() * 1.6; v *= 0.993; 0.55 + v } }

/** [seconds] long, in [takes] variations so repeats don't sound the same. */
enum class Effect(val seconds: Double, val takes: Int, private val make: Clip.() -> FloatArray) {
    WALL(0.55, 3, {
        layer(0.5) { thump(150.0, 58.0, 0.07, 1.0) }.layer(0.42, highpass = 200.0, drive = 1.6) { ring(METAL, 1.0) }.snap(0.5)
            .layer(0.62, 420.0, 6500.0, 2.2, 3) { chew(0.004, 0.24, 2100.0, 900.0, 1.0).grit(26, 0.02, 0.32, 600.0, 2900.0, 0.006, 0.7) }.drive(1.5).done(0.85)
    }),
    /** Into a rock. */
    HIT(0.85, 3, {
        layer(0.62) { thump(132.0, 44.0, 0.12, 1.0) }.layer(0.4, highpass = 180.0, drive = 2.0) { ring(ROCK.of(2.1), 1.0).noise(0.0, 0.09, 900.0, 300.0, 0.9, 0.7) }.snap(0.5, 2000.0)
            .layer(0.72, 300.0, 5200.0, 2.4, 3) { chew(0.004, 0.4, 1500.0, 520.0, 1.0).grit(54, 0.02, 0.62, 320.0, 2100.0, 0.011, 0.85) }.drive(1.7).done(0.97)
    }),
    /** Through a rock. */
    SMASH(1.0, 3, {
        layer(0.58) { thump(165.0, 46.0, 0.11, 1.0) }.layer(0.36, highpass = 200.0, drive = 2.0) { ring(ROCK.of(2.4), 1.0) }.snap(0.6, 3000.0)
            .layer(0.82, 360.0, 7000.0, 2.4, 3) { chew(0.002, 0.46, 2500.0, 700.0, 1.0).grit(90, 0.01, 0.78, 420.0, 3300.0, 0.009, 0.95) }.layer(0.22) { noise(0.02, 0.5, 1300.0, 320.0, 0.9, 1.0, attack = 0.05) }.drive(1.7).done(0.93)
    }),
    RAM(0.7, 3, {
        layer(0.58) { thump(140.0, 48.0, 0.1, 1.0) }.layer(0.62, highpass = 180.0, drive = 2.4) { ring(METAL.of(1.25), 1.0, 0.0, 0.06).ring(METAL.of(1.83, 0.7, 0.6), 0.7, 0.014, 0.06) }.snap(0.55)
            .layer(0.55, 420.0, 6500.0, 2.0, 3) { chew(0.004, 0.2, 1900.0, 800.0, 1.0).grit(22, 0.03, 0.36, 700.0, 2700.0, 0.007, 0.8) }.drive(1.6).done(0.94)
    }),
    BUMP(0.26, 3, {
        layer(0.45) { thump(170.0, 84.0, 0.04, 1.0) }.layer(0.5, highpass = 220.0, drive = 1.4) { ring(METAL, 1.0, 0.0, 0.08) }.snap(0.22, 1800.0).layer(0.2, 400.0, 4200.0) { chew(0.004, 0.07, 1300.0, 800.0, 1.0) }.done(0.52)
    }),
    SCRAPE(0.2, 5, { val pitch = 900 + random() * 500; noise(0.0, 0.2, pitch, 520.0, 1.3, 0.9, attack = 0.02, shape = 1.1, flutter = crackle()).grit(9, 0.0, 0.14, 500.0, 1700.0, 0.005, 0.3).drive(1.8).lowpass(2600.0).done(0.34) }),
    CRATE(0.42, 4, {
        val planks = { c: Clip -> listOf(0.0, 0.018 + random() * 0.02, 0.05 + random() * 0.03).forEach { c.ring(WOOD.of(1.6), 1 - it * 7, it, 0.12) } }
        layer(0.3) { thump(190.0, 92.0, 0.035, 1.0) }.layer(0.62, highpass = 200.0, drive = 1.6) { planks(this) }.snap(0.45, 2800.0)
            .layer(0.5, 500.0, 6500.0, crush = 2) { chew(0.004, 0.13, 2100.0, 1000.0, 1.0).grit(20, 0.01, 0.24, 700.0, 3000.0, 0.005, 0.9) }.drive(1.4).done(0.62)
    }),
    LAND(0.5, 3, {
        layer(0.7) { thump(126.0, 46.0, 0.1, 1.0) }.layer(0.45, highpass = 160.0, drive = 1.8) { noise(0.0, 0.12, 900.0, 240.0, 0.8, 1.0, Keep.LOW).ring(listOf(Ring(284.0, 0.08, 1.0), Ring(462.0, 0.05, 0.5)), 0.5, 0.02) }
            .layer(0.36, 280.0, 3600.0, 1.6) { chew(0.006, 0.16, 1000.0, 520.0, 1.0).grit(18, 0.02, 0.26, 350.0, 1500.0, 0.008, 0.8) }.drive(1.5).done(0.74)
    }),
    BOOST(0.85, 3, {
        val fire = crackle()
        layer(0.5) { thump(130.0, 56.0, 0.08, 1.0) }.snap(0.3, 1700.0).layer(0.72, 260.0, 4200.0, 2.0) { noise(0.0, 0.8, 480.0, 1500.0, 0.8, 1.0, attack = 0.02, shape = 1.5, flutter = fire) }
            .layer(0.3) { noise(0.0, 0.6, 170.0, 380.0, 0.8, 1.0, Keep.LOW, 0.02) }.drive(1.4).done(0.62)
    }),
    TETHERBURN(2.0, 2, {
        val fire = crackle()
        layer(0.3, highpass = 200.0) { noise(0.0, 0.21, 300.0, 2400.0, 1.6, 1.0, attack = 0.2, shape = 0.12) }
        layer(0.8) { thump(190.0, 38.0, 0.3, 1.0, 0.19, 0.09) }.layer(0.3, highpass = 500.0) { noise(0.19, 0.03, 2800.0, 900.0, 0.9, 1.0, attack = 0.0005) }
            .layer(0.85, 260.0, 4300.0, 2.2, 3) { noise(0.19, 1.6, 2300.0, 420.0, 0.75, 1.0, attack = 0.004, shape = 1.4, flutter = fire).chew(0.19, 0.5, 1900.0, 600.0, 0.8) }
            .layer(0.62, highpass = 120.0, drive = 1.8) { for (f in listOf(C / 2, C * 0.749, C, FIFTH)) synth(f, 0.2, 0.62, 0.3) }.layer(0.3, highpass = 350.0) { grit(34, 0.24, 0.9, 500.0, 2600.0, 0.01, 1.0) }.drive(1.6).done(1.0)
    }),
    /** A Tetherburn running out. */
    TBEND(0.6, 1, { noise(0.0, 0.55, 1500.0, 140.0, 1.1, 1.0, attack = 0.01, shape = 1.2).thump(140.0, 50.0, 0.2, 0.6, 0.0, 0.2).drive(1.6).lowpass(2600.0).done(0.42) }),
    /** Snapping one: the cable cracks and the rest goes off at once. */
    SNAP(1.1, 2, {
        layer(0.8) { thump(210.0, 36.0, 0.2, 1.0, 0.0, 0.06) }.snap(0.8, 3200.0).layer(0.45, highpass = 250.0, drive = 1.8) { ring(METAL.of(2.2, 1.4), 1.0, 0.0, 0.04) }
            .layer(0.8, 300.0, 5600.0, 2.4) { chew(0.0, 0.3, 2800.0, 800.0, 1.0).noise(0.02, 0.8, 2600.0, 380.0, 0.8, 0.9, attack = 0.004, shape = 1.9) }
            .layer(0.5, highpass = 150.0, drive = 1.6) { synth(C, 0.02, 0.24, 0.34).synth(FIFTH, 0.05, 0.24, 0.28).synth(OCTAVE, 0.08, 0.3, 0.28) }.drive(1.5).done(0.92)
    }),
    /** Letting go of a drift. */
    KICK(0.62, 3, {
        val fire = crackle()
        layer(0.55) { thump(165.0, 62.0, 0.065, 1.0) }.snap(0.36, 2200.0).layer(0.6, 300.0, 5200.0, 2.0) { noise(0.0, 0.5, 700.0, 2100.0, 0.9, 1.0, attack = 0.01, shape = 1.7, flutter = fire) }
            .layer(0.52, highpass = 150.0, drive = 1.6) { synth(C, 0.0, 0.17, 0.32).synth(FIFTH, 0.02, 0.17, 0.24).synth(OCTAVE, 0.045, 0.2, 0.22) }.drive(1.4).done(0.7)
    }),
    /** A drift reaching the next tier. */
    TIER(0.24, 2, { layer(0.4, highpass = 200.0) { ring(WOOD.of(2.0), 1.0, 0.0, 0.03) }.snap(0.22, 2400.0).layer(0.45) { bell(OCTAVE, 0.006, 0.085, 0.42).bell(C * 3, 0.03, 0.07, 0.2) }.done(0.42) }),
    NEAR(0.4, 3, { layer(0.8, 200.0, 4200.0) { noise(0.0, 0.36, 1700.0, 380.0, 1.5, 1.0, attack = 0.045, shape = 1.2) }.layer(0.25) { noise(0.0, 0.25, 420.0, 170.0, 1.0, 1.0, Keep.LOW, 0.05) }.done(0.5) }),
    PING(0.42, 1, { bell(OCTAVE, 0.0, 0.12, 0.8).bell(C * 4, 0.0, 0.035, 0.12).lowpass(4600.0).done(0.34) }),
    CELL(0.26, 1, { bell(OCTAVE, 0.0, 0.062, 0.8).ring(listOf(Ring(C * 5.4, 0.02, 1.0)), 0.1).lowpass(4200.0).done(0.26) }),
    PAD(0.55, 2, {
        layer(0.3) { thump(120.0, 190.0, 0.09, 1.0, 0.0, 0.12) }.layer(0.5, 250.0, 5200.0) { noise(0.0, 0.42, 520.0, 2200.0, 1.4, 1.0, attack = 0.03, shape = 1.4) }
            .layer(0.55, highpass = 150.0, drive = 1.4) { synth(C, 0.0, 0.16, 0.3).synth(OCTAVE, 0.05, 0.18, 0.24) }.done(0.56)
    }),
    FIX(0.8, 1, { bell(C, 0.0, 0.2, 0.5).bell(THIRD, 0.08, 0.2, 0.46).bell(FIFTH, 0.16, 0.3, 0.46).noise(0.0, 0.1, 1800.0, 900.0, 1.0, 0.12).lowpass(4600.0).done(0.46) }),
    BLOW(1.7, 2, {
        layer(0.95) { thump(140.0, 32.0, 0.26, 1.0, 0.0, 0.08) }.snap(0.6, 2200.0).layer(0.95, 110.0, 5200.0, 3.0) { noise(0.0, 1.2, 1500.0, 130.0, 0.7, 1.0, Keep.LOW, 0.001, 2.6).noise(0.0, 0.3, 2600.0, 400.0, 0.8, 0.8) }
            .layer(0.75, 260.0, 5200.0, 2.2, 3) { chew(0.01, 0.7, 1500.0, 420.0, 1.0).grit(84, 0.04, 1.35, 260.0, 2300.0, 0.014, 0.9) }.layer(0.3, highpass = 200.0) { ring(METAL.of(1.5, 1.5), 1.0, 0.02, 0.08) }.drive(1.8).done(1.0)
    }),
    TAKEDOWN(1.0, 1, {
        layer(0.5) { thump(150.0, 50.0, 0.12, 1.0) }.layer(0.4, highpass = 200.0, drive = 1.8) { ring(METAL.of(1.4), 1.0) }.snap(0.4)
            .layer(0.75, highpass = 130.0, drive = 1.6) { synth(C, 0.02, 0.3, 0.4).synth(THIRD, 0.12, 0.22, 0.34).synth(FIFTH, 0.21, 0.22, 0.34).synth(OCTAVE, 0.3, 0.4, 0.36) }.drive(1.4).done(0.76)
    }),
    OUT(0.6, 1, { layer(0.7, highpass = 140.0) { synth(OCTAVE, 0.0, 0.16, 0.4).synth(C * 1.682, 0.12, 0.16, 0.4).synth(THIRD, 0.24, 0.24, 0.44) }.layer(0.35) { thump(110.0, 50.0, 0.1, 1.0, 0.24) }.done(0.5) }),
    LAP(0.6, 1, { bell(C, 0.0, 0.13, 0.55).bell(FIFTH, 0.09, 0.24, 0.55).bell(OCTAVE, 0.18, 0.26, 0.45).lowpass(4800.0).done(0.44) }),
    FINISH(1.6, 1, {
        listOf(C, THIRD, FIFTH, OCTAVE).forEachIndexed { i, f -> synth(f, i * 0.11, 0.3, 0.36).bell(f * 2, i * 0.11, 0.24, 0.2) }
        for (f in listOf(C / 2, C, THIRD, FIFTH, OCTAVE)) synth(f, 0.48, 0.5, 0.24); thump(110.0, 42.0, 0.2, 0.9, 0.48).drive(1.6).lowpass(4800.0).done(0.72)
    }),
    BEEP(0.34, 1, { layer(0.35) { thump(150.0, 70.0, 0.05, 1.0) }.layer(0.7, highpass = 150.0) { synth(OCTAVE, 0.0, 0.1, 0.5) }.layer(0.25, highpass = 250.0) { ring(WOOD.of(2.0), 1.0) }.drive(1.3).done(0.56) }),
    GO(1.0, 1, {
        layer(0.55) { thump(165.0, 48.0, 0.13, 1.0) }.snap(0.3, 2000.0).layer(0.8, highpass = 140.0, drive = 1.5) { for (f in listOf(C, FIFTH, OCTAVE, C * 3)) synth(f, 0.0, 0.36, 0.3) }
            .layer(0.35, 300.0, 5200.0) { noise(0.0, 0.6, 600.0, 2600.0, 0.9, 1.0, attack = 0.02) }.drive(1.4).done(0.78)
    }),
    /** A harpoon leaving, and its cable going tight. */
    HOOK(0.6, 2, {
        layer(0.5) { thump(170.0, 60.0, 0.06, 1.0) }.snap(0.4, 2400.0).layer(0.5, 400.0, 5200.0, 1.8) { noise(0.0, 0.3, 2400.0, 700.0, 1.4, 1.0, attack = 0.004) }
            .layer(0.5, highpass = 200.0, drive = 1.6) { ring(METAL.of(1.7, 1.3), 1.0, 0.16, 0.05).grit(12, 0.02, 0.2, 900.0, 2600.0, 0.005, 0.5) }.drive(1.4).done(0.66)
    }),
    /** A mine let go: a clunk, then it arms. */
    DROP(0.42, 1, { layer(0.5) { thump(150.0, 80.0, 0.05, 1.0) }.layer(0.5, highpass = 200.0, drive = 1.4) { ring(METAL.of(1.2), 1.0) }.layer(0.35) { bell(C, 0.16, 0.05, 0.6).bell(C, 0.27, 0.05, 0.6) }.done(0.5) }),
    /** Off something bouncy. */
    BOUNCE(0.5, 3, { layer(0.5) { thump(95.0, 240.0, 0.11, 1.0, 0.0, 0.16) }.snap(0.2, 1500.0).layer(0.5, 200.0, 4200.0, 1.4) { synth(C, 0.0, 0.13, 0.4).synth(FIFTH, 0.05, 0.13, 0.34).synth(OCTAVE, 0.1, 0.16, 0.3) }.layer(0.25, 300.0, 4200.0) { noise(0.0, 0.3, 500.0, 1900.0, 1.4, 1.0, attack = 0.03) }.done(0.6) }),
    /** Out of a mass driver. */
    LAUNCH(1.7, 1, {
        layer(1.0) { thump(170.0, 34.0, 0.3, 1.0, 0.0, 0.07) }.snap(0.7, 2400.0).layer(0.9, 110.0, 4800.0, 2.8) { noise(0.0, 1.0, 1900.0, 150.0, 0.7, 1.0, Keep.LOW, 0.001, 2.4) }.layer(0.45, highpass = 180.0, drive = 1.8) { ring(METAL.of(0.8, 2.2), 1.0, 0.01, 0.08) }
            .layer(0.5, 300.0, 5200.0) { noise(0.1, 1.4, 700.0, 2600.0, 1.1, 1.0, attack = 0.25, shape = 1.4) }.drive(1.7).done(1.0)
    }),
    /** Into water. */
    SPLASH(0.6, 3, { layer(0.35) { thump(150.0, 70.0, 0.06, 1.0) }.layer(0.8, 250.0, 5200.0, 1.4) { noise(0.0, 0.42, 2600.0, 700.0, 0.8, 1.0, attack = 0.012, shape = 1.4).grit(24, 0.03, 0.42, 900.0, 3200.0, 0.006, 0.5) }.done(0.5) }),
    /** Engines choking on gas, and gas going up. */
    COUGH(0.6, 2, { layer(0.7) { thump(120.0, 62.0, 0.05, 1.0).thump(104.0, 56.0, 0.05, 0.8, 0.13).thump(92.0, 50.0, 0.06, 0.7, 0.31) }.layer(0.6, 180.0, 2400.0, 2.0) { noise(0.0, 0.1, 900.0, 300.0, 0.9, 1.0).noise(0.13, 0.1, 800.0, 260.0, 0.9, 0.8).noise(0.31, 0.16, 700.0, 200.0, 0.9, 0.7) }.done(0.55) }),
    WHOOMP(1.0, 2, { val fire = crackle(); layer(0.8) { thump(130.0, 40.0, 0.18, 1.0, 0.0, 0.08) }.layer(0.9, 140.0, 4600.0, 2.0) { noise(0.0, 0.9, 1800.0, 260.0, 0.7, 1.0, attack = 0.02, shape = 1.6, flutter = fire) }.drive(1.4).done(0.78) }),
    /** Lifted by an aurora. */
    FLOAT(1.0, 1, { layer(0.6, 200.0, 4200.0) { bell(C, 0.0, 0.3, 0.4).bell(FIFTH, 0.09, 0.3, 0.36).bell(OCTAVE, 0.18, 0.4, 0.32) }.layer(0.35, 300.0, 3600.0) { noise(0.0, 0.8, 500.0, 1700.0, 1.6, 1.0, attack = 0.2, shape = 1.2) }.done(0.42) }),
    /** On something hot. */
    SIZZLE(0.45, 3, { val fire = crackle(); layer(0.8, 700.0, 6200.0, 1.6) { noise(0.0, 0.42, 3600.0, 2200.0, 0.9, 1.0, attack = 0.02, shape = 1.3, flutter = fire) }.layer(0.3) { thump(120.0, 70.0, 0.05, 1.0) }.done(0.42) }),
    /** Buttons: moving, choosing, paying, and not allowed. */
    TICK(0.06, 3, { ring(WOOD.of(2.1, 0.4), 0.6, 0.0, 0.05).lowpass(4600.0).done(0.24) }),
    OK(0.3, 1, { ring(WOOD, 0.3, 0.0, 0.02).bell(C, 0.0, 0.07, 0.5).bell(FIFTH, 0.06, 0.11, 0.5).lowpass(4400.0).done(0.36) }),
    BUY(0.7, 1, { grit(9, 0.0, 0.1, 900.0, 2400.0, 0.007, 0.3).ring(METAL.of(2.0, 0.6), 0.22, 0.09).bell(C, 0.1, 0.16, 0.42).bell(THIRD, 0.16, 0.16, 0.42).bell(OCTAVE, 0.22, 0.26, 0.42).drive(1.2).lowpass(5200.0).done(0.46) }),
    NO(0.24, 1, { layer(0.5, drive = 1.5) { ring(listOf(Ring(196.0, 0.05, 1.0), Ring(294.0, 0.035, 0.6)), 1.0, 0.0, 0.02).ring(listOf(Ring(165.0, 0.06, 1.0), Ring(247.0, 0.04, 0.6)), 1.0, 0.09, 0.02) }.layer(0.2) { thump(130.0, 90.0, 0.05, 1.0) }.done(0.42) });

    /** Makes one take. It always comes out the same. */
    fun render(take: Int, rate: Int = RATE): FloatArray = Clip(rate, seconds, 7L + take * 131 + name.length * 17 + name[0].lowercaseChar().code).make()

    companion object {
        /** Samples a second in a finished effect. */
        const val RATE = 26000
    }
}
