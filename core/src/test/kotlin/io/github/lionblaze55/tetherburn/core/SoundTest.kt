/*
 * Checks the sound effects against the ones the old JavaScript version made, and that the mix behaves.
 */
package io.github.lionblaze55.tetherburn.core

import io.github.lionblaze55.tetherburn.core.audio.Effect
import io.github.lionblaze55.tetherburn.core.audio.Synth
import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.save.int
import io.github.lionblaze55.tetherburn.core.save.list
import io.github.lionblaze55.tetherburn.core.save.num
import io.github.lionblaze55.tetherburn.core.save.obj
import io.github.lionblaze55.tetherburn.core.sim.Track
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

class SoundTest {
    /** With -Ptetherburn.audio=<folder>, writes what the tests make as WAV files to listen to. */
    private fun save(name: String, data: FloatArray, rate: Int, channels: Int) {
        val folder = System.getProperty("tetherburn.audio") ?: return
        val bytes = ByteArray(data.size * 2); data.forEachIndexed { i, v -> val s = (v.coerceIn(-1f, 1f) * 32767).toInt(); bytes[i * 2] = s.toByte(); bytes[i * 2 + 1] = (s shr 8).toByte() }
        File(folder).mkdirs(); AudioSystem.write(AudioInputStream(ByteArrayInputStream(bytes), AudioFormat(rate.toFloat(), 16, channels, true, false), data.size.toLong() / channels), AudioFileFormat.Type.WAVE, File(folder, "$name.wav"))
    }

    @Test fun effectsMatchTheOriginal() {
        val all = Json.parseToJsonElement(javaClass.getResource("/original/sounds.json")!!.readText()).obj!!; assertTrue(Effect.entries.map { it.name.lowercase() }.containsAll(all.keys))
        for (e in Effect.entries) {
            // the ones added since have nothing to match
            val o = all[e.name.lowercase()].obj; if (o == null) { val b = e.render(0); assertTrue("$e", b.all { it.isFinite() && abs(it) <= 1f } && b.any { abs(it) > 0.2f }); save(e.name.lowercase(), b, Effect.RATE, 1); continue }
            val b = e.render(o["take"].int!!); assertEquals(e.name, o["length"].int, b.size)
            assertEquals("$e energy", o["energy"].num!!, b.sumOf { it.toDouble() * it }, 0.02 + o["energy"].num!! * 1e-3); val step = max(1, b.size / 60)
            o["at"].list.forEachIndexed { i, v -> assertEquals("$e at $i", v.num!!, b[i * step].toDouble(), 2e-3) }; save(e.name.lowercase(), b, Effect.RATE, 1)
        }
    }

    /** Runs the mixer for [seconds], calling [each] every tenth of one. */
    private fun mix(name: String, seconds: Int, each: Synth.(Int) -> Unit): FloatArray {
        val s = Synth(48000); s.prepare().join(); val out = FloatArray(seconds * 48000 * 2); val block = FloatArray(480 * 2)
        for (i in 0 until seconds * 100) { if (i % 10 == 0) s.each(i / 10); s.render(block, 480); block.copyInto(out, i * 960) }
        save(name, out, 48000, 2); return out
    }
    private fun loudness(a: FloatArray, from: Double, to: Double): Double { val i = (from * 96000).toInt(); val j = (to * 96000).toInt(); return sqrt((i until j).sumOf { a[it].toDouble() * a[it] } / (j - i)) }

    @Test fun aRaceNeverClips() {
        val out = mix("race", 20) { t ->
            if (t == 0) { play(Track(Course.of("ochre")!!)); startEngine(Build()); intensity(0.9) }
            engine((t / 60.0).coerceAtMost(1.0), t % 40 > 25, t % 30 > 20, t in 120..150); if (t % 7 == 0) play(Effect.CRATE, pan = 0.5); if (t % 23 == 0) play(Effect.HIT, pan = -0.5); if (t == 120) play(Effect.TETHERBURN); if (t == 160) play(Effect.BLOW)
        }
        assertTrue(out.all { it.isFinite() && abs(it) <= 0.95f }); assertTrue(loudness(out, 2.0, 20.0) > 0.05); assertEquals(0.0, out.average(), 0.01)
    }

    @Test fun musicStopsWhenTurnedDown() {
        val out = mix("menu", 12) { t -> if (t == 0) play(null); if (t == 80) volumes(0.8, 0.0) }
        assertTrue(loudness(out, 3.0, 7.0) > 0.02); assertTrue(loudness(out, 10.0, 12.0) < 0.001)
    }
}
