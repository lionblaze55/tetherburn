/*
 * The four ways a pod can play. Its engine decides which (Parts.kt).
 */
package io.github.lionblaze55.tetherburn.core.data

/** [about] is what the workshop says. [stats] are points added to what the parts give, or taken from it. */
enum class PlayStyle(val label: String, val about: String, val stats: Map<Stat, Double>, /** How hard it is to push about. */ val mass: Double = 1.0, /** How fast a drift builds sparks. */ val sparks: Double = 1.0) {
    ALL_ROUND("All-round", "No weak spot. Gets back up to speed quickly.", mapOf(Stat.THRUST to 11.0, Stat.SPEED to 1.0)),
    FAST("Fast", "Quickest on the straights. Hates bends and bumps.", mapOf(Stat.SPEED to 9.0, Stat.BOOST to 6.0, Stat.THRUST to -20.0, Stat.TURN to -20.0, Stat.GRIP to -18.0, Stat.ARMOR to -20.0), mass = 0.9, sparks = 0.9),
    HEAVY("Heavy", "Wins every bump and shrugs off hits. Slow to turn.", mapOf(Stat.ARMOR to 35.0, Stat.RAM to 40.0, Stat.TURN to -20.0, Stat.THRUST to -8.0, Stat.SPEED to 2.0), mass = 1.8),
    NIMBLE("Nimble", "Drifts build faster and it turns on a coin. Easily knocked about.", mapOf(Stat.TURN to 26.0, Stat.GRIP to 20.0, Stat.THRUST to 18.0, Stat.ARMOR to -8.0, Stat.RAM to -25.0, Stat.SPEED to -3.0), mass = 0.7, sparks = 1.15),
}
