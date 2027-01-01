/*
 * Game controllers on Linux. GLFW knows the layout of most of them (Xbox, PlayStation, Switch Pro and
 * many more), so a button here is named for where it sits on an Xbox controller, whatever is printed on
 * it. More layouts come from gamecontrollerdb.txt, packed with the game, and from
 * SDL_GAMECONTROLLERCONFIG if it's set (Steam sets it), in the same format.
 *
 * In a race the left stick or D-pad steers, A or the right trigger boosts, and B, X, the right bumper or
 * the left trigger drifts. In the menus the D-pad or left stick moves the highlight, A presses it, B goes
 * back and the right stick scrolls, by standing in for the arrow keys, Enter and Esc.
 */
package io.github.lionblaze55.tetherburn.pc

import io.github.lionblaze55.tetherburn.core.input.Hands
import io.github.lionblaze55.tetherburn.platform.clock
import org.lwjgl.glfw.GLFW.*
import org.lwjgl.glfw.GLFWGamepadState
import org.lwjgl.system.MemoryUtil
import kotlin.math.abs
import kotlin.math.max

/**
 * @param racing whether a race is on, rather than a menu.
 * @param menuKey presses or lets go of a key (GLFW's number for it) in the menus.
 * @param scroll scrolls the menu on screen by that many notches of a mouse wheel (down is positive).
 * @param onStart the Start button was pressed. @param onBack B was pressed in a menu. @param onItem Y or the left bumper was pressed in a race.
 * @param onUse a button is down, or the stick pushed over.
 */
class Gamepad(
    private val pad: Hands.Device, private val racing: () -> Boolean, private val menuKey: (key: Int, down: Boolean) -> Unit, private val scroll: (Float) -> Unit, private val onStart: () -> Unit, private val onBack: () -> Unit, private val onItem: () -> Unit, private val onUse: () -> Unit, private val say: (String) -> Unit,
) {
    private val state = GLFWGamepadState.create(); private val on = BooleanArray(GLFW_GAMEPAD_BUTTON_LAST + 1); private val was = BooleanArray(on.size); private val axes = FloatArray(GLFW_GAMEPAD_AXIS_LAST + 1)
    private var hadOne = false; private var last = 0.0
    /** The arrow key the D-pad or stick is holding in a menu (0 for none), and when it next repeats. */
    private var arrow = 0; private var repeatAt = 0.0

    /** Loads the extra layouts, says which controllers are plugged in now, and keeps saying as they come and go. */
    fun watch() {
        Gamepad::class.java.getResourceAsStream("/gamecontrollerdb.txt")?.use { learn(it.readBytes().decodeToString()) }; System.getenv("SDL_GAMECONTROLLERCONFIG")?.let(::learn)
        for (id in GLFW_JOYSTICK_1..GLFW_JOYSTICK_LAST) if (glfwJoystickPresent(id)) announce(id)
        glfwSetJoystickCallback { id, event -> if (event == GLFW_CONNECTED) announce(id) else say("Controller unplugged") }
    }
    private fun learn(layouts: String) { val text = MemoryUtil.memASCII(layouts); try { glfwUpdateGamepadMappings(text) } finally { MemoryUtil.memFree(text) } }

    private fun announce(id: Int) {
        if (glfwJoystickIsGamepad(id)) { say("Controller ready: ${glfwGetGamepadName(id)}"); return }
        // a stick or wheel GLFW has no layout for: say so, and leave what it is in the terminal for a bug report
        val name = glfwGetJoystickName(id) ?: "unknown"; say("Tetherburn doesn't know this controller's layout: $name"); System.err.println("Controller without a known layout: $name (id ${glfwGetJoystickGUID(id)})")
    }

    /** Reads every controller plugged in. Called once a frame. */
    fun poll() {
        on.fill(false); axes.fill(0f); axes[GLFW_GAMEPAD_AXIS_LEFT_TRIGGER] = -1f; axes[GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER] = -1f; var found = false
        for (id in GLFW_JOYSTICK_1..GLFW_JOYSTICK_LAST) {
            if (!glfwJoystickPresent(id) || !glfwJoystickIsGamepad(id) || !glfwGetGamepadState(id, state)) continue
            found = true   // with more than one plugged in, whichever is being used wins
            for (b in on.indices) if (state.buttons(b).toInt() == GLFW_PRESS) on[b] = true
            for (a in axes.indices) { val v = state.axes(a); val trigger = a == GLFW_GAMEPAD_AXIS_LEFT_TRIGGER || a == GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER; if (if (trigger) v > axes[a] else abs(v) > abs(axes[a])) axes[a] = v }
        }
        if (on.any { it } || abs(axes[GLFW_GAMEPAD_AXIS_LEFT_X]) > 0.5f) onUse(); if (found || hadOne) feed(on, axes, clock()); hadOne = found   // once more after the last one is unplugged, so nothing it was holding sticks
    }

    /** What a controller's [buttons] and [axes] mean at time [now], in seconds (both numbered as GLFW numbers a gamepad's). */
    internal fun feed(buttons: BooleanArray, axes: FloatArray, now: Double) {
        fun held(b: Int) = buttons[b]
        fun pressed(b: Int) = buttons[b] && !was[b]
        if (pressed(GLFW_GAMEPAD_BUTTON_START)) onStart()
        if (racing()) {
            hold(0, now); fun squeezed(axis: Int) = (axes[axis] + 1) / 2 > 0.3
            pad.steer = if (held(GLFW_GAMEPAD_BUTTON_DPAD_LEFT)) -1.0 else if (held(GLFW_GAMEPAD_BUTTON_DPAD_RIGHT)) 1.0 else Hands.stick(axes[GLFW_GAMEPAD_AXIS_LEFT_X].toDouble())
            pad.boost = held(GLFW_GAMEPAD_BUTTON_A) || squeezed(GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER); pad.drift = held(GLFW_GAMEPAD_BUTTON_B) || held(GLFW_GAMEPAD_BUTTON_X) || held(GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER) || squeezed(GLFW_GAMEPAD_AXIS_LEFT_TRIGGER)
            if (pressed(GLFW_GAMEPAD_BUTTON_Y) || pressed(GLFW_GAMEPAD_BUTTON_LEFT_BUMPER)) onItem()
        } else {
            pad.letGo(); val x = axes[GLFW_GAMEPAD_AXIS_LEFT_X]; val y = axes[GLFW_GAMEPAD_AXIS_LEFT_Y]
            hold(when {
                held(GLFW_GAMEPAD_BUTTON_DPAD_LEFT) -> GLFW_KEY_LEFT; held(GLFW_GAMEPAD_BUTTON_DPAD_RIGHT) -> GLFW_KEY_RIGHT; held(GLFW_GAMEPAD_BUTTON_DPAD_UP) -> GLFW_KEY_UP; held(GLFW_GAMEPAD_BUTTON_DPAD_DOWN) -> GLFW_KEY_DOWN
                // the stick: whichever way it's pushed furthest, once it's pushed well over
                max(abs(x), abs(y)) < 0.6f -> 0; abs(x) > abs(y) -> if (x < 0) GLFW_KEY_LEFT else GLFW_KEY_RIGHT; else -> if (y < 0) GLFW_KEY_UP else GLFW_KEY_DOWN
            }, now)
            if (buttons[GLFW_GAMEPAD_BUTTON_A] != was[GLFW_GAMEPAD_BUTTON_A]) menuKey(GLFW_KEY_ENTER, buttons[GLFW_GAMEPAD_BUTTON_A]); if (pressed(GLFW_GAMEPAD_BUTTON_B)) onBack()
            val ry = axes[GLFW_GAMEPAD_AXIS_RIGHT_Y]; if (abs(ry) > 0.25f) scroll(ry * 14 * (now - last).coerceIn(0.0, 0.1).toFloat())
        }
        buttons.copyInto(was); last = now
    }

    /** Holds down arrow key [key] (0 for none) in the menus. Held, it repeats like a keyboard's. */
    private fun hold(key: Int, now: Double) {
        if (key != arrow) { if (arrow != 0) menuKey(arrow, false); arrow = key; if (key != 0) { menuKey(key, true); repeatAt = now + 0.4 } }
        else if (key != 0 && now >= repeatAt) { menuKey(key, true); repeatAt = now + 0.13 }
    }
}
