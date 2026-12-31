package com.hakkanshah.wingman.overlay

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.hakkanshah.wingman.R
import com.hakkanshah.wingman.core.context.Tone
import com.hakkanshah.wingman.core.context.Twist
import com.hakkanshah.wingman.core.reply.Problem
import com.hakkanshah.wingman.core.reply.Suggestion
import com.hakkanshah.wingman.ui.components.IconAction
import com.hakkanshah.wingman.ui.components.Icons
import com.hakkanshah.wingman.ui.components.gives
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Motion
import com.hakkanshah.wingman.ui.theme.Soft
import com.hakkanshah.wingman.ui.theme.Space
import com.hakkanshah.wingman.ui.theme.Type
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val LANGUAGES = listOf("English", "Hindi", "Hinglish", "Bengali", "Banglish", "Urdu", "Marathi", "Tamil", "Telugu", "Spanish", "Arabic")

/** Where the window sits. */
enum class Place {
    /** Grown out of the floating button. */
    BUTTON,
    /** Centred on the floating button, for the wheel. */
    WHEEL,
    /** Nearly full width, just above the keyboard. */
    ABOVE,
}

/** A finger that is still down on the floating button after holding it: how far it has moved, and whether it let go. */
data class Thumb(val y: Float, val up: Boolean)

class LineActions(
    val close: () -> Unit = {}, val use: (String) -> Unit = {}, val copy: (String) -> Unit = {}, val open: (String) -> Unit = {},
    val tone: (Tone) -> Unit = {}, val mode: (Mode) -> Unit = {}, val language: (String) -> Unit = {},
    /** Opens or closes the line for telling Wingman what to say. The window needs the keyboard only then. */
    val typing: (Boolean) -> Unit = {}, val instruction: (String) -> Unit = {}, val write: () -> Unit = {},
    val retry: () -> Unit = {}, val others: () -> Unit = {},
    /** Picks the reply on show to change it, or lets go of it with null. */
    val hold: (String?) -> Unit = {}, val twist: (Twist) -> Unit = {}, val refresh: () -> Unit = {},
    /** Moves to the next reply, or back. */
    val step: (Int) -> Unit = {},
    /** Opens or closes the modes. */
    val modes: (Boolean) -> Unit = {},
    val tick: () -> Unit = {},
    /** Whether the shape is at rest. Only then may the window blur what is behind it. */
    val settled: (Boolean) -> Unit = {},
    val place: (Place) -> Unit = {},
)

/**
 * The floating button, alive: it stretches to hold one reply at a time, and opens into a small wheel to change the
 * mode. Everything is a piece of clear glass, so the chat stays in sight.
 *
 * @param shown whether the window has already moved to where this belongs. Nothing is drawn until it has.
 * @param blurred whether the phone blurs what is behind the glass. Without that the glass has to be darker.
 */
@Composable
fun LineLayout(s: PanelState, a: LineActions, right: Boolean = true, thumb: Thumb? = null, shown: (Place) -> Boolean = { true }, blurred: Boolean = false, animate: Boolean = true) {
    val place = when {
        s.typing -> Place.ABOVE
        s.modes || s.held != null -> Place.WHEEL
        else -> Place.BUTTON
    }
    LaunchedEffect(place) { a.place(place) }
    CompositionLocalProvider(LocalBlurred provides blurred) {
        Box(Modifier.graphicsLayer { alpha = if (shown(place)) 1f else 0f }) {
            when {
                s.typing -> SayLine(s.instruction, a)
                s.modes || s.held != null -> key(s.held, s.mode == Mode.TRANSLATE) { Wheel(s, a, right, thumb, animate) }
                else -> ButtonLine(s, a, right, animate)
            }
        }
    }
}

private val LocalBlurred = staticCompositionLocalOf { false }
private val ROUND = 28.dp
/** Things that are let go swing back like something wet, not like something mechanical. */
private val Back = spring<Float>(dampingRatio = .55f, stiffness = 380f)

/**
 * Glass as a smooth drop: every point near the edge is tilted outwards and catches the light by how much it faces it.
 * The middle is flat and evenly tinted, so that words stay readable. At the very edge the light splits a little into
 * colours, as it does in thick glass.
 */
private const val GLASS = """
uniform float2 size;
uniform float2 corner;
uniform float round;
uniform float dp;
uniform float tint;
uniform float glint;
half4 main(float2 at) {
    float2 halfSize = size * .5;
    float2 p = at - corner - halfSize;
    float2 q = abs(p) - halfSize + round;
    float inside = -(length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - round) / dp;
    float2 n = max(q, 0.0);
    n = length(n) > .001 ? normalize(n) : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
    n *= float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    float facing = dot(n, normalize(float2(-.45, -.9)));
    float rim = exp(-pow(max(inside - .7, 0.0) / .75, 2.0));
    float glow = exp(-max(inside, 0.0) / 4.5);
    float lit = .16 + .62 * pow(max(facing, 0.0), 1.5) + .5 * pow(max(-facing, 0.0), 2.5);
    float spot = exp(-pow((at.x - corner.x - size.x * glint) / (size.x * .14 + 8.0 * dp), 2.0)) * max(-n.y, 0.0);
    float light = rim * lit + glow * (.05 + .16 * max(-facing, 0.0) + .07 * max(facing, 0.0)) + spot * (rim * .55 + glow * .13);
    light = min(light, 1.0);
    float3 split = float3(1.0 + .1 * n.x, 1.0, 1.0 - .1 * n.x) - .1 * rim;
    float3 base = mix(float3(.085, .085, .105), float3(.03, .03, .04), clamp(at.y / size.y, 0.0, 1.0));
    float a = tint * (1.0 - .22 * glow);
    float3 c = base * a * (1.0 - light) + clamp(split, 0.0, 1.0) * light;
    float alpha = a + light * (1.0 - a);
    return half4(half3(min(c, float3(alpha))), alpha);
}
"""

/**
 * Dark liquid glass over the chat, whatever theme the app has. From Android 13 it is drawn by [GLASS], before that by a plain tint with a bright rim.
 *
 * @param glint where along the top the glint sits, from 0 to 1. Read while drawing, so moving it costs little.
 */
@Composable
private fun Modifier.glass(shape: Shape, glint: () -> Float = { .24f }): Modifier {
    // Words from the chat must never be readable through the words of a reply.
    val blurred = LocalBlurred.current
    val tint by animateFloatAsState(if (blurred) .7f else .95f, if (blurred) tween(Motion.STANDARD) else snap(), label = "glass")
    val shader = remember { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) RuntimeShader(GLASS) else null }
    val brush = remember(shader) { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null) ShaderBrush(shader) else null }
    return clip(shape).drawWithContent {
        val outline = shape.createOutline(size, layoutDirection, this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null && brush != null) {
            val on = outline.bounds
            shader.setFloatUniform("size", on.width, on.height)
            shader.setFloatUniform("corner", on.left, on.top)
            shader.setFloatUniform("round", minOf(ROUND.toPx(), on.width / 2, on.height / 2))
            shader.setFloatUniform("dp", density)
            shader.setFloatUniform("tint", tint)
            shader.setFloatUniform("glint", glint())
            drawOutline(outline, brush)
            drawContent()
        } else {
            val light = Color.White
            drawOutline(outline, Color(0xFF101014).copy(alpha = tint))
            drawContent()
            drawOutline(outline, Brush.linearGradient(0f to light.copy(alpha = .75f), .3f to light.copy(alpha = .2f), .7f to light.copy(alpha = .1f), 1f to light.copy(alpha = .5f), end = Offset(size.width, size.height)), style = Stroke(2.dp.toPx()))
        }
    }
}

/**
 * How the glass moves: like a drop being pulled. It starts as the button, thins in the middle while it stretches,
 * and gives a little when it arrives. When what it holds changes size it flows to the new size the same way.
 */
private class Drop(animate: Boolean) {
    val flow = mutableFloatStateOf(if (animate) 0f else 1f)
    /** Changes with every new size, to start the movement. */
    val run = mutableIntStateOf(0)
    private var from: Size? = null
    private var to = Size.Zero
    /** What is on screen now, which may be halfway. */
    private var seen = Size.Zero

    fun resized(size: Size, animate: Boolean) {
        if (to != Size.Zero && size != to && animate) { from = seen; flow.floatValue = 0f; run.intValue++ }
        to = size
    }
    fun now(size: Size, density: Density): Size {
        val button = with(density) { ROUND.toPx() } * 2
        val start = from ?: Size(button, button)
        val p = flow.floatValue
        val on = p.coerceIn(0f, 1f)
        fun part(a: Float, b: Float) = minOf(a, b).let { it + (b - it) * on }
        // The window ends where the shape does, so instead of growing past its size it draws back a little.
        val give = if (from == null) with(density) { (p - 1f).coerceIn(0f, .12f) * 60.dp.toPx() } else 0f
        return Size(part(start.width, size.width) - give, part(start.height, size.height)).also { seen = it }
    }
    /** How thin the middle is, as a part of the height. Only a drop that leaves the button has a neck. */
    fun neck() = if (from == null) sin(PI.toFloat() * flow.floatValue.coerceIn(0f, 1f)) * .17f else 0f
    /** Words appear once there is room for them. */
    fun words() = ((flow.floatValue - .4f) / .5f).coerceIn(0f, 1f)
}

@Composable
private fun rememberDrop(a: LineActions, animate: Boolean): Drop {
    val drop = remember { Drop(animate) }
    LaunchedEffect(drop.run.intValue) {
        if (animate) {
            a.settled(false)
            animate(drop.flow.floatValue, 1f, animationSpec = spring(dampingRatio = .62f, stiffness = 260f, visibilityThreshold = .004f)) { v, _ -> drop.flow.floatValue = v }
        }
        a.settled(true)
    }
    return drop
}

/** The outline of a [Drop]. It stays attached on the side of the button, and in the middle of the height when [up]. */
private class DropShape(private val drop: Drop, private val right: Boolean, private val up: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val s = drop.now(size, density)
        val l = if (right) size.width - s.width else 0f
        val t = if (up) (size.height - s.height) / 2 else size.height - s.height
        val r = l + s.width
        val b = t + s.height
        val round = minOf(with(density) { ROUND.toPx() }, s.width / 2, s.height / 2)
        val straight = s.width - 2 * round
        val dip = if (straight > round) drop.neck() * s.height * 1.33f else 0f
        if (dip < .5f) return Outline.Rounded(RoundRect(l, t, r, b, CornerRadius(round)))
        return Outline.Generic(Path().apply {
            val d = round * 2
            moveTo(l + round, t)
            cubicTo(l + round + straight * .35f, t + dip, l + round + straight * .65f, t + dip, r - round, t)
            arcTo(Rect(r - d, t, r, t + d), 270f, 90f, false)
            lineTo(r, b - round)
            arcTo(Rect(r - d, b - d, r, b), 0f, 90f, false)
            cubicTo(l + round + straight * .65f, b - dip, l + round + straight * .35f, b - dip, l + round, b)
            arcTo(Rect(l, b - d, l + d, b), 90f, 90f, false)
            lineTo(l, t + round)
            arcTo(Rect(l, t, l + d, t + d), 180f, 90f, false)
            close()
        })
    }
}

/** Glass that flows out of the button. The glint runs along it as it opens, and leans with [tilt]. */
@Composable
private fun Modifier.drop(drop: Drop, right: Boolean, animate: Boolean, up: Boolean = false, tilt: () -> Float = { 0f }): Modifier {
    // Read here, so that the outline is made again for every step of the movement.
    val p = drop.flow.floatValue
    val shape = remember(p, right) { DropShape(drop, right, up) }
    return onSizeChanged { drop.resized(it.toSize(), animate) }.glass(shape) {
        val rest = if (right) .24f else .76f
        (if (right) 1f else 0f).let { it + (rest - it) * drop.flow.floatValue.coerceIn(0f, 1f) } + tilt()
    }
}

/** The button stretched to hold a reply, or the reason why there is none. */
@Composable
private fun ButtonLine(s: PanelState, a: LineActions, right: Boolean, animate: Boolean) {
    val c = LocalWing.current
    val aside = remember(s.at, s.suggestions.isEmpty()) { Animatable(0f) }
    val pull = remember { Animatable(0f) }
    val drop = rememberDrop(a, animate)
    val lean = with(LocalDensity.current) { 60.dp.toPx() }
    Column(Modifier.widthIn(max = if (s.problem != null) 340.dp else 324.dp).drop(drop, right, animate) { aside.value * .4f + pull.value / lean }.semantics { liveRegion = LiveRegionMode.Polite }) {
        if (s.problem != null) ProblemLine(s.problem, a, Modifier.graphicsLayer { alpha = drop.words() })
        else Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!right) Mark(a)
            val now = s.now
            Box(Modifier.weight(1f, fill = false).graphicsLayer { alpha = drop.words() }.padding(start = if (right) 14.dp else 0.dp, end = if (right) 0.dp else 14.dp)) {
                when {
                    s.stale -> Fresh(a)
                    now == null -> Writing(s)
                    else -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Words(s, now, a, aside, pull, Modifier.weight(1f, fill = false).graphicsLayer { alpha = 1f - abs(aside.value).coerceAtMost(1f) }) { text ->
                            Text(text, style = Type.body.copy(fontWeight = FontWeight.Medium), color = c.text, maxLines = 8, overflow = TextOverflow.Ellipsis)
                        }
                        Dots(s)
                    }
                }
            }
            if (right) Mark(a)
        }
        // The only explanation there is. It is shown once in the life of the app.
        if (s.tip && s.now != null && !s.stale && s.problem == null) Text("Tap to use it. Swipe up for another. Hold the W to change the mode.", Modifier.graphicsLayer { alpha = drop.words() }.padding(start = 22.dp, end = 18.dp, bottom = 12.dp), style = Type.small, color = c.text.copy(alpha = .82f))
    }
}

/** The W inside the glass. It opens the wheel. */
@Composable
private fun Mark(a: LineActions) = Box(Modifier.size(48.dp).clip(Soft.pill).combinedClickable(role = Role.Button, onClickLabel = "Change the mode", onLongClick = { a.modes(true) }, onClick = { a.modes(true) }), Alignment.Center) {
    Image(painterResource(R.drawable.w_front), "Modes", Modifier.size(35.dp))
}

/**
 * The words of the reply and everything a thumb can do with them: tap to use it, up and down for the other
 * replies, sideways to send it away, hold to change this one.
 */
@Composable
private fun Words(
    s: PanelState, now: String, a: LineActions, across: Animatable<Float, *>, pull: Animatable<Float, *>, modifier: Modifier, content: @Composable (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val act by rememberUpdatedState(a)
    Box(
        // One detector for tap, hold and swipe. It judges by how far the finger went from where it landed, so a swipe
        // on a phone that stutters is never taken for a tap.
        modifier.pointerInput(now) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                var level: Boolean? = null
                var moved = Offset.Zero
                // Counted by the touches themselves: on a phone that stutters, a tap handled late is still a tap.
                var heldFor = 0L
                var ended = false
                try {
                    while (!ended) {
                        val left = viewConfiguration.longPressTimeoutMillis - heldFor
                        val event = if (level != null) awaitPointerEvent() else withTimeoutOrNull(left.coerceAtLeast(1)) { awaitPointerEvent() }
                        if (event == null) {
                            ended = true
                            act.hold(now)
                            return@awaitEachGesture
                        }
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        heldFor = change.uptimeMillis - down.uptimeMillis
                        moved = change.position - down.position
                        // The first movement decides the direction, so a crooked swipe does one thing and not two.
                        if (level == null && moved.getDistance() > viewConfiguration.touchSlop) level = abs(moved.x) > abs(moved.y)
                        val x = (moved.x / (size.width * .5f)).coerceIn(-1f, 1f)
                        val y = moved.y
                        when (level) {
                            true -> scope.launch { across.snapTo(x) }
                            false -> scope.launch { pull.snapTo((y * .5f).coerceIn(-20.dp.toPx(), 20.dp.toPx())) }
                            null -> Unit
                        }
                        if (!change.pressed) {
                            ended = true
                            when {
                                level == null -> act.use(now)
                                level == true && abs(x) > .5f -> scope.launch { across.animateTo(if (x > 0) 1f else -1f, tween(Motion.QUICK)); act.close() }
                                level == true -> scope.launch { across.animateTo(0f, Back) }
                                else -> {
                                    scope.launch { pull.animateTo(0f, Back) }
                                    if (abs(y) > 14.dp.toPx()) act.step(if (y < 0) 1 else -1)
                                }
                            }
                        }
                    }
                } finally {
                    if (!ended) scope.launch { across.snapTo(0f); pull.snapTo(0f) }
                }
            }
        }
            .semantics(mergeDescendants = true) {
                onClick("Put it in the message box") { a.use(now); true }
                onLongClick("Change this reply") { a.hold(now); true }
                customActions = listOf(
                    CustomAccessibilityAction("Next reply") { a.step(1); true },
                    CustomAccessibilityAction("Close") { a.close(); true },
                )
            }.heightIn(min = 48.dp).padding(horizontal = 4.dp, vertical = 11.dp).graphicsLayer { translationY = pull.value },
        Alignment.CenterStart,
    ) {
        AnimatedContent(
            now,
            transitionSpec = { val way = if (s.forward) 1 else -1; slideInVertically(tween(Motion.STANDARD, easing = Motion.level)) { it * way } + fadeIn(tween(Motion.QUICK)) togetherWith slideOutVertically(tween(Motion.QUICK)) { -it * way } + fadeOut(tween(Motion.QUICK)) },
            contentAlignment = Alignment.CenterStart, label = "reply",
        ) { Box { content(it) } }
    }
}

/** Which of the replies is on show. One that is still being written is hollow. */
@Composable
private fun Dots(s: PanelState) {
    val c = LocalWing.current
    val n = if (s.working) maxOf(3, s.suggestions.size) else s.suggestions.size
    if (n > 1) Column(Modifier.padding(horizontal = 5.dp).clearAndSetSemantics {}, Arrangement.spacedBy(4.dp)) {
        repeat(n) { i -> Box(Modifier.size(5.dp).clip(Soft.pill).background(if (i == s.at) c.accent else c.text.copy(alpha = if (i < s.suggestions.size) .45f else .18f))) }
    }
}

@Composable
private fun Fresh(a: LineActions) = Row(Modifier.clip(Soft.pill).clickable(role = Role.Button, onClick = a.refresh).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
    Sign(Icons.Refresh, start = 0.dp)
    Says("New message", "Tap for fresh replies")
}

/** The icon that carries the meaning of a line, so that the words only have to confirm it. */
@Composable
private fun Sign(icon: ImageVector, start: Dp = 17.dp) = Icon(icon, null, Modifier.padding(start = start, end = 10.dp).size(24.dp), tint = LocalWing.current.accentText)

/** A few words to take in at once, and a quiet line under them. */
@Composable
private fun Says(title: String, detail: String?, modifier: Modifier = Modifier) {
    val c = LocalWing.current
    Column(modifier.padding(top = 7.dp, bottom = 7.dp, end = 10.dp)) {
        Text(title, style = Type.strong, color = c.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (detail != null) Text(detail, style = Type.small, color = c.text.copy(alpha = .75f), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Says which mode is being written, with a light running through its dots. */
@Composable
private fun Writing(s: PanelState, modifier: Modifier = Modifier) {
    val c = LocalWing.current
    val t by rememberInfiniteTransition(label = "writing").animateFloat(0f, 1f, infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart), label = "run")
    Row(modifier.heightIn(min = 48.dp).padding(horizontal = 4.dp).semantics(mergeDescendants = true) { contentDescription = "Writing replies" }, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Text(if (s.mode == Mode.REPLY) s.tone.label else s.mode.label, style = Type.label, color = c.text, maxLines = 1)
        Spacer(
            Modifier.size(44.dp, 7.dp).drawBehind {
                val r = size.height / 2
                for (k in 0 until 4) {
                    val at = Offset(r + k * (size.width - size.height) / 3, r)
                    val d = t * 7 - k
                    drawCircle(c.text.copy(alpha = .3f), r, at)
                    if (d in 0f..3f) drawCircle(c.accent, r, at, alpha = 1 - d / 3f)
                }
            },
        )
    }
}

private class Option(val label: String, val on: Boolean = false, val pick: () -> Unit)

/** What the wheel offers: ways to change the reply being held, a language, or the modes. */
private fun options(s: PanelState, a: LineActions): List<Option> = when {
    s.held != null -> Twist.entries.map { t -> Option(t.label) { a.twist(t) } } + Option("Copy") { a.copy(s.held); a.hold(null) }
    s.mode == Mode.TRANSLATE -> listOf(Option("Replies") { a.mode(Mode.REPLY) }) + LANGUAGES.map { l -> Option(l, l == s.language) { a.language(l) } }
    // Work on the user's own text comes first, but only when there is some.
    else -> (if (s.draft.isNullOrBlank()) emptyList() else Mode.entries.filter { it != Mode.REPLY }.map { m -> Option(m.label, s.mode == m) { a.mode(m) } }) +
        Tone.entries.map { t -> Option(t.label, s.mode == Mode.REPLY && s.tone == t) { a.tone(t) } }
}

private val WHEEL_ROW = 40.dp
/** Three lines and a hint of the next one on either side. The three buttons beside it fill the same height. */
val WHEEL_HEIGHT = 144.dp
/** Rows turned per row of finger travel, so that the last mode is one comfortable slide away. */
private const val WHEEL_GEAR = 1.7f

/** Lines stick to the lens and jump over the gap between two, so a finger that rests is nearly always on a word. */
internal fun click(at: Float): Float = at.roundToInt().let { val off = at - it; it + 16 * off.pow(5) }

/**
 * A small wheel that turns under the thumb. Letting go on a line picks it, whether the slide began on the wheel or
 * on the floating button ([thumb]). A tap on any line picks that one. It has no first or last line: it goes round, so
 * there is always something above and below, and nothing is more than a few lines away.
 */
@Composable
private fun Wheel(s: PanelState, a: LineActions, right: Boolean, thumb: Thumb?, animate: Boolean) {
    val c = LocalWing.current
    val all = options(s, a)
    val live by rememberUpdatedState(all)
    var start by remember { mutableIntStateOf(all.indexOfFirst { it.on }.coerceAtLeast(0)) }
    val turn = remember { Animatable(start.toFloat()) }
    val scope = rememberCoroutineScope()
    val act by rememberUpdatedState(a)
    val row = with(LocalDensity.current) { WHEEL_ROW.toPx() }
    val count = all.size
    /** How far line [i] is from the lens, the short way round. */
    fun away(i: Int, at: Float = turn.value) = (i - at).mod(count.toFloat()).let { if (it > count / 2f) it - count else it }
    var chosen by remember { mutableStateOf(false) }
    /** [to] counts on past the last line, once for every time round. */
    fun choose(to: Int) {
        if (chosen) return
        chosen = true
        val i = to.mod(count)
        scope.launch { turn.animateTo(to.toFloat(), spring(dampingRatio = .7f, stiffness = 700f, visibilityThreshold = .02f)); live[i].pick() }
    }
    /** The line that was last under the lens. */
    val passed = remember { mutableIntStateOf(start) }
    // The mode remembered for this chat is read while the wheel opens, and can arrive a moment after it.
    // The wheel then moves without a finger on it, which should not be felt or heard.
    val on = all.indexOfFirst { it.on }.coerceAtLeast(0)
    LaunchedEffect(on) { if (on != start && !chosen) { val to = turn.value + on - start; passed.intValue = to.roundToInt(); turn.snapTo(to); start = on } }
    LaunchedEffect(Unit) { snapshotFlow { turn.value.roundToInt() }.collect { if (it != passed.intValue) { passed.intValue = it; act.tick() } } }
    // A thumb that had already let go when the wheel came up did not see it, so it chose nothing.
    val held = remember { thumb != null && !thumb.up }
    LaunchedEffect(thumb) {
        if (!held || thumb == null || chosen) return@LaunchedEffect
        val to = start - thumb.y / row * WHEEL_GEAR
        if (!thumb.up) turn.snapTo(click(to)) else if (abs(thumb.y) > row / 3) choose(to.roundToInt())
    }
    val drop = rememberDrop(a, animate)
    val lean = { (turn.value - start) * .05f }
    val d = LocalDensity.current
    // Rows have a fixed height, so very large text settles for the largest size that fits.
    CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale.coerceAtMost(1.2f))) {
        // Centred on the button's side, where the thumb is.
        Row(Modifier.width(196.dp).height(WHEEL_HEIGHT).drop(drop, right, animate, up = true, tilt = lean).graphicsLayer { alpha = drop.words() }, verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.weight(1f).fillMaxHeight().pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val from = turn.value
                        var slid = false
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            val y = change.position.y - down.position.y
                            if (abs(y) > viewConfiguration.touchSlop) slid = true
                            val to = from - y / row * WHEEL_GEAR
                            if (change.pressed) { if (slid) scope.launch { if (!chosen) turn.snapTo(click(to)) } }
                            else {
                                choose((if (slid) to else from + (down.position.y - size.height / 2f) / row).roundToInt())
                                break
                            }
                        }
                    }
                },
                Alignment.Center,
            ) {
                // The lens. Whatever is under it is chosen.
                // Between two lines it draws out tall and narrow, and on a line it relaxes again.
                Box(
                    Modifier.fillMaxWidth().padding(start = 8.dp).height(WHEEL_ROW).graphicsLayer {
                        val between = abs(turn.value - turn.value.roundToInt())
                        scaleX = 1f - between * .16f; scaleY = 1f + between * .26f
                    }.lens(c.text),
                )
                all.forEachIndexed { i, o ->
                    val near = turn.value.roundToInt().mod(count) == i
                    Text(
                        o.label,
                        Modifier.padding(start = 8.dp).graphicsLayer {
                            val away = away(i)
                            translationY = away * row * (1f - abs(away) * .05f)
                            alpha = (1f - abs(away).pow(2.5f) * .2f).coerceIn(0f, 1f)
                            scaleX = (1.08f - abs(away) * .13f).coerceAtLeast(.5f); scaleY = scaleX
                        }.semantics { selected = o.on; onClick("Choose") { choose((turn.value + away(i)).roundToInt()); true } },
                        style = Type.strong, color = if (near) c.accentText else c.text, maxLines = 1,
                    )
                }
            }
            Column(Modifier.width(52.dp).fillMaxHeight(), Arrangement.Center, Alignment.CenterHorizontally) {
                if (s.held != null) IconAction(Icons.Close, "Leave it as it is") { a.hold(null) }
                else {
                    if (s.suggestions.isNotEmpty()) IconAction(Icons.Refresh, "Other replies", a.others)
                    IconAction(Icons.Pen, "Say what you want") { a.typing(true) }
                    IconAction(Icons.Close, "Close", a.close)
                }
            }
        }
    }
}

/** The clear bead that marks what can be picked: the line under the thumb on the wheel, and the button of a problem. */
private fun Modifier.lens(light: Color) = clip(Soft.pill).background(Brush.verticalGradient(0f to light.copy(alpha = .2f), .5f to light.copy(alpha = .07f), 1f to light.copy(alpha = .16f)))
    .border(1.dp, Brush.linearGradient(0f to light.copy(alpha = .7f), .4f to light.copy(alpha = .12f), 1f to light.copy(alpha = .4f)), Soft.pill)

/** Lets a test hold the countdown still. */
internal val LocalClock = staticCompositionLocalOf<() -> Long> { System::currentTimeMillis }

/** Why there is no reply: a sign, a few words, and at most one thing to do. */
@Composable
private fun ProblemLine(p: Problem, a: LineActions, modifier: Modifier = Modifier) {
    val clock = LocalClock.current
    var now by remember(p) { mutableLongStateOf(clock()) }
    LaunchedEffect(p) { while (p.waiting(now)) { delay(p.tick(now)); now = clock() } }
    // Said once. The numbers that change afterwards are only for the eye.
    val spoken = remember(p) { p.spoken(now) }
    Row(modifier.heightIn(min = 56.dp).padding(end = Space.hair), verticalAlignment = Alignment.CenterVertically) {
        // While Wingman is about to try again the ring stays, so that nothing jumps in between.
        if (p.counting(now) || p.auto) Countdown(p, now) else Sign(sign(p.kind))
        Says(p.title, p.detail(now), Modifier.weight(1f, fill = false).clearAndSetSemantics { contentDescription = spoken })
        p.action(now)?.let { label -> LineButton(label, if (p.fix(now) == Problem.Fix.OPEN) ({ p.link?.let(a.open) ?: Unit }) else a.retry) }
        IconAction(Icons.Close, "Close", a.close)
    }
}

private fun sign(kind: Problem.Kind): ImageVector = when (kind) {
    Problem.Kind.BUSY, Problem.Kind.LIMIT, Problem.Kind.DAILY -> Icons.Clock
    Problem.Kind.NO_PROVIDER -> Icons.Add
    Problem.Kind.KEY -> Icons.Key
    Problem.Kind.SETUP -> Icons.Settings
    Problem.Kind.OFFLINE -> Icons.Offline
    Problem.Kind.FAILED -> Icons.Alert
    Problem.Kind.MEMORY_OFF, Problem.Kind.MEMORY_LOST -> Icons.Hidden
    Problem.Kind.SAME_NAME -> Icons.People
}

/** The seconds that are left, in a ring that runs out with them. It moves once a second. */
@Composable
private fun Countdown(p: Problem, now: Long) {
    val c = LocalWing.current
    val left by animateFloatAsState(p.left(now), tween(Motion.QUICK), label = "left")
    // The ring does not grow with the phone's text size, so the number in it must not either.
    val fixed = with(LocalDensity.current) { 14.dp.toSp() }
    Box(
        Modifier.padding(start = 10.dp, end = 10.dp).size(36.dp).clearAndSetSemantics {}.drawBehind {
            val line = 3.dp.toPx()
            val at = Offset(line / 2, line / 2)
            val round = Size(size.width - line, size.height - line)
            drawArc(c.text.copy(alpha = .18f), 0f, 360f, false, at, round, style = Stroke(line))
            if (left > 0f) drawArc(c.accent, -90f, 360f * left, false, at, round, style = Stroke(line, cap = StrokeCap.Round))
        },
        Alignment.Center,
    ) { Text("${p.seconds(now)}", style = Type.label.copy(fontSize = fixed, lineHeight = fixed), color = c.text, maxLines = 1) }
}

/** The one thing to do about a problem. As high as the lines of the wheel, with room around it for a finger. */
@Composable
private fun LineButton(label: String, onClick: () -> Unit) {
    val c = LocalWing.current
    val source = remember { MutableInteractionSource() }
    Box(Modifier.gives(source).clickable(source, null, role = Role.Button, onClick = onClick).widthIn(min = 48.dp).heightIn(min = 48.dp), Alignment.Center) {
        Box(Modifier.heightIn(min = 36.dp).lens(c.text).padding(horizontal = 14.dp), Alignment.Center) { Text(label, style = Type.label, color = c.text, maxLines = 1) }
    }
}

@Composable
private fun SayLine(start: String, a: LineActions) {
    // The field owns its text. Going through the session and back could lose fast typing.
    var text by remember { mutableStateOf(start) }
    val c = LocalWing.current
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val ready = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(ready) { if (ready) { runCatching { focus.requestFocus() }; keyboard?.show() } }
    val hint = "Say what you want, e.g. I'll be late"
    LaunchedEffect(Unit) { a.settled(true) }
    Row(Modifier.fillMaxWidth().height(56.dp).glass(RoundedCornerShape(ROUND)).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(Icons.Close, "Cancel") { a.typing(false) }
        BasicTextField(
            text, { text = it; a.instruction(it) }, Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = hint },
            textStyle = Type.body.copy(color = c.text), cursorBrush = SolidColor(c.accent), singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { a.write() }),
            decorationBox = { inner -> Box { if (text.isEmpty()) Text(hint, style = Type.body, color = c.text.copy(alpha = .6f), maxLines = 1, overflow = TextOverflow.Ellipsis); inner() } },
        )
        IconAction(Icons.Up, "Write it", a.write)
    }
}

/** The stretched button without its behaviour, for showing the idea inside the app. */
@Composable
fun LineSample(replies: List<String>, modifier: Modifier = Modifier) = Box(modifier.clearAndSetSemantics { contentDescription = "Suggested reply: ${replies.first()}" }) {
    ButtonLine(PanelState("", suggestions = replies.map { Suggestion("natural", it) }), LineActions(), right = true, animate = false)
    // Keeps the sample from reacting to touch.
    Box(Modifier.matchParentSize().pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } })
}
