/*
 * What the shared game needs from the device it runs on. Everything in shared/ is built into both the
 * Android app and the Linux version, so it can't use anything that only one of them has; it goes
 * through these instead. The Android side is app/.../AndroidPlatform.kt, the Linux side is
 * pc/.../PcPlatform.kt.
 */
package io.github.lionblaze55.tetherburn.platform

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontWeight
import io.github.lionblaze55.tetherburn.core.audio.Synth
import io.github.lionblaze55.tetherburn.net.Rtc
import kotlinx.coroutines.CoroutineDispatcher

/** Seconds on a clock that only ever goes forward, for timing things (it isn't the time of day). */
fun clock(): Double = System.nanoTime() / 1e9

/** A newer version on GitHub. [url] is the download for this kind of device, [size] bytes long. */
data class Release(val version: String, val notes: String, val url: String, val size: Long)

/** The device: its UI thread, clipboard, files, network and updates. */
interface Platform {
    /** Runs coroutines on the UI thread. */
    val ui: CoroutineDispatcher
    /** Runs [f] on the UI thread soon, or after [delayMs]. Any thread. */
    fun post(delayMs: Long = 0, f: () -> Unit)
    /** Closes the game. */
    fun quit()

    /** Played by touch: show the on-screen controls and their settings. */
    val touch: Boolean
    /** The clipboard's text, or null if it has none. */
    var clipboard: String?
    /** One of the game's fonts, from shared/src/main/assets/fonts. */
    fun font(file: String, weight: FontWeight): Font

    /** Asks where to save [text] as [name], saves it, and says how that went (null if the player changed their mind). */
    fun saveFile(name: String, text: String, done: (ok: Boolean?) -> Unit)
    /** Asks for a file and gives its text. Doesn't call [done] if the player changed their mind. */
    fun openFile(done: (text: String?) -> Unit)

    /** Vibrates for [ms] milliseconds, on devices that can. */
    fun buzz(ms: Int) {}

    /** Lets broadcasts from other devices on the network through until closed (phones filter them out to save power). */
    fun hearBroadcasts(): AutoCloseable = AutoCloseable { }
    /** WebRTC, for rooms over the internet. */
    val rtc: Rtc

    /** The installed version, like "5.0.0". */
    val version: String
    /** What the name of this device's download on a release ends in, or null if the game can't update itself here. */
    val updateFile: String? get() = null
    /** Downloads and installs [r], calling [progress] with 0 to 1 as it goes. Throws if that fails. */
    suspend fun update(r: Release, progress: (Float) -> Unit) {}
}

/** Plays the synthesiser out loud. Its sound methods can be called from any thread. */
interface Sound { val synth: Synth }
