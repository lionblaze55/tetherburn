/*
 * The top of the UI: picks the screen, and shows messages and questions over everything.
 */
package io.github.lionblaze55.tetherburn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.lionblaze55.tetherburn.core.race.Mode
import io.github.lionblaze55.tetherburn.platform.Release
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun TetherburnUi(app: AppModel) = Theme(app.platform, app::play) {
    // for getting round the menus with keys or a controller (see Focus.kt)
    val focus = LocalFocusManager.current; DisposableEffect(focus) { Nav.manager = focus; onDispose { if (Nav.manager === focus) Nav.manager = null } }
    val stage = app.stage(); SideEffect { app.engine.stage = stage }
    Box(Modifier.fillMaxSize().onFocusChanged { Nav.somethingFocused = it.hasFocus }) {
        when (app.phase) {
            Phase.LOADING -> Loading(app.loading)
            Phase.RACING -> { RaceScreen(app); if (app.paused) PauseMenu(app) }
            Phase.MENU -> {
                // a drag beside the menu turns whatever is on the stage
                Box(Modifier.fillMaxSize().pointerInput(Unit) { detectDragGestures { _, d -> app.engine.turn(d.x / density.toDouble(), d.y / density.toDouble()) } }); val s = app.screen; key(s) { Show(app, s) }
            }
        }
        if (app.quitting) Dialog("Leave the game?") { HotBtn("Keep playing", Modifier.fillMaxWidth()) { app.quitting = false }; Btn("Quit", Modifier.fillMaxWidth()) { app.platform.quit() } }
        app.update?.let { UpdateDialog(app, it) }
        app.toast?.let { (text, until) ->
            LaunchedEffect(text, until) { delay((until - System.currentTimeMillis()).coerceAtLeast(0)); if (app.toast?.second == until) app.toast = null }
            Say(text, Modifier.align(Alignment.BottomCenter).padding(18.dp).widthIn(max = 700.dp).inked(Look.cream, 12.dp, drop = 4.dp).padding(horizontal = 20.dp, vertical = 9.dp), 17, heavy = true, colour = Look.ink, align = TextAlign.Center)
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.Show(app: AppModel, s: Screen) = when (s) {
    Screen.Title -> TitleScreen(app)
    Screen.Characters -> CharactersScreen(app)
    is Screen.Create -> CreateScreen(app, s)
    is Screen.Restore -> RestoreScreen(app, s.backup)
    Screen.StoryMap -> StoryScreen(app)
    is Screen.Talk -> TalkScreen(app, s)
    is Screen.Ask -> AskScreen(s)
    Screen.Career -> CareerScreen(app)
    is Screen.Fixture -> FixtureScreen(app, s)
    Screen.Quick -> QuickScreen(app)
    Screen.School -> SchoolScreen(app)
    Screen.Welcome -> WelcomeScreen(app)
    Screen.Rooms -> RoomsScreen(app)
    Screen.Lobby -> LobbyScreen(app)
    Screen.Workshop -> WorkshopScreen(app)
    Screen.Settings -> SettingsScreen(app)
    is Screen.Done -> ResultsScreen(app, s.outcome)
    Screen.CupDone -> CupDoneScreen(app)
    is Screen.RoomDone -> RoomResultsScreen(app, s.results)
}

@Composable
private fun Loading(course: String) = Box(Modifier.fillMaxSize().background(Look.yellow), Alignment.Center) { Say(course, size = 56, loud = true, colour = Look.ink, line = 1.0, align = TextAlign.Center) }

@Composable
private fun PauseMenu(app: AppModel) {
    val room = app.room != null; val career = app.racing?.mode == Mode.CAREER; val wide = Modifier.fillMaxWidth()
    if (app.racing?.mode == Mode.SCHOOL) return Dialog("Paused") {
        HotBtn("Keep going", wide, sound = null) { app.pause(false) }; Btn("Show me this step", wide, Look.cream) { app.showMe(); app.pause(false) }; Btn("Skip this step", wide, Look.cream) { app.skipStep(); app.pause(false) }; Btn("Leave the lesson", wide) { app.quitRace() }
    }
    Dialog(if (room) "Race menu" else "Paused") {
        val note = if (room) "The race keeps going while this menu is open." else if (career) "Quitting loses your entry fee" + (if (app.racing?.wager != null) " and your bet." else ".") else null; if (note != null) Say(note, wide, colour = Look.muted, line = 1.3, align = TextAlign.Center)
        HotBtn("Keep racing", wide, sound = null) { app.pause(false) }; if (!room && !career) Btn("Restart race", wide, Look.cream) { app.again() }; Btn(if (room) "Leave the race" else "Quit to menu", wide) { app.quitRace() }
    }
}

/** "A new version is out": what changed, then download and install. */
@Composable
private fun UpdateDialog(app: AppModel, r: Release) {
    var progress by remember { mutableStateOf<Float?>(null) }; val scope = rememberCoroutineScope(); val wide = Modifier.fillMaxWidth()
    Dialog("Tetherburn ${r.version} is out", big = false) {
        Blurb("You have ${app.platform.version}."); if (r.notes.isNotBlank()) Say(r.notes, line = 1.3); val p = progress
        if (p != null) Box(wide.height(18.dp).inked(Look.panel2, 6.dp).drawBehind { val w = 3.dp.toPx(); drawRect(Look.yellow, androidx.compose.ui.geometry.Offset(w, w), Size((size.width - 2 * w) * p, size.height - 2 * w)) })
        else Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
            HotBtn("Update", wide) { progress = 0f; scope.launch { try { app.flush(); app.platform.update(r) { progress = it }; app.update = null } catch (e: Exception) { app.say("The update failed. Try again later."); progress = null } } }
            Btn("Later", wide) { app.update = null }; Btn("Don't ask again", wide) { app.set(app.settings.copy(autoUpdate = false)); app.update = null; app.say("Turn checks back on in Settings") }
        }
    }
}
