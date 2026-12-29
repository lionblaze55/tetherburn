/*
 * Tetherburn's look for menus: comic-book ink outlines and hard shadows, plum panels, cream paper and
 * marigold buttons. Dela Gothic One for the loud words, Barlow Condensed for the rest.
 */
package io.github.lionblaze55.tetherburn.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.lionblaze55.tetherburn.core.audio.Effect
import io.github.lionblaze55.tetherburn.platform.Platform

object Look {
    val ink = Color(0xFF160B26); val panel = Color(0xFF25173F); val panel2 = Color(0xFF33225A); val chosen = Color(0xFF4A3277)
    val cream = Color(0xFFFFF3DC); val muted = Color(0xFFC9BBE2); val yellow = Color(0xFFFFD23F); val teal = Color(0xFF2FD6C8); val coral = Color(0xFFFF5D5D); val orange = Color(0xFFFF8F3C); val pink = Color(0xFFFF4D8C)
    val good = teal; val bad = Color(0xFFFF8A86); val aside = Color(0xFF6A5688)
}

/** The body text's font, and the one for loud words. */
class Fonts(val text: FontFamily, val loud: FontFamily)
val LocalFonts = staticCompositionLocalOf<Fonts> { error("no fonts") }
/** Plays a sound for a button. */
val LocalPlay = staticCompositionLocalOf<(Effect) -> Unit> { {} }

@Composable
fun Theme(platform: Platform, play: (Effect) -> Unit, content: @Composable () -> Unit) {
    val fonts = remember {
        Fonts(FontFamily(platform.font("BarlowCondensed-Medium.ttf", FontWeight.Medium), platform.font("BarlowCondensed-Bold.ttf", FontWeight.Bold), platform.font("BarlowCondensed-ExtraBold.ttf", FontWeight.ExtraBold)), FontFamily(platform.font("DelaGothicOne.ttf", FontWeight.Normal)))
    }
    val d = LocalDensity.current
    // very large system text would push buttons off a phone's screen
    CompositionLocalProvider(LocalFonts provides fonts, LocalPlay provides play, LocalDensity provides Density(d.density, d.fontScale.coerceAtMost(1.15f)), content = content)
}

/** Text in the game's style. [size] is in sp. An [outline] is inked round the letters. */
@Composable
fun Say(
    text: String, modifier: Modifier = Modifier, size: Number = 16, bold: Boolean = false, heavy: Boolean = false, loud: Boolean = false, colour: Color = Look.cream, outline: Dp = 0.dp, line: Double = 1.2, spacing: Double = 0.0, align: TextAlign? = null, lines: Int = Int.MAX_VALUE,
) {
    val fonts = LocalFonts.current
    val style = TextStyle(
        color = colour, fontSize = size.toFloat().sp, fontFamily = if (loud) fonts.loud else fonts.text, fontWeight = if (loud) FontWeight.Normal else if (heavy) FontWeight.ExtraBold else if (bold) FontWeight.Bold else FontWeight.Medium, lineHeight = line.em, letterSpacing = spacing.em, textAlign = align ?: TextAlign.Unspecified,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None), fontFeatureSettings = "tnum",
    )
    if (outline == 0.dp) { Text(text, modifier, style = style, maxLines = lines, overflow = TextOverflow.Ellipsis); return }
    val width = with(LocalDensity.current) { outline.toPx() }
    Box(modifier) { Text(text, style = style.copy(color = Look.ink, drawStyle = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)), maxLines = lines, softWrap = lines != 1); Text(text, style = style, maxLines = lines, softWrap = lines != 1) }
}

/** A filled shape with an ink outline, and a hard shadow [drop] down and to the right. */
fun Modifier.inked(fill: Color, corner: Dp = 10.dp, width: Dp = 3.dp, drop: Dp = 0.dp, edge: Color = Look.ink) = drawBehind {
    val r = CornerRadius(corner.toPx()); val w = width.toPx()
    if (drop > 0.dp) drawRoundRect(Look.ink, Offset(drop.toPx(), drop.toPx()), size, r)
    drawRoundRect(edge, Offset.Zero, size, r); drawRoundRect(fill, Offset(w, w), androidx.compose.ui.geometry.Size(size.width - 2 * w, size.height - 2 * w), CornerRadius((corner.toPx() - w).coerceAtLeast(0f)))
}

/** A colour from 0xRRGGBB. */
fun rgb(c: Int) = Color(0xFF000000.toInt() or c)
