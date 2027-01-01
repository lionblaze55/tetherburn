/*
 * Everything you hear, mixed live: sound effects (Effect.kt), the engine (EngineSound.kt) and music
 * (Music.kt). It is plain Kotlin, so the same code runs on a phone, on Linux and in tests.
 *
 *   effects, engine -> volume -> a little treble off --\
 *   music -> volume, ducked under big hits ------------+--> compressor -> soft clip -> out
 *
 * The game calls these functions from any thread; they only queue up. The sound thread calls
 * [render], which does what is queued and mixes the next block.
 */
package io.github.lionblaze55.tetherburn.core.audio

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.clamp
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

class Synth(val rate: Int) {
    private val queue = ConcurrentLinkedQueue<() -> Unit>()
    private val bank = ConcurrentHashMap<Effect, List<FloatArray>>()
    private val random = Random(77)
    /** Two seconds of hiss that the engine and the drums are cut from. */
    private val hiss = FloatArray(rate * 2) { random.nextFloat() * 2 - 1 }

    private val music = Music(rate, hiss)
    private var engine: EngineSound? = null
    private val volume = Eased(0.8, rate, 0.01)
    private val treble = List(2) { Biquad(Filter.HIGHSHELF, -5.0, rate).tune(5200.0) }
    private val compressor = Compressor(rate, -13.0, 8.0, 14.0, 0.003, 0.14)
    private var now = 0L
    @Volatile private var paused = false

    /** Makes all the effects in the background, the ones needed first first. */
    fun prepare() = thread(name = "tetherburn-sounds", isDaemon = true, priority = Thread.MIN_PRIORITY) {
        val first = listOf(Effect.TICK, Effect.OK, Effect.BEEP, Effect.GO, Effect.CELL, Effect.PING, Effect.NEAR, Effect.WALL, Effect.BOOST, Effect.KICK)
        for (e in first + (Effect.entries - first.toSet())) bank[e] = List(e.takes) { e.render(it) }
    }

    // --- from the game ---

    /** Volumes from 0 to 1. */
    fun volumes(effects: Double, music: Double) = tell { volume.target = effects; this.music.volume = music }
    fun pause() { paused = true }
    fun resume() { paused = false }
    /** Plays the menu's tune, or [track]'s own. Does nothing if it is already playing. */
    fun play(track: Track?) = tell { music.play(track) }
    /** How busy the music is, from 0 to 1. */
    fun intensity(v: Double) = tell { music.want = v }
    /** Lifts the music a semitone, for the last lap. */
    fun lift() = tell { music.root++ }
    fun startEngine(b: Build) { val e = EngineSound(b, rate, hiss); tell { engine = e } }
    fun stopEngine() = tell { engine = null }
    /** [speed] from 0 to about 1. */
    fun engine(speed: Double, boost: Boolean, drift: Boolean, tetherburn: Boolean) = tell { engine?.set(speed, boost, drift, tetherburn) }

    /** Plays [e]. [x] is how much of it: a chain, a tier, seconds in the air. [pan] is -1 left to 1 right. */
    fun play(e: Effect, x: Double = 0.0, pan: Double = 0.0) = tell {
        val key = music.key; val n = x.toInt()
        when (e) {
            Effect.CELL -> hit(e, 0.9, semitones = key + SCALE[min(8, n)], gap = 0.045)
            Effect.NEAR -> { hit(e, 0.95, pan, gap = 0.12); hit(Effect.PING, 1.0, pan * 0.5, key + SCALE[clamp(x - 1, 0.0, 7.0).toInt()], gap = 0.1, delay = 0.05) }
            Effect.TIER -> hit(e, 0.75 + x * 0.12, semitones = key + listOf(0, 4, 7)[(n - 1).coerceIn(0, 2)])
            Effect.KICK -> hit(e, 0.7 + x * 0.12, semitones = key * 0.5 + n * 2 - 2, duck = if (n > 2) 0.6 else 1.0)
            Effect.TETHERBURN -> hit(e, semitones = key, duck = 0.35, gap = 0.5)
            Effect.SNAP -> hit(e, duck = 0.45)
            Effect.PAD -> hit(e, semitones = key)
            Effect.FLOAT -> hit(e, semitones = key, gap = 0.4)
            Effect.SPLASH, Effect.COUGH, Effect.WHOOMP -> hit(e, 1.0, pan, gap = 0.4)
            Effect.FIX, Effect.LAP, Effect.FINISH, Effect.GO, Effect.BEEP, Effect.OUT, Effect.BUY, Effect.OK -> hit(e, semitones = key, gap = 0.03)
            Effect.TAKEDOWN -> hit(e, semitones = key, duck = 0.5, gap = 0.2)
            Effect.SCRAPE -> hit(e, 0.8, pan, gap = 0.13, loose = 0.12)
            Effect.WALL -> hit(e, 1.0, pan, duck = 0.7, loose = 0.07, gap = 0.12)
            Effect.HIT -> hit(e, 1.0, pan, duck = 0.45, loose = 0.07)
            Effect.SMASH -> hit(e, 1.0, pan, duck = 0.6, loose = 0.08, gap = 0.07)
            Effect.RAM -> hit(e, 1.0, pan, duck = 0.55, loose = 0.08, gap = 0.1)
            Effect.BUMP -> hit(e, 0.75 + x * 0.35, pan, gap = 0.15, loose = 0.1)
            Effect.CRATE -> hit(e, 1.0, pan, gap = 0.055, loose = 0.12)
            Effect.LAND -> hit(e, clamp(0.45 + (if (x == 0.0) 0.4 else x) * 0.5, 0.4, 1.0), loose = 0.06)
            Effect.BLOW -> hit(e, 1.0, pan, duck = 0.3, loose = 0.06)
            Effect.BOOST -> hit(e, gap = 0.3, loose = 0.04)
            Effect.TICK -> hit(e, loose = 0.08, gap = 0.03)
            else -> hit(e)
        }
    }
    /** Something that happened to somebody else, [g] as loud. */
    fun playFar(e: Effect, g: Double, pan: Double) = tell { hit(e, g, pan) }

    private fun tell(f: () -> Unit) { if (queue.size < 500) queue += f }

    // --- one-shot effects ---

    private class Shot(val data: FloatArray, val start: Long, val speed: Double, val left: Double, val right: Double) { var at = 0.0 }
    private class Last { var time = -9.0; var take = -1; var loud = 1.0 }
    private val shots = ArrayList<Shot>()
    private val last = HashMap<Effect, Last>()

    /**
     * Plays a random take of [e], slightly off pitch, quieter if it repeats quickly and not at all if it
     * would sound like a machine gun ([gap] is in seconds). [duck] dips the music so that it lands.
     */
    private fun hit(e: Effect, g: Double = 1.0, pan: Double = 0.0, semitones: Double? = null, gap: Double = 0.05, loose: Double = 0.05, duck: Double = 1.0, delay: Double = 0.0) {
        val takes = bank[e] ?: return; if (shots.size > 18) return
        val t = now.toDouble() / rate + delay; val p = last.getOrPut(e) { Last() }; val since = t - p.time; if (since < gap) return
        p.loud = if (since < 0.7) max(0.45, p.loud * 0.84) else min(1.0, p.loud + since * 0.35); p.time = t
        var take = random.nextInt(takes.size); if (takes.size > 1 && take == p.take) take = (take + 1) % takes.size; p.take = take
        val speed = if (semitones != null) 2.0.pow(semitones / 12) else 1 + (random.nextDouble() - 0.5) * 2 * loose; val side = (clamp(pan, -0.8, 0.8) + 1) * PI / 4
        shots += Shot(takes[take], now + (delay * rate).toLong(), speed * Effect.RATE / rate, g * p.loud * if (pan == 0.0) 1.0 else cos(side), g * p.loud * if (pan == 0.0) 1.0 else sin(side)); if (duck < 1) music.duck(duck)
    }

    // --- the sound thread ---

    /** Fills [out] with [frames] of sound, left and right by turns. */
    fun render(out: FloatArray, frames: Int) {
        while (true) (queue.poll() ?: break)()
        if (paused) { out.fill(0f, 0, frames * 2); return }
        for (i in 0 until frames) {
            var l = 0.0; var r = 0.0
            for (s in shots) if (now >= s.start) {
                val k = s.at.toInt(); if (k + 1 >= s.data.size) continue
                val v = s.data[k] + (s.data[k + 1] - s.data[k]) * (s.at - k); s.at += s.speed; l += v * s.left; r += v * s.right
            }
            engine?.let { val v = it.next(); l += v; r += v }
            val g = volume.next(); val m = music.next(); compressor.next(treble[0].next(l * g) + m, treble[1].next(r * g) + m)
            out[i * 2] = clip(compressor.outLeft); out[i * 2 + 1] = clip(compressor.outRight); now++
        }
        shots.removeAll { it.at.toInt() + 1 >= it.data.size }
    }
    private fun clip(x: Double) = (0.94 * tanh(1.6 * clamp(x * 0.56, -1.0, 1.0)) / tanh(1.6)).toFloat()

    private companion object { /** Semitones above the key for each cell in a row, or link in a chain. */ val SCALE = listOf(0, 2, 4, 7, 9, 12, 14, 16, 19) }
}
