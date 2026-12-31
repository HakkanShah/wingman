package com.hakkanshah.wingman.ui.brand

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.hakkanshah.wingman.R
import com.hakkanshah.wingman.overlay.SoundPlayer
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Motion
import com.hakkanshah.wingman.ui.theme.Type
import kotlin.math.abs
import kotlinx.coroutines.delay

/** What the mark notices of the page it is on, and what the page notices of the mark. */
class Attention {
    internal var page: LayoutCoordinates? = null
    internal var mark: LayoutCoordinates? = null
    internal var finger: Offset? = null
    /** How glad it is, from 0 to 1. */
    var joy by mutableFloatStateOf(0f)
        internal set
    /** What it answered to the last touch, and how often it has answered. */
    internal var line by mutableStateOf("")
    internal var said by mutableIntStateOf(0)

    /** The finger as seen from the middle of the mark, where 1 is as far as it can turn. */
    internal fun seen(): Offset? {
        val at = finger ?: return null
        val page = page?.takeIf { it.isAttached } ?: return null
        val mark = mark?.takeIf { it.isAttached } ?: return null
        val from = mark.localPositionOf(page, at)
        return Offset((from.x / mark.size.width - .5f) * 1.3f, (from.y / mark.size.height - .5f) * .7f)
    }
}

/** Lets the mark follow a finger anywhere on this page. It only looks on: every touch still goes where it was meant to. */
fun Modifier.noticedBy(attention: Attention) = onGloballyPositioned { attention.page = it }.pointerInput(attention) {
    awaitPointerEventScope {
        try {
            while (true) attention.finger = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.pressed }?.position
        } finally { attention.finger = null }
    }
}

/** They fly in once when the app is opened, and greet when someone comes back after a while. */
private var seenAt = 0L

/**
 * The mark as something alive, see [Mind]. Swipe across it to spin it, rub it, tap it or hold it. Moving up and down
 * still scrolls the page, and makes it jump. [news] is anything that changes when a message comes in.
 */
@Composable
fun Emblem3D(awake: Boolean, haptics: Boolean, sounds: Boolean, attention: Attention, news: Any?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val dark = LocalWing.current.dark
    val touch = LocalHapticFeedback.current
    val buzz by rememberUpdatedState(haptics)
    var broken by remember { mutableStateOf(false) }
    val view = remember {
        // Fresh from the opening shot it is still the same one.
        val given = Shot.mind.also { Shot.mind = null }
        MarkView(context, given) { broken = true }.apply {
            if (given == null) { mind.awake = awake; if (seenAt == 0L) mind.arrive() }
            finger = attention::seen
            onJoy = { attention.joy = it }
            mind.tell = { attention.line = it; attention.said++ }
            mind.feel = { f ->
                if (buzz) touch.performHapticFeedback(when (f) { Mind.Feel.TICK -> HapticFeedbackType.SegmentFrequentTick; Mind.Feel.SOFT -> HapticFeedbackType.ContextClick; Mind.Feel.FIRM -> HapticFeedbackType.LongPress })
            }
        }
    }
    // Not read into memory at all when sounds are off.
    val shot = Shot.playing
    DisposableEffect(view, sounds, shot) {
        val player = if (sounds && !shot) SoundPlayer(context.applicationContext, voice) else null
        // What it was in the middle of is cut short by what it does next, as a voice would be.
        var last = 0
        view.mind.say = { what, pitch -> player?.let { it.stop(last); last = it.play(what.ordinal, pitch) } }
        onDispose { view.mind.say = { _, _ -> }; player?.release() }
    }
    LifecycleResumeEffect(view) {
        view.resume()
        if (seenAt != 0L && SystemClock.elapsedRealtime() - seenAt > 20_000) view.mind.greet()
        seenAt = SystemClock.elapsedRealtime()
        onPauseOrDispose { seenAt = SystemClock.elapsedRealtime(); view.pause() }
    }
    val before = remember { arrayOf(news) }
    LaunchedEffect(news) { if (before[0] != news) { before[0] = news; view.mind.news() } }
    Box(modifier.size(300.dp, MarkView.TALL.dp).onGloballyPositioned { attention.mark = it; if (Shot.playing) Shot.landing = it.boundsInRoot() }.graphicsLayer { alpha = if (Shot.playing) 0f else 1f }.pointerInput(view) { play(view) }, Alignment.Center) {
        // A phone whose graphics driver refuses gets the same mark as a picture.
        if (broken) Image(painterResource(if (dark) R.drawable.w_night else R.drawable.w_day), null, Modifier.fillMaxWidth(.82f), alpha = if (awake) 1f else .45f)
        // The picture is larger than the place it takes, so that nothing is cut off when it jumps or throws sparks.
        else AndroidView({ view }, Modifier.requiredSize(360.dp, MarkView.HIGH.dp)) { if (!shot) it.mind.awake = awake; it.dark = dark; it.wake() }
    }
}

/** Tells a tap, a hold and a swipe across apart. A move up or down belongs to the page. */
private suspend fun PointerInputScope.play(view: MarkView) = awaitEachGesture {
    val mind = view.mind
    val down = awaitFirstDown()
    view.wake()
    var held = false
    var dragging = false
    try {
        var before = down.uptimeMillis
        while (true) {
            val event = if (held || dragging) awaitPointerEvent() else withTimeoutOrNull(HOLD - (before - down.uptimeMillis).coerceIn(0, HOLD - 1)) { awaitPointerEvent() }
            if (event == null) { held = true; mind.hold(); view.wake(); continue }
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                if (!held && !dragging && !change.isConsumed) {
                    change.consume()
                    val x = down.position.x / size.width
                    mind.tap(x > .5f, (if (x > .5f) x - .75f else x - .25f) * 4, down.position.y / size.height)
                }
                break
            }
            if (change.isConsumed) break
            val moved = change.position - down.position
            if (!held && !dragging && moved.getDistance() > viewConfiguration.touchSlop) {
                if (abs(moved.x) <= abs(moved.y)) { if (moved.y < 0) mind.flick(); break }
                dragging = true
                mind.grab()
            }
            if (dragging) mind.drag(change.positionChange().x / size.width, (change.uptimeMillis - before) / 1000f)
            if (held || dragging) change.consume()
            view.wake()
            before = change.uptimeMillis
        }
    } finally {
        mind.release()
        mind.letGo()
        view.wake()
    }
}

/** What the mark says when it is touched. It has a place of its own, so nothing on the page moves for it. */
@Composable
fun Reply3D(attention: Attention, modifier: Modifier = Modifier) {
    val said = attention.said
    var shown by remember { mutableStateOf(false) }
    // Only what is said while this page is open, and not again when coming back to it.
    val before = remember { intArrayOf(said) }
    LaunchedEffect(said) {
        if (said == before[0]) return@LaunchedEffect
        before[0] = said
        shown = true
        delay(1_900)
        shown = false
    }
    val there by animateFloatAsState(if (shown) 1f else 0f, if (shown) spring(dampingRatio = .6f, stiffness = 500f) else tween(Motion.STANDARD, easing = Motion.level), label = "line")
    Text(attention.line, modifier.graphicsLayer { alpha = there.coerceIn(0f, 1f); translationY = (1 - there) * 8.dp.toPx(); scaleX = .92f + .08f * there; scaleY = scaleX }, style = Type.strong, textAlign = TextAlign.Center, maxLines = 1)
}

private const val HOLD = 320L

/** In the order of [Mind.Say]. */
private val voice = listOf(R.raw.w_boop, R.raw.w_giggle, R.raw.w_wee, R.raw.w_purr, R.raw.w_crouch, R.raw.w_leap, R.raw.w_huff, R.raw.w_dizzy, R.raw.w_wake, R.raw.w_sigh)
