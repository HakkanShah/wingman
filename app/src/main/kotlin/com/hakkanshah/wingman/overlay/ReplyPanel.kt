package com.hakkanshah.wingman.overlay

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hakkanshah.wingman.core.context.Tone
import com.hakkanshah.wingman.ui.components.Field
import com.hakkanshah.wingman.ui.components.IconAction
import com.hakkanshah.wingman.ui.components.Icons
import com.hakkanshah.wingman.ui.components.PrimaryButton
import com.hakkanshah.wingman.ui.components.Rule
import com.hakkanshah.wingman.ui.components.Tabs
import com.hakkanshah.wingman.ui.components.TextAction
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Motion
import com.hakkanshah.wingman.ui.theme.Space
import com.hakkanshah.wingman.ui.theme.Type
import com.hakkanshah.wingman.ui.theme.climbShape

private val LANGUAGES = listOf("English", "Hindi", "Hinglish", "Bengali", "Banglish", "Urdu", "Marathi", "Tamil", "Telugu", "Spanish", "Arabic")

@Composable
fun ReplyPanel(session: ReplySession, onClose: () -> Unit, onUse: (text: String, overDraft: Boolean, append: Boolean) -> Unit, onCopy: (String) -> Unit, onProviders: () -> Unit) {
    val s by session.state.collectAsState()
    PanelLayout(s, PanelActions(onClose, onUse, onCopy, onProviders, session::setTone, session::setMode, session::setInstruction, session::setLanguage, { session.generate() }, session::regenerate, session::edit, session::editText, session::cancelEdit))
}

class PanelActions(
    val close: () -> Unit = {}, val use: (String, Boolean, Boolean) -> Unit = { _, _, _ -> }, val copy: (String) -> Unit = {}, val providers: () -> Unit = {},
    val tone: (Tone) -> Unit = {}, val mode: (Mode) -> Unit = {}, val instruction: (String) -> Unit = {}, val language: (String) -> Unit = {},
    val generate: () -> Unit = {}, val regenerate: () -> Unit = {}, val edit: (Int) -> Unit = {}, val editText: (String) -> Unit = {}, val cancelEdit: () -> Unit = {},
)

@Composable
fun PanelLayout(s: PanelState, a: PanelActions, animate: Boolean = true) {
    val c = LocalWing.current
    val shown = remember { MutableTransitionState(!animate).apply { targetState = true } }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .32f)).clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Close", onClick = a.close), Alignment.BottomCenter) {
        AnimatedVisibility(shown, enter = slideInVertically(tween(Motion.STANDARD, easing = Motion.level)) { it / 3 } + fadeIn(tween(Motion.QUICK))) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * .82f).dp).clip(climbShape(LocalDensity.current)).background(c.ground)
                    .clickable(remember { MutableInteractionSource() }, null) {}.imePadding().navigationBarsPadding(),
            ) {
                Row(Modifier.fillMaxWidth().padding(start = Space.edge, end = 10.dp, top = 34.dp, bottom = Space.snug), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.title, Modifier.semantics { heading() }, style = Type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (s.memory.isNotEmpty()) Text(s.memory, Modifier.padding(top = 2.dp), style = Type.small, color = c.muted)
                    }
                    IconAction(Icons.Close, "Close", a.close)
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    when {
                        s.conflict != null -> DraftConflict(s.conflict, a)
                        s.editing != null -> Editor(s.editing.second, a)
                        else -> Replies(s, a)
                    }
                }
            }
        }
    }
}

@Composable
private fun Replies(s: PanelState, a: PanelActions) {
    val c = LocalWing.current
    s.latest?.takeIf { s.mode == Mode.REPLY }?.let {
        Text("“$it”", Modifier.padding(horizontal = Space.edge).padding(bottom = Space.snug), style = Type.small, color = c.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        s.suggestions.forEachIndexed { i, r -> Rule(); SuggestionRow(r.text, first = i == 0, a, i) }
        if (s.working) repeat((3 - s.suggestions.size).coerceAtLeast(0)) { Rule(); Pending(it + s.suggestions.size) }
        s.problem?.let { p ->
            Rule()
            Column(Modifier.padding(horizontal = Space.edge, vertical = Space.base)) {
                Text(p.text, style = Type.body)
                when (p.fix) {
                    Fix.RETRY -> PrimaryButton("Try again", Modifier.padding(top = Space.snug), onClick = a.generate)
                    Fix.PROVIDERS -> PrimaryButton("Set up providers", Modifier.padding(top = Space.snug), onClick = a.providers)
                    Fix.NONE -> Unit
                }
            }
        }
    }
    Rule()
    Tabs(Tone.entries.map { it to it.label }, s.tone, Modifier.padding(top = 4.dp), PaddingValues(horizontal = Space.edge), a.tone)
    if (s.mode == Mode.TRANSLATE) Tabs(LANGUAGES.map { it to it }, s.language, padding = PaddingValues(horizontal = Space.edge), onSelect = a.language)

    Row(Modifier.fillMaxWidth().padding(horizontal = Space.edge, vertical = Space.tight), verticalAlignment = Alignment.CenterVertically) {
        Field(s.instruction, a.instruction, "", Modifier.weight(1f), placeholder = "Tell it what to say, e.g. say I'll be late")
        if (s.instruction.isNotBlank()) TextAction("Write", Modifier.padding(start = Space.snug), strong = true, onClick = a.generate)
    }

    val modes = Mode.entries.filter { it.ordinal < Mode.REWRITE.ordinal || !s.draft.isNullOrBlank() }
    Tabs(modes.map { it to it.label }, s.mode, padding = PaddingValues(horizontal = Space.edge), onSelect = a.mode)

    Row(Modifier.fillMaxWidth().padding(start = Space.edge, end = Space.edge, bottom = Space.snug), verticalAlignment = Alignment.CenterVertically) {
        Text(s.source.orEmpty(), Modifier.weight(1f), style = Type.small, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        TextAction("Show others", enabled = !s.working && s.suggestions.isNotEmpty(), strong = true, onClick = a.regenerate)
    }
}

/** The likeliest reply is set larger and carries the red leading edge. The others stay quiet. */
@Composable
private fun SuggestionRow(text: String, first: Boolean, a: PanelActions, index: Int) {
    val c = LocalWing.current
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clickable(onClickLabel = "Insert reply") { a.use(text, false, false) }) {
        Spacer(
            Modifier.width(11.dp).fillMaxHeight().padding(vertical = 14.dp).drawBehind {
                if (first) drawPath(Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width * .35f, size.height); lineTo(0f, size.height); close() }, c.accent)
            },
        )
        Column(Modifier.weight(1f).padding(start = 11.dp, end = Space.edge, top = 13.dp, bottom = 3.dp)) {
            Text(text, style = if (first) Type.lead else Type.body)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
                TextAction("Insert", strong = first) { a.use(text, false, false) }
                TextAction("Edit") { a.edit(index) }
                TextAction("Copy") { a.copy(text) }
            }
        }
    }
}

/** Slanted dashes that run along the line while a reply is on its way. */
@Composable
private fun Pending(index: Int) {
    val c = LocalWing.current
    val t by rememberInfiniteTransition(label = "pending").animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart), label = "run")
    Box(Modifier.fillMaxWidth().height(70.dp).padding(horizontal = Space.edge).semantics { contentDescription = if (index == 0) "Writing replies" else "" }, Alignment.CenterStart) {
        Spacer(
            Modifier.size((250 - index * 55).dp, 14.dp).drawBehind {
                val step = size.height * 1.7f
                val n = (size.width / step).toInt()
                val head = t * (n + 6) - index
                for (i in 0 until n) {
                    val d = head - i
                    val hot = if (d in 0f..5f) 1 - d / 5f else 0f
                    val x = i * step
                    val path = Path().apply { moveTo(x + size.height * .35f, 0f); lineTo(x + step * .75f, 0f); lineTo(x + step * .75f - size.height * .35f, size.height); lineTo(x, size.height); close() }
                    drawPath(path, c.line)
                    if (hot > 0f) drawPath(path, c.accent, alpha = hot)
                }
            },
        )
    }
}

@Composable
private fun Editor(initial: String, a: PanelActions) {
    var text by remember { mutableStateOf(initial) }
    Column(Modifier.padding(horizontal = Space.edge).padding(bottom = Space.base)) {
        Field(text, { text = it; a.editText(it) }, "Your version", singleLine = false)
        Row(Modifier.padding(top = Space.base), Arrangement.spacedBy(Space.edge), Alignment.CenterVertically) {
            PrimaryButton("Insert", enabled = text.isNotBlank()) { a.use(text.trim(), false, false) }
            TextAction("Copy", enabled = text.isNotBlank()) { a.copy(text.trim()) }
            TextAction("Back", onClick = a.cancelEdit)
        }
    }
}

@Composable
private fun DraftConflict(conflict: Conflict, a: PanelActions) {
    Column(Modifier.padding(horizontal = Space.edge).padding(bottom = Space.base)) {
        Text("You already typed something", style = Type.lead)
        Text("“${conflict.draft}”", Modifier.padding(vertical = Space.snug), style = Type.body, color = LocalWing.current.muted, maxLines = 4, overflow = TextOverflow.Ellipsis)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.edge), verticalAlignment = Alignment.CenterVertically) {
            PrimaryButton("Add after it") { a.use(conflict.reply, false, true) }
            TextAction("Replace it") { a.use(conflict.reply, true, false) }
            TextAction("Copy instead") { a.copy(conflict.reply); a.close() }
        }
    }
}
