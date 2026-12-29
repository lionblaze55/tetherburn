/*
 * "The Long Tether": twelve chapters, with one choice that changes later chapters and the ending.
 */
package io.github.lionblaze55.tetherburn.core.data

/** Someone in the story. [dress] paints and fits their pod, if they race. */
class Character(val id: String, val name: String, val role: String, val pilot: Pilot, val dress: ((Build) -> Build)? = null)

/** Something said before or after a race. [who] is a [Character]'s id, or null when it's the player. */
class Line(val who: String?, val text: String)

/** A question with two answers. */
class Choice(val question: String, vararg val options: Option)
class Option(val id: String, val title: String, val text: String)

/** What a chapter asks of you. race/Goals.kt checks them. */
sealed class Goal {
    class Place(val place: Int) : Goal()
    class Beat(val who: String) : Goal()
    class FinishBehind(val who: String) : Goal()
    class Wreck(val who: String) : Goal()
    class Takedowns(val n: Int) : Goal()
    class Tetherburns(val n: Int) : Goal()
    class Chain(val n: Int) : Goal()
    data object NoWrecks : Goal()
}

class Chapter(
    val title: String, val course: String, val tier: Int, val laps: Int, val reward: Int, val cast: List<String>, val goals: List<Goal>,
    val before: List<Line>, val won: List<Line>, val lost: List<Line>,
    /** Extra hunters on the grid. */
    val ambush: Int = 0,
    /** What changes if you turned Kade down: the goals and the talk before the race. */
    val goalsRefused: List<Goal>? = null, val beforeRefused: List<Line>? = null,
    /** Said as well, if you took Kade's money. */
    val beforeAccepted: List<Line> = emptyList(),
    /** Asked after winning. */
    val choice: Choice? = null,
    /** Asked before the race if you took Kade's money, and the goals if you then obey him. */
    val order: Choice? = null, val goalsObeyed: List<Goal>? = null,
)

object Story {
    const val TITLE = "The Long Tether"

    val CAST = listOf(
        Character(
            "nell", "Nell Harrow", "Your mechanic",
            Pilot("Nell Harrow", "mireling", skin = 0xC8A8D0, eyes = 0x202060, hair = 0xF0A8C0, suit = 0x6B3D1E, trim = 0xFFB400, headgear = "goggles", feature = 0.8, build = 0.3),
        ),
        Character(
            "marlo", "Marlo Vex", "Rival racer",
            Pilot("Marlo Vex", "krinn", skin = 0x5A7A28, eyes = 0xE8B020, hair = 0xE8B020, suit = 0x14161C, trim = 0x8CCB2C, headgear = "none", feature = 0.7, build = 0.4),
            dress = { it.with(Paint.MAIN, 0x8CCB2C).with(Paint.SECOND, 0x14161C).with(Paint.TRIM, 0xF3E23A).with(Look.PATTERN, "chev").with(Look.FINISH, "candy").with(Slot.FRAME, "tandem").copy(number = 13) },
        ),
        Character(
            "kade", "Vantor Kade", "Boss of the Gilt Hand",
            Pilot("Vantor Kade", "thrask", skin = 0x6A4A5A, eyes = 0xF0D040, hair = 0xE8DCC0, suit = 0xFFB400, trim = 0x14161C, headgear = "none", feature = 0.9, build = 0.9),
        ),
        Character(
            "tobin", "Tobin Rusk", "Gilt Hand enforcer",
            Pilot("Tobin Rusk", "vaskari", skin = 0x5A6B3A, eyes = 0xE86A1C, hair = Species.of("vaskari").hair[0], suit = 0x14161C, trim = 0xFFB400, headgear = "full", feature = 0.6, build = 0.8),
            dress = { it.with(Paint.MAIN, 0x14161C).with(Paint.SECOND, 0xFFB400).with(Paint.TRIM, 0xFFB400).with(Look.PATTERN, "hazard").with(Look.FINISH, "matte").with(Slot.RAM, "spikes").with(Slot.FRAME, "wing").with(Slot.PLATING, "riveted").copy(number = 66) },
        ),
        Character(
            "ida", "Ida Quench", "Circuit broadcaster",
            Pilot("Ida Quench", "sereth", skin = 0x2F6F8A, eyes = 0xF0F0A0, hair = Species.of("sereth").hair[0], suit = 0xE23FA8, trim = 0xF3EEDF, headgear = "none", feature = 0.5, build = 0.4),
        ),
        Character(
            "sable", "Sable Orr", "Reigning champion",
            Pilot("Sable Orr", "quill", skin = 0x2A2A3A, eyes = 0xE8A020, hair = 0xE8B830, suit = 0xF3EEDF, trim = 0x1F6FE0, headgear = "crest", feature = 0.9, build = 0.4),
            dress = { it.with(Paint.MAIN, 0xF3EEDF).with(Paint.SECOND, 0x1F6FE0).with(Paint.TRIM, 0xC8C9C4).with(Look.PATTERN, "fade").with(Look.FINISH, "pearl").with(Slot.FRAME, "twin").copy(number = 1) },
        ),
        Character(
            "oskar", "Oskar Ve", "Sable's crew chief",
            Pilot("Oskar Ve", "golvar", skin = 0x7A7A7A, eyes = 0xFF8040, hair = Species.of("golvar").hair[0], suit = 0x5B6168, trim = 0xFF5A1F, headgear = "cap", feature = 0.5, build = 0.7),
            dress = { it.with(Paint.MAIN, 0x5B6168).with(Paint.SECOND, 0xFF5A1F).with(Paint.TRIM, 0x14161C).with(Look.PATTERN, "splinter").with(Look.FINISH, "raw").with(Slot.FRAME, "quad").copy(number = 31) },
        ),
    )
    fun character(id: String) = CAST.first { it.id == id }

    val CHAPTERS = listOf(
        Chapter(
            "Scrap and Spark", "ochre", tier = 0, laps = 2, reward = 600,
            cast = listOf("marlo"), goals = listOf(Goal.Place(5)),
            before = listOf(
                Line("nell", "So you are Rhea's kid. You have her chin. Let us hope you have her hands."),
                Line("nell", "She left you this workshop, this junk pile of a pod, and twelve thousand credits of debt to the Gilt Hand."),
                Line(null, "Twelve thousand? Racing pays that?"),
                Line("nell", "Winning does. Finish in the top five at Ochre Gorge and we eat this week."),
                Line("nell", "Two things Rhea lived by. In the bends, steer in and hold Drift, then let go and it kicks you out the other side."),
                Line("nell", "And skim close to everything. That is what fills your Burn. Fill it right up, press Boost, and nothing on that course can stop you."),
            ),
            won = listOf(
                Line("nell", "Not bad. Not good, but not bad. The engines held, which is more than I promised."),
            ),
            lost = listOf(
                Line("nell", "We need a top five. Again, and this time do not hug the walls."),
            ),
        ),
        Chapter(
            "Mirror Talk", "salt", tier = 0, laps = 2, reward = 800,
            cast = listOf("marlo"), goals = listOf(Goal.Beat("marlo")),
            before = listOf(
                Line("marlo", "Kestrel? Like the dead one? Ha. The circuit loves a tribute act."),
                Line(null, "Keep talking. You will have a great view of my exhaust."),
                Line("nell", "Marlo Vex is quick and knows it. Beat him across the salt and he will stop laughing."),
            ),
            won = listOf(
                Line("marlo", "Lucky line through the last bend. That is all that was."),
                Line("nell", "He will be back. That kind always is. Good."),
            ),
            lost = listOf(
                Line("nell", "Vex got away. He brakes late on the salt. Brake later."),
            ),
        ),
        Chapter(
            "Green Hell", "verdance", tier = 0, laps = 2, reward = 1000,
            cast = listOf("marlo"), goals = listOf(Goal.Place(3)),
            before = listOf(
                Line("ida", "Ida Quench, Circuit Live. The Kestrel name is back on a grid sheet and the stands want to know: can they win?"),
                Line(null, "Ask me after the podium."),
                Line("ida", "Bold. I like bold. It makes good footage either way."),
            ),
            won = listOf(
                Line("kade", "A podium. Rhea was good on podiums too."),
                Line("kade", "Your debt is twelve thousand. I can halve it today. Wear my colours, race when and how I say."),
                Line("nell", "Rhea never raced in anyone's colours. Do what you want, kid, but think first."),
            ),
            lost = listOf(
                Line("nell", "Top three or nobody notices us. Go again."),
            ),
            choice = Choice(
                "Vantor Kade offers to halve your debt if you race for the Gilt Hand.",
                Option("accept", "Take the deal", "Kade cuts 6,000 cr from your debt and pays you 2,000 cr now. He will ask for things later."),
                Option("refuse", "Turn him down", "You stay free. Kade does not take no well."),
            ),
        ),
        Chapter(
            "Cold Feet", "frost", tier = 1, laps = 2, reward = 1200,
            cast = listOf("marlo", "tobin"), goals = listOf(Goal.Place(4), Goal.NoWrecks),
            before = listOf(
                Line("nell", "Hollowfrost eats engines. The cold makes the casings brittle and the ice makes you slide into everything."),
                Line("nell", "Finish top four, and do not blow an engine. I do not have spares."),
            ),
            won = listOf(
                Line("nell", "Both engines still attached. I could kiss you. I will not."),
            ),
            lost = listOf(
                Line("nell", "Top four with both engines in one piece. Again."),
            ),
        ),
        Chapter(
            "Fire Line", "cinder", tier = 1, laps = 3, reward = 1500,
            cast = listOf("tobin", "marlo"), goals = listOf(Goal.Place(3)),
            before = listOf(
                Line("kade", "Cinder Maw. Tobin Rusk races for me there. You will finish on the podium beside him."),
            ),
            won = listOf(
                Line("nell", "Still breathing. That counts as a good day at Cinder Maw."),
            ),
            lost = listOf(
                Line("nell", "We go again. Same plan, more fire."),
            ),
            goalsRefused = listOf(Goal.Wreck("tobin")),
            beforeRefused = listOf(
                Line("ida", "Word in the pits says the Gilt Hand put a price on your pod. Tobin Rusk is racing with spikes today."),
                Line("tobin", "Nothing personal. Kade pays by the wreck."),
                Line("nell", "Then you wreck him first. Swerve into him hard, pin him to the lava wall, and let him explain that to Kade."),
            ),
        ),
        Chapter(
            "Undercity Whispers", "neon", tier = 1, laps = 3, reward = 1800,
            cast = listOf("marlo", "ida"), goals = listOf(Goal.Place(3), Goal.Tetherburns(2)),
            before = listOf(
                Line("ida", "I pulled the old broadcast tapes from Rhea's last Cup. Watch her binder on lap two."),
                Line(null, "It snaps. Clean. Binders do not snap clean."),
                Line("ida", "Unless someone files them. Get me a podium tonight and I will dig further. Viewers love a mystery."),
            ),
            won = listOf(
                Line("ida", "The pit roster that day lists a Golvar crewman named Oskar Ve. He works for Sable Orr now."),
            ),
            lost = listOf(
                Line("ida", "No podium, no story. Try again."),
            ),
        ),
        Chapter(
            "Sinkmire", "sink", tier = 2, laps = 2, reward = 2000,
            cast = listOf("marlo", "tobin"), goals = listOf(Goal.Takedowns(2)),
            before = listOf(
                Line("marlo", "Hey, Kestrel. Gilt Hand thugs jumped me in the swamp pits last night. You and I are on the same side now."),
                Line("marlo", "They put three wreckers in this race. Take two of them out and I owe you a drink."),
            ),
            won = listOf(
                Line("marlo", "Two down! Okay, okay. Maybe you are not a tribute act."),
            ),
            lost = listOf(
                Line("marlo", "Two wrecks, Kestrel. When they pull alongside, swerve into them hard."),
            ),
        ),
        Chapter(
            "Rustbelt Yards", "scrap", tier = 2, laps = 3, reward = 2400,
            cast = listOf("oskar", "tobin"), goals = listOf(Goal.Beat("oskar")),
            before = listOf(
                Line("nell", "Oskar Ve is racing the yards today. Beat him and he will have to talk to you on the podium."),
                Line("oskar", "I know that face. I knew Rhea. Race me and we will talk after."),
            ),
            won = listOf(
                Line("oskar", "Kade paid me to file the binder. Said it would only lose her the race. I did not know it would kill her."),
                Line("oskar", "I have carried it eight seasons. Ida can have it all on record."),
                Line("ida", "Recording. Every word."),
            ),
            lost = listOf(
                Line("nell", "Ve stays ahead, Ve stays quiet. Again."),
            ),
        ),
        Chapter(
            "Stormspire", "storm", tier = 2, laps = 3, reward = 2800,
            cast = listOf("sable", "marlo"), goals = listOf(Goal.Beat("sable"), Goal.Chain(4)),
            before = listOf(
                Line("sable", "I won Rhea's last Cup. If her line was cut, my trophy is a lie. Beat me fair up here and I will stand with you at the tribunal."),
                Line(null, "No favours?"),
                Line("sable", "Never. That is the point."),
            ),
            won = listOf(
                Line("sable", "Fair and square. Rhea would have liked that pass. I am with you."),
            ),
            lost = listOf(
                Line("sable", "Not yet. Come back faster."),
            ),
        ),
        Chapter(
            "Glasswake", "glass", tier = 3, laps = 3, reward = 3200,
            cast = listOf("sable", "tobin", "marlo"), goals = listOf(Goal.Place(2)),
            before = listOf(
                Line("kade", "I hear you have been talking to Ve. And to Quench. Careless."),
                Line("kade", "The Grand Tether Cup is next. Win at Glasswake if you like. It will be your last good day."),
            ),
            won = listOf(
                Line("nell", "Second or better against that field. You are ready, kid."),
            ),
            lost = listOf(
                Line("nell", "Top two. You have the pod for it now."),
            ),
        ),
        Chapter(
            "Ashveil Ambush", "ash", tier = 3, laps = 3, reward = 3600,
            cast = listOf("tobin", "marlo"), goals = listOf(Goal.Place(3), Goal.NoWrecks),
            before = listOf(
                Line("ida", "Kade has entered four Gilt Hand pods in the dunes. Every one of them is hunting you."),
                Line("nell", "Podium, and keep both engines. Do not get drawn into fights you do not need."),
            ),
            won = listOf(
                Line("ida", "Footage is beautiful. The tribunal sits after the Cup."),
            ),
            lost = listOf(
                Line("nell", "They will try again. So do we."),
            ),
            ambush = 3,
        ),
        Chapter(
            "The Grand Tether Cup", "crown", tier = 3, laps = 4, reward = 8000,
            cast = listOf("sable", "tobin", "marlo", "oskar"), goals = listOf(Goal.Place(1)),
            before = listOf(
                Line("ida", "Circuit Live from the Crown Ring. Sable Orr, Tobin Rusk, Marlo Vex, and a Kestrel on the grid for the first time in eight seasons."),
                Line("nell", "This is it. Rhea's race. Bring it home."),
            ),
            won = listOf(
                Line("sable", "Champion. She would have been unbearable about this. Congratulations."),
            ),
            lost = listOf(
                Line("nell", "One more time. For Rhea."),
            ),
            beforeAccepted = listOf(
                Line("kade", "You took my money. Today you pay it back. Finish behind Tobin Rusk, or the Gilt Hand collects in other ways."),
            ),
            order = Choice(
                "Vantor Kade orders you to lose the Cup.",
                Option("defy", "Race to win", "Break the deal and win it for Rhea."),
                Option("obey", "Throw the race", "Finish behind Tobin Rusk. Kade wipes your debt."),
            ),
            goalsObeyed = listOf(Goal.FinishBehind("tobin")),
        ),
    )

    /** How it ends, by what you did about Kade's offer: turned it down, broke the deal, or kept it. */
    val ENDINGS = mapOf(
        "refused" to
            "You won the Grand Tether Cup without ever wearing anyone's colours. Oskar Ve's confession runs on Circuit Live that night, and the tribunal seizes the Gilt Hand's books. Vantor Kade loses his garages, his pods and his seat on the circuit. The Kestrel name goes back up on the champions' wall, right beside Rhea's.",
        "defied" to
            "You took Kade's money and then beat his racer anyway. The crowd never knew there was a deal. Kade's men are waiting by your hangar, until Ida's broadcast of Oskar's confession goes out and the tribunal guards arrive first. Champion, and free, but you will be watching your back for a few seasons.",
        "obeyed" to
            "You crossed the line behind Tobin Rusk and Kade kept his word: the debt is gone. That night Sable Orr finds you in the pits. Ida still has Oskar's confession, Sable says, and next season you can race clean. The Cup can wait a year.",
    )
}
