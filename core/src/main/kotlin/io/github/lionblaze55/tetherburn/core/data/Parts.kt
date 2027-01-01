/*
 * Every part you can bolt on, slot by slot, cheapest first. The first part of each slot is the free
 * starter part. Stats are rating points; Stats.kt adds them up into how the pod drives.
 */
package io.github.lionblaze55.tetherburn.core.data

/** Something to bolt on. */
class Part(
    val id: String, val name: String, val price: Int, val kg: Double, val about: String,
    val stats: Map<Stat, Double> = emptyMap(),
    /** Frames: how much of the engine's weight the frame carries (more engines, more weight). */
    val engineWeight: Double = 1.0,
    /** Air brakes: how hard they bite. */
    val brake: Double? = null,
    /** Binders: which tether is drawn. */
    val tether: Int = 0,
)

/** A place on the pod for one part. [key] is its name in save files. */
enum class Slot(val key: String, val label: String, val blurb: String, val parts: List<Part>) {
    FRAME(
        "frame", "Frame", "The racer style. How many engines you run and how they are laid out.",
        listOf(
            Part("twin", "Classic Twin", 0, 40.0, "Two engines side by side. The balanced original."),
            Part("tandem", "Tandem Line", 900, 40.0, "One engine in front of the other. Narrow enough to slip through gaps.", mapOf(Stat.SPEED to 6.0, Stat.GRIP to -6.0, Stat.TURN to -2.0)),
            Part("wing", "Winged Twin", 1600, 100.0, "Twin engines welded to a lifting wing. Planted and sturdy.", mapOf(Stat.GRIP to 14.0, Stat.ARMOR to 8.0, Stat.TURN to -6.0, Stat.RAM to 6.0)),
            Part("mono", "Monolith", 2800, 30.0, "One enormous engine. Nimble, but a single point of failure.", mapOf(Stat.TURN to 12.0, Stat.THRUST to -4.0, Stat.ARMOR to -6.0), engineWeight = 0.78),
            Part("tri", "Tri-Stack", 3600, 70.0, "Three engines abreast. Wide, hard pulling, slow to turn.", mapOf(Stat.THRUST to 10.0, Stat.SPEED to 6.0, Stat.TURN to -6.0, Stat.GRIP to 4.0), engineWeight = 1.45),
            Part("quad", "Quad Block", 7500, 90.0, "Four engines in two rows. Brutal pull and a brutal weight bill.", mapOf(Stat.THRUST to 18.0, Stat.SPEED to 6.0, Stat.TURN to -6.0, Stat.ARMOR to 6.0, Stat.RAM to 6.0), engineWeight = 1.75),
        ),
    ),
    ENGINE(
        "engine", "Engines", "The machines dragging you around the course. Sets top speed and acceleration.",
        listOf(
            Part("scrapjet", "Scrapjet 40", 0, 240.0, "Salvaged cargo thruster. Loud, forgiving, slow.", mapOf(Stat.SPEED to 22.0, Stat.THRUST to 20.0, Stat.COOL to 8.0, Stat.ARMOR to 6.0)),
            Part("longbore", "Longbore", 900, 260.0, "Very long barrel, gentle pull, good top end.", mapOf(Stat.SPEED to 34.0, Stat.THRUST to 16.0, Stat.COOL to 4.0, Stat.ARMOR to 4.0)),
            Part("stack", "Twin Stack", 1400, 300.0, "Two small jets in one mount. Launches hard.", mapOf(Stat.SPEED to 28.0, Stat.THRUST to 32.0, Stat.ARMOR to 6.0)),
            Part("ramscoop", "Ramscoop", 2600, 280.0, "Swallows air and runs cool.", mapOf(Stat.SPEED to 40.0, Stat.THRUST to 24.0, Stat.COOL to 10.0, Stat.ARMOR to 6.0)),
            Part("blade", "Razor Blade", 4200, 210.0, "Built around a blade. Featherweight and fragile.", mapOf(Stat.SPEED to 44.0, Stat.THRUST to 26.0, Stat.TURN to 6.0, Stat.ARMOR to -4.0)),
            Part("hammer", "Hammerhead", 5800, 380.0, "A wide, armored brick that shrugs off walls.", mapOf(Stat.SPEED to 40.0, Stat.THRUST to 40.0, Stat.TURN to -4.0, Stat.ARMOR to 14.0, Stat.RAM to 8.0)),
            Part("vanguard", "Vanguard Turbine", 8800, 300.0, "A properly engineered racing turbine.", mapOf(Stat.SPEED to 52.0, Stat.THRUST to 36.0, Stat.COOL to 6.0, Stat.ARMOR to 6.0)),
            Part("sunspear", "Sunspear", 14000, 290.0, "The fastest thing you can legally bolt on. It runs hot.", mapOf(Stat.SPEED to 62.0, Stat.THRUST to 44.0, Stat.COOL to -6.0, Stat.ARMOR to 0.0)),
        ),
    ),
    COCKPIT(
        "cockpit", "Cockpit", "Where you sit. Shapes turning and how much punishment you can take.",
        listOf(
            Part("tub", "Tin Tub", 0, 120.0, "An open bucket with a windscreen.", mapOf(Stat.TURN to 16.0, Stat.ARMOR to 10.0, Stat.GRIP to 8.0)),
            Part("dart", "Dart", 800, 90.0, "Slim and quick to rotate.", mapOf(Stat.TURN to 24.0, Stat.ARMOR to 6.0, Stat.GRIP to 10.0)),
            Part("bathy", "Bathysphere", 1500, 170.0, "A ball of plate with one big porthole.", mapOf(Stat.TURN to 14.0, Stat.ARMOR to 26.0, Stat.GRIP to 10.0)),
            Part("wedge", "Wedge", 2400, 110.0, "Sits low and bites into corners.", mapOf(Stat.TURN to 26.0, Stat.ARMOR to 10.0, Stat.GRIP to 16.0)),
            Part("needle", "Needle", 3800, 80.0, "Almost nothing but nose and nerve.", mapOf(Stat.TURN to 34.0, Stat.ARMOR to 2.0, Stat.GRIP to 14.0)),
            Part("manta", "Manta", 5200, 130.0, "Wide lifting body that hangs on to bends.", mapOf(Stat.TURN to 28.0, Stat.ARMOR to 12.0, Stat.GRIP to 24.0)),
            Part("bulwark", "Bulwark", 6200, 210.0, "Hull plating first, comfort never.", mapOf(Stat.TURN to 20.0, Stat.ARMOR to 36.0, Stat.GRIP to 16.0, Stat.RAM to 4.0)),
            Part("halo", "Halo Canopy", 11000, 100.0, "Top-tier racing shell with a ring frame.", mapOf(Stat.TURN to 38.0, Stat.ARMOR to 16.0, Stat.GRIP to 24.0)),
        ),
    ),
    INTAKE(
        "intake", "Intakes", "Efficiency. Better intakes fill Burn faster and make it last longer.",
        listOf(
            Part("grille", "Mesh Grille", 0, 6.0, "A bit of chicken wire.", mapOf(Stat.COOL to 14.0)),
            Part("ring", "Ring Cowl", 600, 9.0, "Directs clean air into the barrel.", mapOf(Stat.COOL to 26.0)),
            Part("scoop", "Top Scoop", 1500, 12.0, "Big dorsal scoop. A little draggy.", mapOf(Stat.COOL to 38.0, Stat.SPEED to -1.0)),
            Part("twin", "Twin Cheeks", 3200, 14.0, "Side-mounted scoops on both flanks.", mapOf(Stat.COOL to 50.0, Stat.SPEED to -1.0)),
            Part("cryo", "Cryo Collar", 7000, 18.0, "Glowing coolant collar. Almost cheating.", mapOf(Stat.COOL to 66.0)),
        ),
    ),
    INJECTOR(
        "injector", "Injectors", "How hard your boost hits when you fire it.",
        listOf(
            Part("stock", "Stock Jets", 0, 5.0, "It technically goes faster.", mapOf(Stat.BOOST to 16.0)),
            Part("nitro", "Nitro Line", 700, 8.0, "A bottle and some hope.", mapOf(Stat.BOOST to 30.0)),
            Part("plasma", "Plasma Feed", 1900, 11.0, "Sharp, strong kick.", mapOf(Stat.BOOST to 44.0)),
            Part("fusion", "Fusion Spike", 4500, 15.0, "Massive kick, thirsty.", mapOf(Stat.BOOST to 60.0, Stat.COOL to -4.0)),
            Part("singular", "Hard Burn", 9500, 18.0, "Pins you to the seat. Drinks Burn like water.", mapOf(Stat.BOOST to 80.0, Stat.COOL to -8.0)),
        ),
    ),
    NOZZLE(
        "nozzle", "Nozzles", "The exhaust end of each engine. Shapes your flame and how boost comes on.",
        listOf(
            Part("bell", "Plain Bell", 0, 4.0, "A pipe that ends."),
            Part("flare", "Flared Bell", 600, 6.0, "Wider mouth, cleaner thrust.", mapOf(Stat.BOOST to 6.0, Stat.SPEED to 2.0)),
            Part("vector", "Vector Vanes", 1800, 9.0, "Steerable vanes that push the tail round.", mapOf(Stat.TURN to 8.0, Stat.BOOST to 2.0)),
            Part("twinport", "Twin Port", 2600, 10.0, "Splits the exhaust in two. Punchy and thrifty.", mapOf(Stat.THRUST to 8.0, Stat.COOL to 4.0)),
            Part("burner", "Afterburner Ring", 6000, 12.0, "Dumps raw fuel into the flame. Glorious and wasteful.", mapOf(Stat.BOOST to 14.0, Stat.SPEED to 4.0, Stat.COOL to -6.0)),
        ),
    ),
    STAB(
        "stab", "Stabilizers", "The fins on your engines. They keep you from sliding wide.",
        listOf(
            Part("none", "Stub Tabs", 0, 2.0, "Short tabs for short budgets.", mapOf(Stat.GRIP to 12.0)),
            Part("swept", "Swept Fins", 500, 6.0, "Classic and clean.", mapOf(Stat.GRIP to 22.0, Stat.TURN to 2.0)),
            Part("twinfin", "Twin Rudders", 1300, 9.0, "A pair of tall tail rudders.", mapOf(Stat.GRIP to 30.0, Stat.TURN to 4.0)),
            Part("xwing", "Cross Vanes", 2800, 12.0, "Four-way cross fins.", mapOf(Stat.GRIP to 38.0, Stat.TURN to 6.0)),
            Part("blades", "Sabre Vanes", 5200, 9.0, "Long sabre-shaped vanes.", mapOf(Stat.GRIP to 44.0, Stat.TURN to 10.0)),
            Part("ring", "Ring Wing", 8000, 14.0, "A full ring wrapped round the tail.", mapOf(Stat.GRIP to 56.0, Stat.TURN to 8.0)),
        ),
    ),
    REPULSOR(
        "repulsor", "Repulsors", "The lift field. Stops you skittering after hits and on rough surfaces.",
        listOf(
            Part("coil", "Bent Coil", 0, 20.0, "Bouncy, but it floats.", mapOf(Stat.GRIP to 6.0, Stat.ARMOR to 2.0)),
            Part("mag", "Mag Plates", 800, 18.0, "Steadier ride.", mapOf(Stat.GRIP to 14.0, Stat.ARMOR to 4.0)),
            Part("field", "Field Array", 2200, 16.0, "Pushes off the road from every side.", mapOf(Stat.GRIP to 22.0, Stat.ARMOR to 6.0)),
            Part("grav", "Grav Keel", 5400, 14.0, "Feels like rails.", mapOf(Stat.GRIP to 32.0, Stat.ARMOR to 10.0)),
        ),
    ),
    BINDER(
        "binder", "Binder", "The tether linking cockpit to engines. Stiffer lines rotate faster.",
        listOf(
            Part("cable", "Steel Cable", 0, 12.0, "Actual rope, basically.", mapOf(Stat.TURN to 4.0)),
            Part("chain", "Heavy Chain", 400, 22.0, "Clanks. Tough.", mapOf(Stat.TURN to 6.0, Stat.ARMOR to 6.0), tether = 1),
            Part("beam", "Energy Beam", 1400, 6.0, "A single bright beam.", mapOf(Stat.TURN to 12.0), tether = 2),
            Part("twin", "Twin Beam", 3000, 8.0, "Parallel beams, stiffer link.", mapOf(Stat.TURN to 18.0), tether = 3),
            Part("helix", "Helix Binder", 6200, 9.0, "Twisted field lines. Razor response.", mapOf(Stat.TURN to 26.0), tether = 4),
        ),
    ),
    BRAKE(
        "brake", "Air Brakes", "Flaps that bite when you drift. Better ones turn a tighter drift and stop you quicker.",
        listOf(
            Part("flap", "Hinged Flaps", 0, 5.0, "Doors, more or less.", brake = 22.0),
            Part("petal", "Petal Brakes", 600, 7.0, "Open like a flower.", mapOf(Stat.GRIP to 2.0), brake = 34.0),
            Part("reverse", "Thrust Reversers", 1800, 11.0, "Hit the anchors, hard.", mapOf(Stat.GRIP to 4.0), brake = 48.0),
            Part("vector", "Vector Drift", 4400, 10.0, "Built for sliding through corners.", mapOf(Stat.GRIP to 6.0, Stat.TURN to 6.0), brake = 60.0),
        ),
    ),
    REPAIR(
        "repair", "Repair Unit", "Mends the hull on its own once you have gone a few seconds without a hit.",
        listOf(
            Part("tape", "Tape and Hope", 0, 3.0, "Better than nothing.", mapOf(Stat.REPAIR to 12.0)),
            Part("bot", "Patch Bot", 700, 10.0, "A small welding robot on the hull.", mapOf(Stat.REPAIR to 30.0)),
            Part("twinbot", "Twin Bots", 2400, 18.0, "One for each engine.", mapOf(Stat.REPAIR to 52.0)),
            Part("nanofoam", "Nanofoam", 6500, 12.0, "Fills cracks almost as fast as you make them.", mapOf(Stat.REPAIR to 80.0)),
        ),
    ),
    PLATING(
        "plating", "Plating", "Armor bolted over the engine casings. Soaks up walls, rocks and rams.",
        listOf(
            Part("bare", "Bare Casing", 0, 0.0, "Whatever the factory left on."),
            Part("sheet", "Sheet Plate", 500, 30.0, "Flat panels, pop-riveted.", mapOf(Stat.ARMOR to 8.0)),
            Part("riveted", "Riveted Armor", 1500, 70.0, "Heavy bands of plate.", mapOf(Stat.ARMOR to 16.0)),
            Part("ablative", "Ablative Skin", 3800, 50.0, "Burns away instead of your engine.", mapOf(Stat.ARMOR to 20.0, Stat.COOL to 4.0)),
            Part("reactive", "Reactive Plate", 7200, 80.0, "Kicks back at whatever hits it.", mapOf(Stat.ARMOR to 28.0, Stat.RAM to 6.0)),
        ),
    ),
    RAM(
        "ram", "Rams", "Hardware for wrecking. Swerve hard into a rival and these decide how much it hurts them.",
        listOf(
            Part("none", "No Rams", 0, 0.0, "Bare flanks. You will feel every bump.", mapOf(Stat.RAM to 6.0)),
            Part("bumper", "Bumper Bars", 500, 20.0, "Steel bars along both sides.", mapOf(Stat.RAM to 16.0, Stat.ARMOR to 2.0)),
            Part("blades", "Side Blades", 1700, 25.0, "Swept blades that bite into a rival casing.", mapOf(Stat.RAM to 30.0)),
            Part("spikes", "Spike Ring", 3400, 35.0, "A crown of spikes round each engine.", mapOf(Stat.RAM to 44.0, Stat.SPEED to -1.0)),
            Part("shock", "Shock Rams", 6800, 30.0, "Discharges into whatever you hit and cooks its engines.", mapOf(Stat.RAM to 60.0)),
        ),
    ),
    ;

    /** The free part everyone starts with. */
    val starter get() = parts[0]
    fun part(id: String?) = parts.firstOrNull { it.id == id } ?: starter
    companion object { fun of(key: String) = entries.firstOrNull { it.key == key } }
}
