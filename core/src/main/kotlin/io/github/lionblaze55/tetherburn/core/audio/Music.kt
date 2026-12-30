/*
 * Music, played live by a small sequencer: drums, bass, stabs and a lead. Every course gets its own
 * key, scale and riff from its seed, and layers come in as the race heats up.
 */
package io.github.lionblaze55.tetherburn.core.audio

import io.github.lionblaze55.tetherburn.core.data.Biome
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.Rng
import kotlin.math.pow

internal class Music(private val rate: Int, private val hiss: FloatArray) {
    // --- the tune ---
    private var playing: String? = null; private var menu = true
    /** The key, as a note number. */
    var root = 40
    private var tempo = 98; private var bass = BASS[0]; private var chords = listOf(0, 0, 0, 0); private var lead = listOf<List<Int?>>(); private var toms = listOf<Int>()
    /** How busy it is now and should become, from 0 to 1. */
    private var level = 0.35; var want = 0.35
    var volume = 0.6
    /** Semitones from C to the key, the short way round. Effects are shifted by this. */
    val key: Double get() { var k = (root - 60) % 12; if (k < -6) k += 12; if (k > 6) k -= 12; return k.toDouble() }

    fun play(track: Track?) {
        val name = track?.course?.id ?: "menu"; if (playing == name) return
        playing = name; menu = track == null; val r = Rng((track?.course?.seed ?: 5) * 13 + 1); val scale = SCALES.getValue(track?.biome ?: Biome.DESERT); val n = scale.size
        fun note(k: Int) = scale[k.mod(n)] + 12 * k.floorDiv(n)
        root = if (menu) 40 else 38 + r.int(0, 6); tempo = if (menu) 98 else 146 + r.int(0, 3) * 4; level = if (menu) 0.35 else 0.4; want = level; bass = r.pick(BASS)
        fun riff(): List<Int?> { var k = r.int(0, 3) + n; return List(16) { i -> if (r.next() < (if (i % 4 == 0) 0.92 else if (i % 2 == 0) 0.62 else 0.3)) { k = (k + r.int(-2, 2)).coerceIn(n - 2, n * 2); note(k) } else null } }
        val a = riff(); val b = riff(); lead = listOf(a, a.mapIndexed { i, v -> if (i > 11) riff()[i] else v }, b, a)
        chords = r.pick(CHORDS).map(::note); toms = List(16) { if (r.next() < 0.3) r.int(0, 2) else -1 }; step = 0; due = now + rate * 8 / 100
    }

    // --- one block at a time ---

    private var now = 0L; private var due = 0L; private var step = 0
    private val gain = Eased(volume * 0.55, rate, 0.012); private val back = Eased(1.0, rate, 0.16); private var dip = 1.0; private var dipUntil = 0L
    private val brightness = Eased(2500.0, rate, 0.1); private val filter = Biquad(Filter.LOWPASS, 1.0, rate)

    /** Dips to [k] for a moment under a big hit. */
    fun duck(k: Double) { dip = k; dipUntil = now + rate * 14 / 100 }

    fun next(): Double {
        val length = 60.0 / tempo / 4
        if (playing != null && now >= due) { play(step, now + (if (step % 2 == 1) (length * 0.12 * rate).toLong() else 0), length); step++; due += (length * rate).toLong() }
        // down fast, back up slower
        if (now < dipUntil) { gain.target = volume * 0.55 * dip; back.value = gain.next() } else { back.target = volume * 0.55; gain.value = back.next() }
        var dry = 0.0; var wet = 0.0; var i = 0
        while (i < notes.size) { val v = notes[i]; if (now >= v.start) { val x = v.next(); if (v.dry) dry += x else wet += x }; if (now >= v.end) { notes[i] = notes.last(); notes.removeAt(notes.size - 1) } else i++ }
        val b = brightness.next(); if (now % 32 == 0L) filter.tune(b); now++
        return (dry + filter.next(wet)) * (if (now <= dipUntil) gain.value else back.value)
    }

    // --- notes ---

    /** One note or drum hit. It rises over [attack] seconds, then falls away over [length]. */
    private abstract inner class Note(val start: Long, private val length: Double, private val attack: Double, private val g: Double, val dry: Boolean) {
        val end = start + ((length + 0.05) * rate).toLong(); private var n = 0
        protected var t = 0.0; private set
        abstract fun wave(): Double
        fun next(): Double { t = n++.toDouble() / rate; val e = if (t < attack) 0.0001 + (g - 0.0001) * t / attack else if (t < attack + length) g * (0.0008 / g).pow((t - attack) / length) else 0.0008; return wave() * e }
    }
    private val notes = ArrayList<Note>()

    /** A note at [pitch] Hz, gliding to [to] if given. [dry] ones skip the filter. */
    private fun tone(wave: Wave, pitch: Double, at: Long, length: Double, g: Double, to: Double? = null, dry: Boolean = false) {
        val o = Oscillator(wave, rate); notes += object : Note(at, length, 0.004, g, dry) { override fun wave() = o.next(if (to == null) pitch else pitch * (to / pitch).pow((t / (length * 0.8)).coerceAtMost(1.0))) }
    }
    private fun noise(at: Long, length: Double, pitch: Double, q: Double, g: Double, kind: Filter = Filter.BANDPASS) {
        val f = Biquad(kind, q, rate).tune(pitch); var i = ((at.toDouble() / rate * 7.3) % 1.5 * rate).toInt(); notes += object : Note(at, length, 0.002, g, true) { override fun wave() = f.next(hiss[i++ % hiss.size].toDouble()) }
    }
    private fun hz(note: Int) = 440 * 2.0.pow((note - 69) / 12.0)

    /** Step [n] of the tune, sixteen to a bar, each [length] seconds long. */
    private fun play(n: Int, at: Long, length: Double) {
        level += (want - level) * 0.06; val i = n % 16; val bar = n / 16; val chord = chords[bar / 2 % 4]; val fill = bar % 8 == 7 && i >= 8; val l = level; val tune = lead[bar % 4][i]; brightness.target = 500 + l * l * 6500
        if (menu) {
            if (i == 0 || i == 10) tone(Wave.SINE, 130.0, at, 0.22, 0.75, 42.0, true); if (i == 4 || i == 12) noise(at, 0.13, 1700.0, 0.8, 0.28); if (i % 2 == 0) noise(at, 0.03, 8500.0, 1.0, if (i % 4 == 2) 0.13 else 0.06, Filter.HIGHPASS)
            if (toms[i] >= 0) tone(Wave.SINE, listOf(98.0, 131.0, 165.0)[toms[i]], at, 0.2, 0.3, 62.0, true); if (bass[i] == 1) tone(Wave.SAW, hz(root + chord - 12), at, length * 1.7, 0.2)
            if (tune != null && bar % 8 >= 2) tone(Wave.TRIANGLE, hz(root + tune + 12), at, length * 2.4, 0.13); return
        }
        // drums
        if (i % 4 == 0 || (fill && i % 2 == 0)) tone(Wave.SINE, 155.0, at, 0.17, 0.95, 44.0, true)
        if (i == 4 || i == 12 || (fill && i % 3 == 0)) { noise(at, 0.14, 1900.0, 0.7, 0.42); tone(Wave.TRIANGLE, 230.0, at, 0.09, 0.24, 130.0, true) }
        noise(at, if (i % 4 == 2) 0.09 else 0.028, 9000.0, 1.0, (if (i % 4 == 2) 0.17 else if (i % 2 == 1) 0.05 else 0.09) * (0.6 + l * 0.6), Filter.HIGHPASS)
        if (toms[i] >= 0 && l > 0.3) tone(Wave.SINE, listOf(92.0, 123.0, 165.0)[toms[i]], at, 0.18, 0.36, 58.0, true)
        // bass, stabs and lead
        if (bass[i] == 1 || l > 0.85) { val f = hz(root + chord - 12 + if (i == 14) 12 else 0); tone(Wave.SAW, f, at, length * 1.25, 0.27); tone(Wave.SQUARE, f * 0.5, at, length * 1.25, 0.15) }
        if (l > 0.45 && (i == 0 || i == 6 || i == 12) && bar % 4 > 1) for (k in listOf(0, 7, 12)) tone(Wave.SAW, hz(root + chord + k + 12), at, length * 2.2, 0.052)
        if (l > 0.42 && tune != null && bar % 16 >= 2) { tone(Wave.SQUARE, hz(root + tune + 12), at, length * 1.5, 0.05 + 0.055 * l); if (l > 0.8) tone(Wave.SAW, hz(root + tune + 24), at, length * 1.1, 0.055) }
    }

    private companion object {
        val BASS = listOf(listOf(1, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1, 0, 0, 1, 0), listOf(1, 0, 1, 0, 0, 1, 0, 1, 1, 0, 1, 0, 0, 1, 0, 0), listOf(1, 1, 0, 1, 0, 1, 1, 0, 1, 1, 0, 1, 0, 1, 0, 1))
        /** As steps of the scale, two bars each. */
        val CHORDS = listOf(listOf(0, 0, 3, 4), listOf(0, 5, 3, 0), listOf(0, 0, 5, 4), listOf(0, 2, 0, 5))
        /** Semitones above the key. */
        val SCALES = mapOf(
            Biome.DESERT to listOf(0, 1, 4, 5, 7, 8, 10), Biome.MESA to listOf(0, 1, 4, 5, 7, 8, 10), Biome.VOLCANO to listOf(0, 1, 3, 5, 7, 8, 10), Biome.SCRAP to listOf(0, 3, 5, 6, 7, 10), Biome.CITY to listOf(0, 2, 3, 5, 7, 8, 10), Biome.CRYSTAL to listOf(0, 2, 3, 5, 7, 9, 10),
            Biome.ICE to listOf(0, 2, 3, 7, 8), Biome.SALT to listOf(0, 2, 4, 7, 9), Biome.SKY to listOf(0, 2, 4, 7, 9), Biome.JUNGLE to listOf(0, 3, 5, 7, 10), Biome.SWAMP to listOf(0, 3, 5, 6, 7, 10), Biome.ASH to listOf(0, 1, 3, 5, 7, 8, 10),
            Biome.ARENA to listOf(0, 2, 4, 5, 7, 9, 11), Biome.COAST to listOf(0, 2, 4, 7, 9), Biome.MAPLE to listOf(0, 2, 3, 5, 7, 9, 10), Biome.FACTORY to listOf(0, 3, 5, 6, 7, 10), Biome.PEAK to listOf(0, 2, 4, 6, 7, 9, 11), Biome.NIGHT to listOf(0, 1, 4, 5, 7, 8, 10),
            Biome.CANYON to listOf(0, 2, 4, 5, 7, 9, 10), Biome.FORGE to listOf(0, 1, 3, 5, 6, 8, 10), Biome.BLIZZARD to listOf(0, 2, 3, 7, 8), Biome.SUNSET to listOf(0, 2, 3, 5, 7, 9, 10), Biome.REEF to listOf(0, 2, 3, 6, 7, 8, 11), Biome.SPACE to listOf(0, 2, 4, 6, 7, 9, 11),
        )
    }
}
