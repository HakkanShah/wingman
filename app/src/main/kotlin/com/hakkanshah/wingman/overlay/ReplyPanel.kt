package com.hakkanshah.wingman.overlay

import com.hakkanshah.wingman.ui.components.gives
import com.hakkanshah.wingman.ui.components.fadingEnds
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hakkanshah.wingman.R
import com.hakkanshah.wingman.core.context.Tone
import com.hakkanshah.wingman.core.context.Twist
import com.hakkanshah.wingman.ui.components.IconAction
import com.hakkanshah.wingman.ui.components.Icons
import com.hakkanshah.wingman.ui.components.PrimaryButton
import com.hakkanshah.wingman.ui.theme.FlightShape
import com.hakkanshah.wingman.ui.theme.Ink
import com.hakkanshah.wingman.ui.theme.LEAN
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Motion
import com.hakkanshah.wingman.ui.theme.Type
import com.hakkanshah.wingman.ui.theme.leanShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private val LANGUAGES = listOf("English", "Hindi", "Hinglish", "Bengali", "Banglish", "Urdu", "Marathi", "Tamil", "Telugu", "Spanish", "Arabic")
private val CARD_LEAN = 14.dp

class PanelActions(
    val close: () -> Unit = {}, val use: (String) -> Unit = {}, val copy: (String) -> Unit = {}, val providers: () -> Unit = {},
    val tone: (Tone) -> Unit = {}, val mode: (Mode) -> Unit = {}, val language: (String) -> Unit = {},
    /** Opens or closes the line for telling Wingman what to say. The window needs the keyboard only then. */
    val typing: (Boolean) -> Unit = {}, val instruction: (String) -> Unit = {}, val write: () -> Unit = {},
    val retry: () -> Unit = {}, val others: () -> Unit = {},
    /** Picks one reply to change, or lets go of it with null. */
    val hold: (String?) -> Unit = {}, val twist: (Twist) -> Unit = {}, val refresh: () -> Unit = {},
)

@Composable
fun ReplyPanel(session: ReplySession, a: PanelActions) {
    val s by session.state.collectAsState()
    PanelLayout(s, a)
}

/**
 * Three replies flying in formation over the chat. There is no sheet and no dimmed screen: each reply is a
 * slanted card just above the message box, one tap drops it in, and the strip underneath changes how
 * they sound. The right edges line up along one slope, which is why every card steps to the left.
 */
@Composable
fun PanelLayout(s: PanelState, a: PanelActions, animate: Boolean = true) {
    var picked by remember(s.suggestions) { mutableStateOf<Int?>(null) }
    val room = with(LocalDensity.current) { (LocalWindowInfo.current.containerSize.height * .5f).toDp() }.coerceAtLeast(260.dp)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        // While the user types an instruction the old replies would only hide the chat.
        if (!s.typing) Column(
            Modifier.fillMaxWidth().heightIn(max = room).verticalScroll(rememberScrollState()).semantics { liveRegion = LiveRegionMode.Polite },
            Arrangement.spacedBy(6.dp), Alignment.End,
        ) {
            s.suggestions.forEachIndexed { i, r ->
                key(r.text) { Flight(i, picked, animate) { ReplyCard(r.text, first = if (s.held == null) i == 0 && !s.stale else s.held == r.text, dim = if (s.held == null) s.stale else s.held != r.text, onHold = { a.hold(r.text) }) { if (picked == null) { picked = i; a.use(r.text) } } } }
            }
            if (s.working) for (i in s.suggestions.size until 3) Pending(i)
            s.problem?.let { ProblemCard(it, a) }
            if (s.stale) Note("New message. Tap for fresh replies", a.refresh)
            else if (s.tip && !s.working && s.suggestions.isNotEmpty()) Note("Almost right? Hold a reply to change it")
        }
        Spacer(Modifier.height(6.dp))
        when { s.typing -> SayLine(s.instruction, a); s.held != null -> ChangeStrip(s.held, a); else -> Strip(s, a) }
    }
}

/** The same three cards without the behaviour, for explaining the idea inside the app. */
@Composable
fun FormationSample(replies: List<String>) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.End) {
    replies.forEachIndexed { i, t -> Box(Modifier.padding(end = step(i))) { ReplyCard(t, first = i == 0) } }
}

/** The button on its way past with one reply. Tapping the reply uses it, tapping the button opens all three. */
@Composable
fun PeekLayout(text: String, onUse: () -> Unit, onMore: () -> Unit, onDismiss: () -> Unit = {}, animate: Boolean = true) {
    val aside = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val rise = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(Motion.STANDARD + 120, easing = Motion.level)) }
    Row(
        Modifier.padding(end = 6.dp).graphicsLayer { alpha = rise.value * (1f - (abs(aside.value) / size.width).coerceIn(0f, 1f)); translationY = (1f - rise.value) * 56.dp.toPx(); translationX = aside.value }
            .pointerInput(Unit) {
                fun settle() = scope.launch {
                    if (abs(aside.value) > size.width / 4f) { aside.animateTo(if (aside.value > 0) size.width.toFloat() else -size.width.toFloat(), tween(Motion.QUICK)); onDismiss() } else aside.animateTo(0f, tween(Motion.QUICK))
                }
                detectHorizontalDragGestures(onDragEnd = { settle() }, onDragCancel = { settle() }) { e, by -> e.consume(); scope.launch { aside.snapTo(aside.value + by) } }
            }.semantics { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(2.dp), Alignment.Bottom,
    ) {
        // A long reply gives way to the button, never the other way round.
        Box(Modifier.weight(1f, fill = false)) { ReplyCard(text, first = false, onUse = onUse) }
        Box(Modifier.size(50.dp).clip(FlightShape).background(Ink).border(1.5.dp, Color(0xFF48484C), FlightShape).clickable(role = Role.Button, onClickLabel = "Show all replies", onClick = onMore), Alignment.Center) {
            Image(painterResource(R.drawable.ic_mark), "Wingman", Modifier.size(28.dp))
        }
    }
}

private fun step(i: Int): Dp = 8.dp + 11.dp * i

/** Slides a card in from the button's side, and drops the picked one towards the message box. */
@Composable
private fun Flight(i: Int, picked: Int?, animate: Boolean, content: @Composable () -> Unit) {
    val arrive = remember { Animatable(if (animate) 0f else 1f) }
    val leave = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(i * 45L); arrive.animateTo(1f, tween(Motion.STANDARD, easing = Motion.level)) }
    LaunchedEffect(picked) { if (picked != null) launch { leave.animateTo(1f, tween(Motion.QUICK, easing = if (picked == i) Motion.climb else LinearEasing)) } }
    Box(
        Modifier.padding(end = step(i)).graphicsLayer {
            alpha = arrive.value * (1f - leave.value)
            translationX = (1f - arrive.value) * 90.dp.toPx()
            if (picked == i) { translationY = leave.value * (140 - i * 45).dp.toPx(); scaleX = 1f - leave.value * .15f; scaleY = scaleX }
        },
    ) { content() }
}

@Composable
private fun ReplyCard(text: String, first: Boolean, dim: Boolean = false, onHold: (() -> Unit)? = null, onUse: (() -> Unit)? = null) {
    val c = LocalWing.current
    val shape = remember { leanShape(CARD_LEAN) }
    val source = remember { MutableInteractionSource() }
    // The shadow lifts a pale card off a pale chat. On black it would not be seen.
    Box(
        Modifier.gives(source).then(if (c.dark || onUse == null) Modifier else Modifier.shadow(4.dp, shape)).widthIn(min = 110.dp, max = 320.dp).clip(shape).background(if (first) c.accent else c.ground)
            .then(if (first) Modifier else Modifier.border(1.dp, if (c.dark) c.muted.copy(alpha = .45f) else c.line, shape))
            .then(if (onUse == null) Modifier else Modifier.combinedClickable(source, LocalIndication.current, role = Role.Button, onClickLabel = "Put it in the message box", onLongClickLabel = "Change it".takeIf { onHold != null }, onLongClick = onHold, onClick = onUse))
            .heightIn(min = 48.dp).padding(horizontal = 24.dp, vertical = 12.dp),
        Alignment.CenterStart,
    ) { Text(text, style = if (first) Type.strong else Type.body, color = if (first) c.onAccent else if (dim) c.muted else c.text) }
}

/** One small line under the replies, readable on any chat background. */
@Composable
private fun Note(text: String, onClick: (() -> Unit)? = null) {
    val c = LocalWing.current
    val shape = remember { leanShape(9.dp) }
    Box(
        Modifier.padding(end = 8.dp).clip(shape).background(if (onClick == null) c.ground else c.accent).then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp))
            .padding(horizontal = 18.dp, vertical = 8.dp),
        Alignment.Center,
    ) { Text(text, style = Type.label, color = if (onClick == null) c.muted else c.onAccent) }
}

/** An empty card with slanted dashes running through it while its reply is being written. */
@Composable
private fun Pending(i: Int) {
    val c = LocalWing.current
    val shape = remember { leanShape(CARD_LEAN) }
    val t by rememberInfiniteTransition(label = "pending").animateFloat(0f, 1f, infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart), label = "run")
    Box(
        Modifier.padding(end = step(i)).size((230 - i * 38).dp, 48.dp).clip(shape).background(c.ground).border(1.dp, if (c.dark) c.muted.copy(alpha = .45f) else c.line, shape)
            .semantics { contentDescription = if (i == 0) "Writing replies" else "" }.padding(horizontal = 24.dp),
        Alignment.CenterStart,
    ) {
        Spacer(
            Modifier.fillMaxWidth().height(12.dp).drawBehind {
                val step = size.height * 1.7f
                val n = (size.width / step).toInt()
                val head = t * (n + 5) - i * .6f
                for (k in 0 until n) {
                    val d = head - k
                    val path = Path().apply {
                        val x = k * step; val lean = size.height * LEAN * 1.7f; val w = step * .62f
                        moveTo(x + lean, 0f); lineTo(x + w, 0f); lineTo(x + w - lean, size.height); lineTo(x, size.height); close()
                    }
                    drawPath(path, c.line)
                    if (d in 0f..4f) drawPath(path, c.accent, alpha = 1 - d / 4f)
                }
            },
        )
    }
}

@Composable
private fun ProblemCard(p: Problem, a: PanelActions) {
    val c = LocalWing.current
    val shape = remember { leanShape(CARD_LEAN) }
    Column(Modifier.padding(end = step(0)).widthIn(max = 330.dp).clip(shape).background(c.ground).border(1.dp, if (c.dark) c.muted.copy(alpha = .45f) else c.line, shape).padding(horizontal = 26.dp, vertical = 16.dp)) {
        Text(p.text, style = Type.body)
        when (p.fix) {
            Fix.RETRY -> PrimaryButton("Try again", Modifier.padding(top = 12.dp), onClick = a.retry)
            Fix.PROVIDERS -> PrimaryButton("Set up providers", Modifier.padding(top = 12.dp), onClick = a.providers)
            Fix.NONE -> Unit
        }
    }
}

/** The one row of controls. Each word rewrites the three replies straight away. */
@Composable
private fun Strip(s: PanelState, a: PanelActions) = Bar {
    IconAction(Icons.Refresh, "Show other replies", a.others)
    val scroll = rememberScrollState()
    Row(Modifier.weight(1f).fadingEnds(scroll).horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
        if (s.mode == Mode.TRANSLATE) {
            Word("Back", false) { a.mode(Mode.REPLY) }
            LANGUAGES.forEach { l -> Word(l, l == s.language, find = true) { a.language(l) } }
        } else {
            // Work on the user's own text comes first, but only when there is some.
            if (!s.draft.isNullOrBlank()) Mode.entries.filter { it != Mode.REPLY }.forEach { m -> Word(m.label, s.mode == m) { a.mode(m) } }
            Tone.entries.forEach { t -> Word(t.label, s.mode == Mode.REPLY && s.tone == t, find = s.draft.isNullOrBlank()) { a.tone(t) } }
        }
    }
    IconAction(Icons.Pen, "Tell it what to say") { a.typing(true) }
    IconAction(Icons.Close, "Close", a.close)
}

/** What can be done with the one reply being held. */
@Composable
private fun ChangeStrip(text: String, a: PanelActions) = Bar {
    val scroll = rememberScrollState()
    Row(Modifier.weight(1f).padding(start = 6.dp).fadingEnds(scroll).horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
        Twist.entries.forEach { t -> Word(t.label, false) { a.twist(t) } }
        Word("Copy", false) { a.copy(text); a.hold(null) }
    }
    IconAction(Icons.Close, "Leave it as it is") { a.hold(null) }
}

/** One choice in the strip. The current one sits on its own small wing, and [find] scrolls it into sight. */
@Composable
private fun Word(label: String, on: Boolean, find: Boolean = false, onClick: () -> Unit) {
    val c = LocalWing.current
    val sight = remember { BringIntoViewRequester() }
    LaunchedEffect(on, find) { if (on && find) sight.bringIntoView() }
    val back by animateColorAsState(if (on) c.raised else c.raised.copy(alpha = 0f), tween(Motion.QUICK), label = "word")
    Box(Modifier.fillMaxHeight().bringIntoViewRequester(sight).selectable(on, role = Role.Tab, onClick = onClick).padding(vertical = 7.dp).clip(FlightShape).background(back).padding(horizontal = 12.dp), Alignment.Center) {
        Text(label, style = if (on) Type.label else Type.label.copy(fontWeight = FontWeight.Medium), color = if (on) c.accentText else c.muted, maxLines = 1)
    }
}

@Composable
private fun SayLine(start: String, a: PanelActions) {
    // The field owns its text. Going through the session and back could lose fast typing.
    var text by remember { mutableStateOf(start) }
    val c = LocalWing.current
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val ready = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(ready) { if (ready) { runCatching { focus.requestFocus() }; keyboard?.show() } }
    val hint = "Say what you want, e.g. I'll be late"
    Bar {
        IconAction(Icons.Close, "Cancel") { a.typing(false) }
        BasicTextField(
            text, { text = it; a.instruction(it) }, Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = hint },
            textStyle = Type.body.copy(color = c.text), cursorBrush = SolidColor(c.accent), singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { a.write() }),
            decorationBox = { inner -> Box { if (text.isEmpty()) Text(hint, style = Type.body, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis); inner() } },
        )
        IconAction(Icons.Up, "Write it", a.write)
    }
}

@Composable
private fun Bar(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val c = LocalWing.current
    val shape = remember { leanShape(10.dp) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp).height(48.dp).clip(shape).background(c.ground).border(1.dp, if (c.dark) c.muted.copy(alpha = .45f) else c.line, shape).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically, content = content,
    )
}
