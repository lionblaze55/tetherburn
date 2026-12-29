/*
 * Keeps the save on disk (save.json, in the same format as a backup).
 */
package io.github.lionblaze55.tetherburn.store

import io.github.lionblaze55.tetherburn.core.save.SaveData
import io.github.lionblaze55.tetherburn.core.save.SaveJson
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** The save in [dir]/save.json. */
class SaveStore(dir: File) {
    private val file = File(dir, "save.json")
    private val checked = File(dir, "update-check")
    private val writer = Executors.newSingleThreadExecutor()

    val data: SaveData = if (!file.exists()) SaveData() else try {
        val b = SaveJson.read(file.readText()); SaveData(b.settings ?: SaveData().settings, b.profiles.toMutableList(), b.current)
    } catch (e: Exception) { file.copyTo(File(dir, "save-unreadable.json"), overwrite = true); SaveData() }

    /** Writes the save to disk in the background: to a new file first, so a crash can't leave half of one. */
    fun write() {
        val text = SaveJson.write(data)
        writer.execute { val new = File(file.path + ".new"); runCatching { new.writeText(text); new.renameTo(file) } }
    }

    /** When the game last looked for an update, in milliseconds since 1970. */
    var updateCheck: Long get() = checked.lastModified(); set(v) { runCatching { checked.writeText(""); checked.setLastModified(v) } }

    /** Waits for the last change to reach the disk. Call before the program ends. */
    fun close() { writer.shutdown(); writer.awaitTermination(2, TimeUnit.SECONDS) }
}
