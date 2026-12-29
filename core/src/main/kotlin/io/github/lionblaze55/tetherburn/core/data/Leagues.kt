/*
 * The four career leagues: what they pay, what they cost to enter, and their races.
 */
package io.github.lionblaze55.tetherburn.core.data

/** One career race. */
class Fixture(val course: String, val reverse: Boolean = false)

/** [pay] multiplies prize money. [fee] is paid to enter each race. */
class League(val name: String, val tier: Int, val pay: Double, val fee: Int, vararg val races: Fixture)

val LEAGUES = listOf(
    League("Dust League", 0, 1.0, 150, Fixture("ochre"), Fixture("salt"), Fixture("verdance"), Fixture("sink"), Fixture("ochre", true)),
    League("Iron League", 1, 2.4, 500, Fixture("frost"), Fixture("cinder"), Fixture("scrap"), Fixture("salt", true), Fixture("ash")),
    League("Apex League", 2, 5.0, 1500, Fixture("neon"), Fixture("glass"), Fixture("storm"), Fixture("frost", true), Fixture("cinder", true)),
    League("Crown League", 3, 9.0, 4000, Fixture("crown"), Fixture("storm", true), Fixture("glass", true), Fixture("neon", true), Fixture("crown", true)),
)

/** Prize money for finishing first to eighth, before the league's or the race's multiplier. */
fun purse(prizes: List<Int>, place: Int) = prizes.getOrElse(place - 1) { 40 }
