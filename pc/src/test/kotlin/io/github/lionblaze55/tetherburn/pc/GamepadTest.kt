/*
 * What a controller's buttons and sticks do in a race and in the menus.
 */
package io.github.lionblaze55.tetherburn.pc

import io.github.lionblaze55.tetherburn.core.input.Hands
import org.lwjgl.glfw.GLFW.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GamepadTest {
    private val hands = Hands.Device(); private var racing = true; private val log = ArrayList<String>(); private var now = 0.0
    private val pad = Gamepad(hands, { racing }, { k, d -> log += "$k ${if (d) "down" else "up"}" }, { log += "scroll" }, { log += "start" }, { log += "back" }, { log += "item" }, {}) {}
    private fun feed(vararg down: Int, x: Float = 0f, y: Float = 0f, lt: Float = -1f, rt: Float = -1f, after: Double = 0.016) { now += after; pad.feed(BooleanArray(GLFW_GAMEPAD_BUTTON_LAST + 1) { it in down }, FloatArray(GLFW_GAMEPAD_AXIS_LAST + 1).also { it[GLFW_GAMEPAD_AXIS_LEFT_X] = x; it[GLFW_GAMEPAD_AXIS_LEFT_Y] = y; it[GLFW_GAMEPAD_AXIS_LEFT_TRIGGER] = lt; it[GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER] = rt }, now) }

    @Test fun driving() {
        feed(x = 0.05f); assertEquals(0.0, hands.steer); feed(x = 1f, rt = 1f); assertEquals(1.0, hands.steer, 1e-6); assertTrue(hands.boost); assertFalse(hands.drift)
        feed(GLFW_GAMEPAD_BUTTON_DPAD_LEFT, GLFW_GAMEPAD_BUTTON_A, lt = 0.5f); assertEquals(-1.0, hands.steer); assertTrue(hands.boost && hands.drift); feed(GLFW_GAMEPAD_BUTTON_START); assertEquals(listOf("start"), log); assertFalse(hands.boost)
        feed(GLFW_GAMEPAD_BUTTON_Y); feed(GLFW_GAMEPAD_BUTTON_Y); feed(); feed(GLFW_GAMEPAD_BUTTON_LEFT_BUMPER); assertEquals(listOf("start", "item", "item"), log)
    }

    @Test fun menus() {
        racing = false; feed(y = 1f); feed(y = 1f, after = 0.5); feed(); assertEquals(listOf("$GLFW_KEY_DOWN down", "$GLFW_KEY_DOWN down", "$GLFW_KEY_DOWN up"), log); log.clear()
        feed(GLFW_GAMEPAD_BUTTON_A); feed(); feed(GLFW_GAMEPAD_BUTTON_B); feed(GLFW_GAMEPAD_BUTTON_B); assertEquals(listOf("$GLFW_KEY_ENTER down", "$GLFW_KEY_ENTER up", "back"), log)
    }

    /** Whatever was held when a menu opened over the race is let go. */
    @Test fun pausingLetsGo() { feed(x = 1f, rt = 1f); racing = false; feed(x = 0f, rt = 1f); assertFalse(hands.boost); assertEquals(0.0, hands.steer) }
}
