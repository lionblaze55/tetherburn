/*
 * The player's engine: two voices a fifth apart and one an octave down through a soft clipper and a
 * low-pass, with rough air on top for speed and for drifts.
 */
package io.github.lionblaze55.tetherburn.core.audio

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Dial
import io.github.lionblaze55.tetherburn.core.data.Look
import io.github.lionblaze55.tetherburn.core.util.clamp
import kotlin.math.tanh

/** The two waves, how high it is, how bright and how loud. */
private class Voice(val first: Wave, val second: Wave, val pitch: Double, val bright: Double, val loud: Double)

private val VOICES = mapOf(
    "turbine" to Voice(Wave.SAW, Wave.TRIANGLE, 1.3, 760.0, 0.15), "rattle" to Voice(Wave.SQUARE, Wave.SAW, 0.72, 520.0, 0.13), "growl" to Voice(Wave.SAW, Wave.SQUARE, 0.5, 430.0, 0.2),
    "scream" to Voice(Wave.SAW, Wave.SAW, 1.75, 1250.0, 0.1), "hum" to Voice(Wave.TRIANGLE, Wave.TRIANGLE, 0.95, 900.0, 0.26), "wail" to Voice(Wave.TRIANGLE, Wave.SAW, 1.5, 1100.0, 0.14),
)

internal class EngineSound(b: Build, rate: Int, private val hiss: FloatArray) {
    private val voice = VOICES.getValue(b[Look.VOICE]); private val tuned = voice.pitch * b[Dial.PITCH]; private val rough = b[Look.VOICE] == "rattle"
    private val one = Oscillator(voice.first, rate); private val two = Oscillator(voice.second, rate); private val low = Oscillator(Wave.SINE, rate); private val wobble = Oscillator(Wave.SINE, rate); private val flutter = Oscillator(Wave.SAW, rate)
    private val pitch = Eased(440.0, rate, 0.07); private val bright = Eased(voice.bright, rate, 0.1); private val loud = Eased(0.0, rate, 0.07)
    private val air = Eased(0.0, rate, 0.1); private val airPitch = Eased(500.0, rate, 0.12); private val slide = Eased(0.0, rate, 0.05); private val slideFlutter = Eased(0.0, rate, 0.05); private val slidePitch = Eased(720.0, rate, 0.06)
    private val body = Biquad(Filter.LOWPASS, 0.7, rate); private val airBand = Biquad(Filter.BANDPASS, 0.6, rate); private val slideBand = Biquad(Filter.BANDPASS, 0.9, rate)
    private var n = 0

    fun set(speed: Double, boost: Boolean, drift: Boolean, tetherburn: Boolean) {
        pitch.target = (46 + speed * 118) * tuned * (if (tetherburn) 1.3 else if (boost) 1.15 else 1.0) * (if (drift) 0.94 else 1.0)
        bright.target = voice.bright * (0.5 + speed * 0.75) + if (tetherburn) 900.0 else if (boost) 450.0 else 0.0; loud.target = voice.loud * (0.5 + 0.25 * speed) * if (tetherburn) 1.5 else if (boost) 1.25 else 1.0
        air.target = speed * speed * 0.1 + if (tetherburn) 0.2 else if (boost) 0.1 else 0.0; airPitch.target = 280 + speed * 520 + if (boost) 260.0 else 0.0
        slide.target = if (drift) 0.3 else 0.0; slideFlutter.target = if (drift) 0.13 else 0.0; slidePitch.target = if (drift) 730.0 else 600.0
    }

    fun next(): Double {
        val f = pitch.next(); val b = bright.next(); val a = airPitch.next(); val s = slidePitch.next(); if (n % 32 == 0) { body.tune(b); airBand.tune(a); slideBand.tune(s) }
        val tone = one.next(f + wobble.next(if (rough) 23.0 else 6.5) * (if (rough) 11.0 else 2.5)) + two.next(f * 1.498) + low.next(f * 0.5)
        // the drift's hiss is slowed down, so it rumbles
        val at = n * 0.42; val k = at.toInt(); val rumble = hiss[k % hiss.size] + (hiss[(k + 1) % hiss.size] - hiss[k % hiss.size]) * (at - k); val wind = hiss[n % hiss.size].toDouble(); n = (n + 1) % (hiss.size * 50)
        return body.next(tanh(2.1 * clamp(tone, -1.0, 1.0))) * loud.next() + airBand.next(wind) * air.next() + slideBand.next(rumble) * (slide.next() + flutter.next(31.0) * slideFlutter.next())
    }
}
