/*
 * The pieces every screen is made of: sheets, buttons, chips, sliders, swatches and text boxes.
 */
package io.github.lionblaze55.tetherburn.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.tetherburn.core.audio.Effect
import kotlin.math.roundToInt

// --- layout ---

/** This much of the width there is, up to [most]. */
fun Modifier.share(part: Float, most: Dp) = layout { m, c -> val w = (c.maxWidth * part).toInt().coerceAtMost(most.roundToPx()); val p = m.measure(c.copy(minWidth = w, maxWidth = w)); layout(w, p.height) { p.place(0, 0) } }

/** A panel over the right half of the screen (or all of it, when [full]) with a title bar. The buttons in [footer] stay at the bottom while the rest scrolls. */
@Composable
fun BoxScope.Sheet(title: String, onBack: (() -> Unit)?, right: String = "", full: Boolean = false, tabs: @Composable () -> Unit = {}, footer: (@Composable RowScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shown = remember { Animatable(0f) }; LaunchedEffect(Unit) { shown.animateTo(1f, tween(200)) }
    Column(
        Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(if (full) 1f else 0.54f).graphicsLayer { alpha = shown.value; translationX = if (full) 0f else (1 - shown.value) * 60.dp.toPx() }
            .background(Look.panel).drawBehind { if (!full) drawRect(Look.ink, size = Size(4.dp.toPx(), size.height)) }.tapped(),
    ) {
        val inset = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
        Row(
            Modifier.fillMaxWidth().drawBehind { drawRect(Look.yellow); drawRect(Look.ink, Offset(0f, size.height - 4.dp.toPx()), Size(size.width, 4.dp.toPx())) }.then(if (full) inset else Modifier).padding(start = 14.dp, end = 12.dp, top = 7.dp, bottom = 11.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            if (onBack != null) Btn("‹", Modifier.height(40.dp), fill = Look.cream, size = 26, drop = 0.dp, sound = null, onClick = onBack)
            Say(title, Modifier.weight(1f), 21, loud = true, colour = Look.ink, lines = 1); if (right != "") Say(right, size = 18, heavy = true, colour = Look.ink)
        }
        tabs()
        Column(Modifier.weight(1f).fillMaxWidth().imePadding().focusArea().verticalScroll(rememberScrollState()).then(if (full) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier).padding(start = 17.dp, end = 13.dp, top = 11.dp, bottom = if (footer != null) 4.dp else 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 1240.dp).fillMaxWidth(), content = content)
        }
        if (footer != null) Row(Modifier.fillMaxWidth().drawBehind { drawRect(Look.ink, size = Size(size.width, 3.dp.toPx())) }.then(if (full) inset else Modifier).padding(start = 17.dp, end = 17.dp, top = 8.dp, bottom = 11.dp), Arrangement.spacedBy(9.dp), content = footer)
    }
}

/** A question over a darkened screen. */
@Composable
fun Dialog(title: String, big: Boolean = true, content: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize().background(Look.ink.copy(alpha = 0.78f)).tapped(), Alignment.Center) {
    Column(Modifier.share(0.72f, 430.dp).focusArea(dialog = true).verticalScroll(rememberScrollState()).padding(6.dp), Arrangement.spacedBy(11.dp)) { Say(title, Modifier.fillMaxWidth(), if (big) 34 else 26, loud = true, align = TextAlign.Center); content() }
}

/** Buttons side by side. */
@Composable
fun Buttons(content: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 11.dp), Arrangement.spacedBy(9.dp), content = content)
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Chips(content: @Composable () -> Unit) = FlowRow(Modifier.fillMaxWidth().padding(bottom = 9.dp), Arrangement.spacedBy(7.dp), Arrangement.spacedBy(7.dp)) { content() }
/** [items] in [n] columns, filled row by row. */
@Composable
fun <T> Grid(n: Int, items: List<T>, gap: Dp = 9.dp, cell: @Composable (T) -> Unit) = Column { for (row in items.chunked(n)) Row(horizontalArrangement = Arrangement.spacedBy(gap)) { for (x in row) Box(Modifier.weight(1f)) { cell(x) }; repeat(n - row.size) { Spacer(Modifier.weight(1f)) } } }

@Composable
fun Head(text: String) = Say(text, Modifier.padding(top = 11.dp, bottom = 7.dp), 19, heavy = true, line = 1.1)
@Composable
fun Blurb(text: String, colour: Color = Look.muted, bold: Boolean = false, align: TextAlign? = null) = Say(text, Modifier.widthIn(max = 560.dp).padding(bottom = 8.dp), colour = colour, bold = bold, line = 1.3, align = align)
@Composable
fun Warning(text: String) = Say(text, Modifier.padding(top = 4.dp, bottom = 9.dp).fillMaxWidth().inked(Look.coral, 9.dp, 2.5.dp).padding(horizontal = 12.dp, vertical = 7.dp), bold = true, colour = Look.ink, line = 1.25)

// --- buttons ---

/** Something to press, which sinks into its shadow. Plain ones are plum; [fill] makes others stand out. [sound] null leaves the sound to [onClick]. */
@Composable
fun Btn(
    text: String, modifier: Modifier = Modifier, fill: Color = Look.panel2, enabled: Boolean = true, size: Number = 17, loud: Boolean = false, note: String? = null, noteSize: Number = 14, left: Boolean = false, drop: Dp = 4.dp, sound: Effect? = Effect.TICK, onClick: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }; val pressed by src.collectIsPressedAsState(); val play = LocalPlay.current; val ink = if (fill == Look.panel2) Look.cream else Look.ink; val down = if (pressed) 3.dp else 0.dp
    Column(
        modifier.alpha(if (enabled) 1f else 0.45f).offset(down, down).inked(fill, 10.dp, 3.dp, if (enabled) drop - down.coerceAtMost(drop) else 0.dp).focusOutline(src).clickable(src, null, enabled) { sound?.let(play); onClick() }.defaultMinSize(minHeight = 40.dp).padding(horizontal = 14.dp, vertical = 6.dp),
        Arrangement.Center, if (left) Alignment.Start else Alignment.CenterHorizontally,
    ) { Say(text, size = size, heavy = true, loud = loud, colour = ink, line = 1.1, align = if (left) null else TextAlign.Center); if (note != null) Say(note, size = noteSize, colour = ink, line = 1.2) }
}
/** The button that matters most on its screen. */
@Composable
fun HotBtn(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, sound: Effect? = Effect.OK, onClick: () -> Unit) = Btn(text, modifier, Look.yellow, enabled, 20, sound = sound, onClick = onClick)
/** Asks once more before doing something that can't be undone. */
@Composable
fun SureBtn(text: String, sure: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) { var asked by remember(text) { mutableStateOf(false) }; Btn(if (asked) sure else text, modifier, enabled = enabled) { if (asked) { asked = false; onClick() } else asked = true } }

/** One of a few choices. */
@Composable
fun Chip(text: String, on: Boolean, enabled: Boolean = true, note: String? = null, noteColour: Color? = null, edge: Color? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }; val play = LocalPlay.current; val ink = if (on) Look.ink else Look.cream
    Column(
        modifier.alpha(if (enabled || on) 1f else 0.55f).inked(if (on) Look.yellow else Look.panel2, 9.dp, 2.5.dp).stripe(edge, 9.dp).focusOutline(src, 9.dp).clickable(src, null, enabled) { play(Effect.TICK); onClick() }
            .defaultMinSize(minHeight = 38.dp, minWidth = if (note != null) 88.dp else 0.dp).padding(start = if (edge != null) 19.dp else 12.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), Arrangement.Center,
    ) { Say(text, bold = true, colour = ink, line = 1.1); if (note != null) Say(note, size = 13, colour = noteColour ?: ink) }
}
/** A row of choices for [value], one lit. */
@Composable
fun <T> Pick(value: T, options: List<Pair<T, String>>, enabled: Boolean = true, onPick: (T) -> Unit) = Chips { for ((v, name) in options) Chip(name, v == value, enabled) { onPick(v) } }

// --- settings that fold away ---

/** A list of [Fold]s, of which one is open at a time. */
class Folds(first: String? = null) {
    var open by mutableStateOf(first); private set
    /** Whether anyone has opened or closed one yet. */
    var used = false; private set
    fun flip(name: String) { used = true; open = if (open == name) null else name }
}
@Composable
fun rememberFolds(first: String? = null) = remember { Folds(first) }

/** The top line of a fold, or all of a switch: a name, what it is set to, and what is drawn at the end. */
@Composable
private fun SettingRow(name: String, shown: String, colours: List<Int>, enabled: Boolean, lit: Boolean, onClick: () -> Unit, end: @Composable () -> Unit) {
    val src = remember { MutableInteractionSource() }; val play = LocalPlay.current
    Row(Modifier.fillMaxWidth().focusOutline(src).clickable(src, null, enabled) { play(Effect.TICK); onClick() }.heightIn(min = 38.dp).padding(horizontal = 12.dp, vertical = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Say(name, size = 17, heavy = true, lines = 1); Say(shown, Modifier.weight(1f), bold = true, colour = if (lit) Look.yellow else Look.muted, align = TextAlign.End, lines = 1)
        if (colours.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { for (c in colours) Box(Modifier.size(20.dp).inked(rgb(c), 6.dp, 2.dp)) }; end()
    }
}

/** Points down at something that opens, and up once it has. */
@Composable
fun Chevron(open: Boolean) = Canvas(Modifier.size(12.dp, 7.dp)) { val y = if (open) size.height else 0f; val tip = size.height - y; val w = 3.dp.toPx(); drawLine(Look.cream, Offset(0f, y), Offset(size.width / 2, tip), w, StrokeCap.Round); drawLine(Look.cream, Offset(size.width / 2, tip), Offset(size.width, y), w, StrokeCap.Round) }

/** Scrolls something into view when it opens. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.showWhen(open: Boolean): Modifier { val view = remember { BringIntoViewRequester() }; LaunchedEffect(open) { if (open) { withFrameMillis {}; view.bringIntoView() } }; return bringIntoViewRequester(view) }

/** One of [all]: a line saying what it is set to, [shown] in words or [colours], which opens to change it and closes the others. */
@Composable
fun Fold(all: Folds, name: String, shown: String = "", colours: List<Int> = emptyList(), content: @Composable ColumnScope.() -> Unit) {
    val open = all.open == name
    Column(Modifier.padding(bottom = 5.dp).fillMaxWidth().showWhen(open && all.used).inked(if (open) Look.panel else Look.panel2, 10.dp, 2.5.dp, edge = if (open) Look.aside else Look.ink)) {
        SettingRow(name, shown, colours, true, true, { all.flip(name) }) {
            Chevron(open)
        }
        if (open) Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 3.dp, bottom = 3.dp), content = content)
    }
}
/** A [Fold] with one choice in it. */
@Composable
fun <T> FoldPick(all: Folds, name: String, value: T, options: List<Pair<T, String>>, enabled: Boolean = true, onPick: (T) -> Unit) = Fold(all, name, options.firstOrNull { it.first == value }?.second.orEmpty()) { Pick(value, options, enabled, onPick) }

/** Something with two sides. A tap flips it. */
@Composable
fun Switch(name: String, value: Boolean, on: String = "On", off: String = "Off", enabled: Boolean = true, onFlip: (Boolean) -> Unit) = Box(Modifier.padding(bottom = 5.dp).alpha(if (enabled) 1f else 0.7f).inked(Look.panel2, 10.dp, 2.5.dp)) {
    SettingRow(name, if (value) on else off, emptyList(), enabled, value, { onFlip(!value) }) {
        Canvas(Modifier.size(32.dp, 18.dp)) { val r = size.height / 2; drawRoundRect(Look.ink, cornerRadius = CornerRadius(r)); drawCircle(if (value) Look.yellow else Look.muted, r - 3.dp.toPx(), Offset(if (value) size.width - r else r, r)) }
    }
}

/** A band of colour down the left edge. */
private fun Modifier.stripe(c: Color?, w: Dp) = if (c == null) this else drawBehind { val i = 2.5.dp.toPx(); drawRoundRect(c, Offset(i, i), Size(w.toPx() * 2, size.height - 2 * i), CornerRadius(7.dp.toPx())); drawRect(Look.ink, Offset(w.toPx() + i, i), Size(2.dp.toPx(), size.height - 2 * i)); drawRect(Look.panel2, Offset(w.toPx() + i + 2.dp.toPx(), i), Size(w.toPx(), size.height - 2 * i)) }

/** A row in a list, lit when [on], with a line or more under its name. */
@Composable
fun Item(onClick: (() -> Unit)?, on: Boolean = false, bright: Boolean = false, enabled: Boolean = true, edge: Color? = null, border: Color? = null, content: @Composable ColumnScope.() -> Unit) {
    val src = remember { MutableInteractionSource() }; val play = LocalPlay.current
    Column(
        Modifier.padding(bottom = 7.dp).fillMaxWidth().alpha(if (enabled) 1f else 0.45f).inked(if (on && bright) Look.yellow else if (on) Look.chosen else Look.panel2, 10.dp, 2.5.dp, edge = border ?: if (on && !bright) Look.yellow else Look.ink).then(if (on && bright) Modifier else Modifier.stripe(edge, 11.dp)).focusOutline(src)
            .then(if (onClick != null) Modifier.clickable(src, null, enabled) { play(Effect.TICK); onClick() } else Modifier).heightIn(min = 48.dp).padding(start = if (edge != null) 21.dp else 12.dp, end = 12.dp, top = 7.dp, bottom = 8.dp), Arrangement.Center, content = content,
    )
}
/** A course in a list. */
@Composable
fun CourseItem(name: String, note: String, on: Boolean = false, done: Boolean = false, enabled: Boolean = true, edge: Color? = null, lines: Int = 2, onClick: () -> Unit) = Item(onClick, on, true, enabled, edge) {
    val ink = if (on) Look.ink else Look.cream; Row { Say(name, size = 18, heavy = true, colour = ink, line = 1.1); if (done) Say(" ✓", size = 18, heavy = true, colour = if (on) Color(0xFF0A6D64) else Look.teal, line = 1.1) }; Say(note, size = if (lines == 1) 12 else 14.5, colour = if (on) Look.ink else Look.muted, lines = lines)
}

// --- sliders, colours and text ---

/** A slider on one line with its [name], and [shown] as its value in words. [rainbow] paints its track with every hue. */
@Composable
fun Dial(name: String, value: Double, from: Double, to: Double, shown: String? = null, note: String? = null, step: Double = 0.01, rainbow: Boolean = false, onDone: () -> Unit = {}, onChange: (Double) -> Unit) {
    val src = remember { MutableInteractionSource() }; val set by rememberUpdatedState(onChange); val done by rememberUpdatedState(onDone); val now by rememberUpdatedState(value)
    fun snap(v: Double) = ((v / step).roundToInt() * step).coerceIn(from, to)
    Column { Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        Say(name, Modifier.width(112.dp), 16, bold = true, line = 1.0)
        Box(
            Modifier.weight(1f).height(34.dp).focusOutline(src).onKeyEvent {
                val way = when (it.key) { Key.DirectionLeft -> -1; Key.DirectionRight -> 1; else -> 0 }
                if (way != 0 && it.type == KeyEventType.KeyDown) { set(snap(now + way * maxOf(step, (to - from) / 20))); done() }; way != 0
            }.focusable(interactionSource = src).pointerInput(from, to) {
                awaitEachGesture {
                    val thumb = 27.dp.toPx(); fun at(x: Float) = snap(from + ((x - thumb / 2) / (size.width - thumb)).coerceIn(0f, 1f) * (to - from))
                    val down = awaitFirstDown(); down.consume(); set(at(down.position.x)); horizontalDrag(down.id) { it.consume(); set(at(it.position.x)) }; done()
                }
            }.drawBehind {
                val h = 10.dp.toPx(); val w = 2.5.dp.toPx(); val y = (size.height - h) / 2; val r = CornerRadius(6.dp.toPx()); val t = 27.dp.toPx() / 2; val x = t + ((now - from) / (to - from)).toFloat().coerceIn(0f, 1f) * (size.width - 2 * t)
                drawRoundRect(Look.ink, Offset(0f, y), Size(size.width, h), r)
                val track = if (rainbow) Brush.horizontalGradient(List(7) { Color.hsv(it * 60f % 360, 0.8f, 1f) }) else SolidColor(Look.panel2); drawRoundRect(track, Offset(w, y + w), Size(size.width - 2 * w, h - 2 * w), r)
                drawCircle(Look.ink, t, Offset(x, size.height / 2)); drawCircle(Look.yellow, t - 3.dp.toPx(), Offset(x, size.height / 2))
            },
        )
        if (shown != null) Say(shown, Modifier.width(50.dp), 15.5, bold = true, colour = Look.yellow, align = TextAlign.End, lines = 1) }
        if (note != null) Say(note, size = 14, colour = Look.muted)
    }
}

@Composable
fun Swatches(colours: List<Int>, value: Int, onPick: (Int) -> Unit) = Column(Modifier.padding(bottom = 9.dp), Arrangement.spacedBy(5.dp)) {
    val play = LocalPlay.current
    for (row in colours.chunked(10)) Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for (c in row) { val src = remember { MutableInteractionSource() }; Box(Modifier.weight(1f).aspectRatio(1f).inked(rgb(c), 8.dp, if (c == value) 4.dp else 2.5.dp, edge = if (c == value) Look.yellow else Look.ink).focusOutline(src, 8.dp).clickable(src, null) { play(Effect.TICK); onPick(c) }) }
        repeat(10 - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

/** A box to type in. [onEnter] runs on Enter. */
@Composable
fun Field(value: String, hint: String, modifier: Modifier = Modifier, longest: Int = Int.MAX_VALUE, size: Number = 17, lines: Int = 1, readOnly: Boolean = false, onEnter: (() -> Unit)? = null, onChange: (String) -> Unit = {}) {
    val src = remember { MutableInteractionSource() }
    BasicTextField(
        value, { onChange(it.take(longest)) }, modifier.fillMaxWidth(), readOnly = readOnly, interactionSource = src, singleLine = lines == 1, minLines = lines, maxLines = lines, cursorBrush = SolidColor(Look.ink), textStyle = TextStyle(Look.ink, size.toFloat().sp, if (lines == 1) FontWeight.Bold else FontWeight.Medium, fontFamily = LocalFonts.current.text),
        keyboardOptions = KeyboardOptions(imeAction = if (lines == 1) ImeAction.Done else ImeAction.Default), keyboardActions = KeyboardActions(onDone = { onEnter?.invoke(); defaultKeyboardAction(ImeAction.Done) }),
        decorationBox = { box -> Box(Modifier.inked(Look.cream, 8.dp).focusOutline(src, 8.dp).padding(horizontal = 14.dp, vertical = 10.dp)) { if (value == "") Say(hint, size = size, colour = Look.aside); box() } },
    )
}
