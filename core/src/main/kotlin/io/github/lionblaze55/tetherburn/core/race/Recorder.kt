/*
 * Time trials: writes down where you go, and plays the best run back as a ghost.
 */
package io.github.lionblaze55.tetherburn.core.race

import io.github.lionblaze55.tetherburn.core.save.Ghost
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.clamp
import io.github.lionblaze55.tetherburn.core.util.lerp
import io.github.lionblaze55.tetherburn.core.util.roundInt
import kotlin.math.max

class Recorder {
    private val path = ArrayList<Int>()
    fun path() = path.toIntArray()

    /** Call every frame. */
    fun watch(race: Race, r: Racer) {
        if (race.go && !r.finished) while (path.size / 4 * EVERY <= race.t) { path += roundInt(r.s * 10); path += roundInt(r.d * 10); path += roundInt(r.yaw * 100); path += roundInt((r.y - race.track.heightAt(r.s, r.d)) * 10) }
    }

    companion object {
        /** Seconds between points. */
        private const val EVERY = 0.2

        /** Puts [r] where the ghost was [t] seconds into its run. */
        fun replay(g: Ghost, r: Racer, t: Double, track: Track) {
            val d = g.path; val n = d.size / 4; val f = clamp(t / EVERY, 0.0, n - 1.001); val i = f.toInt(); fun at(k: Int) = lerp(d[i * 4 + k].toDouble(), d[(i + 1) * 4 + k].toDouble(), f - i)
            r.s = if (t < 0) -14.0 else at(0) / 10; r.d = at(1) / 10; r.yaw = at(2) / 100; r.drive = r.yaw * 0.5; r.v = if (n > 2) (d[(i + 1) * 4] - d[i * 4]) / 2.0 else 0.0; r.y = track.heightAt(r.s, r.d) + max(1.0, at(3) / 10); r.gone = t >= n * EVERY
        }
    }
}
