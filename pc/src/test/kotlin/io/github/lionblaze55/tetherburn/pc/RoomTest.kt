/*
 * Getting into a room and starting a race, with a real room on each side and a LAN connection between
 * them that never leaves this computer.
 */
package io.github.lionblaze55.tetherburn.pc

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontWeight
import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Cup
import io.github.lionblaze55.tetherburn.core.data.Paint
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.net.Member
import io.github.lionblaze55.tetherburn.core.net.Result
import io.github.lionblaze55.tetherburn.core.race.RaceSetup
import io.github.lionblaze55.tetherburn.core.race.Standings
import io.github.lionblaze55.tetherburn.core.sim.Input
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceRules
import io.github.lionblaze55.tetherburn.core.sim.Team
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.net.HostEvents
import io.github.lionblaze55.tetherburn.net.Lan
import io.github.lionblaze55.tetherburn.platform.Platform
import io.github.lionblaze55.tetherburn.session.Room
import io.github.lionblaze55.tetherburn.session.RoomEvents
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.Socket
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RoomTest {
    /** The UI thread, shared by both sides. */
    private val uiThread = Executors.newSingleThreadScheduledExecutor()
    private val rooms = ArrayList<Room>()
    @AfterTest fun tidy() { onUi { rooms.forEach { it.close() } }; uiThread.shutdown() }

    private inner class Device(override val version: String) : Platform {
        override val ui = uiThread.asCoroutineDispatcher()
        override fun post(delayMs: Long, f: () -> Unit) { uiThread.schedule(f, delayMs, TimeUnit.MILLISECONDS) }
        override fun quit() {}
        override val touch = false
        override var clipboard: String? = null
        override fun font(file: String, weight: FontWeight): Font = error("no screen")
        override fun saveFile(name: String, text: String, done: (Boolean?) -> Unit) {}
        override fun openFile(done: (String?) -> Unit) {}
        override val rtc get() = error("not on a LAN")
    }
    private class App : RoomEvents { var setup: RaceSetup? = null; var results: List<Result>? = null; var ended: String? = null; val gone = ArrayList<String>()
        override fun onStart(setup: RaceSetup) { this.setup = setup }
        override fun onGone(id: String) { gone += id }
        override fun onResults(results: List<Result>) { this.results = results }
        override fun onEnd(why: String) { ended = why }
    }
    /** A computer with no network can't host, but these rooms never leave it. */
    private class Anywhere(private val ev: HostEvents) : HostEvents by ev { override fun onError(message: String) = ev.onReady("127.0.0.1") }
    private fun member(name: String) = Member("", Pilot(name), Build().with(Paint.MAIN, 0x112233))

    private fun <T> onUi(f: () -> T): T = uiThread.submit(Callable { f() }).get()
    private fun wait(what: String, ok: () -> Boolean) { repeat(250) { if (onUi(ok)) return; Thread.sleep(20) }; error("timed out waiting for $what") }

    private val hostApp = App(); private val guestApp = App()
    /** A room hosted on version [host], and someone on version [guest] trying to join it. */
    private fun join(host: String, guest: String): Pair<Room, Room> {
        val hd = Device(host); val h = Room(true, hd, hostApp); rooms += h; var lan: Lan.Host? = null; onUi { h.open(member("Hana")) { ev -> Lan.Host(hd, "Test room", Anywhere(ev)).also { lan = it } } }; wait("the room to open") { lan != null }
        val g = Room(false, Device(guest), guestApp); rooms += g; onUi { g.join(member("Gus")) { ev -> Lan.Client("127.0.0.1:${lan!!.port}", ev) } }; wait("an answer") { guestApp.ended != null || g.people.size == 2 }; return h to g
    }

    @Test fun aGuestJoinsRacesAndSeesTheResults() {
        val (h, g) = join("5.0.0", "5.0.0"); assertEquals(listOf("Hana", "Gus"), onUi { g.people.map { it.name } }); assertEquals(0x112233, onUi { g.people[1].build[Paint.MAIN] }); assertFalse(onUi { h.canStart })
        onUi { g.say("  Ready!  ") }; wait("the chat") { h.chat.lastOrNull()?.text == "Ready!" && g.chat.lastOrNull()?.who == "Gus" }
        onUi { g.setReady(true) }; wait("ready") { h.canStart }; onUi { h.set(h.rules.copy(laps = 1)) }; wait("a new race to need a new yes") { !h.canStart && g.me?.ready == false && g.rules.laps == 1 }
        onUi { g.setReady(true) }; wait("ready again") { h.canStart }; onUi { h.start() }; wait("the start") { guestApp.setup != null }
        val a = hostApp.setup!!.entries!!; val b = guestApp.setup!!.entries!!; assertEquals(4, b.size); assertEquals(a.map { it.name }, b.map { it.name }); assertTrue(h.waiting()); g.loaded(); wait("everyone to load") { !h.waiting() }
        val hands = Input(); g.sendHands(Input().apply { steer = -0.5; boost = true; item = true }, 2.0, 1); wait("the guest's hands") { h.reins(g.myId)?.take(2.0, hands); hands.steer == -0.5 && hands.boost && hands.item && !hands.drift && hands.tier == 1 }
        val race = Race(Track(hostApp.setup!!.course), a.map { it.racer(it.netId == "host") }, RaceRules()); onUi { h.finish(race) }; wait("the results") { guestApp.results?.size == 4 }; assertNotNull(guestApp.results!!.firstOrNull { it.netId == g.myId }); assertFalse(onUi { h.racing || g.racing || h.canStart })
    }

    /** Everyone keeps the steering help they have chosen, on both sides, and can change it in the room. */
    @Test fun steeringHelpIsYourOwn() {
        val (h, g) = join("5.0.0", "5.0.0"); onUi { h.look(member("Hana").copy(help = 0.15)); g.look(member("Gus").copy(help = 0.8)) }; wait("the help") { g.people.map { it.help } == listOf(0.15, 0.8) }
        onUi { g.setReady(true) }; wait("ready") { h.canStart }; onUi { h.start() }; wait("the start") { guestApp.setup != null }
        for (a in listOf(hostApp, guestApp)) assertEquals(listOf(0.15, 0.8), a.setup!!.entries!!.filter { it.netId != null }.map { it.racer().help })
    }

    @Test fun theHostSetsUpTheBots() {
        val (h, g) = join("5.0.0", "5.0.0"); val (a, b) = onUi { h.members.filter { it.bot }.map { it.id } }
        onUi { g.setReady(true) }; wait("ready") { h.canStart }; onUi { h.setSkill(a, 3); h.addBot(); h.remove(b); h.setSkill(g.myId, 3) }
        wait("the bots") { g.members.filter { it.bot }.let { l -> l.size == 2 && l[0].id == a && l[0].skill == 3 && l[1].id != b && l[1].skill == 1 } }; assertTrue(onUi { h.canStart && !h.members.first { it.id == g.myId }.bot })
        onUi { h.start() }; wait("the start") { guestApp.setup != null }; assertEquals(onUi { h.members.map { it.name }.toSet() }, guestApp.setup!!.entries!!.map { it.name }.toSet())
    }

    @Test fun anyoneCanBeMovedBetweenTeams() {
        val (h, g) = join("5.0.0", "5.0.0"); onUi { h.set(h.rules.copy(teams = true)) }; wait("teams") { g.rules.teams }; fun team(r: Room, id: String) = r.members.first { it.id == id }.team
        val before = onUi { team(h, g.myId) }; val other = Team.entries.first { it != before }; onUi { g.setTeam(g.myId, other) }; wait("the guest to move themselves") { team(h, g.myId) == other }
        val bot = onUi { h.members.first { it.bot }.id }; val was = onUi { team(h, bot) }; onUi { g.setTeam(bot, Team.entries.first { it != was }); h.setTeam(g.myId, before) }; wait("the host to move the guest") { team(g, g.myId) == before }; assertEquals(was, onUi { team(h, bot) })
        onUi { g.setReady(true) }; wait("ready") { h.canStart }; onUi { h.members.forEach { h.setTeam(it.id, Team.BLUE) } }; assertFalse(onUi { h.canStart })
    }

    @Test fun aBotGivesUpItsSeatInAFullRoom() {
        val hd = Device("5.0.0"); val h = Room(true, hd, hostApp); rooms += h; var lan: Lan.Host? = null; onUi { h.open(member("Hana")) { ev -> Lan.Host(hd, "Test room", Anywhere(ev)).also { lan = it } } }; wait("the room to open") { lan != null }
        onUi { repeat(9) { h.addBot() } }; assertEquals(8, onUi { h.members.size }); assertEquals(8, onUi { h.members.map { it.name }.toSet().size })
        val guests = List(6) { i -> val a = App(); val g = Room(false, Device("5.0.0"), a); rooms += g; onUi { g.join(member("Gus $i")) { ev -> Lan.Client("127.0.0.1:${lan!!.port}", ev) } }; wait("an answer") { a.ended != null || g.me != null }; a }
        assertEquals(8, onUi { h.members.size }); assertEquals(6, onUi { h.people.size }); assertEquals(listOf(null, null, null, null, null, "That room is full."), guests.map { it.ended })
    }

    /** Whoever says hello the moment they connect gets an answer too. */
    @Test fun everyHelloIsAnswered() {
        var host: Lan.Host? = null; val answer = buildJsonObject { put("t", "hi") }
        host = Lan.Host(Device("5.0.0"), "Test room", object : HostEvents { override fun onReady(address: String) {}; override fun onJoin(id: String) {}; override fun onLeave(id: String) {}; override fun onError(message: String) {}; override fun onMessage(id: String, o: JsonObject) { host!!.send(id, answer) } })
        try { repeat(400) { n -> Socket("127.0.0.1", host.port).use { s -> s.soTimeout = 3000; s.getOutputStream().write("{\"t\":\"hello\"}\n".toByteArray()); assertEquals(answer.toString(), s.getInputStream().bufferedReader().readLine(), "guest $n") } } } finally { host.close() }
    }

    @Test fun aCupIsFourRacesWithPoints() {
        val (h, g) = join("5.0.0", "5.0.0"); onUi { h.set(h.rules.copy(course = Cup.TORRENT.courses[0].id, cup = true)) }
        for (n in 0 until Standings.RACES) {
            guestApp.setup = null; guestApp.results = null; onUi { g.setReady(true) }; wait("ready") { h.canStart }; onUi { h.start() }; wait("race ${n + 1}") { guestApp.setup != null }; assertEquals(Cup.TORRENT.courses[n].id, guestApp.setup!!.course.id); assertEquals(guestApp.setup!!.course.laps, guestApp.setup!!.laps)
            val race = Race(Track(guestApp.setup!!.course), hostApp.setup!!.entries!!.map { it.racer(it.netId == "host") }, RaceRules()); onUi { h.finish(race) }; wait("the results") { guestApp.results != null }; assertEquals(n + 1, onUi { g.standings.round })
        }
        assertTrue(onUi { g.standings.over && g.standings == h.standings }); assertEquals(4 * (10 + 8 + 6 + 5), onUi { g.standings.points.values.sum() })
        onUi { g.setReady(true) }; wait("ready again") { h.canStart }; onUi { h.start() }; assertEquals(0, onUi { h.standings.round })
    }

    @Test fun leavingAndClosingAreNoticed() {
        val (h, g) = join("5.0.0", "5.0.0"); val id = g.myId; onUi { g.setReady(true) }; wait("ready") { h.canStart }; onUi { h.start(); g.close() }; wait("the guest to be gone") { h.people.size == 1 }; assertEquals(listOf(id), hostApp.gone)
    }
    @Test fun theHostClosingEndsTheRoom() { val (h, _) = join("5.0.0", "5.0.0"); onUi { h.close() }; wait("the end") { guestApp.ended != null }; assertEquals("The host closed the room.", guestApp.ended) }
    @Test fun aRemovedGuestIsToldWhy() { val (h, g) = join("5.0.0", "5.0.0"); onUi { h.remove(g.myId) }; wait("the end") { guestApp.ended != null }; assertEquals("The host removed you from the room.", guestApp.ended); wait("an empty room") { h.people.size == 1 } }

    @Test fun anOlderGuestIsToldToUpdate() { val (h, _) = join("5.1.0", "5.0.0"); assertEquals("The host has Tetherburn 5.1.0. Update yours to race together.", guestApp.ended); assertEquals(1, onUi { h.people.size }) }
    @Test fun aNewerGuestIsToldTheHostMustUpdate() { val (h, _) = join("5.0.0", "5.1.0"); assertEquals("The host has Tetherburn 5.0.0 and you have 5.1.0. They need to update to race with you.", guestApp.ended); assertEquals(1, onUi { h.people.size }) }
}
