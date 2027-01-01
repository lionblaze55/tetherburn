/*
 * Tetherburn on Linux: opens the window and runs the loop.
 *
 * Everything happens on the main thread, once per screen refresh: read the keyboard, mouse and
 * controller, run what was posted to the UI, draw the game, draw the menus and HUD over it, show the
 * result. The race itself steps 60 times a second inside the engine, so any refresh rate works.
 *
 * The window asks for X11 (through XWayland on Wayland desktops), because that's the only kind of OpenGL
 * ES window the menu toolkit's drawing library accepts.
 */
package io.github.lionblaze55.tetherburn.pc

import io.github.lionblaze55.tetherburn.core.input.Hands
import io.github.lionblaze55.tetherburn.desktop.LwjglGl
import io.github.lionblaze55.tetherburn.game.Engine
import io.github.lionblaze55.tetherburn.store.SaveStore
import io.github.lionblaze55.tetherburn.ui.AppModel
import io.github.lionblaze55.tetherburn.ui.Phase
import io.github.lionblaze55.tetherburn.ui.TetherburnUi
import org.lwjgl.glfw.GLFW.*
import org.lwjgl.glfw.GLFWErrorCallback
import org.lwjgl.opengles.GLES
import org.lwjgl.system.MemoryUtil.NULL
import java.awt.AWTEvent
import java.awt.ActiveEvent
import java.awt.EventQueue
import java.awt.Toolkit
import java.io.File
import kotlin.system.exitProcess

fun main() {
    val win = openWindow(); val platform = PcPlatform(win); keepOnThisThread(platform)
    val sound = JavaSound(); val hands = Hands(); val engine = Engine(platform, sound, hands); val app = AppModel(platform, SaveStore(saveFolder()), engine, sound, hands)
    engine.start(LwjglGl()); app.begin(); sound.start()
    val ui = UiLayer(platform) { TetherburnUi(app) }; val racing = { app.phase == Phase.RACING && !app.paused }; val back = { if (!app.back()) app.quitting = true }
    connectInput(win, app, racing, ui, back); val pad = Gamepad(hands.pad, racing, { key, down -> ui.key(key, down, 0) }, ui::scrollPanel, { if (app.phase == Phase.RACING) app.back() }, back, hands::useItem, { hands.using = Hands.Using.PAD }) { app.say(it, 3500) }; pad.watch()

    val w = IntArray(1); val h = IntArray(1); var frames = 0
    while (!glfwWindowShouldClose(win)) {
        glfwPollEvents(); pad.poll(); platform.runPosted(); glfwGetFramebufferSize(win, w, h)
        if (w[0] == 0 || h[0] == 0) { glfwWaitEventsTimeout(0.1); continue }   // minimised
        engine.resize(w[0], h[0], UiLayer.density(h[0])); engine.frame(); ui.draw(w[0], h[0])
        Script.shared?.step(frames++, app, ui, w[0], h[0])
        glfwSwapBuffers(win); glfwSetInputMode(win, GLFW_CURSOR, if (racing()) GLFW_CURSOR_HIDDEN else GLFW_CURSOR_NORMAL)
    }
    app.close(); sound.stop(); ui.close(); glfwDestroyWindow(win); glfwTerminate()
    Thread.sleep(300)   // for a room's goodbyes to go out
    exitProcess(0)      // WebRTC and the web client leave threads running that would keep the program open
}

/** Opens the game's window, with OpenGL ES 3.0 ready to use in it. */
private fun openWindow(): Long {
    GLFWErrorCallback.createPrint(System.err).set()
    if (glfwPlatformSupported(GLFW_PLATFORM_X11)) glfwInitHint(GLFW_PLATFORM, GLFW_PLATFORM_X11)
    check(glfwInit()) { "Couldn't open the display" }
    glfwWindowHint(GLFW_CLIENT_API, GLFW_OPENGL_ES_API); glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3); glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 0)
    glfwWindowHint(GLFW_STENCIL_BITS, 8)   // the menus clip with it
    glfwWindowHint(GLFW_DEPTH_BITS, 0)     // the renderer brings its own
    glfwWindowHintString(GLFW_X11_CLASS_NAME, "tetherburn"); glfwWindowHintString(GLFW_X11_INSTANCE_NAME, "tetherburn")
    val win = glfwCreateWindow(1280, 720, "Tetherburn", NULL, NULL); check(win != NULL) { "Couldn't make an OpenGL ES 3.0 window. Updating your graphics driver may help." }
    glfwSetWindowSizeLimits(win, 640, 360, GLFW_DONT_CARE, GLFW_DONT_CARE); glfwMakeContextCurrent(win); GLES.createCapabilities(); glfwSwapInterval(1); return win
}

/**
 * Sends the work Java would do on its own window-event thread to the main loop instead. Compose uses that
 * thread to announce that something on screen has changed, and when an announcement arrived while the main
 * loop was drawing, it got lost.
 */
private fun keepOnThisThread(platform: PcPlatform) {
    System.setProperty("java.awt.headless", "true")   // Java has no windows of its own here
    Toolkit.getDefaultToolkit().systemEventQueue.push(object : EventQueue() { override fun postEvent(e: AWTEvent) { if (e is ActiveEvent) platform.post { e.dispatch() } } })
}

/** Where the save goes: ~/.local/share/tetherburn, or wherever the desktop keeps such things. */
private fun saveFolder(): File = File(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() } ?: (System.getProperty("user.home") + "/.local/share"), "tetherburn").apply { mkdirs() }

private val LEFT = setOf(GLFW_KEY_A, GLFW_KEY_LEFT); private val RIGHT = setOf(GLFW_KEY_D, GLFW_KEY_RIGHT)
private val BOOST = setOf(GLFW_KEY_SPACE, GLFW_KEY_W, GLFW_KEY_UP); private val DRIFT = setOf(GLFW_KEY_LEFT_SHIFT, GLFW_KEY_RIGHT_SHIFT, GLFW_KEY_S, GLFW_KEY_DOWN)

/** Sends the window's keyboard and mouse to the race while it's on, and to the menus otherwise. */
private fun connectInput(win: Long, app: AppModel, racing: () -> Boolean, ui: UiLayer, back: () -> Unit) {
    val held = HashSet<Int>(); val keys = app.hands.keys
    fun on(l: Set<Int>) = held.any { it in l }
    fun drive() { keys.steer = (if (on(RIGHT)) 1.0 else 0.0) - (if (on(LEFT)) 1.0 else 0.0); keys.boost = on(BOOST); keys.drift = on(DRIFT) }
    glfwSetKeyCallback(win) { _, key, _, action, mods ->
        val down = action != GLFW_RELEASE
        when {
            key == GLFW_KEY_F11 -> if (action == GLFW_PRESS) toggleFullscreen(win)
            key == GLFW_KEY_ESCAPE -> if (action == GLFW_PRESS) back()
            // a key let go always reaches the race, so none can stick when a menu opens
            racing() || !down && key in held -> { app.hands.using = Hands.Using.KEYS; if (key == GLFW_KEY_H && action == GLFW_PRESS) app.showMe(); if (down) held += key else held -= key; if (key == GLFW_KEY_E && action == GLFW_PRESS) app.hands.useItem(); drive() }
            else -> ui.key(key, down, mods)
        }
    }
    glfwSetCharCallback(win) { _, c -> if (!racing()) ui.typed(c) }; glfwSetCursorPosCallback(win) { _, x, y -> ui.mouseMoved(x, y) }
    glfwSetMouseButtonCallback(win) { _, button, action, _ -> ui.mouseButton(button, action == GLFW_PRESS) }; glfwSetScrollCallback(win) { _, x, y -> ui.scrolled(x, y) }
    // switching to another window pauses, as leaving the app does on a phone
    glfwSetWindowFocusCallback(win) { _, focused -> if (!focused) held.clear(); app.away(!focused) }
}

private var windowed = IntArray(4)

/** Switches between a window and the whole screen, and puts the window back where it was. */
private fun toggleFullscreen(win: Long) {
    if (glfwGetWindowMonitor(win) != NULL) glfwSetWindowMonitor(win, NULL, windowed[0], windowed[1], windowed[2], windowed[3], GLFW_DONT_CARE)
    else {
        val x = IntArray(1); val y = IntArray(1); val w = IntArray(1); val h = IntArray(1); glfwGetWindowPos(win, x, y); glfwGetWindowSize(win, w, h); windowed = intArrayOf(x[0], y[0], w[0], h[0])
        val screen = glfwGetPrimaryMonitor(); val mode = glfwGetVideoMode(screen) ?: return; glfwSetWindowMonitor(win, screen, 0, 0, mode.width(), mode.height(), mode.refreshRate())
    }
    glfwSwapInterval(1)
}
