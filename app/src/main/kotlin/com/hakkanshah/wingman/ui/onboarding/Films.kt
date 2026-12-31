package com.hakkanshah.wingman.ui.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.graphicsLayer
import android.animation.ValueAnimator
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.hakkanshah.wingman.ui.theme.Flare
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Type
import com.hakkanshah.wingman.ui.theme.WingColors
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.imageResource
import com.hakkanshah.wingman.R
import kotlin.math.PI
import kotlin.math.sin

/*
 * The moving pictures of the onboarding. Each is one canvas drawn from one clock that runs from 0 to 1 and starts
 * again, so nothing is laid out while it plays and every movement can overlap the next.
 */

private const val W = 256f
private const val H = 236f

@Composable
internal fun clock(ms: Int, still: Float): State<Float> {
    if (LocalHeldShot.current != null || !ValueAnimator.areAnimatorsEnabled()) return remember(still) { mutableFloatStateOf(still) }
    return rememberInfiniteTransition(label = "film").animateFloat(0f, 1f, infiniteRepeatable(tween(ms, easing = LinearEasing)), label = "clock")
}

private fun part(t: Float, from: Float, to: Float) = FastOutSlowInEasing.transform(((t - from) / (to - from)).coerceIn(0f, 1f))
/** There between two moments, and moving in and out around them. */
private fun during(t: Float, from: Float, to: Float, soft: Float = .035f) = part(t, from, from + soft) * (1f - part(t, to, to + soft))
/** Arrives a little too far and settles, like something with weight. */
private fun pop(t: Float, from: Float, length: Float = .06f): Float {
    val p = ((t - from) / length).coerceIn(0f, 1f) - 1f
    return 1f + 2.4f * p * p * p + 1.4f * p * p
}

/** A drawing on a small phone, [W] by [H], as large as the page allows. */
private class Scene(val on: DrawScope, val c: WingColors, val words: TextMeasurer, val front: ImageBitmap) {
    fun text(s: String, x: Float, y: Float, color: Color, alpha: Float = 1f, bold: Boolean = false, size: Float = 13f, center: Boolean = false) {
        if (alpha <= .01f) return
        val l = words.measure(s, TextStyle(fontFamily = Type.body.fontFamily, fontSize = size.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1, softWrap = false)
        on.drawText(l, color, Offset(if (center) x - l.size.width / 2f else x, y - l.size.height / 2f), alpha.coerceIn(0f, 1f))
    }
    fun wide(s: String) = words.measure(s, TextStyle(fontFamily = Type.body.fontFamily, fontSize = 13.sp), maxLines = 1, softWrap = false).size.width.toFloat()
    fun box(x: Float, y: Float, w: Float, h: Float, r: Float, color: Color, alpha: Float = 1f) = on.drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(r), alpha = alpha.coerceIn(0f, 1f))

    /** A message. It grows out of the corner it was sent from. */
    fun bubble(s: String, y: Float, mine: Boolean, grown: Float, lit: Float = 0f) {
        if (grown <= .01f) return
        val w = wide(s) + 26f
        val x = if (mine) W - 12f - w else 12f
        on.scale(grown, Offset(if (mine) x + w else x, y + 32f)) {
            box(x, y, w, 32f, 16f, if (mine) (if (c.dark) Color(0xFF1F6B4F) else Color(0xFFBFEBD0)) else c.raised, grown)
            if (lit > 0f) drawRoundRect(Flare, Offset(x, y), Size(w, 32f), CornerRadius(16f), alpha = lit, style = Stroke(1.6f))
            text(s, x + 13f, y + 16f, c.text, grown)
        }
    }

    /** The dark glass of the button, whatever size it has just now. */
    fun glass(r: Rect, round: Float) {
        on.drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF24242A), Color(0xFF0C0C0E)), r.top, r.bottom), r.topLeft, r.size, CornerRadius(round))
        on.drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .85f), Color.White.copy(alpha = .14f), Color.White.copy(alpha = .5f)), r.topLeft, r.bottomRight), r.topLeft, r.size, CornerRadius(round), style = Stroke(1.3f))
    }
    fun mark(x: Float, y: Float, wide: Float, alpha: Float = 1f) {
        if (alpha <= .01f) return
        // The picture has a little air around the W.
        val s = wide * 1.17f / front.width
        on.withTransform({ translate(x - front.width * s / 2, y - front.height * s / 2); scale(s, s, Offset.Zero) }) { drawImage(front, alpha = alpha) }
    }
    /** A fingertip. Rings run out from it when it touches. */
    fun finger(at: Offset, down: Float, alpha: Float) {
        if (alpha <= .01f) return
        if (down > 0f && down < 1f) {
            on.drawCircle(Flare, 10f + 24f * down, at, alpha * (1f - down) * .45f)
            on.drawCircle(Flare, 10f + 34f * down, at, alpha * (1f - down) * .7f, style = Stroke(1.5f))
        }
        val press = sin(PI.toFloat() * down.coerceIn(0f, 1f))
        on.drawCircle(Color.Black, 12.5f, at + Offset(0f, 2f), alpha * .22f)
        on.drawCircle(Color.White, 11f - 2.4f * press, at, alpha)
        on.drawCircle(Color.Black, 11f - 2.4f * press, at, alpha * .25f, style = Stroke(1f))
    }
    fun head(name: String) {
        on.drawCircle(Brush.linearGradient(listOf(Color(0xFFFF8A73), Flare), Offset(12f, 9f), Offset(36f, 33f)), 12f, Offset(24f, 21f))
        text(name.take(1), 24f, 21f, Color.White, bold = true, size = 12f, center = true)
        text(name, 44f, 21f, c.text, bold = true)
        on.drawRect(c.line, Offset(0f, 41f), Size(W, 1f))
    }
}

@Composable
private fun Stage(time: State<Float>, about: String, modifier: Modifier = Modifier, draw: Scene.(Float) -> Unit) {
    val c = LocalWing.current
    // One unit is one point of the small phone. Letters are measured in it too, so they ignore the text size of the real one.
    val fonts = LocalFontFamilyResolver.current
    val way = LocalLayoutDirection.current
    val words = remember(fonts, way) { TextMeasurer(fonts, Density(1f, 1f), way, 32) }
    val res = LocalResources.current
    val front = remember(res) { ImageBitmap.imageResource(res, R.drawable.w_front) }
    val body = remember { Path().apply { addRoundRect(RoundRect(0f, 0f, W, H, CornerRadius(28f))) } }
    // A layer of its own, so that a frame of the film does not record the page around it again.
    Canvas(modifier.widthIn(max = 300.dp).fillMaxWidth().aspectRatio(W / H).graphicsLayer {}.clearAndSetSemantics { contentDescription = about }) {
        val k = size.width / W
        withTransform({ scale(k, k, Offset.Zero) }) {
            clipPath(body) { drawRect(c.ground, size = Size(W, H)); Scene(this, c, words, front).draw(time.value) }
            drawPath(body, Brush.linearGradient(listOf(c.text.copy(alpha = .7f), c.text.copy(alpha = .16f), c.text.copy(alpha = .45f)), Offset.Zero, Offset(W, H)), style = Stroke(1.6f))
        }
    }
}

/** The words under a film. All of them are laid out once, and the clock only fades them, so a new line costs no layout. */
@Composable
private fun Captions(time: State<Float>, lines: List<Pair<Float, String>>) = Box(Modifier.fillMaxWidth().padding(top = 14.dp).clearAndSetSemantics {}, Alignment.Center) {
    lines.forEachIndexed { i, (from, words) ->
        val to = lines.getOrNull(i + 1)?.first ?: 1f
        Row(
            Modifier.graphicsLayer {
                val come = part(time.value, from, from + .02f)
                alpha = come * (1f - part(time.value, to - .012f, to))
                translationY = (1f - come) * 8.dp.toPx()
            },
            Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
        ) {
            Text("${i + 1}", style = Type.badge, color = LocalWing.current.accentText)
            Text(words, style = Type.label)
        }
    }
}

private val TOLD = listOf(0f to "A message comes in", .10f to "Tap the W", .30f to "Tap the reply, or swipe up for another", .54f to "Check it and send it yourself", .74f to "Hold the W to change the mode")

/** The whole of Wingman in one shot: a message, the W, the reply, sending it, and the modes. */
@Composable
fun ChatFilm(modifier: Modifier = Modifier) {
    val time = clock(11_000, .40f)
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Stage(time, "How it works. " + TOLD.mapIndexed { i, (_, s) -> "${i + 1}. $s." }.joinToString(" ")) { t ->
            val gone = 1f - part(t, .965f, .995f)
            head("Riya")
            bubble("Running late?", 54f, mine = false, grown = pop(t, .015f) * gone)
            bubble("5 more minutes", 94f, mine = true, grown = pop(t, .665f) * gone)

            // The message box, and what was put into it.
            val filled = part(t, .50f, .53f) * (1f - part(t, .655f, .67f))
            box(12f, 192f, 196f, 34f, 17f, c.raised)
            text("Message", 28f, 209f, c.muted, 1f - filled)
            text("5 more minutes", 28f, 209f, c.text, filled)
            on.drawCircle(if (filled > .5f) Flare else c.raised, 17f, Offset(227f, 209f))
            val arrow = Path().apply { moveTo(221f, 202f); lineTo(236f, 209f); lineTo(221f, 216f); lineTo(224f, 209f); close() }
            on.drawPath(arrow, if (filled > .5f) Color.White else c.muted)

            // The button: a drop that opens into a reply, closes, and opens again into the modes.
            val reply = pop(t, .20f, .07f) * (1f - part(t, .455f, .50f))
            val wheel = pop(t, .80f, .06f) * (1f - part(t, .93f, .96f))
            val w = 42f + 142f * reply + 72f * wheel
            val h = 42f + 2f * reply + 54f * wheel
            val drop = Rect(Offset(246f - w, 146f - h / 2), Size(w, h))
            glass(drop, minOf(21f + 5f * wheel, h / 2))
            val read = part(t, .235f, .265f) * (1f - part(t, .445f, .46f))
            text("5 more minutes", drop.left + 18f, 146f, Color.White, read)
            mark(225f, 146f, 24f, 1f - part(t, .80f, .82f) + part(t, .945f, .96f))
            if (wheel > .3f) {
                val turn = part(t, .855f, .885f) + part(t, .895f, .92f)
                val seen = ((wheel - .5f) * 2f).coerceIn(0f, 1f)
                box(drop.left + 8f, 146f - 14f, w - 16f, 28f, 14f, Color.White, .17f * seen)
                listOf("Like me", "Short", "Funny", "Sarcastic").forEachIndexed { i, s ->
                    val away = i - turn
                    text(s, drop.center.x, 146f + away * 27f, if (kotlin.math.abs(away) < .5f) Color(0xFFFF6B52) else Color.White, seen * (1f - kotlin.math.abs(away) * .55f), bold = true, center = true)
                }
            }
            // The reply on its way into the message box.
            val fly = part(t, .455f, .515f)
            if (fly > 0f && fly < 1f) text("5 more minutes", lerp(80f, 28f, fly), lerp(146f, 209f, fly) - sin(PI.toFloat() * fly) * 14f, c.text, 1f - part(t, .50f, .515f))

            // The finger goes from one place to the next, and is away while there is nothing to touch.
            val rest = Offset(176f, 262f)
            val hand = path(t, listOf(.10f to rest, .165f to Offset(225f, 150f), .30f to Offset(225f, 150f), .39f to Offset(128f, 150f), .47f to Offset(128f, 150f), .585f to Offset(227f, 212f), .68f to Offset(227f, 212f), .75f to Offset(225f, 150f), .84f to Offset(225f, 150f), .92f to Offset(225f, 114f), .97f to rest))
            val touch = listOf(.18f, .425f, .625f).firstOrNull { t in it..it + .05f }?.let { (t - it) / .05f } ?: 0f
            val hold = during(t, .76f, .915f, .02f)
            if (hold > 0f) on.drawCircle(Flare, 13f + 6f * hold, hand, hold * .35f)
            finger(hand, touch, during(t, .10f, .95f, .03f))
        }
        Captions(time, TOLD)
    }
}

private fun path(t: Float, stops: List<Pair<Float, Offset>>): Offset {
    val i = stops.indexOfLast { it.first <= t }
    if (i < 0) return stops.first().second
    if (i == stops.lastIndex) return stops.last().second
    val p = part(t, stops[i].first, stops[i + 1].first)
    return Offset(lerp(stops[i].second.x, stops[i + 1].second.x, p), lerp(stops[i].second.y, stops[i + 1].second.y, p))
}

/** Screen reading is on: a light passes over the chat, and every message it finds goes to the W. */
@Composable
fun ReadingFilm(modifier: Modifier = Modifier) {
    val time = clock(6_000, .44f)
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Stage(time, "Wingman reads the messages of the open chat") { t ->
            head("Riya")
            val at = lerp(40f, 214f, part(t, .08f, .62f))
            val on = during(t, .06f, .60f, .04f)
            listOf(Triple("Dinner at 8?", 54f, false), Triple("yes, where", 94f, true), Triple("That new place", 134f, false)).forEach { (s, y, mine) ->
                val found = ((at - y - 8f) / 20f).coerceIn(0f, 1f) * part(t, .08f, .1f)
                bubble(s, y, mine, 1f, lit = found * (1f - part(t, .84f, .92f)))
                // A spark of it travels to the button.
                val go = part(t, .08f + (y - 30f) / 330f, .24f + (y - 30f) / 330f)
                if (go > 0f && go < 1f) this.on.drawCircle(Flare, 4.5f * (1f - go * .4f), Offset(lerp(if (mine) 170f else 100f, 128f, go) + sin(PI.toFloat() * go) * 26f, lerp(y + 16f, 202f, go)), 1f - go * go)
            }
            if (on > 0f) this.on.drawRect(Brush.verticalGradient(listOf(Flare.copy(alpha = 0f), Flare.copy(alpha = .30f)), at - 44f, at), Offset(0f, at - 44f), Size(W, 44f), alpha = on)
            if (on > 0f) this.on.drawRect(Flare, Offset(0f, at - 1f), Size(W, 1.6f), alpha = on)
            val full = pop(t, .62f, .08f) * (1f - part(t, .9f, .97f))
            val r = 21f + 4f * sin(PI.toFloat() * full.coerceIn(0f, 1f))
            glass(Rect(Offset(128f, 204f), r), r)
            mark(128f, 204f, 24f)
            tick(158f, 188f, full)
        }
    }
}

/** Notification access is on: messages fall in while the chat is closed, and the W keeps them. */
@Composable
fun CatchingFilm(modifier: Modifier = Modifier) {
    val time = clock(6_600, .36f)
    Stage(time, "Wingman remembers messages from notifications", modifier) { t ->
        listOf(Triple("Riya", "Reached?", .02f), Triple("Goa trip", "Tickets are booked", .22f), Triple("Boss", "Call me when free", .42f)).forEachIndexed { i, (who, what, from) ->
            val down = pop(t, from, .10f)
            val away = part(t, from + .24f, from + .36f)
            if (t > from && away < 1f) {
                val y = lerp(-50f, 18f + i * 14f, down)
                val k = 1f - .86f * away
                on.withTransform({ translate(0f, lerp(0f, 172f - y, away)); scale(k, k, Offset(128f, y + 25f)) }) {
                    box(14f, y, 228f, 50f, 18f, c.card, 1f - part(away, .8f, 1f)); box(14f, y, 228f, 50f, 18f, c.raised, 1f - part(away, .8f, 1f))
                    drawCircle(if (i == 1) Color(0xFF4D7DFF) else if (i == 2) Color(0xFF2FAE77) else Flare, 14f, Offset(39f, y + 25f), 1f - away)
                    text(who.take(1), 39f, y + 25f, Color.White, 1f - away, bold = true, center = true)
                    text(who, 62f, y + 16f, c.text, 1f - away, bold = true)
                    text(what, 62f, y + 34f, c.muted, 1f - away)
                }
            }
        }
        // It gives a little each time something lands in it.
        val gulp = listOf(.38f, .58f, .78f).sumOf { sin(PI * ((t - it) / .07f).coerceIn(0f, 1f)).toDouble() }.toFloat()
        on.drawCircle(Flare, 27f + 16f * gulp, Offset(128f, 192f), .22f * gulp)
        val r = 27f + 4f * gulp
        glass(Rect(Offset(128f, 192f), r), r)
        mark(128f, 192f, 31f)
        val kept = listOf(.38f, .58f, .78f).count { t >= it + .035f }
        if (kept > 0) { val a = 1f - part(t, .95f, .99f); box(145f, 160f, 22f, 22f, 11f, Flare, a); text("$kept", 156f, 171f, Color.White, a, bold = true, center = true) }
    }
}

private fun Scene.tick(x: Float, y: Float, grown: Float) {
    if (grown <= .01f) return
    on.scale(grown, Offset(x, y)) {
        drawCircle(Flare, 11f, Offset(x, y))
        drawPath(Path().apply { moveTo(x - 5f, y + .5f); lineTo(x - 1.5f, y + 4f); lineTo(x + 5f, y - 3.5f) }, Color.White, style = Stroke(2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
