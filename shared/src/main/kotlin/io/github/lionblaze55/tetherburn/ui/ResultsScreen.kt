/*
 * How a race went, what it paid, and where to go next.
 */
package io.github.lionblaze55.tetherburn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.lionblaze55.tetherburn.core.race.Mode
import io.github.lionblaze55.tetherburn.core.race.Outcome
import io.github.lionblaze55.tetherburn.core.race.grouped
import io.github.lionblaze55.tetherburn.core.sim.RaceKind
import io.github.lionblaze55.tetherburn.core.sim.racePoints
import io.github.lionblaze55.tetherburn.core.util.ordinal
import io.github.lionblaze55.tetherburn.core.util.raceTime

private val WIDTHS = listOf(0.4f, 2f, 1.6f, 1.3f, 1.05f, 0.95f)

/** Rows of text under [titles], with row [mine] lit and each row's left edge in one of [edges]. */
@Composable
fun Table(titles: List<String>, rows: List<List<String>>, mine: Int, edges: List<Int?> = emptyList()) = Column {
    Row { titles.forEachIndexed { i, t -> Say(t, Modifier.weight(WIDTHS[i]).padding(horizontal = 8.dp, vertical = 3.dp), 14.5, colour = Look.muted, lines = 1) } }
    rows.forEachIndexed { n, row -> val me = n == mine; val edge = edges.getOrNull(n)
        Row((if (me) Modifier.background(Look.yellow) else Modifier).drawBehind { if (edge != null) drawRect(rgb(edge), size = Size(6.dp.toPx(), size.height)) }.padding(start = if (edge != null) 6.dp else 0.dp)) { row.forEachIndexed { i, t -> Say(t, Modifier.weight(WIDTHS[i]).padding(horizontal = 8.dp, vertical = 3.dp), 16.5, heavy = me, colour = if (me) Look.ink else Look.cream, lines = 1) } } }
}

@Composable
fun BoxScope.ResultsScreen(app: AppModel, o: Outcome) {
    val cup = app.cup.takeIf { o.setup.mode == Mode.CUP }; val me = o.me; val mode = o.setup.mode; val knockout = o.setup.kind == RaceKind.KNOCKOUT; val p = app.profile
    Sheet("${if (mode == Mode.TRIAL) "Time trial" else ordinal(me.place)} at ${o.race.track.name}", null, credits(p.credits)) {
        for ((goal, met) in o.goals) Say("${if (met) "Done" else "Missed"}: $goal", Modifier.padding(vertical = 2.dp), 18, heavy = true, colour = if (met) Look.good else Look.bad)
        if (mode == Mode.TRIAL && me.finished) { val old = o.oldBest; Say(if (!o.bestRun) "Your best run is still ${raceTime(old)}" else if (old != null) "New best run, ${"%.2f".format(java.util.Locale.US, old - me.finishTime)} s faster" else "First run saved. Race its ghost next time", Modifier.padding(bottom = 8.dp), 20, heavy = true, colour = Look.good) }
        Chips { for ((n, what) in listOf("${me.nears}" to "near misses", "x${me.maxChain}" to "best chain", "${me.timed} of ${me.drifts}" to "drifts timed", "${me.landed}" to "tricks", "${me.tetherburns}" to "Tetherburns", "%.1f s".format(java.util.Locale.US, me.airTotal) to "of air")) Column(Modifier.inked(Look.panel2, 9.dp, 2.5.dp).padding(horizontal = 13.dp, vertical = 6.dp)) { Say(n, size = 21, heavy = true, line = 1.1); Say(what, size = 15, colour = Look.muted, line = 1.1) } }
        if (o.bestLap) Say("New best lap", Modifier.padding(horizontal = 4.dp, vertical = 2.dp), heavy = true, colour = Look.good)
        for (l in o.lines) Row(Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) { Say(l.text, Modifier.weight(1f), 16.5); if (l.amount != 0) Say("${if (l.amount > 0) "+" else ""}${grouped(l.amount)} cr", size = 16.5, heavy = true, colour = if (l.amount > 0) Look.good else Look.bad, align = TextAlign.End) }
        if (mode == Mode.CAREER && p.career.debt > 0) Warning("Debt: ${credits(p.career.debt)}")
        if (cup != null) { Say(o.setup.goal, Modifier.padding(top = 4.dp, bottom = 6.dp), 19, heavy = true, colour = Look.yellow); Table(listOf("", "Pilot", "Time", "Points", "Total"), o.race.order.mapIndexed { i, x -> listOf("${i + 1}", x.name, if (x.finished) raceTime(x.finishTime) else "Racing", "+${racePoints(i + 1)}", "${cup.standings.points[x.cupId]}") }, o.race.order.indexOf(me)) }
        else Table(listOf("", "Pilot", "Time", "Best lap", "Wrecks"), o.race.order.mapIndexed { i, x ->
            val time = if (knockout) (if (x.out) "Out at ${raceTime(x.finishTime)}" else if (i > 0) "Still in" else "Last one standing") else if (x.finished) raceTime(x.finishTime) else "Racing"
            listOf("${i + 1}", x.name, time, if (x.bestLap.isFinite()) raceTime(x.bestLap) else "--", if (x.takedowns > 0) "${x.takedowns}" else "")
        }, o.race.order.indexOf(me))
        Buttons {
            val m = Modifier.weight(1f).padding(top = 10.dp); val workshop = @Composable { Btn("Workshop", m) { app.home(Screen.Workshop) } }
            when {
                cup != null -> { if (cup.standings.over) HotBtn("See who won the cup", m) { app.endCup() } else { HotBtn("Next: ${cup.cup.courses[cup.standings.round].name}", m) { app.nextInCup() }; Btn("Leave the cup", m) { app.home(Screen.Quick) } } }
                mode == Mode.STORY && o.passed -> HotBtn("Continue the story", m) { app.afterChapter(o.setup.chapter!!) }
                mode == Mode.STORY -> { HotBtn("Try again", m) { app.again() }; workshop(); Btn("Chapters", m) { app.home(Screen.StoryMap) } }
                mode == Mode.CAREER -> { HotBtn("Career", m) { app.home(Screen.Career) }; workshop(); Btn("Menu", m) { app.home() } }
                else -> { HotBtn("Race again", m) { app.again() }; workshop(); Btn("Menu", m) { app.home() } }
            }
        }
    }
}
