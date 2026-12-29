/*
 * The Android side of [Platform]: what the shared game asks of the phone.
 */
package io.github.lionblaze55.tetherburn

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.FileProvider
import io.github.lionblaze55.tetherburn.net.Updates
import io.github.lionblaze55.tetherburn.platform.Platform
import io.github.lionblaze55.tetherburn.platform.Release
import kotlinx.coroutines.Dispatchers
import java.io.File

/** Make this before the activity starts: Android wants to know about file windows by then. */
class AndroidPlatform(private val activity: ComponentActivity) : Platform {
    private val main = Handler(Looper.getMainLooper())
    private val clip = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    override val ui get() = Dispatchers.Main
    override fun post(delayMs: Long, f: () -> Unit) { main.postDelayed(f, delayMs) }
    override fun quit() = activity.finishAndRemoveTask()
    override val touch = true
    override var clipboard: String? get() = clip.primaryClip?.getItemAt(0)?.coerceToText(activity)?.toString(); set(v) = clip.setPrimaryClip(ClipData.newPlainText("Tetherburn", v.orEmpty()))
    override fun font(file: String, weight: FontWeight) = Font("fonts/$file", activity.assets, weight)

    // --- files, through Android's own windows ---

    private var saving: Pair<String, (Boolean?) -> Unit>? = null; private var opening: ((String?) -> Unit)? = null
    private val save = activity.registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { to: Uri? ->
        val (text, done) = saving ?: return@registerForActivityResult; saving = null
        done(to?.let { runCatching { activity.contentResolver.openOutputStream(it, "wt")!!.use { o -> o.write(text.toByteArray()) } }.isSuccess })
    }
    private val open = activity.registerForActivityResult(ActivityResultContracts.GetContent()) { from: Uri? ->
        val done = opening; opening = null; if (from != null && done != null) done(runCatching { activity.contentResolver.openInputStream(from)!!.use { it.readBytes().decodeToString() } }.getOrNull())
    }
    override fun saveFile(name: String, text: String, done: (Boolean?) -> Unit) { saving = text to done; runCatching { save.launch(name) }.onFailure { done(false) } }
    override fun openFile(done: (String?) -> Unit) { opening = done; runCatching { open.launch("*/*") }.onFailure { done(null) } }

    // --- the rest of the phone ---

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) (activity.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator else @Suppress("DEPRECATION") (activity.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)
    override fun buzz(ms: Int) { runCatching { vibrator?.vibrate(VibrationEffect.createOneShot(ms.toLong(), VibrationEffect.DEFAULT_AMPLITUDE)) } }

    override fun hearBroadcasts(): AutoCloseable {
        val lock = (activity.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)?.createMulticastLock("tetherburn"); lock?.setReferenceCounted(false); lock?.acquire()
        return AutoCloseable { lock?.release() }
    }
    override val rtc = AndroidRtc(activity)

    override val version: String get() = BuildConfig.VERSION_NAME
    override val updateFile = ".apk"
    /** Hands the new APK to Android's installer, which asks the player to confirm (and, the first time, to allow installs from Tetherburn). */
    override suspend fun update(r: Release, progress: (Float) -> Unit) {
        val dir = File(activity.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }; val apk = File(dir, "Tetherburn-${r.version}.apk"); Updates.download(r, apk, progress)
        val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.files", apk)
        activity.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
