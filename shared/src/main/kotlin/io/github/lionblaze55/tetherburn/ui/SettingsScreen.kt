/*
 * Settings, backups and updates.
 */
package io.github.lionblaze55.tetherburn.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.lionblaze55.tetherburn.core.save.SaveJson
import io.github.lionblaze55.tetherburn.core.save.Settings
import io.github.lionblaze55.tetherburn.core.save.Steering
import kotlin.math.roundToInt

@Composable
fun BoxScope.SettingsScreen(app: AppModel) = Sheet("Settings", { app.back() }, full = true) {
    val s = app.settings; val touch = app.platform.touch; val set = app::set; val folds = rememberFolds(); fun percent(x: Double) = "${(x * 100).roundToInt()}%"
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1f)) {
            val ways = listOf(Steering.STICK to "Thumb drag", Steering.TILT to "Tilt phone", Steering.SIDES to "Two buttons")
            Fold(folds, "Steering", if (touch) ways.first { it.first == s.steering }.second else percent(s.sensitivity)) {
                if (touch) { Pick(s.steering, ways) { set(s.copy(steering = it)) }; Switch("Steer with", s.leftHanded, "Right hand", "Left hand") { set(s.copy(leftHanded = it)) }; if (s.steering == Steering.TILT) Switch("Flip tilt", s.invertTilt) { set(s.copy(invertTilt = it)) } }
                Dial("Sensitivity", s.sensitivity, 0.6, 1.35, percent(s.sensitivity), step = 0.05) { set(app.settings.copy(sensitivity = it)) }
            }
            val help = listOf(0 to "Off", 1 to "Some", 2 to "Lots"); Fold(folds, "Steering help", help.first { it.first == s.assist }.second) { Pick(s.assist, help) { set(s.copy(assist = it)) }; Blurb("How much the pod follows bends for you.") }
            Fold(folds, "Sound", "${percent(s.sound)}, music ${percent(s.music)}") { Dial("Sound", s.sound, 0.0, 1.0, percent(s.sound), step = 0.05) { set(app.settings.copy(sound = it)) }; Dial("Music", s.music, 0.0, 1.0, percent(s.music), step = 0.05) { set(app.settings.copy(music = it)) } }
            Fold(folds, "Camera and effects", if (s.farCamera) "Far" else "Close") {
                Switch("Camera", s.farCamera, "Far", "Close") { set(s.copy(farCamera = it)) }; Switch("Speed streaks", s.streaks) { set(s.copy(streaks = it)) }; Switch("Camera shake", s.shake) { set(s.copy(shake = it)) }; if (touch) Switch("Vibration", s.vibration) { set(s.copy(vibration = it)) }
            }
            val sharp = listOf(1.0 to "Sharp", 0.75 to "Medium", 0.55 to "Fast")
            Fold(folds, "Picture", sharp.firstOrNull { it.first == s.sharpness }?.second.orEmpty()) { Say("Render sharpness", Modifier.padding(bottom = 5.dp), bold = true); Pick(s.sharpness, sharp) { set(s.copy(sharpness = it)) }; Switch("Shadows and scenery", s.quality > 0, "Full", "Lower") { set(s.copy(quality = if (it) 1 else 0)) }; Blurb("Lower is smoother on older devices.") }
        }
        Column(Modifier.weight(1f)) {
            Fold(folds, "Updates", app.platform.version) {
                if (app.platform.updateFile != null) { Switch("Look for new versions", s.autoUpdate) { set(s.copy(autoUpdate = it)) }; Buttons { Btn("Check now") { app.lookForUpdate(true) } } } else Blurb("This copy can't update itself. New versions are at github.com/lionblaze55/tetherburn.")
            }
            Fold(folds, "Backup") {
                var pasting by remember { mutableStateOf(false) }; var text by remember { mutableStateOf("") }
                Blurb("Saves every character, pod and setting to one JSON file you can keep or move to another device."); BackupButtons(app)
                Buttons { Btn("Copy backup text", Modifier.weight(1f)) { app.platform.clipboard = SaveJson.write(app.data); app.say("Backup copied. Paste it somewhere safe.") }; Btn("Paste backup text", Modifier.weight(1f)) { if (!pasting) { pasting = true; text = app.platform.clipboard.orEmpty().takeIf { "tetherburn-backup" in it }.orEmpty() } else if (text.isNotBlank()) app.readBackup(text) } }
                if (pasting) Field(text, "Paste backup text here, then tap Paste backup text", Modifier.padding(bottom = 7.dp), size = 13, lines = 3) { text = it }
            }
            Fold(folds, "Multiplayer connection", if (s.server == Settings.PUBLIC_SERVER) "Default" else "Your own") {
                var server by remember(s.server) { mutableStateOf(s.server) }
                Blurb("Room codes use this matchmaking server. Only change it if you run your own PeerJS server.")
                Field(server, Settings.PUBLIC_SERVER, Modifier.padding(bottom = 6.dp), size = 15) { server = it; val v = it.trim(); if (Regex("wss?://.+").matches(v)) set(app.settings.copy(server = v)) }; Buttons { Btn("Reset to default") { server = Settings.PUBLIC_SERVER; set(app.settings.copy(server = server)) } }
            }
            Fold(folds, "Erase") { Buttons { SureBtn("Erase all characters and progress", "Tap again. Save a backup first if unsure", Modifier.weight(1f)) { app.erase() } } }
        }
    }
}
