/*
 * What the player is doing with their thumbs, the phone, a keyboard or a controller, turned into
 * steering, boost and drift. The platform's code and the touch controls write these from the UI
 * thread; the race reads them once a frame.
 */
package io.github.lionblaze55.tetherburn.core.input

import io.github.lionblaze55.tetherburn.core.save.Settings
import io.github.lionblaze55.tetherburn.core.save.Steering
import io.github.lionblaze55.tetherburn.core.sim.Input
import io.github.lionblaze55.tetherburn.core.util.clamp
import io.github.lionblaze55.tetherburn.core.util.sgn
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow

class Hands {
    /** What the player last used, so lessons can name the right buttons. Null until something has been. */
    enum class Using { TOUCH, KEYS, PAD }
    @Volatile var using: Using? = null
    /** One device's buttons and steering, from -1 (left) to 1 (right). */
    class Device { @Volatile var steer = 0.0; @Volatile var boost = false; @Volatile var drift = false; fun letGo() { steer = 0.0; boost = false; drift = false } }

    /** The thumb drag or the two buttons on the screen, the keyboard (always all the way over) and a controller. */
    val touch = Device(); val keys = Device(); val pad = Device()
    /** How far the phone leans, and when it last said so ([System.nanoTime]). */
    @Volatile var lean = 0.0; @Volatile var leanAt = 0L
    /** Keys have no halfway, so they swing over in a moment. */
    private var swing = 0.0
    /** Using an item is one press, which lasts a moment so a guest's host is sure to hear of it. */
    @Volatile private var pressed = false; private var itemFor = 0.0
    fun useItem() { pressed = true }

    fun letGo() { touch.letGo(); keys.letGo(); pad.letGo(); pressed = false }

    /** Puts what they add up to, [dt] seconds on, in [out]. */
    fun read(dt: Double, s: Settings, out: Input) {
        val key = keys.steer; val most = dt * (if (key == 0.0) 11 else 7); swing += clamp(key - swing, -most, most)
        val phone = if (s.steering == Steering.TILT) lean * (if (s.invertTilt) -1 else 1) else touch.steer
        val x = clamp(swing + pad.steer + phone, -1.0, 1.0)
        out.steer = sgn(x) * abs(x).pow(1.2) * min(1.2, s.sensitivity); out.boost = touch.boost || keys.boost || pad.boost; out.drift = touch.drift || keys.drift || pad.drift
        if (pressed) { pressed = false; itemFor = 0.15 }; out.item = itemFor > 0; itemFor -= dt
    }

    companion object {
        /** A stick at [x] with its loose middle taken out. */
        fun stick(x: Double) = if (abs(x) < 0.12) 0.0 else (x - sgn(x) * 0.12) / 0.88
        /** The phone leaning [degrees] to the right. 24 is all the way over. */
        fun lean(degrees: Double) = clamp(degrees / 24, -1.0, 1.0).let { if (abs(it) < 0.06) 0.0 else it }
    }
}
