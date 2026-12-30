/*
 * How a cup is going: four races, with points for where you finish in each.
 */
package io.github.lionblaze55.tetherburn.core.race

import io.github.lionblaze55.tetherburn.core.sim.Team
import io.github.lionblaze55.tetherburn.core.sim.racePoints
import io.github.lionblaze55.tetherburn.core.sim.teamPoints

/** After [round] races. [points] are kept by racer, and by [Team] name in team races. */
data class Standings(val round: Int = 0, val points: Map<String, Int> = emptyMap()) {
    val over get() = round >= RACES
    /** With one more race, finished in this [order]. */
    fun after(order: List<String>, teams: List<Team?> = emptyList()): Standings {
        val p = LinkedHashMap(points); order.forEachIndexed { i, id -> p.merge(id, racePoints(i + 1), Int::plus) }
        if (teams.any { it != null }) for ((t, n) in teamPoints(teams)) p.merge(t.name, n, Int::plus)
        return Standings(round + 1, p)
    }
    /** [ids], most points first. Ties stay in the order they came, so pass the last race's. */
    fun ranked(ids: List<String>) = ids.sortedByDescending { points[it] ?: 0 }

    companion object { /** Races in a cup. */ const val RACES = 4 }
}
