/*
 * How the host drives a guest's pod. Guests run a little ahead and say which moment of the race each move is for,
 * so most moves are here before they are due. Each one waits for its moment, and the pod does here exactly what it
 * did on the guest's screen, down to a quick tap.
 */
package io.github.lionblaze55.tetherburn.core.net

import io.github.lionblaze55.tetherburn.core.sim.Input
import io.github.lionblaze55.tetherburn.core.sim.STEP
import io.github.lionblaze55.tetherburn.core.util.clamp
import java.util.concurrent.ConcurrentLinkedQueue

/** What a guest's hands do from race time [t] on, and the colour its sparks have on its own screen ([Input.tier]). */
class Move(val t: Double, steer: Double, val boost: Boolean, val drift: Boolean, val item: Boolean, val tier: Int = 0) { val steer = clamp(steer, -1.4, 1.4) }

/** The moves one guest has sent. They are added and taken on different threads. */
class Reins {
    private val moves = ConcurrentLinkedQueue<Move>()
    fun add(m: Move) { moves += m }

    /** Sets [into] to what the guest does in the step after race time [t]. Moves that come late are made up for one button at a time, so that no tap is lost. */
    fun take(t: Double, into: Input) {
        while (true) {
            val m = moves.peek() ?: return; if (m.t > t + STEP / 2 && m.t < t + 1) return
            val pressed = m.boost != into.boost || m.drift != into.drift || m.item != into.item
            into.steer = m.steer; into.boost = m.boost; into.drift = m.drift; into.item = m.item; into.tier = m.tier; moves.poll(); if (pressed) return
        }
    }
}
