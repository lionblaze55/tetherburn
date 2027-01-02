/*
 * Multiplayer: finding a room, its lobby and its results.
 */
package io.github.lionblaze55.tetherburn.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.lionblaze55.tetherburn.core.audio.Effect
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Cup
import io.github.lionblaze55.tetherburn.core.data.Paint
import io.github.lionblaze55.tetherburn.core.net.MOST_PEOPLE
import io.github.lionblaze55.tetherburn.core.net.MOST_PODS
import io.github.lionblaze55.tetherburn.core.net.Member
import io.github.lionblaze55.tetherburn.core.net.Result
import io.github.lionblaze55.tetherburn.core.race.RaceSetup
import io.github.lionblaze55.tetherburn.core.race.Speed
import io.github.lionblaze55.tetherburn.core.race.Standings
import io.github.lionblaze55.tetherburn.core.sim.Team
import io.github.lionblaze55.tetherburn.core.sim.teamPoints
import io.github.lionblaze55.tetherburn.core.sim.winningTeam
import io.github.lionblaze55.tetherburn.core.util.raceTime
import io.github.lionblaze55.tetherburn.net.Lan
import io.github.lionblaze55.tetherburn.net.RoomCode
import io.github.lionblaze55.tetherburn.platform.clock
import io.github.lionblaze55.tetherburn.session.Room
import kotlinx.coroutines.delay

@Composable
fun BoxScope.RoomsScreen(app: AppModel) = Sheet("Multiplayer", { app.roomError = null; app.back() }, credits(app.profile.credits)) {
    var code by remember { mutableStateOf("") }; var address by remember { mutableStateOf("") }; val found = remember { mutableStateListOf<Lan.Found>() }; val heard = remember { HashMap<String, Double>() }
    DisposableEffect(Unit) { val stop = Lan.discover(app.platform, 10 * 60_000L) { f -> app.platform.post { heard[f.host + f.port] = clock(); if (found.none { it.host == f.host && it.port == f.port }) found += f else found[found.indexOfFirst { it.host == f.host && it.port == f.port }] = f } }; onDispose { stop() } }
    LaunchedEffect(Unit) { while (true) { delay(1000); found.removeAll { clock() - heard.getValue(it.host + it.port) > 5 } } }   // rooms that have closed
    fun join() { val c = RoomCode.clean(code); if (c.length < 5) app.say("Room codes are 5 letters and numbers") else { app.play(Effect.OK); app.join(true, c) } }
    fun joinLan(a: String) { if (a.isBlank()) app.say("Type the address the host's screen shows") else { app.play(Effect.OK); app.join(false, a.trim()) } }
    app.roomError?.let { Warning(it) }
    Head("With a room code"); Blurb("Up to $MOST_PEOPLE people, over the internet.")
    Buttons { HotBtn("Host a room", Modifier.weight(1f)) { app.host(true) } }
    Row(Modifier.padding(end = 4.dp, bottom = 11.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Field(code, "Room code", Modifier.weight(1f), 6, 20, onEnter = ::join) { code = it.uppercase() }; Btn("Join", fill = Look.cream, sound = null) { join() } }
    Head("On the same Wi-Fi"); Blurb("No internet needed. Rooms near you show up here.")
    Buttons { Btn("Host on this network", Modifier.weight(1f), sound = Effect.OK) { app.host(false) } }
    for (f in found) Item({ joinLan("${f.host}:${f.port}") }) { Say(f.name, size = 18, heavy = true); Say("${f.players} of $MOST_PEOPLE players. ${f.host}", size = 14.5, colour = Look.muted) }
    Row(Modifier.padding(end = 4.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Field(address, "Or type the host's address", Modifier.weight(1f), 40, onEnter = { joinLan(address) }) { address = it }; Btn("Join", fill = Look.cream, sound = null) { joinLan(address) } }
}

@Composable
fun BoxScope.LobbyScreen(app: AppModel) {
    val room = app.room ?: return; val host = room.hosting; val r = room.rules; val me = room.me; val address = room.address; val folds = rememberFolds("Racers")
    Sheet(if (host) "Your room" else "Room lobby", { app.back() }, footer = if (!room.joined) null else ({
        if (host) HotBtn(if (room.canStart) "Start race" else if (!room.sided) "Both teams need a racer" else "Waiting for everyone to be ready", Modifier.weight(1f), room.canStart && address != null) { room.start() }
        else { val ready = me?.ready == true; Btn(if (ready) "Not ready" else "Ready", Modifier.weight(1f), if (ready) Look.cream else Look.yellow, size = 20) { room.setReady(!ready) } }
        Btn("Workshop") { app.open(Screen.Workshop) }
    })) {
        if (!room.joined) { Blurb("Joining…"); return@Sheet }; if (host && address == null) Blurb("Opening the room…")
        if (host && address != null) Row(Modifier.padding(end = 4.dp, bottom = 10.dp).fillMaxWidth().inked(Look.teal, 12.dp).padding(horizontal = 15.dp, vertical = 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            val lan = ':' in address; Say(if (lan) "Address" else "Room code", size = 15, bold = true, colour = Look.ink); Say(address, Modifier.weight(1f), if (lan) 20 else 32, loud = true, colour = Look.ink, spacing = if (lan) 0.0 else 0.16, lines = 1); Btn("Copy") { app.platform.clipboard = address; app.say("Copied") }
        }
        val people = room.people.size; val bots = room.members.size - people; val waiting = room.members.count { !it.ready }
        Fold(folds, "Racers", "$people player${if (people == 1) "" else "s"}, $bots bot${if (bots == 1) "" else "s"}" + if (waiting > 0) ", $waiting not ready" else "") { Racers(room) }
        StyleFold(app, folds)
        Fold(folds, "Match settings", "${if (r.cup) "${Cup.of(Course.of(r.course)!!).label}, race ${room.standings.round % Standings.RACES + 1} of ${Standings.RACES}" else Course.of(r.course)!!.name}, ${r.speed.label}") { RulesView(room) }
        Fold(folds, "Chat", room.chat.lastOrNull()?.let { (if (it.who == null) "" else "${it.who}: ") + it.text }.orEmpty()) { Chat(room) }
    }
}

/** Everyone who will race, by team if there are any. The host can open a row to change or remove who is in it. */
@Composable
private fun Racers(room: Room) {
    val folds = rememberFolds(); val teams = room.rules.teams
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(Modifier.weight(1f)) { Switch("Teams", teams, enabled = room.hosting) { room.set(room.rules.copy(teams = it)) } }
        if (room.hosting) Btn("Add a bot", enabled = room.members.size < MOST_PODS, drop = 0.dp) { room.addBot() }
    }
    if (!teams) for (m in room.members) key(m.id) { RacerRow(room, folds, m) }
    else for (t in Team.entries) {
        val side = room.members.filter { it.team == t }; Say("${t.label} team: ${side.size}", Modifier.padding(top = 3.dp, bottom = 5.dp), 17, heavy = true, colour = rgb(t.colour))
        for (m in side) key(m.id) { RacerRow(room, folds, m) }
    }
}

@Composable
private fun RacerRow(room: Room, folds: Folds, m: Member) {
    val mine = m.id == room.myId; val change = room.hosting && !m.host; val open = change && folds.open == m.id; val skill = RaceSetup.DIFFICULTIES; val points = if (room.rules.cup) room.standings.points[if (m.bot) m.name else m.id] ?: 0 else null
    Item(if (change) ({ folds.flip(m.id) }) else null, mine) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            TwoTone(m.build[Paint.MAIN], m.pilot.skin)
            Column(Modifier.weight(1f)) { Say(m.name + if (m.host) " (host)" else "", size = 18, heavy = true, lines = 1); Say((if (m.skill != null) "Bot, ${skill[m.skill!!].lowercase()}" else if (m.ready) "Ready" else "Not ready") + ". ${m.build.style.label}" + (if (points != null && room.standings.round > 0) ". $points points" else ""), size = 14.5, colour = if (!m.bot && m.ready) Look.good else Look.muted, lines = 1) }
            val other = Team.entries.first { it != m.team }; if (room.rules.teams && (room.hosting || mine)) Btn("To ${other.label}", fill = rgb(other.colour), size = 14, drop = 0.dp) { room.setTeam(m.id, other) }
            if (change) Chevron(open)
        }
        if (open) Column(Modifier.showWhen(true).padding(top = 9.dp)) {
            m.skill?.let { now -> Pick(now, skill.mapIndexed { i, d -> i to d }) { room.setSkill(m.id, it) } }
            Btn(if (m.bot) "Remove this bot" else "Remove from the room", size = 15, drop = 0.dp) { room.remove(m.id) }
        }
    }
}

@Composable
private fun RulesView(room: Room) {
    val r = room.rules; val host = room.hosting; val folds = rememberFolds()
    val course = Course.of(r.course)!!; val cup = Cup.of(course)
    Switch("Race a whole cup", r.cup, enabled = host) { room.set(r.copy(cup = it, course = if (it) cup.courses[0].id else r.course)) }
    Fold(folds, if (r.cup) "Cup" else "Course", if (r.cup) cup.label else course.name) {
        var shown by remember { mutableStateOf(cup) }; CupPick(if (r.cup) cup else shown, host || !r.cup) { shown = it; if (r.cup) room.set(r.copy(course = it.courses[0].id)) }
        if (!r.cup) Pick(course, shown.courses.map { it to it.name }, host) { room.set(r.copy(course = it.id, laps = it.laps)) }
    }
    FoldPick(folds, "Speed", r.speed, Speed.entries.map { it to it.label }, host) { room.set(r.copy(speed = it)) }; if (!r.cup) FoldPick(folds, "Laps", r.laps, listOf(1 to "1", 2 to "2", 3 to "3", 5 to "5"), host) { room.set(r.copy(laps = it)) }
    Switch("Wrecking", r.fights, enabled = host) { room.set(r.copy(fights = it)) }; Switch("Items", r.items, enabled = host) { room.set(r.copy(items = it)) }; Switch("Reverse", r.reverse, enabled = host) { room.set(r.copy(reverse = it)) }; Switch("Even pods", r.even, enabled = host) { room.set(r.copy(even = it)) }
}

@Composable
private fun Chat(room: Room) {
    var text by remember { mutableStateOf("") }; val scroll = rememberScrollState(); LaunchedEffect(room.chat.size) { scroll.animateScrollTo(scroll.maxValue) }; fun send() { room.say(text); text = "" }
    Column(Modifier.padding(bottom = 7.dp).fillMaxWidth().heightIn(max = 120.dp).inked(Look.ink, 9.dp).verticalScroll(scroll).padding(horizontal = 12.dp, vertical = 7.dp)) {
        if (room.chat.isEmpty()) Say("No messages yet", size = 15.5, colour = Look.muted)
        for (m in room.chat) if (m.who == null) Say(m.text, size = 15.5, colour = Look.muted) else Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Say(m.who, size = 15.5, bold = true); Say(m.text, size = 15.5) }
    }
    Row(Modifier.padding(end = 4.dp, bottom = 11.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Field(text, "Say something", Modifier.weight(1f), 120, onEnter = ::send) { text = it }; Btn("Send", fill = Look.cream) { send() } }
    Chips { for (t in listOf("Good luck!", "Ready when you are", "Watch your back", "Rematch?")) Chip(t, false) { room.say(t) } }
}

@Composable
fun BoxScope.RoomResultsScreen(app: AppModel, results: List<Result>) {
    val room = app.room; val me = room?.myId; val sides = results.map { it.team }; val now = room?.standings; val cup = room?.rules?.takeIf { it.cup }?.let { Cup.of(Course.of(it.course)!!) }; val over = cup != null && now!!.over
    Sheet(if (cup == null) "Race results" else if (over) "${cup.label} results" else "${cup.label}, race ${now!!.round} of ${Standings.RACES}", null) {
        winningTeam(sides)?.let { w -> val p = teamPoints(sides); Say("${w.label} team wins, ${p.getValue(w)} to ${p.values.sum() - p.getValue(w)}", Modifier.padding(bottom = 8.dp), 24, heavy = true, colour = rgb(w.colour)) }
        if (over) {
            val best = now!!.ranked(results.map { it.id })[0]; val teams = Team.entries.sortedByDescending { now.points[it.name] ?: 0 }
            if (sides.any { it != null }) Say("${teams[0].label} team wins the cup, ${now.points[teams[0].name]} to ${now.points[teams[1].name]}", Modifier.padding(bottom = 8.dp), 24, heavy = true, colour = rgb(teams[0].colour)) else Say("${results.first { it.id == best }.name} wins the ${cup!!.label}", Modifier.padding(bottom = 8.dp), 24, heavy = true, colour = Look.yellow)
        }
        val rows = if (over) now!!.ranked(results.map { it.id }).map { id -> results.first { it.id == id } } else results
        Table(listOf("", "Pilot", "Time", "Best lap", "Wrecks") + if (cup != null) listOf("Points") else emptyList(), rows.mapIndexed { i, x -> listOf("${i + 1}", x.name + if (x.netId == null) " (bot)" else "", x.time?.let { raceTime(it) } ?: "Did not finish", x.bestLap?.let { raceTime(it) } ?: "--", "${x.takedowns}") + if (cup != null) listOf("${now!!.points[x.id]}") else emptyList() }, rows.indexOfFirst { it.netId != null && it.netId == me }, rows.map { it.team?.colour })
        Buttons { HotBtn("Back to lobby", Modifier.weight(1f).padding(top = 10.dp), sound = Effect.TICK) { app.drop() } }
    }
}
