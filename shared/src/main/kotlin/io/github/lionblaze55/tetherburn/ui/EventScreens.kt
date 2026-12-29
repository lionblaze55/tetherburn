/*
 * The ways into a race: the story, the career and quick races.
 */
package io.github.lionblaze55.tetherburn.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.lionblaze55.tetherburn.core.audio.Effect
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.LEAGUES
import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.data.Story
import io.github.lionblaze55.tetherburn.core.gfx.world.Scenery
import io.github.lionblaze55.tetherburn.core.race.Goals
import io.github.lionblaze55.tetherburn.core.race.Mode
import io.github.lionblaze55.tetherburn.core.race.Payout
import io.github.lionblaze55.tetherburn.core.race.RaceSetup
import io.github.lionblaze55.tetherburn.core.race.Speed
import io.github.lionblaze55.tetherburn.core.race.Wager
import io.github.lionblaze55.tetherburn.core.race.recordKey
import io.github.lionblaze55.tetherburn.core.sim.RaceKind
import io.github.lionblaze55.tetherburn.core.util.Colour
import io.github.lionblaze55.tetherburn.core.util.ordinal
import io.github.lionblaze55.tetherburn.core.util.raceTime
import kotlin.math.roundToInt

// --- the story ---

@Composable
fun BoxScope.StoryScreen(app: AppModel) = Sheet(Story.TITLE, { app.back() }, credits(app.profile.credits), full = true) {
    val s = app.profile.story
    Blurb("Your aunt Rhea Kestrel was a champion until a crash at the Grand Tether Cup. She left you her workshop, her old mechanic, and her debts.")
    s.choice?.let { Blurb(if (it == "accept") "You took Vantor Kade's deal." else "You turned Vantor Kade down.") }
    s.ending?.let { Item(null) { Say("Ending", size = 19, heavy = true); Say(Story.ENDINGS.getValue(it), size = 17, line = 1.35) } }
    Grid(2, Story.CHAPTERS.withIndex().toList()) { (i, c) ->
        val open = i <= s.chapter; CourseItem("${i + 1}. ${c.title}", if (open) "${Course.of(c.course)!!.name}. ${Goals.of(c, s).joinToString(". ") { Goals.text(it) }}" else "Locked", i == s.chapter && s.ending == null, i in s.done, open) { app.chapter(i) }
    }
}

/** The point of a speech bubble, over the middle of its top edge. */
private fun Modifier.tip(half: Dp, high: Dp, into: Dp, c: Color) = drawBehind { val x = size.width / 2; val y = into.toPx(); drawPath(Path().apply { moveTo(x - half.toPx(), y); lineTo(x, -high.toPx()); lineTo(x + half.toPx(), y); close() }, c) }

/** People talking, a line at a time. */
@Composable
fun BoxScope.TalkScreen(app: AppModel, s: Screen.Talk) {
    var i by remember { mutableStateOf(0) }; val line = s.lines[i.coerceAtMost(s.lines.size - 1)]; val who = line.who?.let(Story::character); val play = LocalPlay.current; val src = remember { MutableInteractionSource() }
    val pilot = who?.pilot ?: app.profile.pilot; SideEffect { app.talking = pilot }
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).focusArea()) {
        Column(
            Modifier.align(Alignment.BottomCenter).padding(horizontal = 40.dp, vertical = 18.dp).fillMaxWidth().tip(14.dp, 22.dp, 1.dp, Look.ink)
                .inked(Look.cream, 18.dp, 4.dp, 6.dp).tip(9.dp, 13.dp, 5.dp, Look.cream)
                .focusOutline(src, 18.dp).clickable(src, null) { play(Effect.TICK); if (++i >= s.lines.size) s.then() }.defaultMinSize(minHeight = 104.dp).padding(start = 24.dp, end = 24.dp, top = 13.dp, bottom = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) { Say(who?.name ?: app.profile.pilot.name, size = 21, heavy = true, colour = Look.ink); Say(who?.role ?: "You", size = 15, colour = Look.aside) }
            Say(line.text, size = 20, colour = Look.ink, line = 1.25); Say("Tap to continue", Modifier.align(Alignment.End), 13.5, colour = Look.aside)
        }
        Btn("Skip", Modifier.align(Alignment.TopEnd).padding(14.dp), Look.cream, drop = 0.dp) { i = s.lines.size; s.then() }
    }
}

@Composable
fun AskScreen(s: Screen.Ask) = Dialog(s.choice.question, big = false) { s.choice.options.forEachIndexed { i, o -> Btn(o.title, Modifier.fillMaxWidth(), if (i == 0) Look.yellow else Look.cream, size = 20, note = o.text, noteSize = 15.5, left = true, sound = Effect.OK) { s.then(o.id) } } }

// --- the career ---

/** What the winner of a career race takes. */
private fun prize(league: Int) = (1500 * LEAGUES[league].pay).roundToInt()
private fun knockout(race: Int) = race % 3 == 2

@Composable
fun BoxScope.CareerScreen(app: AppModel) = Sheet("Career", { app.back() }, credits(app.profile.credits), full = true) {
    val p = app.profile; val c = p.career
    Blurb("Pay to enter, win prize money, and pay for every scratch. Parts wear out and can be scrapped. Bets can cost you parts. Fall too far into debt and the loan office takes your parts.")
    if (c.debt > 0) Warning("You owe ${credits(c.debt)}. Interest is 12% a race. After four races in debt, or owing more than the limit, parts get repossessed.")
    Blurb("Record: ${c.races} races, ${c.wins} wins, ${c.takedowns} takedowns.")
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { for (half in LEAGUES.withIndex().chunked(2)) Column(Modifier.weight(1f)) { for ((l, league) in half) {
        Head(league.name)
        if (l == LEAGUES.size - 1 && c.blacklisted) Blurb("You are blacklisted from the Crown League. Win a Dust League race to clear your name.") else if (!Payout.leagueOpen(p, l)) Blurb("Clear the ${LEAGUES[l - 1].name} to open this.")
        else league.races.forEachIndexed { i, r ->
            val key = Payout.key(league, i); val open = Payout.open(p, l, i); val best = c.medals[key]?.let { " Best: ${ordinal(it)}" } ?: ""
            CourseItem(Course.of(r.course)!!.name + if (r.reverse) " Reverse" else "", (if (open) "${if (knockout(i)) "Knockout. " else ""}Entry ${credits(league.fee)}. Win ${credits(prize(l))}." else "Finish in the top 3 before this") + best, done = key in c.cleared, enabled = open) { app.open(Screen.Fixture(l, i)) }
        }
    } } }
}

private enum class Bet { NONE, CREDITS, SLIP }

@Composable
fun BoxScope.FixtureScreen(app: AppModel, s: Screen.Fixture) {
    val p = app.profile; val league = LEAGUES[s.league]; val r = league.races[s.race]; val course = Course.of(r.course)!!; val b = p.build; val fee = league.fee; val ko = knockout(s.race); val spare = p.credits - fee
    var bet by remember { mutableStateOf(Bet.NONE) }; var amount by remember { mutableStateOf(250) }; var staked by remember { mutableStateOf<Slot?>(null) }
    fun setup(w: Wager?, goal: String = "") = RaceSetup(Mode.CAREER, course, r.reverse, if (ko) RaceSetup.ENDLESS else listOf(2, 3, 3, 4)[s.league], if (ko) RaceKind.KNOCKOUT else RaceKind.RACE, 7, league.tier, RaceSetup.CAREER_SKILL[s.league], 0.09, true, s.league * 100 + s.race * 7 + p.career.races, league = s.league, fixture = s.race, wager = w, goal = goal)
    val grid = remember { setup(null).grid() }; val rival = grid.last().name
    // a pink slip needs a part worth staking and a better one to win
    fun place(q: Slot) = q.parts.indexOfFirst { it.id == b[q] }
    val slots = Slot.entries.filter { place(it) in 1 until it.parts.size - 1 }; val slot = staked?.takeIf { it in slots } ?: slots.firstOrNull(); fun theirs(q: Slot) = q.parts.let { l -> val i = place(q); l[(i + if (i < l.size - 2) 2 else 1).coerceAtMost(l.size - 1)] }
    val worn = Slot.entries.filter { p.condition(it, b[it]) < 45 }.map { b.part(it).name }
    fun go() {
        val w = if (bet == Bet.CREDITS && amount in 1..p.credits) Wager.Credits(grid.size - 1, amount) else if (bet == Bet.SLIP && slot != null) Wager.Slip(grid.size - 1, slot, b[slot], theirs(slot).id) else null; val ready = setup(w, if (w != null) "Beat $rival to win your bet" else "")
        if (p.credits >= fee) p.credits -= fee else { p.career.debt += fee - p.credits; p.credits = 0 }; app.changed(); app.race(ready, Screen.Career, s)
    }
    Sheet(course.name + if (r.reverse) " Reverse" else "", { app.back() }, credits(p.credits)) {
        Blurb("${league.name}. ${if (ko) "Knockout: last place is eliminated each time the clock runs out." else "${listOf(2, 3, 3, 4)[s.league]} laps against 7 rivals."} Entry fee ${credits(fee)}. The winner takes ${credits(prize(s.league))}.")
        if (worn.isNotEmpty()) Warning("Worn out: ${worn.joinToString(", ")}. Worn parts lose performance and can be scrapped. Service them in the Workshop.")
        Head("Side bet against $rival"); Blurb("$rival is the strongest racer in this field. You win the bet if you finish ahead of them.")
        Chips { Chip("No bet", bet == Bet.NONE) { bet = Bet.NONE }; Chip("Bet credits", bet == Bet.CREDITS) { bet = Bet.CREDITS }; Chip("Pink slip", bet == Bet.SLIP, slots.isNotEmpty()) { bet = Bet.SLIP } }
        if (bet == Bet.CREDITS) Chips { for (v in listOf(250, 1000, 3000, spare).distinct().filter { it in 1..spare }) Chip(if (v == spare) "Everything (${credits(v)})" else credits(v), amount == v) { amount = v } }
        if (bet == Bet.SLIP) { Blurb("Stake one fitted part. Win and you take $rival's better one. Lose and yours is gone for good."); Chips { for (q in slots) Chip(q.label, slot == q, note = "${b.part(q).name} for ${theirs(q).name}") { staked = q } } }
        Buttons { HotBtn(if (spare >= 0) "Pay ${credits(fee)} and race" else "Borrow ${credits(fee - p.credits)} and race", Modifier.weight(1f)) { go() } }
        if (spare < 0) Warning("You cannot afford the entry fee. Borrowing adds it to your debt at 12% a race.")
    }
}

// --- quick races ---

enum class QuickEvent(val label: String, val blurb: String) { RACE("Race", "First across the line wins."), KNOCKOUT("Knockout", "Whoever is last when the clock runs out is eliminated. Outlast everyone."), TRIAL("Time trial", "You against the clock and the ghost of your best run.") }
data class QuickChoice(val event: QuickEvent = QuickEvent.RACE, val course: Course = Course.ALL[0], val reverse: Boolean = false, val laps: Int = 3, val rivals: Int = 7, val difficulty: Int = 1, val fights: Boolean = true, val items: Boolean = false, val speed: Speed = Speed.FAST) {
    fun setup() = RaceSetup(if (event == QuickEvent.TRIAL) Mode.TRIAL else Mode.QUICK, course, reverse, if (event == QuickEvent.KNOCKOUT) RaceSetup.ENDLESS else laps, if (event == QuickEvent.KNOCKOUT) RaceKind.KNOCKOUT else RaceKind.RACE, if (event == QuickEvent.TRIAL) 0 else if (event == QuickEvent.KNOCKOUT) 7 else rivals, difficulty, RaceSetup.QUICK_SKILL[difficulty], 0.09, fights, (Math.random() * 1e6).toInt(), items && event != QuickEvent.TRIAL, speed)
}

private fun counts(vararg n: Int) = n.map { it to "$it" }

@Composable
fun BoxScope.QuickScreen(app: AppModel) = Sheet("Quick race", { app.back() }, credits(app.profile.credits), full = true, footer = { HotBtn("Start race", Modifier.weight(1f)) { app.race(app.quick.setup(), Screen.Quick) } }) {
    val q = app.quick; val p = app.profile; val folds = rememberFolds(); fun set(n: QuickChoice) { app.quick = n }
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1.75f)) { Grid(3, Course.ALL) { c ->
            val key = recordKey(c, q.reverse, q.speed); val run = if (q.event == QuickEvent.TRIAL) p.ghosts["$key:${q.laps}"]?.let { "Best run ${raceTime(it.time)}" } else null; val lap = p.bestLaps[key]?.let { "Best lap ${raceTime(it)}" }
            CourseItem(c.name, run ?: lap ?: c.place, c === q.course, lines = 1, edge = remember(c) { val m = Scenery.of(c.biome).middle; rgb(Colour.of(m.x, m.y, m.z)) }) { set(q.copy(course = c)) }
        } }
        Column(Modifier.weight(1f)) {
            Fold(folds, "Event", q.event.label) { Pick(q.event, QuickEvent.entries.map { it to it.label }) { set(q.copy(event = it)) }; Blurb(q.event.blurb) }
            FoldPick(folds, "Speed", q.speed, Speed.entries.map { it to it.label }) { set(q.copy(speed = it)) }
            val laps = q.event != QuickEvent.KNOCKOUT; val way = if (q.reverse) "Reverse" else "Normal"
            Fold(folds, if (laps) "Laps and direction" else "Direction", if (laps) "${q.laps}, $way" else way) { if (laps) Pick(q.laps, counts(1, 2, 3, 5, 7)) { set(q.copy(laps = it)) }; Switch("Reverse", q.reverse) { set(q.copy(reverse = it)) } }
            if (q.event != QuickEvent.TRIAL) {
                val race = q.event == QuickEvent.RACE; val skill = RaceSetup.DIFFICULTIES
                Fold(folds, "Rivals", "${if (race) q.rivals else 7}, ${skill[q.difficulty]}") { if (race) Pick(q.rivals, counts(1, 3, 5, 7)) { set(q.copy(rivals = it)) }; Pick(q.difficulty, skill.mapIndexed { i, d -> i to d }) { set(q.copy(difficulty = it)) } }
                Switch("Wrecking", q.fights) { set(q.copy(fights = it)) }; Switch("Items", q.items) { set(q.copy(items = it)) }
            }
        }
    }

}
