/*
 * The Linux side of [Platform]: what the shared game asks of the computer.
 */
package io.github.lionblaze55.tetherburn.pc

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import io.github.lionblaze55.tetherburn.platform.Platform
import io.github.lionblaze55.tetherburn.platform.Release
import io.github.lionblaze55.tetherburn.platform.clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import org.lwjgl.glfw.GLFW.glfwGetClipboardString
import org.lwjgl.glfw.GLFW.glfwSetClipboardString
import org.lwjgl.glfw.GLFW.glfwSetWindowShouldClose
import org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_openFileDialog
import org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_saveFileDialog
import java.io.File
import java.util.concurrent.PriorityBlockingQueue
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import kotlin.coroutines.CoroutineContext

/** TETHERBURN_PHONE=1 shows what a phone would: its size of text and its touch controls. For checking and for pictures. */
val LIKE_A_PHONE = System.getenv("TETHERBURN_PHONE") != null

/** [win] is the GLFW window. */
class PcPlatform(private val win: Long) : Platform {
    /** Something to run on the main thread at [due] (see [clock]); [n] keeps things posted together in order. */
    private class Posted(val due: Double, val n: Long, val run: Runnable)
    private val posted = PriorityBlockingQueue<Posted>(16, compareBy({ it.due }, { it.n }))
    private val count = AtomicLong()

    /** Runs everything that's due. Called by the main loop every frame. */
    fun runPosted() {
        val now = clock(); val upTo = count.get()
        while (true) {
            val p = posted.peek() ?: return
            if (p.due > now || p.n >= upTo) return   // things posted from here on wait for the next frame
            posted.poll(); p.run.run()
        }
    }

    override val ui = object : CoroutineDispatcher() { override fun dispatch(context: CoroutineContext, block: Runnable) = add(0, block) }
    override fun post(delayMs: Long, f: () -> Unit) = add(delayMs, Runnable(f))
    private fun add(delayMs: Long, r: Runnable) { posted += Posted(clock() + delayMs / 1000.0, count.getAndIncrement(), r) }

    override fun quit() = glfwSetWindowShouldClose(win, true)   // ends the main loop
    override val touch = LIKE_A_PHONE
    override var clipboard: String? get() = glfwGetClipboardString(win); set(v) = glfwSetClipboardString(win, v.orEmpty())
    override fun font(file: String, weight: FontWeight) = Font("fonts/$file", weight)

    // The desktop's own file windows, on a thread of their own so the game keeps drawing meanwhile.
    override fun saveFile(name: String, text: String, done: (Boolean?) -> Unit) = ask({ tinyfd_saveFileDialog("Save backup", File(System.getProperty("user.home"), name).path, null, null)?.let { runCatching { File(it).writeText(text) }.isSuccess } }, done)
    override fun openFile(done: (String?) -> Unit) = ask({ tinyfd_openFileDialog("Load backup", System.getProperty("user.home") + "/", null, null, false)?.let { f -> runCatching { File(f).readText() } } }) { r -> if (r != null) done(r.getOrNull()) }
    private fun <T> ask(window: () -> T, done: (T) -> Unit) { thread(name = "tetherburn-files", isDaemon = true) { val r = window(); post { done(r) } } }

    override val rtc get() = PcRtc
    override val version: String = System.getProperty("jpackage.app-version") ?: "dev"

    private val updater = Updater.forThisGame()
    override val updateFile = if (updater != null) "-linux-x64.tar.gz" else null
    /** Gets the new version ready, then closes the game so it can be swapped in and started. */
    override suspend fun update(r: Release, progress: (Float) -> Unit) { updater!!.prepare(r, progress); updater.restart(); quit() }
}
