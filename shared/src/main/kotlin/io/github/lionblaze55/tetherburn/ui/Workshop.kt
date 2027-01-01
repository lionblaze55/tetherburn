/*
 * The workshop: buying and fitting parts, tuning, shaping and painting a pod.
 */
package io.github.lionblaze55.tetherburn.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import io.github.lionblaze55.tetherburn.core.audio.Effect
import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.DIAL_SPEED
import io.github.lionblaze55.tetherburn.core.data.Liveries
import io.github.lionblaze55.tetherburn.core.data.Look as Style
import io.github.lionblaze55.tetherburn.core.data.Paint
import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.data.Stat
import io.github.lionblaze55.tetherburn.core.data.Stats
import io.github.lionblaze55.tetherburn.core.data.TUNING
import io.github.lionblaze55.tetherburn.core.race.grouped
import io.github.lionblaze55.tetherburn.core.save.Profile
import io.github.lionblaze55.tetherburn.core.save.ShareCode
import io.github.lionblaze55.tetherburn.core.util.Colour
import io.github.lionblaze55.tetherburn.core.util.roundInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import io.github.lionblaze55.tetherburn.core.data.Dial as Setting

private enum class Tab(val label: String) { PARTS("Parts"), TUNE("Tune"), BODY("Body"), SHAPE("Shape"), PAINT("Paint"), EFFECTS("Effects"), BUILDS("Builds") }

/** The sliders that shape the pod, and what each one trades. */
private val SHAPE = listOf(
    Triple(Setting.ENGINE_SIZE, "Engine size", "Bigger pulls and rams harder, but adds weight"), Triple(Setting.ENGINE_LENGTH, "Engine length", "Longer gains top speed and loses turning"), Triple(Setting.SPACING, "Engine stance", "Wider grips better and turns slower"),
    Triple(Setting.TETHER, "Tether length", "Shorter turns faster. Longer swings wide and holds bends better"), Triple(Setting.COCKPIT_SIZE, "Cockpit size", "Bigger adds armor and weight"), Triple(Setting.RIDE, "Ride height", "Higher is slightly faster but loses grip"), Triple(Setting.FINS, "Fin size", "Bigger grips better but drags"),
)

private fun percent(v: Double) = "${roundInt(v * 100)}%"
private fun signed(n: Int) = if (n > 0) "+$n" else "$n"

@Composable
fun BoxScope.WorkshopScreen(app: AppModel) {
    val p = app.profile; val b = p.build; var tab by remember { mutableStateOf(Tab.PARTS) }; var slot by remember { mutableStateOf(Slot.ENGINE) }
    Ratings(p, app.preview)
    Sheet("Workshop", { app.back() }, credits(p.credits), tabs = { Tabs(tab) { tab = it; app.preview = null } }, footer = if (tab == Tab.PARTS && (app.preview != null || p.level(slot, b[slot]) < 2)) ({ PartAction(app, p, slot, Modifier.weight(1f)) }) else null) {
        when (tab) { Tab.PARTS -> Parts(app, p, slot) { slot = it; app.preview = null }; Tab.TUNE -> Tune(app, b); Tab.BODY -> Body(app, b); Tab.SHAPE -> Shape(app, b); Tab.PAINT -> Paints(app, b); Tab.EFFECTS -> Effects(app, b); Tab.BUILDS -> Builds(app, p) }
    }
}

@Composable
private fun Tabs(now: Tab, onPick: (Tab) -> Unit) = Row(Modifier.fillMaxWidth().background(Look.ink).horizontalScroll(rememberScrollState()).padding(start = 8.dp, end = 6.dp, top = 5.dp), Arrangement.spacedBy(2.dp)) {
    val play = LocalPlay.current
    for (t in Tab.entries) { val src = remember { MutableInteractionSource() }; val on = t == now; Say(t.label, Modifier.then(if (on) Modifier.background(Look.panel, RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp)) else Modifier).focusOutline(src).clickable(src, null) { play(Effect.TICK); onPick(t) }.padding(horizontal = 8.dp, vertical = 9.dp), 17, bold = true, colour = if (on) Look.cream else Look.muted) }
}

/** The pod's name and its stats, with what [preview] would change. */
@Composable
private fun BoxScope.Ratings(p: Profile, preview: Pair<Slot, String>?) = Column(Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(0.46f).windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp), Arrangement.SpaceBetween) {
    val b = p.build; val now = Stats.of(b, p.pilot, p.upkeep()); val next = preview?.let { Stats.of(b.with(it.first, it.second), p.pilot, p.upkeep()) } ?: now
    Column { Say(b.name, size = 24, loud = true, outline = 6.dp, lines = 1); Say("${b.part(Slot.FRAME).name}. ${next.kg} kg. Top speed ${roundInt(next.top * DIAL_SPEED)} km/h", size = 16, bold = true, outline = 4.dp, lines = 1) }
    var drag by remember { mutableStateOf(true) }; LaunchedEffect(Unit) { delay(3500); drag = false }
    if (drag) Say("Drag to spin", Modifier.align(Alignment.CenterHorizontally).inked(Look.cream, 8.dp, 2.5.dp).padding(horizontal = 12.dp, vertical = 5.dp), 15, bold = true, colour = Look.ink)
    Box(Modifier.fillMaxWidth().inked(Look.panel, 12.dp).padding(start = 14.dp, end = 14.dp, top = 9.dp, bottom = 5.dp)) { Grid(3, Stat.entries, 13.dp) { k ->
        val v = roundInt(now[k]); val w = roundInt(next[k]); val d = w - v; val tint = if (d > 0) Look.good else if (d < 0) Look.bad else Look.cream
        Column(Modifier.padding(bottom = 4.dp)) {
            Row { Say(k.label, Modifier.weight(1f), 14, bold = true, line = 1.1, lines = 1); Say(if (d == 0) "$w" else "$w (${signed(d)})", size = 14, heavy = true, colour = tint, line = 1.1, lines = 1) }
            Box(Modifier.padding(top = 2.dp).fillMaxWidth().height(8.dp).drawBehind {
                val r = CornerRadius(4.dp.toPx()); val low = size.width * min(v, w) / 100; drawRoundRect(Look.ink, cornerRadius = r); drawRoundRect(Look.yellow, size = Size(low, size.height), cornerRadius = r); if (d != 0) drawRect(if (d > 0) Look.teal else Look.coral, Offset(low, 0f), Size(size.width * abs(d) / 100, size.height))
            })
        }
    } }
}

// --- parts ---

private fun spend(app: AppModel, p: Profile, f: () -> Unit) { f(); app.preview = null; app.play(Effect.BUY); app.build(p.build) }

/** Buys the part being tried, or upgrades the one that is fitted. */
@Composable
private fun PartAction(app: AppModel, p: Profile, slot: Slot, modifier: Modifier) {
    val fitted = p.build.part(slot); val trying = app.preview?.takeIf { it.first == slot }?.let { slot.part(it.second) }
    if (trying != null) { val short = trying.price - p.credits; HotBtn(if (short <= 0) "Buy and fit ${trying.name} for ${credits(trying.price)}" else "Need ${grouped(short)} more cr for ${trying.name}", modifier, short <= 0, null) { spend(app, p) { p.buy(slot, trying) } } }
    else { val next = p.level(slot, fitted.id) + 1; if (next > 2) return; val cost = Profile.upgradeCost(fitted, next); Btn("Upgrade to ${Profile.LEVELS[next]} for ${credits(cost)}", modifier, Look.yellow, p.credits >= cost, 19, note = "${fitted.name}. Adds 12% to its bonuses", sound = null) { spend(app, p) { p.upgrade(slot, fitted) } } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Parts(app: AppModel, p: Profile, slot: Slot, onSlot: (Slot) -> Unit) {
    val b = p.build; val fitted = b.part(slot); val trying = app.preview?.takeIf { it.first == slot }?.let { slot.part(it.second) }
    fun spend(f: () -> Unit) = spend(app, p, f)
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 9.dp), Arrangement.spacedBy(7.dp)) { for (s in Slot.entries) { val c = p.condition(s, b[s]); Chip(s.label, s == slot, note = b.part(s).name + if (c < 60) " ${roundInt(c)}%" else "", noteColour = if (c < 60 && s != slot) Look.bad else null) { onSlot(s) } } }
    if (trying == null) {
        val service = p.serviceCost(slot, fitted.id); val all = Slot.entries.sumOf { p.serviceCost(it, b[it]) }
        if (all > 0) Buttons {
            if (service > 0) Btn("Service this for ${credits(service)}", Modifier.weight(1f), Look.teal, p.credits >= service, sound = null) { spend { p.service(slot, fitted.id) } }
            Btn("Service all for ${credits(all)}", Modifier.weight(1f), enabled = p.credits >= all, sound = null) { spend { for (s in Slot.entries) p.service(s, b[s]) } }
        }
    }
    val now = Stats.of(b, p.pilot, p.upkeep())
    for (part in slot.parts) {
        val own = part.id in p.owned.getValue(slot); val on = b[slot] == part.id; val level = p.level(slot, part.id); val condition = p.condition(slot, part.id)
        Item({ if (own) { app.preview = null; app.build(b.with(slot, part.id)) } else app.preview = if (trying === part) null else slot to part.id }, on, border = if (trying === part) Look.teal else null) {
            Row { Say(part.name + if (level > 0) " ${Profile.LEVELS[level]}" else "", Modifier.weight(1f), 18, heavy = true); Say(if (own) (if (on) "Fitted" else "Owned") + (if (condition < 100) ", ${roundInt(condition)}%" else "") else credits(part.price), size = 16, heavy = !own, colour = if (own) Look.muted else Look.yellow) }
            if (on || trying === part) Say(part.about, size = 15, colour = Look.muted, line = 1.25)
            if (own && condition < 100) { Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(6.dp).drawBehind { val r = CornerRadius(3.dp.toPx()); drawRoundRect(Look.ink, cornerRadius = r); drawRoundRect(if (condition < 35) Look.coral else if (condition < 65) Look.yellow else Look.teal, size = Size(size.width * (condition / 100).toFloat(), size.height), cornerRadius = r) }) }
            if (!on) { val s = Stats.of(b.with(slot, part.id), p.pilot, p.upkeep()); val kg = s.kg - now.kg; FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (k in Stat.entries) { val d = roundInt(s[k]) - roundInt(now[k]); if (d != 0) Say("${signed(d)} ${k.short}", size = 15, bold = true, colour = if (d > 0) Look.good else Look.bad) }; if (kg != 0) Say("${signed(kg)} kg", size = 15, bold = true, colour = Look.muted)
            } }
        }
    }
    Blurb(slot.blurb)
}

// --- the free tabs ---

@Composable
private fun Slide(app: AppModel, b: Build, d: Setting, name: String, step: Double = 0.01, words: (Double) -> String = ::percent, onUse: () -> Unit = {}) = Dial(name, b[d], d.lo, d.hi, words(b[d]), step = step) { onUse(); app.build(app.profile.build.with(d, it)) }
@Composable
private fun Options(app: AppModel, b: Build, l: Style) = Pick(b[l], l.options.toList()) { app.build(b.with(l, it)) }
/** The name of what [b] has for [l]. */
private fun chosen(b: Build, l: Style) = l.options.toList().first { it.first == b[l] }.second
@Composable
private fun OptionsFold(app: AppModel, b: Build, folds: Folds, l: Style, more: @Composable () -> Unit = {}) = Fold(folds, l.label, chosen(b, l)) { Options(app, b, l); more() }

@Composable
private fun Tune(app: AppModel, b: Build) {
    var about by remember { mutableStateOf("Every slider trades one strength for another. The middle is neutral.") }; Blurb(about)
    for (t in TUNING) Slide(app, b, t.dial, t.label, 0.05, { roundInt(it * 100).let { n -> if (n == 0) "Neutral" else signed(n) } }) { about = t.about }
    Buttons { Btn("Reset tuning") { app.build(TUNING.fold(b) { x, t -> x.with(t.dial, 0.0) }) } }
}

@Composable
private fun Shape(app: AppModel, b: Build) {
    var about by remember { mutableStateOf("Every slider changes how the pod looks and drives.") }; Blurb(about)
    for ((d, name, note) in SHAPE) Slide(app, b, d, name) { about = note }
    Buttons { Btn("Reset shape") { app.build(SHAPE.fold(b) { x, (d) -> x.with(d, 1.0) }) }; Btn("Random shape") { app.build(SHAPE.fold(b) { x, (d) -> x.with(d, d.lo + Math.random() * (d.hi - d.lo)) }) } }
}

@Composable
private fun Body(app: AppModel, b: Build) {
    val folds = rememberFolds(); for (l in listOf(Style.NOSE, Style.GREEBLE, Style.SPOILER)) OptionsFold(app, b, folds, l)
    Fold(folds, "Race number", "${b.number}") { Dial("Number", b.number.toDouble(), 0.0, 99.0, "${b.number}", step = 1.0) { app.build(app.profile.build.copy(number = roundInt(it))) }; Options(app, b, Style.FONT) }
    OptionsFold(app, b, folds, Style.DECAL) { Slide(app, b, Setting.DECAL_PLACE, "Position", 0.05, { "%.1f".format(java.util.Locale.US, it) }); Slide(app, b, Setting.DECAL_SIZE, "Size") }
    Blurb("All free. Most have a tiny effect on your stats.")
}

/** Picks which of [paints] to change, and its colour. */
@Composable
private fun Colours(app: AppModel, b: Build, paints: List<Paint>) {
    var chosen by remember { mutableStateOf(paints[0]) }; val k = chosen.takeIf { it in paints } ?: paints[0]; val c = b[k]
    Chips { for (x in paints) Chip(x.label, x == k, edge = rgb(b[x])) { chosen = x } }
    // the sliders remember where they were: black and white have no hue of their own
    var mix by remember(k) { mutableStateOf(Colour.toHsl(c)) }; if (Colour.fromHsl(mix.first, mix.second, mix.third) != c) mix = Colour.toHsl(c)
    fun set(m: Triple<Double, Double, Double>) { mix = m; app.build(app.profile.build.with(k, Colour.fromHsl(m.first, m.second, m.third))) }
    Swatches(Liveries.SWATCHES, c) { app.build(b.with(k, it)) }
    Dial("Hue", mix.first, 0.0, 360.0, step = 1.0, rainbow = true) { set(mix.copy(first = it)) }; Dial("Richness", mix.second, 0.0, 1.0) { set(mix.copy(second = it)) }; Dial("Brightness", mix.third, 0.0, 1.0) { set(mix.copy(third = it)) }
}

@Composable
private fun Paints(app: AppModel, b: Build) {
    val folds = rememberFolds(); val play = LocalPlay.current; val paints = listOf(Paint.MAIN, Paint.SECOND, Paint.TRIM, Paint.CANOPY, Paint.HELMET) + if (b.splitPaint) listOf(Paint.COCKPIT, Paint.COCKPIT_SECOND) else emptyList()
    Fold(folds, "Ready-made schemes") { Chips { for (l in Liveries.ALL) Chip(l.name, false, edge = rgb(l.paints.getValue(Paint.MAIN))) { app.build(b.with(l)) }; Chip("Surprise me", false) { play(Effect.OK); app.build(Liveries.surprise(b)) } } }
    Fold(folds, "Colours", colours = paints.map { b[it] }) { Colours(app, b, paints) }
    OptionsFold(app, b, folds, Style.PATTERN) { Slide(app, b, Setting.PATTERN_SIZE, "Size"); Slide(app, b, Setting.PATTERN_ANGLE, "Angle", 1.0, { "${roundInt(it)}°" }) }
    if (b.splitPaint) FoldPick(folds, "Cockpit pattern", b.cockpitPattern, Style.PATTERN.options.toList()) { app.build(b.copy(cockpitPattern = it)) }
    OptionsFold(app, b, folds, Style.FINISH) { Slide(app, b, Setting.WEAR, "Scratches"); Slide(app, b, Setting.GRIME, "Grime") }
    Switch("Cockpit paint", b.splitPaint, "Its own scheme", "Same as engines") { app.build(b.copy(splitPaint = it)) }
}

@Composable
private fun Effects(app: AppModel, b: Build) {
    fun rev(x: Build = app.profile.build) = app.scope.launch {
        val synth = app.sound.synth; synth.startEngine(x); var t = 0.0; while (t < 1.3) { t += 0.05; synth.engine((if (t < 0.7) t / 0.7 else max(0.0, 1 - (t - 0.7) / 0.6)) * 0.95, false, false, false); delay(50) }; if (app.phase == Phase.MENU) synth.stopEngine()
    }
    val folds = rememberFolds(); val glows = listOf(Paint.GLOW, Paint.FLAME, Paint.TETHER, Paint.TRAIL, Paint.UNDERGLOW, Paint.DECAL)
    OptionsFold(app, b, folds, Style.FLAME) { Slide(app, b, Setting.FLAME_LENGTH, "Length") }; OptionsFold(app, b, folds, Style.TRAIL) { Blurb("Trails show up once you are moving in a race.") }
    Fold(folds, "Glow colours", colours = glows.map { b[it] }) { Colours(app, b, glows) }; Switch("Underglow", b.underglow) { app.build(b.copy(underglow = it)) }
    Fold(folds, Style.VOICE.label, chosen(b, Style.VOICE)) { Pick(b[Style.VOICE], Style.VOICE.options.toList()) { val n = b.with(Style.VOICE, it); app.build(n); rev(n) }; Slide(app, b, Setting.PITCH, "Pitch"); Buttons { Btn("Rev the engine", sound = null) { rev() } } }
}

// --- saved pods ---

@Composable
private fun Builds(app: AppModel, p: Profile) {
    val b = p.build; var code by remember { mutableStateOf("") }; val mine = ShareCode.of(b)
    val folds = rememberFolds()
    Fold(folds, "Saved pods", "${p.builds.size} of ${Profile.MOST_BUILDS}") {
        p.builds.forEachIndexed { i, x -> Item({ p.active = i; app.build(x) }, i == p.active) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { TwoTone(x[Paint.MAIN], x[Paint.SECOND]); Column { Say(x.name, size = 18, heavy = true); Say("${x.part(Slot.FRAME).name}. ${if (i == p.active) "In use" else "Tap to use"}", size = 14.5, colour = Look.muted) } } } }
        Buttons {
            Btn("Copy this pod to a new slot", Modifier.weight(1f), enabled = p.builds.size < Profile.MOST_BUILDS, sound = Effect.OK) { p.builds += b.copy(name = "${b.name} copy".take(20)); p.active = p.builds.size - 1; app.build(p.build) }
            SureBtn("Delete this pod", "Tap again to delete", Modifier.weight(1f), p.builds.size > 1) { p.builds.removeAt(p.active); p.active = 0; app.build(p.build) }
        }
    }
    Fold(folds, "Name", b.name) { Field(b.name, "Pod", Modifier.padding(bottom = 7.dp), 20) { app.build(app.profile.build.copy(name = it)) } }
    Fold(folds, "Share this look") { Blurb("Send this code to a friend. It copies paint, shape, decals and bolt-ons, but never parts."); Field(mine, "", Modifier.padding(bottom = 6.dp), size = 13, lines = 3, readOnly = true); Buttons { Btn("Copy code") { app.platform.clipboard = mine; app.say("Copied") } } }
    Fold(folds, "Use a friend's look") {
        Field(code, "Paste a code here", Modifier.padding(bottom = 6.dp), size = 13, lines = 2) { code = it }
        Buttons { Btn("Paste") { code = app.platform.clipboard.orEmpty() }; Btn("Apply code", enabled = code != "", sound = null) { val n = ShareCode.apply(code, b); if (n == null) { app.play(Effect.NO); app.say("That code is not valid. Check it was pasted in full.") } else { app.play(Effect.OK); app.build(n); app.say("Look applied") } } }
    }
}
