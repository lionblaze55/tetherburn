/*
 * The title, and choosing, making and backing up characters.
 */
package io.github.lionblaze55.tetherburn.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import io.github.lionblaze55.tetherburn.core.audio.Effect
import io.github.lionblaze55.tetherburn.core.data.LEAGUES
import io.github.lionblaze55.tetherburn.core.data.Liveries
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.data.Species
import io.github.lionblaze55.tetherburn.core.data.Story
import io.github.lionblaze55.tetherburn.core.race.grouped
import io.github.lionblaze55.tetherburn.core.save.Profile
import io.github.lionblaze55.tetherburn.core.save.SaveData
import io.github.lionblaze55.tetherburn.core.save.SaveJson

fun credits(n: Int) = "${grouped(n)} cr"

@Composable
fun TitleScreen(app: AppModel) = BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).focusArea()) {
    val wide = maxWidth; val high = maxHeight; val p = app.profile; val big = min(maxWidth * 0.096f, maxHeight * 0.21f).value; val c = p.career; val story = p.story; val inkOnPaper = Look.ink; val play = LocalPlay.current
    Column(Modifier.align(Alignment.TopStart).padding(start = 24.dp, top = 14.dp)) {
        Box(Modifier.graphicsLayer { rotationZ = -4f; transformOrigin = TransformOrigin(0f, 1f) }) {
            for ((shadow, dx) in listOf(true to 5.dp, false to 0.dp)) Box(Modifier.offset(dx, dx * 1.2f)) {
                val out = min(wide * 0.015f, 14.dp); Say("Tether", size = big, loud = true, colour = if (shadow) Look.ink else Look.cream, outline = out, line = 0.9, spacing = -0.02, lines = 1)
                Say("burn", Modifier.padding(start = (big * 0.62f).dp, top = (big * 0.92f).dp), big, loud = true, colour = if (shadow) Look.ink else Look.yellow, outline = out, line = 0.9, spacing = -0.02, lines = 1)
            }
        }
        val src = remember { MutableInteractionSource() }
        Column(Modifier.padding(top = 22.dp).inked(Look.cream, drop = 4.dp).focusOutline(src).clickable(src, null) { play(Effect.OK); app.open(Screen.Characters) }.padding(horizontal = 17.dp, vertical = 8.dp)) { Say(p.pilot.name, size = 19, heavy = true, colour = inkOnPaper, line = 1.1); Say("${Species.of(p.pilot.species).name}. Switch character", size = 14, colour = inkOnPaper) }
    }
    Column(Modifier.align(Alignment.TopEnd).padding(16.dp).inked(Look.yellow, 8.dp).padding(horizontal = 14.dp, vertical = 4.dp), horizontalAlignment = Alignment.End) { Say(credits(p.credits), size = 19, heavy = true, colour = inkOnPaper); if (c.debt > 0) Say("Debt ${credits(c.debt)}", size = 13, colour = Color(0xFFA01020)) }
    Column(Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 16.dp).width(min(wide * 0.37f + 26.dp, 456.dp)), Arrangement.spacedBy(9.dp), Alignment.End) {
        val row = Modifier.fillMaxWidth(); val inner = row.padding(start = 26.dp); val size = (high.value * 0.052f).coerceIn(17f, 22f)
        @Composable fun Go(text: String, m: Modifier, fill: Color, to: Screen, note: String? = null, s: Float = size, loud: Boolean = false) = Btn(text, m, fill, size = s, loud = loud, note = note, left = true, sound = Effect.OK) { app.open(to) }
        Go("Story", row, Look.yellow, Screen.StoryMap, if (story.ending != null) "Finished. Replay any chapter" else "Chapter ${story.chapter + 1}: ${Story.CHAPTERS[story.chapter.coerceAtMost(Story.CHAPTERS.size - 1)].title}", (high.value * 0.07f).coerceIn(20f, 28f), true)
        Go("Career", inner, Look.cream, Screen.Career, "${c.cleared.size} of ${LEAGUES.sumOf { it.races.size }} races cleared" + if (c.debt > 0) ". In debt" else "")
        Row(inner, Arrangement.spacedBy(9.dp)) { Go("Quick race", Modifier.weight(1f), Look.cream, Screen.Quick); Go("Multiplayer", Modifier.weight(1f), Look.cream, Screen.Rooms) }
        Row(inner, Arrangement.spacedBy(9.dp)) { Go("Workshop", Modifier.weight(1f), Look.teal, Screen.Workshop); Go("Pilot", Modifier.weight(1f), Look.teal, Screen.Create(edit = true)) }
        Row(inner, Arrangement.spacedBy(9.dp)) { Go("Flight school", Modifier.weight(1f), Look.panel2, Screen.School, s = 17f); Go("Settings", Modifier.weight(1f), Look.panel2, Screen.Settings, s = 17f) }
    }
}

/** A disc in two colours, split corner to corner. */
@Composable
fun TwoTone(a: Int, b: Int) = Canvas(Modifier.size(32.dp)) {
    drawCircle(Look.ink); val r = size.minDimension / 2 - 2.5.dp.toPx(); drawCircle(rgb(a), r)
    clipPath(Path().apply { moveTo(size.width, 0f); lineTo(size.width, size.height); lineTo(0f, size.height); close() }) { drawCircle(rgb(b), r) }
}

@Composable
fun BoxScope.CharactersScreen(app: AppModel) = Sheet("Characters", if (app.data.current >= 0) ({ app.back(); Unit }) else null) {
    val all = app.profiles; val pick = app.picked.coerceIn(0, (all.size - 1).coerceAtLeast(0)); val chosen = all.getOrNull(pick) ?: return@Sheet
    Blurb("Each character has their own money, parts, pods, career and story.")
    all.forEachIndexed { i, p -> Item({ app.picked = i }, i == pick) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        TwoTone(p.pilot.skin, p.pilot.suit); Column { Say(p.pilot.name, size = 18, heavy = true); Say("${Species.of(p.pilot.species).name}. ${credits(p.credits)}. Story chapter ${(p.story.chapter + 1).coerceAtMost(Story.CHAPTERS.size)}", size = 14.5, colour = Look.muted) }
    } } }
    Buttons { HotBtn("Play as ${chosen.pilot.name}", Modifier.weight(1f)) { app.data.current = pick; app.changed(); app.home() } }
    Buttons {
        Btn("New character", Modifier.weight(1f), enabled = all.size < SaveData.MOST_PROFILES, sound = Effect.OK) { app.open(Screen.Create()) }
        SureBtn("Delete", "Tap again to delete ${chosen.pilot.name}", Modifier.weight(1f), all.size > 1) { val d = app.data; d.profiles.removeAt(pick); if (d.current == pick) d.current = -1 else if (d.current > pick) d.current--; app.picked = 0; app.changed(); app.stack.clear(); if (d.current >= 0) app.home(Screen.Characters) else app.open(Screen.Characters) }
    }
    Head("Backups"); Blurb("One file holds every character, every pod and your settings."); BackupButtons(app)
}

@Composable
fun BackupButtons(app: AppModel) = Buttons { Btn("Save backup file", Modifier.weight(1f)) { app.saveBackup() }; Btn("Load backup file", Modifier.weight(1f)) { app.loadBackup() } }

@Composable
fun RestoreScreen(app: AppModel, b: SaveJson.Backup) = Dialog("Load backup") {
    val n = b.profiles.size; val wide = Modifier.fillMaxWidth()
    Say("$n character${if (n == 1) "" else "s"} found${b.from?.let { " from $it" } ?: ""}.", wide, colour = Look.muted, align = TextAlign.Center)
    HotBtn("Add them to my characters", wide) { app.restore(b, false) }
    if (app.data.profiles.isEmpty()) return@Dialog
    SureBtn("Replace everything with this backup", "Tap again. This erases what is on this device", wide) { app.restore(b, true) }; Btn("Cancel", wide) { app.back() }
}

@Composable
fun BoxScope.CreateScreen(app: AppModel, s: Screen.Create) {
    val d = app.draft; val sp = Species.of(d.species); val folds = rememberFolds(if (s.edit) null else "Species"); fun set(p: Pilot) { app.draft = p }
    fun done() {
        val p = d.copy(name = d.name.trim())
        if (p.name == "") app.say("Give your pilot a name")
        else if (s.edit) { app.profile.pilot = p; app.changed(); app.play(Effect.OK); app.sendLook(); app.drop() }
        else { app.data.profiles += Profile(p); app.data.current = app.data.profiles.size - 1; app.changed(); app.play(Effect.BUY); if (s.first) app.home(Screen.Welcome) else app.home() }
    }
    @Composable fun colours(name: String, now: Int, choices: List<Int>, use: (Int) -> Pilot) { Say(name, Modifier.padding(bottom = 4.dp), bold = true); Swatches(choices.distinct().let { if (choices === Liveries.SWATCHES) it else it.take(10) }, now) { set(use(it)) } }
    Sheet(if (s.edit) "Your pilot" else if (s.first) "Create your pilot" else "New character", if (s.first) null else ({ app.back(); Unit }), footer = { HotBtn(if (s.edit) "Save pilot" else "Create pilot", Modifier.weight(1f), sound = null) { done() }; if (s.first) Btn("Load a backup") { app.loadBackup() } }) {
        Field(d.name, "Pilot name", Modifier.padding(bottom = 8.dp), 16) { set(d.copy(name = it)) }
        Fold(folds, "Species", sp.name) {
            Pick(d.species, Species.ALL.map { it.id to it.name }) { id -> val n = Species.of(id); set(d.copy(species = id, skin = n.skins[0], eyes = n.eyes[0], hair = n.hair[0])) }
            Blurb(sp.blurb); Blurb(sp.perk, Look.teal, bold = true)
        }
        Fold(folds, "Face", colours = listOf(d.skin, d.eyes, d.hair)) { colours("Skin", d.skin, sp.skins + Liveries.SWATCHES.take(10)) { d.copy(skin = it) }; colours("Eyes", d.eyes, sp.eyes + EYES) { d.copy(eyes = it) }; colours(sp.hairName, d.hair, sp.hair + HAIR) { d.copy(hair = it) }; Dial(sp.featureName, d.feature, 0.0, 1.0) { set(d.copy(feature = it)) } }
        Fold(folds, "Suit", colours = listOf(d.suit, d.trim)) { colours("Suit", d.suit, Liveries.SWATCHES) { d.copy(suit = it) }; colours("Trim", d.trim, Liveries.SWATCHES) { d.copy(trim = it) } }
        FoldPick(folds, "Headgear", d.headgear, Pilot.HEADGEAR) { set(d.copy(headgear = it)) }
        val build = if (d.build < 0.35) "Slight" else if (d.build > 0.65) "Heavy" else "Medium"; Fold(folds, "Build", build) { Dial("Weight", d.build, 0.0, 1.0, note = "Heavier pilots add weight to the pod") { set(d.copy(build = it)) } }
    }
}

private val EYES = listOf(0x202020, 0x3A6A9A, 0xE8B020, 0xC02818, 0x30C0A0, 0xF0F0A0)
private val HAIR = listOf(0x14100C, 0x8A5A2A, 0xD8B060, 0xE0E0E0, 0xD84A2A, 0x3A8AD8, 0x40E0FF)
