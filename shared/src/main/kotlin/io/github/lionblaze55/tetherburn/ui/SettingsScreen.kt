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

@Composable
fun BoxScope.SettingsScreen(app: AppModel) = Sheet("Settings", { app.back() }, full = true) {
    val s = app.settings; val touch = app.platform.touch; val set = app::set
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1f)) {
            if (touch) { Head("Steering"); Pick(s.steering, listOf(Steering.STICK to "Thumb drag", Steering.TILT to "Tilt phone", Steering.SIDES to "Left and right buttons")) { set(s.copy(steering = it)) } }
            Head("Steering help"); Blurb("How much the pod follows bends for you."); Pick(s.assist, listOf(0 to "Off", 1 to "Some", 2 to "Lots")) { set(s.copy(assist = it)) }
            if (touch) { Head("Controls side"); OnOff(!s.leftHanded, "Steer on left", "Steer on right") { set(s.copy(leftHanded = !it)) }; if (s.steering == Steering.TILT) { Head("Tilt direction"); OnOff(!s.invertTilt, "Normal", "Flipped") { set(s.copy(invertTilt = !it)) } } }
            Head("Steering sensitivity"); Dial("", s.sensitivity, 0.6, 1.35, step = 0.05) { set(app.settings.copy(sensitivity = it)) }
            Head("Sound"); Dial("Sound volume", s.sound, 0.0, 1.0, step = 0.05) { set(app.settings.copy(sound = it)) }; Dial("Music volume", s.music, 0.0, 1.0, step = 0.05) { set(app.settings.copy(music = it)) }
        }
        Column(Modifier.weight(1f)) {
            Head("Camera"); OnOff(!s.farCamera, "Close", "Far") { set(s.copy(farCamera = !it)) }; Head("Screen effects"); OnOff(s.streaks, "Speed streaks on") { set(s.copy(streaks = it)) }; OnOff(s.shake, "Camera shake on") { set(s.copy(shake = it)) }
            if (touch) { Head("Vibration"); OnOff(s.vibration) { set(s.copy(vibration = it)) } }
            Head("Shadows and scenery"); Pick(s.quality, listOf(1 to "Full", 0 to "Lower")) { set(s.copy(quality = it)) }; Head("Render sharpness"); Blurb("Lower is smoother on older devices."); Pick(s.sharpness, listOf(1.0 to "Sharp", 0.75 to "Medium", 0.55 to "Fast")) { set(s.copy(sharpness = it)) }
            Head("Updates"); Blurb("You have Tetherburn ${app.platform.version}.")
            if (app.platform.updateFile != null) { OnOff(s.autoUpdate, "Look for new versions", "Don't look") { set(s.copy(autoUpdate = it)) }; Buttons { Btn("Check now") { app.lookForUpdate(true) } } } else Blurb("This copy can't update itself. New versions are at github.com/lionblaze55/tetherburn.")
        }
        Column(Modifier.weight(1f)) {
            var pasting by remember { mutableStateOf(false) }; var text by remember { mutableStateOf("") }; var server by remember(s.server) { mutableStateOf(s.server) }
            Head("Backup"); Blurb("Saves every character, pod and setting to one JSON file you can keep or move to another device."); BackupButtons(app)
            Buttons { Btn("Copy backup text", Modifier.weight(1f)) { app.platform.clipboard = SaveJson.write(app.data); app.say("Backup copied. Paste it somewhere safe.") }; Btn("Paste backup text", Modifier.weight(1f)) { if (!pasting) { pasting = true; text = app.platform.clipboard.orEmpty().takeIf { "tetherburn-backup" in it }.orEmpty() } else if (text.isNotBlank()) app.readBackup(text) } }
            if (pasting) Field(text, "Paste backup text here, then tap Paste backup text", size = 13, lines = 3) { text = it }
            Head("Multiplayer connection"); Blurb("Room codes use this matchmaking server. Only change it if you run your own PeerJS server.")
            Field(server, Settings.PUBLIC_SERVER, Modifier.padding(bottom = 6.dp), size = 15) { server = it; val v = it.trim(); if (Regex("wss?://.+").matches(v)) set(app.settings.copy(server = v)) }; Buttons { Btn("Reset to default") { server = Settings.PUBLIC_SERVER; set(app.settings.copy(server = server)) } }
            Head("Erase"); SureBtn("Erase all characters and progress", "Tap again. Save a backup first if unsure") { app.erase() }
        }
    }
}
