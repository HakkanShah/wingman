package com.hakkanshah.wingman.ui.brand

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.util.lerp
import com.hakkanshah.wingman.ui.theme.Flare
import com.hakkanshah.wingman.ui.theme.Ink
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Motion

@Composable
fun Mark(width: Dp, modifier: Modifier = Modifier, color: Color = LocalWing.current.text) {
    Canvas(modifier.width(width).aspectRatio(BrandPaths.MARK_WIDTH / BrandPaths.HEIGHT)) {
        val s = size.width / BrandPaths.MARK_WIDTH
        withTransform({ scale(s, s, Offset.Zero) }) {
            drawPath(BrandPaths.lead, color)
            drawPath(BrandPaths.wing, Flare)
        }
    }
}

@Composable
fun Wordmark(width: Dp, modifier: Modifier = Modifier, color: Color = LocalWing.current.text) {
    Canvas(modifier.width(width).aspectRatio(BrandPaths.WIDTH / BrandPaths.HEIGHT).semantics { contentDescription = "Wingman" }) {
        val s = size.width / BrandPaths.WIDTH
        withTransform({ scale(s, s, Offset.Zero) }) {
            drawPath(BrandPaths.lead, color)
            drawPath(BrandPaths.wing, Flare)
            BrandPaths.letters.forEach { drawPath(it, color) }
        }
    }
}

/**
 * The opening shot. Two flyers climb in from below with their trails, the red one pulls ahead and
 * they lock into a W, which then becomes the first letter of the name. The black then lifts away
 * like a curtain with a soft lower edge. Tapping skips it, and it does not play when animations are off.
 */
@Composable
fun Intro(play: Boolean, content: @Composable () -> Unit) {
    var running by remember { mutableStateOf(play && ValueAnimator.areAnimatorsEnabled()) }
    Box(Modifier.fillMaxSize()) {
        content()
        if (running) {
            val t = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                t.animateTo(1f, tween(INTRO_MS, easing = LinearEasing))
                running = false
            }
            Canvas(
                Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Skip intro") { running = false },
            ) { introFrame(t.value) }
        }
    }
}

const val INTRO_MS = 1900

private fun span(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)

internal fun DrawScope.introFrame(t: Float) {
    val w = size.width
    val h = size.height
    val exit = Motion.climb.transform(span(t, 0.86f, 1f))
    val round = w * 0.14f * (exit * 6).coerceAtMost(1f)
    val edge = lerp(h, 0f, exit)
    val curtain = Path().apply { addRoundRect(RoundRect(0f, -w, w, edge, bottomLeftCornerRadius = CornerRadius(round), bottomRightCornerRadius = CornerRadius(round))) }

    clipPath(curtain) {
        drawRect(Ink)
        val settle = Motion.level.transform(span(t, 0.5f, 0.72f))
        val markScale = w * 0.44f / BrandPaths.MARK_WIDTH
        val wordScale = w * 0.74f / BrandPaths.WIDTH
        val s = lerp(markScale, wordScale, settle)
        val x = lerp((w - BrandPaths.MARK_WIDTH * markScale) / 2, (w - BrandPaths.WIDTH * wordScale) / 2, settle)
        val y = lerp(h * 0.46f - BrandPaths.HEIGHT * markScale / 2, h * 0.47f - BrandPaths.HEIGHT * wordScale / 2, settle)

        // Heading of the climb, matched to the outer stroke of each V.
        val dx = 0.40f
        val lead = 1 - Motion.level.transform(span(t, 0.02f, 0.40f))
        val wing = 1 - Motion.level.transform(span(t, 0.09f, 0.46f))
        val run = h * 1.05f

        fun flyer(path: Path, away: Float, footLeft: Float, footRight: Float, footY: Float, color: Color, trail: Color) {
            val ox = -run * dx * away
            val oy = run * away
            val fade = 1 - Motion.level.transform(span(t, 0.40f, 0.60f))
            if (fade > 0f) {
                val l = x + footLeft * s + ox
                val r = x + footRight * s + ox
                val top = y + footY * s + oy
                val length = (h - top) * fade
                val up = 9f * s
                // Fades out below, so a trail has no cut end.
                drawPath(Path().apply { moveTo(l + up * dx, top - up); lineTo(r + up * dx, top - up); lineTo(r - length * dx, top + length); lineTo(l - length * dx, top + length); close() }, Brush.verticalGradient(listOf(trail, trail.copy(alpha = 0f)), top - up, top + length))
            }
            withTransform({ translate(x + ox, y + oy); scale(s, s, Offset.Zero) }) { drawPath(path, color) }
        }
        flyer(BrandPaths.lead, lead, 19.6f, 43f, 88f, Color(0xFFF6F6F4), Color(0xFF242427))
        flyer(BrandPaths.wing, wing, 64.5f, 88f, 80f, Flare, Flare)

        BrandPaths.letters.forEachIndexed { i, letter ->
            val p = Motion.level.transform(span(t, 0.54f + i * 0.022f, 0.70f + i * 0.022f))
            if (p > 0f) clipRect(left = x + BrandPaths.MARK_WIDTH * s * 0.93f) {
                withTransform({ translate(x - (1 - p) * w * 0.35f, y); scale(s, s, Offset.Zero) }) { drawPath(letter, Color(0xFFF6F6F4)) }
            }
        }
    }
}
