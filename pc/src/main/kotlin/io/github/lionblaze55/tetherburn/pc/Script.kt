/*
 * Plays the game by itself, for checking builds and for screenshots. Set TETHERBURN_SCRIPT to steps
 * separated by semicolons:
 *
 *   wait <frames> | tap <x> <y> | scroll <x> <y> <notches> | key <GLFW number> | type <text> | back
 *   drive (the game drives your pod) | until racing | until menu | until ready (a room can start)
 *   hold <steer, -1 to 1> <drift, 0 or 1> <boost, 0 or 1> (like holding keys) | lesson <number> (in flight school) | show (has it shown)
 *   room (prints the room's code) | shot <file.png> | quit
 *
 * Places are shares of the window, 0 to 1. See docs/Building-and-testing.md.
 */
package io.github.lionblaze55.tetherburn.pc

import io.github.lionblaze55.tetherburn.core.race.LESSONS
import io.github.lionblaze55.tetherburn.ui.AppModel
import io.github.lionblaze55.tetherburn.ui.Phase
import org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT
import org.lwjgl.opengles.GLES30.*
import org.lwjgl.system.MemoryUtil
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

class Script private constructor(steps: String) {
    private val steps = ArrayDeque(steps.split(";").map { it.trim() }.filter { it.isNotEmpty() }); private var resume = 0

    /** Does the next step, if the last one is over. Called after each frame is drawn. */
    fun step(frame: Int, app: AppModel, ui: UiLayer, w: Int, h: Int) {
        if (frame < resume) return
        val s = steps.removeFirstOrNull() ?: return; val a = s.split(" "); resume = frame + 4
        fun at(i: Int, size: Int) = a[i].toDouble() * size
        when (a[0]) {
            "wait" -> resume = frame + a[1].toInt()
            "tap" -> { ui.mouseMoved(at(1, w), at(2, h)); ui.mouseButton(GLFW_MOUSE_BUTTON_LEFT, true); ui.mouseButton(GLFW_MOUSE_BUTTON_LEFT, false) }
            "scroll" -> { ui.mouseMoved(at(1, w), at(2, h)); ui.scrolled(0.0, -a[3].toDouble()) }
            "key" -> { ui.key(a[1].toInt(), true, 0); ui.key(a[1].toInt(), false, 0) }
            "type" -> s.drop(5).forEach { ui.typed(it.code) }
            "back" -> app.back()
            "lesson" -> app.lesson(LESSONS[a[1].toInt() - 1]); "show" -> app.showMe()
            "hold" -> app.hands.keys.let { it.steer = a[1].toDouble(); it.drift = a[2] == "1"; it.boost = a[3] == "1" }
            "drive" -> app.engine.driveItself = true
            "until" -> if (!when (a[1]) { "racing" -> app.phase == Phase.RACING; "menu" -> app.phase == Phase.MENU; else -> app.room.let { it != null && it.canStart && it.people.size > 1 } }) steps.addFirst(s)
            "room" -> { val code = app.room?.address; if (code == null) steps.addFirst(s) else println("room $code") }
            "shot" -> save(File(a[1]), w, h)
            "quit" -> app.platform.quit()
            else -> error("no such step: $s")
        }
    }

    private fun save(file: File, w: Int, h: Int) {
        val px = MemoryUtil.memAlloc(w * h * 4); glReadPixels(0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, px); val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until h) for (x in 0 until w) { val i = ((h - 1 - y) * w + x) * 4; img.setRGB(x, y, ((px[i].toInt() and 255) shl 16) or ((px[i + 1].toInt() and 255) shl 8) or (px[i + 2].toInt() and 255)) }
        MemoryUtil.memFree(px); file.absoluteFile.parentFile.mkdirs(); ImageIO.write(img, "png", file); println(file)
    }

    companion object { val shared = System.getenv("TETHERBURN_SCRIPT")?.let(::Script) }
}
