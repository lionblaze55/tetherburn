/*
 * What a story chapter asks for, in words, and whether it was done.
 */
package io.github.lionblaze55.tetherburn.core.race

import io.github.lionblaze55.tetherburn.core.data.Chapter
import io.github.lionblaze55.tetherburn.core.data.Goal
import io.github.lionblaze55.tetherburn.core.data.Story
import io.github.lionblaze55.tetherburn.core.save.StoryProgress
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.Racer

object Goals {
    /** The goals of [c], which depend on what you told Kade. */
    fun of(c: Chapter, s: StoryProgress): List<Goal> = if (c.goalsObeyed != null && s.order == "obey") c.goalsObeyed else if (c.goalsRefused != null && s.choice == "refuse") c.goalsRefused else c.goals

    fun text(g: Goal): String = when (g) {
        is Goal.Place -> if (g.place == 1) "Win the race" else "Finish in the top ${g.place}"
        is Goal.Beat -> "Finish ahead of ${name(g.who)}"
        is Goal.FinishBehind -> "Finish behind ${name(g.who)}"
        is Goal.Wreck -> "Wreck ${name(g.who)}"
        is Goal.Takedowns -> "Wreck ${g.n} rivals"
        is Goal.Tetherburns -> "Fire ${g.n} Tetherburns"
        is Goal.Chain -> "Chain ${g.n} stunts"
        Goal.NoWrecks -> "Do not wreck your pod"
    }
    private fun name(id: String) = Story.character(id).name

    fun met(g: Goal, race: Race, me: Racer): Boolean {
        fun racer(id: String) = race.racers.firstOrNull { it.castId == id }
        return when (g) {
            is Goal.Place -> me.finished && me.place <= g.place
            is Goal.Beat -> me.finished && racer(g.who).let { it == null || me.place < it.place }
            is Goal.FinishBehind -> me.finished && racer(g.who).let { it != null && it.place < me.place }
            is Goal.Wreck -> race.wrecks.any { (by, whom) -> by === me && whom.castId == g.who }
            is Goal.Takedowns -> me.takedowns >= g.n
            is Goal.Tetherburns -> me.tetherburns >= g.n
            is Goal.Chain -> me.maxChain >= g.n
            Goal.NoWrecks -> me.blowups == 0
        }
    }
}
