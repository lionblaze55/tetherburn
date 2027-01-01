/*
 * Draws scenes with the real renderer to PNG files in desktop/out/, on any computer. Each argument is
 * one picture, with its options after commas:
 *
 *   race:<course>,at=<seconds>[,reverse][,feature=<set piece>][,far][,low]   a race driven by the game
 *   tour:<course>[,n=12][,reverse][,pack]                                   a lap in [n] small pictures, alone or in a full race,
 *                                                                            and how much of the road ahead a pack hides
 *   pod[,yaw=1.1][,species=quill][,seed=3][,stand]                           the paddock with a pod
 *   pilot:<species>[,gear=cap][,yaw=0.4][,mood=idle]                         one pilot, full length
 *   lineup                                                                   all ten kinds of pilot
 *   podium
 *
 * Every picture also takes size=1280x640.
 */
package io.github.lionblaze55.tetherburn.desktop

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Course
import io.github.lionblaze55.tetherburn.core.data.Feature
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.data.Rivals
import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.data.Species
import io.github.lionblaze55.tetherburn.core.gfx.Exhibit
import io.github.lionblaze55.tetherburn.core.gfx.Mood
import io.github.lionblaze55.tetherburn.core.gfx.Paddock
import io.github.lionblaze55.tetherburn.core.gfx.RaceView
import io.github.lionblaze55.tetherburn.core.gfx.Renderer
import io.github.lionblaze55.tetherburn.core.gfx.ViewOptions
import io.github.lionblaze55.tetherburn.core.sim.Race
import io.github.lionblaze55.tetherburn.core.sim.RaceRules
import io.github.lionblaze55.tetherburn.core.sim.Racer
import io.github.lionblaze55.tetherburn.core.sim.STEP
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.Rng
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

private class Shot(text: String) {
    private val parts = text.split(",")
    val kind = parts[0].substringBefore(":"); val what = parts[0].substringAfter(":", "")
    private val options = parts.drop(1).associate { it.substringBefore("=") to it.substringAfter("=", "") }
    operator fun get(k: String) = options[k]
    operator fun contains(k: String) = k in options
    fun number(k: String, usual: Double) = options[k]?.toDouble() ?: usual
    /** [b] with the parts named in the shot, like engine=blade. */
    fun parts(b: Build) = Slot.entries.fold(b) { x, k -> options[k.key]?.let { x.with(k, it) } ?: x }
    val name = text.replace(Regex("[^A-Za-z0-9.]+"), "-")
}

fun main(args: Array<String>) {
    var screen: Headless? = null; var renderer: Renderer? = null; var paddock: Paddock? = null
    for (text in args) {
        val shot = Shot(text); val (w, h) = (shot["size"] ?: "1280x640").split("x").map { it.toInt() }
        if (screen == null || screen.w != w || screen.h != h) { screen = Headless(w, h); renderer = Renderer(screen.gl); paddock = null }
        val r = renderer!!; r.resize(w, h); val file = File("desktop/out/${shot.name}.png")
        fun show(what: Exhibit, yaw: Double) { r.freeWorld(); val p = paddock ?: Paddock(r).also { paddock = it }; p.face(yaw); repeat(2) { p.draw(what, 0.6, 0.0, 0.0, true, screen.target, 0, 0, w, h) } }
        fun pilot(s: Species, gear: String) = Pilot("x", s.id, s.skins[0], s.eyes[0], s.hair[0], headgear = gear)
        when (shot.kind) {
            "race" -> race(shot, r, screen)
            "tour" -> tour(shot, r, screen, file)
            "pod" -> { val rng = Rng(shot.number("seed", 3.0).toInt()); val b = shot.parts(if ("seed" in shot) Rivals.build(rng, 2, "x") else Build()); show(Exhibit.Pod(b, pilot(Species.of(shot["species"]), "cap"), "stand" in shot), shot.number("yaw", 1.1)) }
            "pilot" -> show(Exhibit.Person(pilot(Species.of(shot.what), shot["gear"] ?: "none"), Mood.valueOf((shot["mood"] ?: "idle").uppercase())), shot.number("yaw", 0.4))
            "podium" -> show(Exhibit.Podium(listOf("human", "vaskari", "mireling").map { pilot(Species.of(it), "cap") }), 0.0)
            "lineup" -> {
                val all = BufferedImage(w / 2 * 5, h * 2, BufferedImage.TYPE_INT_RGB)
                Species.ALL.forEachIndexed { i, s -> show(Exhibit.Person(pilot(s, shot["gear"] ?: "none")), shot.number("yaw", 0.4)); screen.save(file); all.graphics.drawImage(ImageIO.read(file).getSubimage(w / 4, 0, w / 2, h), i % 5 * (w / 2), i / 5 * h, null) }
                ImageIO.write(all, "png", file)
            }
            else -> error("no such picture: $text")
        }
        if (shot.kind != "lineup" && shot.kind != "tour") screen.save(file)
        println(file)
    }
}

/** Runs a race with the game driving the player's pod too, then draws it. */
private fun race(shot: Shot, r: Renderer, screen: Headless) {
    val track = Track(Course.of(shot.what)!!, "reverse" in shot); r.loadWorld(track, 1); val rng = Rng(4)
    val rivals = List(7) { i -> Racer("AI$i", Rivals.build(rng, 2, "AI$i"), Rivals.pilot(rng, "x"), ai = true, skill = 0.86 + i * 0.015, aggro = if (i % 3 > 0) 0.0 else 0.5) }
    val me = Racer("P", shot.parts(Build().with(Slot.ENGINE, "ramscoop").with(Slot.COCKPIT, "dart")), Pilot(), ai = false, local = true)
    val race = Race(track, rivals + me, RaceRules(items = "items" in shot), Rng(9)::next); val view = RaceView(r, race, ViewOptions(quality = if ("low" in shot) 0 else 1, farCamera = "far" in shot)); race.listener = io.github.lionblaze55.tetherburn.core.sim.RaceListener(view::on)
    val stop = shot["feature"]?.let { f -> (if (f == "box") track.boxes[0].s else track.features.first { it.type == Feature.valueOf(f.uppercase()) }.s) + shot.number("at", -60.0) }
    while (race.t < 200 && if (stop != null) me.s !in stop..stop + 400 else race.t < shot.number("at", 10.0)) {
        me.ai = true; me.skill = 0.95; race.think(me); me.skill = 1.0; me.ai = false; race.step(); view.update(STEP)
    }
    view.draw(screen.target, 0, 0, screen.w, screen.h)
}

/** Drives a lap and takes a picture every so often. With a pack, also measures how much of the road ahead the others and their smoke hide. */
private fun tour(shot: Shot, r: Renderer, screen: Headless, file: File) {
    val track = Track(Course.of(shot.what)!!, "reverse" in shot); r.loadWorld(track, 1); val rng = Rng(4); val pack = "pack" in shot; val n = shot.number("n", 12.0).toInt()
    val rivals = if (pack) List(7) { i -> Racer("AI$i", Rivals.build(rng, 2, "AI$i"), Rivals.pilot(rng, "x"), ai = true, skill = 0.9 + i * 0.012, aggro = if (i % 3 > 0) 0.0 else 0.5) } else emptyList()
    val me = Racer("P", Build().with(Slot.ENGINE, "ramscoop").with(Slot.COCKPIT, "dart"), Pilot(), ai = false, local = true); val race = Race(track, rivals + me, RaceRules(laps = 5, comebacks = true), Rng(9)::next)
    val view = RaceView(r, race, ViewOptions()); race.listener = io.github.lionblaze55.tetherburn.core.sim.RaceListener(view::on); val w = screen.w; val h = screen.h; val all = BufferedImage(w * 4, h * ((n + 3) / 4), BufferedImage.TYPE_INT_RGB)
    fun picture(): BufferedImage { view.draw(screen.target, 0, 0, w, h); screen.save(file); return ImageIO.read(file) }
    var k = 0; val hidden = ArrayList<Double>(); var steps = 0; val g = all.graphics
    while (race.t < 200 && k < n) {
        me.ai = true; me.skill = 0.9; race.think(me); me.skill = 1.0; me.ai = false; race.step(); view.update(STEP); steps++
        if (pack && race.t > 1 && steps % 40 == 0) {
            val full = picture(); view.alone = true; val clean = picture(); view.alone = false; var seen = 0; var lost = 0
            for (ds in 14..110 step 6) for (q in -3..3) { val s = me.s + ds; if (track.gapAt(s) != null) continue; val p = r.project(track.at(s, q / 3.4 * track.halfAt(s), 0.2)) ?: continue; val x = (p.first * w).toInt(); val y = (p.second * h).toInt(); if (x !in 0 until w || y !in 0 until h) continue
                seen++; val a = full.getRGB(x, y); val b = clean.getRGB(x, y); if ((0..2).sumOf { kotlin.math.abs((a shr it * 8 and 255) - (b shr it * 8 and 255)) } > 110) lost++ }
            if (seen > 20) hidden += lost * 100.0 / seen
        }
        if (me.s >= k * track.length / n + 5) { val i = picture(); g.drawImage(i, k % 4 * w, k / 4 * h, null); g.drawString("%s %.0f m".format(shot.what, track.wrap(me.s)), k % 4 * w + 6, k / 4 * h + 14); k++ }
    }
    ImageIO.write(all, "png", file); if (pack) println("hidden %-9s average %4.1f%%, worst tenth %4.1f%%, worst %3.0f%%".format(shot.what, hidden.average(), hidden.sorted().let { it[it.size * 9 / 10] }, hidden.max()))
}
