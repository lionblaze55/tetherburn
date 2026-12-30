/*
 * Team races: two sides, and how they are scored.
 */
package io.github.lionblaze55.tetherburn.core.sim


enum class Team(val label: String, val colour: Int) { BLUE("Blue", 0x4DA3FF), ORANGE("Orange", 0xFF8F3C) }

private val POINTS = listOf(10, 8, 6, 5, 4, 3, 2, 1)
/** What finishing in [place] is worth, in cups and team races. */
fun racePoints(place: Int) = POINTS.getOrElse(place - 1) { 0 }

/**
 * What each team has scored, from everyone's team in the [order] they are in. If one side has fewer racers, only that
 * many of the other side's best count, so nobody wins on numbers alone.
 */
fun teamPoints(order: List<Team?>): Map<Team, Int> {
    val counting = Team.entries.minOf { t -> order.count { it == t } }
    return Team.entries.associateWith { t -> order.indices.filter { order[it] == t }.take(counting).sumOf { racePoints(it + 1) } }
}

/** Who wins, or null without teams. A tie goes to whoever has the racer in front. */
fun winningTeam(order: List<Team?>): Team? { val p = teamPoints(order); val best = p.values.max(); return order.firstOrNull { it != null && p[it] == best } }
