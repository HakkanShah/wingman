package com.hakkanshah.wingman.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.hakkanshah.wingman.ui.theme.Flare
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Motion

/**
 * What the glass of the app lies on: the ground with a warm and a cool light far behind it. Without something to
 * shine through, glass is only grey. Everything is drawn from a cache, so it costs nothing while a screen moves.
 */
@Composable
fun Modifier.backdrop(): Modifier {
    val c = LocalWing.current
    val warm = Flare.copy(alpha = if (c.dark) .20f else .17f)
    val cool = if (c.dark) Color(0x384C6FFF) else Color(0x384C7DFF)
    return drawWithCache {
        val r = size.width * .95f
        fun light(at: Offset, color: Color) = Brush.radialGradient(0f to color, .5f to color.copy(alpha = color.alpha * .34f), 1f to color.copy(alpha = 0f), center = at, radius = r)
        val a = light(Offset(size.width * 1.02f, size.height * .30f), warm)
        val b = light(Offset(size.width * -.05f, size.height * .74f), cool)
        onDrawBehind { drawRect(c.ground); drawRect(a); drawRect(b) }
    }
}

/**
 * A pane of glass inside the app: a thin tint, brighter at the top, and a rim that catches the light at two corners.
 * It is plain gradients on purpose. A real blur under every card would make scrolling stutter on most phones.
 *
 * @param solid for things that lie over other text, such as a question, where nothing may show through.
 */
@Composable
fun Modifier.pane(shape: Shape, solid: Boolean = false, tint: Color? = null): Modifier {
    val c = LocalWing.current
    val white = Color.White
    return clip(shape).drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val fill = when {
            tint != null -> Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(tint, white, .18f), tint))
            c.dark -> Brush.verticalGradient(listOf(white.copy(alpha = .105f), white.copy(alpha = .06f)))
            else -> Brush.verticalGradient(listOf(white.copy(alpha = .62f), white.copy(alpha = .40f)))
        }
        val (bright, dim) = if (tint != null) .6f to .12f else if (c.dark) .34f to .07f else 1f to .5f
        val rim = Brush.linearGradient(0f to white.copy(alpha = bright), .35f to white.copy(alpha = dim), .7f to white.copy(alpha = dim), 1f to white.copy(alpha = bright * .6f), end = Offset(size.width, size.height))
        val edge = Stroke(1.dp.toPx() * 2) // Half of it falls outside the clip.
        val line = Stroke(1.dp.toPx())
        onDrawWithContent {
            if (solid) drawOutline(outline, c.card)
            drawOutline(outline, fill)
            drawContent()
            // White glass on pale ground needs a fine dark line under its bright rim to have an edge at all.
            drawOutline(outline, rim, style = edge)
            if (!c.dark && tint == null) drawOutline(outline, Color.Black.copy(alpha = .10f), style = line)
        }
    }
}

/** Makes something that can be tapped larger on its left and right without moving it off the line it stands on. */
fun Modifier.bleed(by: Dp): Modifier = layout { measurable, constraints ->
    val extra = by.roundToPx()
    val p = measurable.measure(constraints.offset(horizontal = 2 * extra))
    layout((p.width - 2 * extra).coerceAtLeast(0), p.height) { p.place(-extra, 0) }
}

/** Shows [value] once there is one. What was there from the start is simply there; what arrives later fades in. */
@Composable
fun <T : Any> Arriving(value: T?, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    val shown = remember { Animatable(if (value != null) 1f else 0f) }
    if (value == null) return
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(Motion.STANDARD)) }
    Box(modifier.graphicsLayer { alpha = shown.value }) { content(value) }
}
