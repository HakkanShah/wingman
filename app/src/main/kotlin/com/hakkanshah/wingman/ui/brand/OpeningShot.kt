package com.hakkanshah.wingman.ui.brand

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.view.HapticFeedbackConstants
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.util.lerp
import androidx.compose.ui.viewinterop.AndroidView
import com.hakkanshah.wingman.R
import com.hakkanshah.wingman.overlay.SoundPlayer
import com.hakkanshah.wingman.ui.theme.Ink
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Motion
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** What the opening shot and the mark on Home know of each other. */
object Shot {
    /** The shot has the mark now. Home keeps its own out of sight. */
    var playing by mutableStateOf(false)
        internal set
    /** Where the mark sits on Home, in the window. Null when the app opens on something else. */
    @Volatile var landing: Rect? = null
        internal set
    /** Handed over to Home, which goes on with it. */
    internal var mind: Mind? = null
}

/** Plays the opening shot over [content], with its sound. A tap skips both, and it does not play when animations are off. */
@Composable
fun Intro(play: Boolean, sounds: Boolean = false, haptics: Boolean = false, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = LocalWing.current.dark
    val opening = remember { if (play && ValueAnimator.areAnimatorsEnabled()) Opening(Mind()).also { Shot.mind = it.mind; Shot.landing = null; Shot.playing = true } else null }
    // Stays one moment longer than the shot, until Home shows the same picture underneath.
    var up by remember { mutableStateOf(opening != null) }
    if (opening != null) DisposableEffect(Unit) { onDispose { Shot.playing = false } }
    Box(Modifier.fillMaxSize()) {
        content()
        if (opening != null && up) {
            var started by remember { mutableStateOf(false) }
            val view = remember { OpeningView(context, opening, { if (dark) 1f else 1 - it }, { started = true }) { Shot.playing = false } }
            var t by remember { mutableFloatStateOf(0f) }
            val loaded = remember { CompletableDeferred<Unit>() }
            val player = remember { if (sounds) SoundPlayer(context.applicationContext, listOf(R.raw.w_opening)) { loaded.complete(Unit) } else null }
            DisposableEffect(Unit) { onDispose { player?.release() } }
            LaunchedEffect(started) {
                if (!started) { delay(PATIENCE_MS); Shot.playing = false; return@LaunchedEffect }
                // Sound and picture set off together, but nobody waits long for the sound.
                if (player != null) withTimeoutOrNull(300) { loaded.await() }
                player?.play(0)
                view.go()
                var struck = false
                while (true) withFrameNanos {
                    t = opening.time
                    if (!struck && t >= Opening.LOCK) { struck = true; if (haptics) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
                }
            }
            LaunchedEffect(Shot.playing) { if (!Shot.playing) { view.finish(); if (!opening.over) { player?.release(); view.visibility = View.INVISIBLE }; repeat(3) { withFrameNanos { } }; up = false } }
            Box(Modifier.fillMaxSize().drawBehind { if (Shot.playing) backdrop(t) }.clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Skip intro") { Shot.playing = false }) {
                AndroidView({ view }, Modifier.fillMaxSize())
            }
        }
    }
}

/** A phone that cannot get the picture going by then opens without it. */
private const val PATIENCE_MS = 2500L

private fun span(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)

/** The dark room behind it: a light that grows as they come closer, the strike, the name, and out. */
internal fun DrawScope.backdrop(t: Float) {
    val w = size.width
    val h = size.height
    val centre = Offset(w / 2, h * CENTRE)
    val out = 1 - Motion.level.transform(span(t, Opening.LEAVE + .1f, Opening.END - .1f))
    drawRect(Ink, alpha = out)
    val near = Motion.level.transform(span(t, .3f, Opening.LOCK))
    val after = span(t, Opening.LOCK, Opening.LOCK + .6f)
    val blow = if (t < Opening.LOCK) 0f else 1 - span(t, Opening.LOCK, Opening.LOCK + .45f)
    drawRect(Brush.radialGradient(0f to Color(0xFFC93D20), .5f to Color(0xFF4A1209).copy(alpha = .75f), 1f to Color.Transparent, center = centre, radius = w * (.95f + .5f * blow)), alpha = (if (after > 0) .7f + .3f * blow else .5f * near) * out)
    // Two waves run out from the strike, the second slower.
    if (after > 0f && after < 1f) for (i in 0..1) {
        val k = Motion.level.transform((after * (1f - .28f * i)).coerceIn(0f, 1f))
        drawCircle(if (i == 0) Color(0xFFFFB59C) else Color(0xFFFF5A36), w * lerp(.12f, 1.25f, k), centre, alpha = (1 - after) * (.55f - .2f * i) * out, style = Stroke(w * .02f * (1 - after) * (1 + i) + 1))
    }
    val word = w * .52f
    val s = word / BrandPaths.WIDTH
    val left = (w - word) / 2
    val top = h * CENTRE + w * .37f
    // A gleam runs through the name once.
    val gleam = lerp(-.3f, 1.4f, span(t, Opening.LOCK + .28f, Opening.LOCK + .72f)) * BrandPaths.WIDTH
    (listOf(BrandPaths.lead, BrandPaths.wing) + BrandPaths.letters).forEachIndexed { i, letter ->
        val p = Motion.level.transform(span(t, Opening.LOCK + .04f + i * .03f, Opening.LOCK + .36f + i * .03f))
        if (p > 0f) {
            val color = if (i == 1) Color(0xFFFF3B1F) else Color(0xFFD9D6D3)
            withTransform({ translate(left - (1 - p) * w * .10f, top); scale(s, s, Offset.Zero) }) {
                drawPath(letter, Brush.linearGradient(0f to color, .5f to Color.White, 1f to color, start = Offset(gleam - 90f, 0f), end = Offset(gleam + 90f, 40f)), alpha = p * out)
            }
        }
    }
}

private const val CENTRE = .43f

/**
 * A surface of its own above the window, drawn from a thread of its own. So the shot stays smooth even while the app
 * behind it is still busy starting.
 */
@SuppressLint("ViewConstructor") // Only made in code.
private class OpeningView(context: Context, private val opening: Opening, private val shade: (Float) -> Float, private val onStart: () -> Unit, private val onEnd: () -> Unit) : SurfaceView(context), SurfaceHolder.Callback {
    private var painter: Painter? = null
    @Volatile private var going = false
    private val glow = Glow(Painter.EYE)

    fun go() { going = true }

    init { setZOrderOnTop(true); holder.setFormat(PixelFormat.TRANSLUCENT); holder.addCallback(this) }

    override fun surfaceCreated(holder: SurfaceHolder) = Unit
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        painter?.let { it.size(width, height); return }
        painter = Painter(context, holder.surface, width, height, glows = true) { ok -> post { if (ok) onStart() else onEnd() } }.also { p ->
            p.play { dt ->
                if (going) opening.step(dt)
                if (opening.over) { post(onEnd); null } else {
                    opening.shine(glow)
                    Pose(opening.mind, shade(opening.way), opening.flash, spot(width.toFloat(), height.toFloat()), glow)
                }
            }
        }
    }
    override fun surfaceDestroyed(holder: SurfaceHolder) { painter?.closeNow(); painter = null }

    /** Home takes over: not one more step from here, because from now on the main thread moves the mind. */
    fun finish() { painter?.finish() }

    /** In the middle of the screen, then over to where Home has it. Where there is none, it flies off ahead. */
    private fun spot(w: Float, h: Float): Spot {
        val way = opening.way
        val tall = w * .74f
        val dx = opening.shake * w
        val to = Shot.landing ?: return Spot(w / 2 + dx, h * (CENTRE - .5f * way * way), tall * (1 - .55f * way), w, h)
        return Spot(lerp(w / 2, to.center.x, way) + dx, lerp(h * CENTRE, to.center.y, way), lerp(tall, to.height, way), w, h)
    }
}
