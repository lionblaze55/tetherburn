/*
 * Flight school: the list of lessons, the offer of it to new players, and the coach's panel over a lesson.
 */
package io.github.lionblaze55.tetherburn.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.lionblaze55.tetherburn.core.input.Hands.Using
import io.github.lionblaze55.tetherburn.core.race.Control
import io.github.lionblaze55.tetherburn.core.race.LESSONS
import io.github.lionblaze55.tetherburn.core.save.Steering
import io.github.lionblaze55.tetherburn.game.Coach

@Composable
fun BoxScope.SchoolScreen(app: AppModel) {
    val seen = app.profile.seen; val done = LESSONS.count { it.key in seen }; val next = LESSONS.firstOrNull { it.key !in seen }; val passed = app.passed; val to = if (passed != null) LESSONS.getOrNull(LESSONS.indexOf(passed) + 1) else next
    Sheet("Flight school", { app.back() }, "$done of ${LESSONS.size}", footer = {
        if (to != null) HotBtn((if (to.key in seen) "Again: " else if (done == 0) "Start: " else "Next: ") + to.title, Modifier.weight(1f)) { app.lesson(to) } else HotBtn("Quick race", Modifier.weight(1f)) { app.home(Screen.Quick) }
    }) {
        if (passed != null) Say(if (next == null) "That's everything. You're ready for anything out there." else "${passed.title} passed!${if (app.earned > 0) " You earn ${credits(app.earned)}." else ""}", Modifier.padding(bottom = 8.dp), 20, heavy = true, colour = Look.good)
        else Blurb("Short lessons you fly yourself. The clock waits while you try something new, and Show me flies it for you.")
        LESSONS.forEachIndexed { i, l -> CourseItem("${i + 1}. ${l.title}", l.about + if (l.key in seen) "" else ". Pays ${credits(l.reward)}", l == to, l.key in seen) { app.lesson(l) } }
    }
}

/** Shown once, after making the first character. */
@Composable
fun WelcomeScreen(app: AppModel) = Dialog("New to this?") {
    val wide = Modifier.fillMaxWidth(); Say("Flight school teaches you to steer, drift, boost and fight, one thing at a time, while you fly. It takes a few minutes, and it pays.", wide, colour = Look.muted, line = 1.3, align = TextAlign.Center)
    HotBtn("Start flight school", wide) { app.home(Screen.School); app.lesson(LESSONS[0]) }; Btn("Skip it", wide) { app.home(); app.say("Flight school is on this screen if you want it later", 3600) }
}

// --- the coach ---

/** Puts this player's own buttons into what the coach says. */
private fun AppModel.spell(text: String): String {
    val by = hands.using ?: if (platform.touch) Using.TOUCH else Using.KEYS; val s = settings
    val (steer, drift, boost, item) = when (by) {
        Using.KEYS -> listOf("Press A or D to steer", "Shift", "Space", "Press E")
        Using.PAD -> listOf("Steer with the left stick", "B", "A", "Press Y")
        Using.TOUCH -> listOf(when (s.steering) { Steering.STICK -> "Drag your ${if (s.leftHanded) "right" else "left"} thumb to steer"; Steering.SIDES -> "Hold ‹ or › to steer"; Steering.TILT -> "Tilt the phone to steer" }, "Drift", "Boost", "Tap the item")
    }
    return text.replace("{steer}", steer).replace("{drift}", drift).replace("{boost}", boost).replace("{item}", item)
}

/** The keys or buttons for a control, each with whether it's being held. */
private fun keysFor(c: Control, by: Using, k: Coach) = when (c) {
    Control.STEER -> if (by == Using.PAD) listOf("‹ Stick" to (k.steer < -0.3f), "Stick ›" to (k.steer > 0.3f)) else listOf("A" to (k.steer < -0.3f), "D" to (k.steer > 0.3f))
    Control.DRIFT -> listOf((if (by == Using.PAD) "B" else "Shift") to k.drift); Control.BOOST -> listOf((if (by == Using.PAD) "A" else "Space") to k.boost); Control.ITEM -> listOf((if (by == Using.PAD) "Y" else "E") to k.item)
}

/** What to do now, how far along it is, and how the last try went. */
@Composable
fun BoxScope.CoachView(app: AppModel, k: Coach) {
    if (k.stopped) Box(Modifier.fillMaxSize().background(Look.ink.copy(alpha = 0.4f)))
    val by = app.hands.using ?: if (app.platform.touch) Using.TOUCH else Using.KEYS
    Column(Modifier.align(Alignment.TopCenter).padding(start = 176.dp, end = 66.dp, top = 8.dp).widthIn(max = 560.dp).fillMaxWidth().inked(if (k.passed) Look.teal else if (k.stopped) Look.yellow else Look.cream, 12.dp, drop = 4.dp).padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Say("${k.title}, ${k.at} of ${k.of}", size = 13, bold = true, colour = Look.ink, lines = 1)
                Say(app.spell(if (k.passed) k.tip.ifEmpty { k.text } else k.text), size = if (k.stopped || k.passed) 21 else 18, heavy = true, colour = Look.ink, line = 1.15)
            }
            if (by != Using.TOUCH) for (c in k.controls) for ((name, held) in keysFor(c, by, k)) Say(name, Modifier.inked(if (held) Look.orange else Color.White, 7.dp, 2.5.dp, if (held) 0.dp else 3.dp).padding(horizontal = 9.dp, vertical = 4.dp), 17, heavy = true, colour = Look.ink, lines = 1)
            if (!k.passed) Btn((if (k.showing) "Stop" else "Show me") + if (by == Using.KEYS) " (H)" else "", fill = if (k.stuck) Look.orange else Color.White, size = 15, drop = if (k.stuck) 3.dp else 0.dp) { app.showMe() }
        }
        Row(Modifier.padding(top = 5.dp, end = 6.dp), Arrangement.spacedBy(4.dp)) { for (i in 0 until k.need) Pip((k.progress - i).coerceIn(0f, 1f), Modifier.weight(1f)) }
        if (!k.passed && (k.showing || k.tip != "")) Say(if (k.showing) "Watch: this is how it goes" else app.spell(k.tip), Modifier.padding(top = 4.dp), 16, heavy = true, colour = if (k.showing || k.good) Color(0xFF0A6D64) else Color(0xFFB01A2E), line = 1.15)
    }
}

/** One of the things to do, filled as far as it's done. */
@Composable
private fun Pip(full: Float, modifier: Modifier) = Canvas(modifier.height(9.dp)) { val r = CornerRadius(size.height / 2); val w = 2.dp.toPx(); drawRoundRect(Look.ink, cornerRadius = r); if (full > 0) drawRoundRect(Look.orange, Offset(w, w), Size((size.width - 2 * w) * full, size.height - 2 * w), r) }
