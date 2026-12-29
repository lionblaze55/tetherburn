/*
 * Multiplayer: finding a room, its lobby and its results.
 */
package io.github.lionblaze55.tetherburn.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.lionblaze55.tetherburn.core.audio.Effect
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Paint
import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.data.Species
import io.github.lionblaze55.tetherburn.core.net.MOST_PEOPLE
import io.github.lionblaze55.tetherburn.core.net.MOST_PODS
import io.github.lionblaze55.tetherburn.core.net.Result
import io.github.lionblaze55.tetherburn.core.race.RaceSetup
import io.github.lionblaze55.tetherburn.core.race.Speed
import io.github.lionblaze55.tetherburn.core.util.raceTime
import io.github.lionblaze55.tetherburn.net.Lan
import io.github.lionblaze55.tetherburn.net.RoomCode
import io.github.lionblaze55.tetherburn.session.Room
import kotlin.math.min

@Composable
fun BoxScope.RoomsScreen(app: AppModel) = Sheet("Multiplayer", { app.roomError = null; app.back() }, credits(app.profile.credits)) {
    var code by remember { mutableStateOf("") }; var address by remember { mutableStateOf("") }; val found = remember { mutableStateListOf<Lan.Found>() }
    DisposableEffect(Unit) { val stop = Lan.discover(app.platform, 10 * 60_000L) { f -> app.platform.post { if (found.none { it.host == f.host && it.port == f.port }) found += f else found[found.indexOfFirst { it.host == f.host && it.port == f.port }] = f } }; onDispose { stop() } }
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
        if (host) HotBtn(if (room.canStart) "Start race" else "Waiting for everyone to be ready", Modifier.weight(1f), room.canStart && address != null) { room.start() }
        else { val ready = me?.ready == true; Btn(if (ready) "Not ready" else "Ready", Modifier.weight(1f), if (ready) Look.cream else Look.yellow, size = 20) { room.setReady(!ready) } }
        Btn("Workshop") { app.open(Screen.Workshop) }
    })) {
        if (!room.joined) { Blurb("Joining…"); return@Sheet }; if (host && address == null) Blurb("Opening the room…")
        if (host && address != null) Row(Modifier.padding(end = 4.dp, bottom = 10.dp).fillMaxWidth().inked(Look.teal, 12.dp).padding(horizontal = 15.dp, vertical = 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            val lan = ':' in address; Say(if (lan) "Address" else "Room code", size = 15, bold = true, colour = Look.ink); Say(address, Modifier.weight(1f), if (lan) 20 else 32, loud = true, colour = Look.ink, spacing = if (lan) 0.0 else 0.16, lines = 1); Btn("Copy") { app.platform.clipboard = address; app.say("Copied") }
        }
        val waiting = room.members.count { !it.ready }; val cpu = min(r.rivals, MOST_PODS - room.members.size)
        Fold(folds, "Racers", "${room.members.size} of $MOST_PEOPLE, ${if (waiting == 0) "all ready" else "$waiting not ready"}") {
            for (p in room.members) Item(null, p.id == room.myId) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                TwoTone(p.build[Paint.MAIN], p.pilot.skin); Column(Modifier.weight(1f)) { Say(p.name + if (p.host) " (host)" else "", size = 18, heavy = true); Row { Say("${Species.of(p.pilot.species).name}. ${p.build.part(Slot.FRAME).name}. ", size = 14.5, colour = Look.muted); Say(if (p.ready) "Ready" else "Not ready", size = 14.5, colour = if (p.ready) Look.good else Look.muted) } }
                if (host && !p.host) Btn("Remove", size = 14, drop = 0.dp) { room.kick(p.id) }
            } }
            if (cpu > 0) Blurb("Plus $cpu computer racer${if (cpu == 1) "" else "s"}.")
        }
        Fold(folds, "Match settings", "${Course.of(r.course)!!.name}, ${r.speed.label}") { RulesView(room) }
        Fold(folds, "Chat", room.chat.lastOrNull()?.let { (if (it.who == null) "" else "${it.who}: ") + it.text }.orEmpty()) { Chat(room) }
    }
}

@Composable
private fun RulesView(room: Room) {
    val r = room.rules; val host = room.hosting; val folds = rememberFolds(); val rivals = listOf(0 to "None", 2 to "2", 4 to "4", 7 to "Fill grid"); val skill = RaceSetup.DIFFICULTIES
    FoldPick(folds, "Course", r.course, Course.ALL.map { it.id to it.name }, host) { room.set(r.copy(course = it)) }; FoldPick(folds, "Speed", r.speed, Speed.entries.map { it to it.label }, host) { room.set(r.copy(speed = it)) }; FoldPick(folds, "Laps", r.laps, listOf(1 to "1", 2 to "2", 3 to "3", 5 to "5"), host) { room.set(r.copy(laps = it)) }
    Fold(folds, "Computer racers", (rivals.firstOrNull { it.first == r.rivals }?.second ?: "${r.rivals}") + if (r.rivals > 0) ", ${skill[r.difficulty]}" else "") { Pick(r.rivals, rivals, host) { room.set(r.copy(rivals = it)) }; Pick(r.difficulty, skill.mapIndexed { i, d -> i to d }, host) { room.set(r.copy(difficulty = it)) } }
    Switch("Wrecking", r.fights, enabled = host) { room.set(r.copy(fights = it)) }; Switch("Items", r.items, enabled = host) { room.set(r.copy(items = it)) }; Switch("Reverse", r.reverse, enabled = host) { room.set(r.copy(reverse = it)) }; Switch("Stock parts only", r.stock, enabled = host) { room.set(r.copy(stock = it)) }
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
fun BoxScope.RoomResultsScreen(app: AppModel, results: List<Result>) = Sheet("Race results", null) {
    val me = app.room?.myId
    Table(listOf("", "Pilot", "Time", "Best lap", "Wrecks"), results.mapIndexed { i, x -> listOf("${i + 1}", x.name + if (x.netId == null) " (cpu)" else "", x.time?.let { raceTime(it) } ?: "Did not finish", x.bestLap?.let { raceTime(it) } ?: "--", "${x.takedowns}") }, results.indexOfFirst { it.netId != null && it.netId == me })
    Buttons { HotBtn("Back to lobby", Modifier.weight(1f).padding(top = 10.dp), sound = Effect.TICK) { app.drop() } }
}
