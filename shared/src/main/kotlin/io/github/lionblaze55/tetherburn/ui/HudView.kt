/*
 * Everything drawn over a race: place, lap, hull, Burn, the map, the words that pop up, and the touch
 * controls.
 */
package io.github.lionblaze55.tetherburn.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.lionblaze55.tetherburn.core.input.Hands
import io.github.lionblaze55.tetherburn.core.race.Control
import io.github.lionblaze55.tetherburn.core.save.Steering
import io.github.lionblaze55.tetherburn.core.sim.Power
import io.github.lionblaze55.tetherburn.core.util.ordinalEnding
import io.github.lionblaze55.tetherburn.game.HudFrame
import io.github.lionblaze55.tetherburn.game.Message
import io.github.lionblaze55.tetherburn.game.Pop
import io.github.lionblaze55.tetherburn.platform.clock
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun BoxScope.RaceScreen(app: AppModel) {
    // the latest numbers, read once for every frame shown
    var hud by remember { mutableStateOf(app.engine.hud) }; LaunchedEffect(Unit) { while (true) withFrameMillis { hud = app.engine.hud } }
    val h = hud; val flash = h.snap || h.full && (clock() * 6).toInt() % 2 == 0; val touch = app.platform.touch
    BoxWithConstraints(Modifier.fillMaxSize()) { for (p in h.pops) key(p.id) { PopView(p, maxWidth, maxHeight) } }
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        h.coach?.let { CoachView(app, it) }; if (touch) TouchControls(app, h, flash)
        TopLeft(h); MapView(h, Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 70.dp).size(if (touch) 104.dp else 126.dp)); Btn("II", Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 12.dp), Look.cream, size = 18, drop = 0.dp, sound = null) { app.pause(true) }
        if (h.clock != null) Say(h.clock, Modifier.align(Alignment.TopCenter).padding(top = 10.dp), if (h.clockHot) 26 else 21, heavy = true, colour = if (h.clockHot) Look.coral else Look.cream, outline = 5.dp, lines = 1)
        else if (h.goal != "") Say(h.goal, Modifier.align(Alignment.TopCenter).padding(top = 10.dp).fillMaxWidth(0.36f).wrapped().inked(Look.cream).padding(horizontal = 14.dp, vertical = 6.dp), 16, bold = true, colour = Look.ink, line = 1.15, align = TextAlign.Center)
        Speed(h, flash); if (!touch && h.keys) KeyHelp(h.items); if (!touch && h.items) ItemSlot(h, Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 14.dp))
        h.message?.let { key(it.id) { MessageView(it, if (h.coach != null) -0.2f else -0.56f) } }; if (h.count != "") key(h.count) { Slam(Modifier.align(BiasAlignment(0f, if (h.coach != null) -0.05f else -0.36f))) { Say(h.count, size = 120, loud = true, colour = Look.yellow, outline = 20.dp, line = 1.0) } }
    }
}

/** Only as wide as what is in it, and in the middle. */
private fun Modifier.wrapped() = layout { m, c -> val p = m.measure(c.copy(minWidth = 0)); layout(c.maxWidth, p.height) { p.place((c.maxWidth - p.width) / 2, 0) } }

@Composable
private fun BoxScope.TopLeft(h: HudFrame) = Column(Modifier.align(Alignment.TopStart).padding(start = 20.dp, top = 6.dp)) {
    val bump = remember { Animatable(1f) }; var before by remember { mutableStateOf(h.place) }
    LaunchedEffect(h.place) { val b = before; before = h.place; if (b != null && h.place != null && h.place < b) { bump.animateTo(1.3f, tween(140)); bump.animateTo(1f, tween(210)) } }
    if (h.place != null) Row(Modifier.graphicsLayer { rotationZ = -4f; scaleX = bump.value; scaleY = bump.value; transformOrigin = TransformOrigin(0f, 0.5f) }) {
        Say("${h.place}", Modifier.alignByBaseline(), 54, loud = true, colour = Look.yellow, outline = 10.dp, line = 1.0, lines = 1); Say(ordinalEnding(h.place), Modifier.alignByBaseline(), 24, loud = true, colour = Look.yellow, outline = 8.dp, lines = 1); Say("of ${h.racers}", Modifier.alignByBaseline().padding(start = 6.dp), 19, heavy = true, outline = 5.dp, lines = 1)
    }
    if (h.lap != "") Say(h.lap, Modifier.padding(top = 2.dp), 20, heavy = true, outline = 5.dp, lines = 1); if (h.time != "") Say(h.time, size = 18, bold = true, outline = 5.dp, lines = 1)
    if (h.teams.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { h.teams.forEachIndexed { i, (t, n) -> Say("${t.label} $n", Modifier.alignByBaseline(), if (i == 0) 21 else 17, heavy = true, colour = rgb(t.colour), outline = 5.dp, lines = 1) } }
    val low = h.hull < 0.35f
    Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
        Say("Hull", size = 16, heavy = true, colour = if (low) Look.coral else Look.cream, outline = 5.dp, lines = 1); Canvas(Modifier.width(112.dp).height(13.dp)) { val w = 3.dp.toPx(); drawRoundRect(Look.ink, cornerRadius = CornerRadius(5.dp.toPx())); drawRect(if (low) Look.coral else Look.cream, Offset(w, w), Size((size.width - 2 * w) * h.hull, size.height - 2 * w)) }
    }
}

@Composable
private fun MapView(h: HudFrame, modifier: Modifier) {
    val map = h.map ?: return
    Canvas(modifier) {
        val k = size.minDimension; val u = k / 280
        fun at(p: Pair<Float, Float>) = Offset(p.first * k, p.second * k)
        val line = Path().apply { map.line.forEachIndexed { i, p -> if (i == 0) moveTo(p.first * k, p.second * k) else lineTo(p.first * k, p.second * k) }; close() }
        drawPath(line, Look.ink, style = Stroke(20 * u, join = StrokeJoin.Round)); drawPath(line, Look.cream, style = Stroke(9 * u, join = StrokeJoin.Round))
        fun dot(p: Pair<Float, Float>, r: Float, c: Color, edge: Color, w: Float) { drawCircle(edge, (r + w / 2) * u, at(p)); drawCircle(c, (r - w / 2) * u, at(p)) }
        for (d in h.dots) if (d.person) dot(d.at, 11f, rgb(d.colour), Color.White, 4f) else dot(d.at, 9f, rgb(d.colour), Look.ink, 2f); h.me?.let { dot(it, 14f, Look.yellow, Look.ink, 3f) }
    }
}

/** Speed and the Burn bar. */
@Composable
private fun BoxScope.Speed(h: HudFrame, flash: Boolean) = Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).share(0.34f, 340.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Row { Say("${h.speed}", Modifier.alignByBaseline(), 34, loud = true, outline = 8.dp, line = 1.0, lines = 1); Say("km/h", Modifier.alignByBaseline().padding(start = 5.dp), 16, heavy = true, outline = 4.dp, lines = 1) }
    Box(Modifier.padding(top = 2.dp).fillMaxWidth(), Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().height(26.dp)) { withTransform({ transform(androidx.compose.ui.graphics.Matrix().apply { this[1, 0] = -0.25f; this[3, 0] = size.height * 0.125f }) }) {
            val w = 4.dp.toPx(); drawRoundRect(Look.ink, cornerRadius = CornerRadius(9.dp.toPx())); val full = Size((size.width - 2 * w) * h.burn, size.height - 2 * w); val (top, under) = if (h.snap) Color.White to Look.pink else if (h.tetherburn) Color.White to Look.yellow else if (flash) Color(0xFFFFF0B0) to Color(0xFFFFC68A) else Look.yellow to Look.orange
            drawRect(under, Offset(w, w), full); drawRect(top, Offset(w, w), full.copy(height = full.height * 0.55f))
        } }
        Say(if (h.snap) "Snap it now!" else if (h.tetherburn) "Tetherburn!" else if (h.full && Control.BOOST in h.controls) "Full. Boost for a Tetherburn" else "Burn", size = 16, heavy = true, colour = if (h.full) Look.yellow else Look.cream, outline = 5.dp, lines = 1)
    }
}

@Composable
private fun BoxScope.KeyHelp(items: Boolean) = Column(Modifier.align(Alignment.BottomStart).padding(start = 18.dp, bottom = 14.dp)) {
    for ((key, what) in listOf("A, D" to "steer", "Shift" to "drift, brake", "Space" to "boost") + (if (items) listOf("E" to "use item") else emptyList()) + ("Esc" to "pause")) Row { Say(key, Modifier.width(58.dp), 16, heavy = true, colour = Look.yellow, outline = 4.dp, lines = 1); Say(what, size = 16, bold = true, outline = 4.dp, lines = 1) }
}

/** The item in hand, dimmed when using it now would do nothing. */
@Composable
private fun ItemSlot(h: HudFrame, modifier: Modifier) = Column(modifier.graphicsLayer { alpha = if (h.itemReady) 1f else 0.6f }, horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.size(74.dp).drawBehind { drawCircle(Look.ink); drawCircle(if (h.item == null) SIDE else Look.yellow, size.minDimension / 2 - 4.dp.toPx()) }, Alignment.Center) { h.item?.let { ItemIcon(it, Modifier.size(46.dp)) } }
    Say(h.item?.label ?: "No item", Modifier.padding(top = 2.dp), 16, heavy = true, outline = 5.dp, lines = 1)
}

@Composable
private fun ItemIcon(p: Power, modifier: Modifier) = Canvas(modifier) {
    val k = size.minDimension
    fun shape(c: Color, vararg xy: Float) { val path = Path().apply { for (i in xy.indices step 2) if (i == 0) moveTo(xy[0] * k, xy[1] * k) else lineTo(xy[i] * k, xy[i + 1] * k); close() }; drawPath(path, Look.ink, style = Stroke(k * 0.14f, join = StrokeJoin.Round)); drawPath(path, c) }
    fun line(x: Float, y: Float, x2: Float, y2: Float, w: Float, c: Color) = drawLine(c, Offset(x * k, y * k), Offset(x2 * k, y2 * k), w * k, androidx.compose.ui.graphics.StrokeCap.Round)
    when (p) {
        Power.CELL -> shape(Look.orange, 0.5f, 0.06f, 0.8f, 0.5f, 0.5f, 0.94f, 0.2f, 0.5f)
        Power.OVERCHARGE -> shape(Look.pink, 0.6f, 0.04f, 0.18f, 0.56f, 0.46f, 0.56f, 0.38f, 0.96f, 0.82f, 0.42f, 0.54f, 0.42f)
        Power.PATCH -> shape(Look.good, 0.36f, 0.08f, 0.64f, 0.08f, 0.64f, 0.36f, 0.92f, 0.36f, 0.92f, 0.64f, 0.64f, 0.64f, 0.64f, 0.92f, 0.36f, 0.92f, 0.36f, 0.64f, 0.08f, 0.64f, 0.08f, 0.36f, 0.36f, 0.36f)
        Power.MINE -> { for (i in 0 until 4) { val a = i * Math.PI / 4; val x = (Math.cos(a) * 0.44).toFloat(); val y = (Math.sin(a) * 0.44).toFloat(); line(0.5f - x, 0.5f - y, 0.5f + x, 0.5f + y, 0.1f, Look.ink) }; drawCircle(Look.ink, k * 0.32f); drawCircle(Look.coral, k * 0.15f) }
        Power.HARPOON -> { line(0.1f, 0.9f, 0.62f, 0.38f, 0.15f, Look.ink); line(0.1f, 0.9f, 0.62f, 0.38f, 0.05f, Look.cream); shape(Look.teal, 0.94f, 0.06f, 0.82f, 0.62f, 0.62f, 0.38f, 0.38f, 0.18f) }
        Power.SEEKER -> { shape(Look.coral, 0.5f, 0.04f, 0.62f, 0.34f, 0.96f, 0.84f, 0.5f, 0.68f, 0.04f, 0.84f, 0.38f, 0.34f); drawCircle(Look.ink, k * 0.17f); drawCircle(Look.cream, k * 0.08f) }
        Power.PULSE -> for ((r, c) in listOf(0.46f to Look.ink, 0.42f to Look.teal, 0.31f to Look.ink, 0.27f to Look.cream, 0.15f to Look.ink, 0.11f to Look.teal)) drawCircle(c, k * r)
    }
}

// --- words ---

private val overshoot = CubicBezierEasing(0.2f, 1.6f, 0.4f, 1f)

/** Slams its content onto the screen. */
@Composable
private fun Slam(modifier: Modifier, content: @Composable () -> Unit) { val t = remember { Animatable(0f) }; LaunchedEffect(Unit) { t.animateTo(1f, tween(320, easing = overshoot)) }; Box(modifier.graphicsLayer { val k = t.value; scaleX = 2.1f - 1.1f * k; scaleY = scaleX; rotationZ = -6f * (1 - k); alpha = k.coerceIn(0f, 1f) }) { content() } }

@Composable
private fun BoxScope.MessageView(m: Message, high: Float) {
    val at = Modifier.align(BiasAlignment(0f, high))
    if (m.big) Slam(at) { Say(m.text, size = 54, loud = true, colour = Look.yellow, outline = 14.dp, line = 1.0, align = TextAlign.Center) } else Box(at.share(0.76f, 620.dp), Alignment.Center) { Say(m.text, size = 27, heavy = true, outline = 7.dp, line = 1.1, align = TextAlign.Center) }
}

/** Pops up, floats away and fades. */
@Composable
private fun PopView(p: Pop, w: Dp, h: Dp) {
    var t by remember { mutableStateOf(0f) }; LaunchedEffect(Unit) { while (t < 1) withFrameMillis { t = ((clock() - p.born) / 0.85).toFloat().coerceIn(0f, 1f) } }
    fun part(a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
    fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k
    Box(Modifier.layout { m, _ -> val c = m.measure(androidx.compose.ui.unit.Constraints()); layout(0, 0) { c.place((w.toPx() * p.x - c.width / 2).roundToInt(), (h.toPx() * p.y - c.height / 2).roundToInt()) } }.graphicsLayer {
        val size = if (t < 0.14f) mix(0.4f, 1.18f, part(0f, 0.14f)) else mix(1.18f, 1f, part(0.14f, 0.24f)); scaleX = size; scaleY = size; alpha = if (t < 0.14f) part(0f, 0.14f) else 1 - part(0.7f, 1f); translationY = -this.size.height * (if (t < 0.24f) 0.16f * part(0f, 0.24f) else mix(0.16f, 1f, part(0.24f, 1f))); if (p.loud) rotationZ = -9f
    }) { Say(p.text, size = if (p.loud) 44 else 25, heavy = true, loud = p.loud, colour = rgb(p.colour), outline = if (p.loud) 11.dp else 6.dp, lines = 1) }
}

// --- touch controls ---

@Composable
private fun BoxScope.TouchControls(app: AppModel, h: HudFrame, flash: Boolean) {
    val s = app.settings; val hands = app.hands.touch; val left = !s.leftHanded; val steerSide = if (left) Alignment.BottomStart else Alignment.BottomEnd; val pressSide = if (left) Alignment.BottomEnd else Alignment.BottomStart
    val coach = h.coach; fun lit(c: Control) = coach != null && coach.stopped && c in coach.controls
    fun ghost(c: Control) = if (lit(c) || coach?.showing == true) true else null
    when (s.steering) {
        Steering.STICK -> SteerPad(hands, ghost(Control.STEER)?.let { if (coach!!.showing) coach.steer else sin(clock() * 3).toFloat() * 0.9f }, Modifier.align(steerSide).padding(top = 120.dp).fillMaxWidth(0.48f).fillMaxHeight(), left)
        Steering.SIDES -> Row(Modifier.align(steerSide).padding(14.dp), Arrangement.spacedBy(14.dp)) { var l by remember { mutableStateOf(false) }; var r by remember { mutableStateOf(false) }; fun set() { hands.steer = (if (r) 1.0 else 0.0) - (if (l) 1.0 else 0.0) }; Hold(app, "‹", 104.dp, SIDE, 52, lit = lit(Control.STEER), down = coach?.showing == true && coach.steer < -0.3f) { l = it; set() }; Hold(app, "›", 104.dp, SIDE, 52, lit = lit(Control.STEER), down = coach?.showing == true && coach.steer > 0.3f) { r = it; set() } }
        Steering.TILT -> {}
    }
    Box(Modifier.align(pressSide).padding(horizontal = 16.dp, vertical = 14.dp)) {
        val boost = @Composable { Hold(app, if (h.tetherburn) "Snap" else if (h.full) "Tetherburn" else "Boost", 128.dp, Color(0x9E25173F), if (h.full) 18 else 22, ring = h.burn, middle = if (flash) Color(0xFFFFF0B0) else if (h.full) Look.yellow else CREAMY, lit = lit(Control.BOOST), down = coach?.showing == true && coach.boost) { hands.boost = it } }
        val drift = @Composable { Hold(app, if (h.trick) "Trick" else "Drift", 98.dp, listOf(Color(0xDB2FD6C8), Look.teal, Look.orange, Look.pink)[h.tier], 22, lit = lit(Control.DRIFT), down = coach?.showing == true && coach.drift) { hands.drift = it } }
        Column(horizontalAlignment = if (left) Alignment.End else Alignment.Start, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (h.items) ItemSlot(h, Modifier.halo(lit(Control.ITEM)).pointerInput(Unit) { follow({ app.hands.useItem(); if (app.settings.vibration) app.platform.buzz(8) }) {} })
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Bottom) { val both = Control.BOOST in h.controls; if (left) { drift(); if (both) boost() } else { if (both) boost(); drift() } }
        }
    }
}

private val SIDE = Color(0xCCFFF3DC); private val CREAMY = Color(0xE6FFF3DC)

/** Follows one finger from when it lands to when it lifts. */
private suspend fun PointerInputScope.follow(onDown: (Offset) -> Unit, onMove: (Offset) -> Unit = {}, onUp: () -> Unit) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false); down.consume(); onDown(down.position)
    try { while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; if (!c.pressed) break; c.consume(); onMove(c.position) } } finally { onUp() }
}

/** Rings spreading out from something round, to say: press this now. */
private fun Modifier.halo(on: Boolean) = if (!on) this else drawBehind { val t = (clock() * 1.1 % 1).toFloat(); val r = size.minDimension / 2; for (k in listOf(t, (t + 0.5f) % 1)) drawCircle(Look.yellow.copy(alpha = 1 - k), r + k * 30.dp.toPx(), style = Stroke(7.dp.toPx())) }

/** A round button to hold down. [ring] fills its rim, 0 to 1, round a disc of [middle]. [lit] asks for it to be pressed, and [down] shows it held by someone else. */
@Composable
private fun Hold(app: AppModel, text: String, across: Dp, fill: Color, size: Int, ring: Float? = null, middle: Color = CREAMY, lit: Boolean = false, down: Boolean = false, onHold: (Boolean) -> Unit) {
    var held by remember { mutableStateOf(false) }; val k = if (held || down) 0.88f else 1f
    Box(Modifier.size(across).pointerInput(Unit) { follow({ held = true; onHold(true); if (app.settings.vibration) app.platform.buzz(8) }) { held = false; onHold(false) } }.graphicsLayer { scaleX = k; scaleY = k }.halo(lit).drawBehind {
        val w = 4.dp.toPx(); val r = this.size.minDimension / 2; drawCircle(if (down) Look.yellow else Look.ink, r - w / 2, style = Stroke(if (down) 2 * w else w)); drawCircle(fill, r - w); if (ring == null) return@drawBehind
        drawArc(Look.yellow, -90f, ring * 360, true, Offset(w, w), Size(2 * (r - w), 2 * (r - w))); val i = r - 13.dp.toPx(); drawCircle(Look.ink, i); drawCircle(middle, i - w)
    }, Alignment.Center) { Say(text, Modifier.padding(bottom = if (size > 40) 12.dp else 0.dp), size, heavy = true, colour = Look.ink, line = 1.0) }
}

/** Drag anywhere to steer: where the thumb lands is the middle, and it follows a thumb that goes too far. [ghost] shows a thumb doing it, that far over. */
@Composable
private fun SteerPad(hands: Hands.Device, ghost: Float?, modifier: Modifier, left: Boolean) {
    var base by remember { mutableStateOf<Offset?>(null) }; var knob by remember { mutableStateOf(0f) }; var used by remember { mutableStateOf(false) }
    Box(modifier.pointerInput(Unit) {
        val reach = 58.dp.toPx()
        follow({ base = it; knob = 0f; used = true; hands.steer = 0.0 }, { p ->
            val b = base ?: p; var dx = p.x - b.x; if (abs(dx) > reach) { val over = dx - (if (dx > 0) reach else -reach); base = b.copy(x = b.x + over); dx -= over }; knob = dx; val v = (dx / reach).toDouble(); hands.steer = if (abs(v) < 0.05) 0.0 else v
        }) { base = null; hands.steer = 0.0 }
    }) {
        val spot = base; if (spot != null || ghost != null) Canvas(Modifier.fillMaxSize()) {
            val b = spot ?: Offset(size.width * (if (left) 0.36f else 0.64f), size.height * 0.56f); val knob = if (spot != null) knob else ghost!! * 58.dp.toPx()
            val w = 4.dp.toPx(); val s = Size(150.dp.toPx(), 62.dp.toPx()); val at = Offset(b.x - s.width / 2, b.y - s.height / 2); drawRoundRect(Color(0x6BFFF3DC), at, s, CornerRadius(s.height / 2)); drawRoundRect(Look.ink, at, s, CornerRadius(s.height / 2), style = Stroke(w))
            val c = Offset(b.x + knob * 0.72f, b.y); drawCircle(Look.ink, 26.dp.toPx(), c); drawCircle(if (spot == null) Look.yellow else Look.cream, 22.dp.toPx(), c)
        }
        if (!used && ghost == null) Say("Drag here to steer", Modifier.align(if (left) Alignment.BottomStart else Alignment.BottomEnd).padding(horizontal = 26.dp, vertical = 52.dp).inked(Look.cream).padding(horizontal = 15.dp, vertical = 6.dp), 18, heavy = true, colour = Look.ink)
    }
}
