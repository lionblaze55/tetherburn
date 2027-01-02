/*
 * What a finished race does to the character who drove it: money, wear, bets, debt and progress.
 */
package io.github.lionblaze55.tetherburn.core.race

import io.github.lionblaze55.tetherburn.core.data.Cup
import io.github.lionblaze55.tetherburn.core.data.LEAGUES
import io.github.lionblaze55.tetherburn.core.data.League
import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.data.Story
import io.github.lionblaze55.tetherburn.core.data.purse
import io.github.lionblaze55.tetherburn.core.save.Ghost
import io.github.lionblaze55.tetherburn.core.save.Profile
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.winningTeam
import io.github.lionblaze55.tetherburn.core.util.ordinal
import io.github.lionblaze55.tetherburn.core.util.round
import kotlin.math.max
import kotlin.math.min

/** A line on the bill. [amount] is 0 for news that isn't about money. */
class BillLine(val text: String, val amount: Int = 0)

/** How a race went for the player. [oldBest] is the time trial record it was up against. */
class Outcome(val setup: RaceSetup, val race: Race, val me: Racer) {
    val lines = ArrayList<BillLine>()
    /** The chapter's goals, and whether each was met. */
    var goals: List<Pair<String, Boolean>> = emptyList()
    val passed get() = goals.all { it.second }
    var bestLap = false; var bestRun = false; var oldBest: Double? = null
}

/** 1,234 */
fun grouped(n: Int) = "%,d".format(java.util.Locale.US, n)
private fun money(x: Double) = round(x).toInt()

object Payout {
    private val QUICK = listOf(1500, 1000, 700, 400, 260, 160, 100, 60)
    private val CUP = listOf(2000, 1200, 700)
    private val CAREER = listOf(1500, 1000, 700, 450, 300, 180, 110, 70)

    /** What [r] is kept under in a career. */
    fun key(l: League, i: Int) = l.races[i].let { it.course + (if (it.reverse) "-r" else "") + l.tier }
    /** Whether race [i] of league [l] can be entered. */
    fun open(p: Profile, l: Int, i: Int): Boolean = leagueOpen(p, l) && (0 until i).all { key(LEAGUES[l], it) in p.career.cleared }
    fun leagueOpen(p: Profile, l: Int) = (l == 0 || LEAGUES[l - 1].let { o -> o.races.indices.all { key(o, it) in p.career.cleared } }) && !(l == LEAGUES.size - 1 && p.career.blacklisted)

    /** Settles a race with [p]. [path] is what a time trial recorded. */
    fun settle(p: Profile, o: Outcome, path: IntArray) {
        val me = o.me; val key = o.setup.record; if (!o.race.rules.items && o.setup.lesson?.practice != true && me.bestLap.isFinite() && me.bestLap < (p.bestLaps[key] ?: Double.MAX_VALUE)) { p.bestLaps[key] = me.bestLap; o.bestLap = true }
        when (o.setup.mode) {
            Mode.TRIAL -> if (me.finished) { val k = o.setup.trialRecord; val old = p.ghosts[k]; o.oldBest = old?.time; if (old == null || me.finishTime < old.time) { p.ghosts[k] = Ghost(me.finishTime, path); o.bestRun = true } }
            Mode.QUICK, Mode.CUP -> {
                o.lines += BillLine("Prize for ${ordinal(me.place)}", money(purse(QUICK, me.place) * 0.4 * (1 + o.setup.tier * 0.6))); if (me.takedowns > 0) o.lines += BillLine("Takedown bounty x${me.takedowns}", me.takedowns * 40)
                val stunts = me.nears + me.drifts + me.landed; if (stunts > 0) o.lines += BillLine("Crowd money for stunts x$stunts", stunts * 4); p.credits += o.lines.sumOf { it.amount }
            }
            Mode.STORY -> story(p, o)
            Mode.CAREER -> career(p, o)
            Mode.SCHOOL -> { val l = o.setup.lesson!!; if (p.seen.add(l.key)) { o.lines += BillLine("Passed ${l.title}", l.reward); p.credits += l.reward } }
            Mode.ROOM -> p.credits += room(me.place, me.takedowns, me.team != null && me.team == winningTeam(o.race.order.map { it.team }))
        }
    }

    /** Settles a finished cup with [p]: money, and a trophy for the first three. Returns what it paid. */
    fun cup(p: Profile, cup: Cup, difficulty: Int, place: Int): Int {
        val pay = money(CUP.getOrElse(place - 1) { 0 } * (1 + cup.grade.ordinal * 0.5) * (1 + difficulty * 0.6)); p.credits += pay
        if (place <= 3) { val k = trophyKey(cup, difficulty); p.trophies[k] = min(place, p.trophies[k] ?: 9) }; return pay
    }
    fun trophyKey(cup: Cup, difficulty: Int) = "${cup.name.lowercase()}$difficulty"
    /** The same for a cup in a room, which has no difficulty. */
    fun roomCup(place: Int) = CUP.getOrElse(place - 1) { 0 } / 2

    /** What a race in a room pays. [won] is for being on the winning team. */
    fun room(place: Int, takedowns: Int, won: Boolean = false) = money(purse(QUICK, place) * 0.3) + takedowns * 40 + (if (won) 200 else 0)

    private fun story(p: Profile, o: Outcome) {
        val i = o.setup.chapter!!; val c = Story.CHAPTERS[i]; val s = p.story; o.goals = Goals.of(c, s).map { Goals.text(it) to Goals.met(it, o.race, o.me) }; if (!o.passed) return
        if (s.done.add(i)) { p.credits += c.reward; o.lines += BillLine("Chapter reward", c.reward) }
        s.chapter = max(s.chapter, i + 1); if (i == Story.CHAPTERS.size - 1) s.ending = if (s.order == "obey") "obeyed" else if (s.choice == "accept") "defied" else "refused"
    }

    private fun career(p: Profile, o: Outcome) {
        val c = p.career; val me = o.me; val league = LEAGUES[o.setup.league]; val key = key(league, o.setup.fixture); val lines = o.lines
        lines += BillLine("Prize for ${ordinal(me.place)}", money(purse(CAREER, me.place) * league.pay)); if (me.takedowns > 0) lines += BillLine("Takedown bounty x${me.takedowns}", money(me.takedowns * 120 * league.pay))
        o.setup.wager?.let { w -> val rival = o.race.racers[w.rival]; bet(p, w, rival.name, me.place < rival.place, lines) }
        // wear: harder on engines, and damage taken shows on whatever took it (what is fitted now: the bet may have cost a part)
        val fitted = p.build
        for (s in Slot.entries) {
            val id = fitted[s]; var wear = (2.0 + league.tier) * (if (s == Slot.ENGINE || s == Slot.INJECTOR || s == Slot.NOZZLE || s == Slot.INTAKE) 1.3 else 0.5)
            if (s == Slot.ENGINE || s == Slot.PLATING || s == Slot.COCKPIT || s == Slot.RAM) wear += me.damageTaken * 13; if (s == Slot.ENGINE || s == Slot.NOZZLE) wear += me.blowups * 22; if (s == Slot.INJECTOR) wear += min(10, me.tetherburns)
            val left = max(0.0, p.condition(s, id) - wear); p.setCondition(s, id, round(left)); if (left <= 0 && p.lose(s, id)) lines += BillLine("Scrapped: your ${s.part(id).name} was beyond repair")
        }
        val stunts = me.nears + me.drifts + me.landed; if (stunts > 0) lines += BillLine("Crowd money for stunts x$stunts", money(stunts * 6 * league.pay))
        val pit = money((me.damageTaken * 220 + me.blowups * 380) * (1 + league.tier * 0.5)); if (pit > 0) lines += BillLine("Pit crew and towing", -pit)
        val net = lines.sumOf { it.amount }; p.credits += net; if (me.place == 1 && o.setup.league == 0) c.blacklisted = false
        // the loan office
        if (c.debt > 0) {
            val pay = min(c.debt, max(0, p.credits)); if (pay > 0) { c.debt -= pay; p.credits -= pay; lines += BillLine("Paid toward your debt", -pay) }
            if (c.debt > 0) { val interest = money(c.debt * 0.12); c.debt += interest; c.debtRaces++; lines += BillLine("Loan interest", -interest) } else c.debtRaces = 0
        }
        if (p.credits < 0) { c.debt -= p.credits; lines += BillLine("Short by ${grouped(-p.credits)} cr. The loan office covered it"); p.credits = 0 }
        if (c.debt > 0 && (c.debt > max(2500, league.fee * 4) || c.debtRaces >= 4)) repossess(p, lines)
        c.races++; if (me.place == 1) c.wins++; c.takedowns += me.takedowns; c.earned += max(0, net)
        if (me.place <= 3) c.cleared += key; c.medals[key] = min(me.place, c.medals[key] ?: 99)
    }

    /** Leaving a career race early loses the bet on it. Returns what that cost in words, or null if there was no bet. */
    fun forfeit(p: Profile, s: RaceSetup): String? { val w = s.wager ?: return null; val lines = ArrayList<BillLine>(); bet(p, w, s.grid()[w.rival].name, false, lines); p.credits += lines.sumOf { it.amount }; return lines[0].text }

    private fun bet(p: Profile, w: Wager, rival: String, won: Boolean, lines: MutableList<BillLine>) {
        when (w) {
            is Wager.Credits -> lines += BillLine((if (won) "Won" else "Lost") + " bet against $rival", if (won) w.amount else -w.amount)
            is Wager.Slip -> if (won) { if (p.owned.getValue(w.slot).add(w.theirs)) p.setCondition(w.slot, w.theirs, 70.0); lines += BillLine("Won ${w.slot.part(w.theirs).name} from $rival in a pink slip bet") }
                else { val mine = w.slot.part(w.mine).name; lines += BillLine(if (p.lose(w.slot, w.mine)) "Lost your $mine to $rival" else "Lost the bet, and $rival wrecked your $mine") }
        }
    }

    /** Takes parts until the debt is paid: ones not in use first, dearest first. */
    private fun repossess(p: Profile, lines: MutableList<BillLine>) {
        val c = p.career; class Taken(val slot: Slot, val id: String, val worth: Int, val fitted: Boolean)
        val all = p.owned.flatMap { (s, ids) -> ids.filter { s.part(it).price > 0 }.map { id -> val part = s.part(id); Taken(s, id, part.price + (1..p.level(s, id)).sumOf { Profile.upgradeCost(part, it) }, p.build[s] == id) } }.sortedWith(compareBy({ it.fitted }, { -it.worth }))
        for (t in all) { if (c.debt <= 0) break; p.lose(t.slot, t.id); c.debt = max(0, c.debt - money(t.worth * 0.6)); lines += BillLine("Repossessed: ${t.slot.part(t.id).name}") }
        if (c.debt > 0) { lines += BillLine("Nothing left to take. The loan office wrote off ${grouped(c.debt)} cr and blacklisted you from the Crown League"); c.debt = 0; c.blacklisted = true }
        c.debtRaces = 0
    }
}
