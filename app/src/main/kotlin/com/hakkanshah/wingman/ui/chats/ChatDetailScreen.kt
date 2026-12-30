package com.hakkanshah.wingman.ui.chats

import com.hakkanshah.wingman.ui.theme.Motion
import com.hakkanshah.wingman.ui.components.PrimaryButton
import com.hakkanshah.wingman.ui.components.QuietButton
import com.hakkanshah.wingman.ui.components.ButtonPair
import com.hakkanshah.wingman.ui.components.Sheet
import com.hakkanshah.wingman.ui.components.Arriving
import com.hakkanshah.wingman.ui.components.scrolled
import com.hakkanshah.wingman.ui.components.underTitle
import com.hakkanshah.wingman.ui.components.pageEnds
import com.hakkanshah.wingman.ui.components.inset
import com.hakkanshah.wingman.ui.components.pane
import com.hakkanshah.wingman.ui.components.Page
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedContent
import com.hakkanshah.wingman.ui.theme.Soft
import com.hakkanshah.wingman.ui.components.Group
import androidx.compose.ui.draw.clip
import com.hakkanshah.wingman.ui.components.ChoiceRow
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hakkanshah.wingman.core.context.PromptMessage
import com.hakkanshah.wingman.core.context.Tone
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.HistoryCoverage
import com.hakkanshah.wingman.core.model.MemoryKind
import com.hakkanshah.wingman.core.model.Platform
import com.hakkanshah.wingman.data.db.MemoryEntity
import com.hakkanshah.wingman.data.db.MessageEntity
import com.hakkanshah.wingman.ui.components.Confirm
import com.hakkanshah.wingman.ui.components.Empty
import com.hakkanshah.wingman.ui.components.Field
import com.hakkanshah.wingman.ui.components.LinkRow
import com.hakkanshah.wingman.ui.components.Rule
import com.hakkanshah.wingman.ui.components.Screen
import com.hakkanshah.wingman.ui.components.SectionTitle
import com.hakkanshah.wingman.ui.components.SwitchRow
import com.hakkanshah.wingman.ui.components.Tabs
import com.hakkanshah.wingman.ui.components.TextAction
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Space
import com.hakkanshah.wingman.ui.theme.Type

enum class DetailTab(val label: String) { MESSAGES("Messages"), MEMORY("What it knows"), OPTIONS("Options") }

class DetailActions(
    val more: () -> Unit = {}, val deleteMessage: (MessageEntity) -> Unit = {}, val addMemory: (String) -> Unit = {}, val editMemory: (MemoryEntity, String) -> Unit = { _, _ -> },
    val deleteMemory: (MemoryEntity) -> Unit = {}, val summarize: () -> Unit = {}, val clearSummary: () -> Unit = {}, val capture: (Boolean) -> Unit = {},
    val preferences: (String) -> Unit = {}, val tone: (Tone?) -> Unit = {}, val import: () -> Unit = {}, val export: () -> Unit = {}, val context: () -> Unit = {}, val delete: () -> Unit = {},
)

@Composable
fun ChatDetailScreen(onBack: () -> Unit, first: DetailTab, vm: ChatDetailViewModel = hiltViewModel(), onContext: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val notice by vm.notice.collectAsStateWithLifecycle()
    val pending by vm.pending.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(first) }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) vm.openImport(it) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { if (it != null) vm.export(it) }
    LaunchedEffect(notice) { notice?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show(); vm.notice.value = null } }
    LaunchedEffect(s.loaded, s.chat) { if (s.loaded && s.chat == null) onBack() }

    ChatDetailLayout(
        s, tab, { tab = it }, busy, onBack,
        DetailActions(
            vm::showMore, vm::deleteMessage, vm::addMemory, vm::editMemory, vm::deleteMemory, vm::summarize, vm::clearSummary, vm::setCapture, vm::setPreferences, vm::setTone,
            { import.launch(arrayOf("text/plain", "application/octet-stream")) }, { export.launch("wingman-${s.chat?.title.orEmpty().filter { it.isLetterOrDigit() }.take(24).ifEmpty { "chat" }}.json") }, onContext, { vm.delete {} },
        ),
    )
    pending?.let { ImportDialog(it, { vm.pending.value = null }, vm::confirmImport) }
}

@Composable
fun ChatDetailLayout(s: ChatDetailState, tab: DetailTab, onTab: (DetailTab) -> Unit, busy: Boolean, onBack: () -> Unit, a: DetailActions) = Screen(s.chat?.title.orEmpty(), onBack) {
  Arriving(s.chat, Modifier.weight(1f)) { chat -> Column {
    Text(coverageText(s), Modifier.padding(horizontal = Space.edge).inset().padding(bottom = Space.snug), style = Type.small, color = LocalWing.current.muted)
    Tabs(DetailTab.entries.map { it to it.label }, tab, onSelect = onTab)
    AnimatedContent(tab, Modifier.weight(1f).fillMaxWidth(), transitionSpec = { fadeIn(tween(Motion.STANDARD)) togetherWith fadeOut(tween(90)) }, label = "tab") { page -> when (page) {
        DetailTab.MESSAGES -> Messages(s, a)
        DetailTab.MEMORY -> Memory(s, busy, a)
        DetailTab.OPTIONS -> Page {
            var confirm by remember { mutableStateOf(false) }
            var preferences by remember(chat.id) { mutableStateOf(chat.preferences.orEmpty()) }
            Field(preferences, { preferences = it }, "Always keep in mind for this chat", Modifier.padding(top = Space.base), placeholder = "e.g. she's my manager, keep it formal", singleLine = false)
            if (preferences.trim() != chat.preferences.orEmpty()) TextAction("Save", Modifier.inset(), strong = true) { a.preferences(preferences) }
            Group(Modifier.padding(top = Space.base)) {
                ChoiceRow("How replies sound here", listOf<Pair<Tone?, String>>(null to "Same as settings") + Tone.entries.map { it to it.label }, Tone.entries.firstOrNull { it.name == chat.tone }, onSelect = a.tone)
                Rule()
                SwitchRow("Remember this chat", chat.captureEnabled, detail = "Off means nothing new is saved. What is already here stays until you delete it.", onChange = a.capture)
                Rule()
                LinkRow("See what is sent", detail = "The exact text a provider gets when you ask for a reply", onClick = a.context)
                Rule()
                if (chat.platform != Platform.TELEGRAM) { LinkRow("Import older messages", detail = "In WhatsApp: open the chat, menu, More, Export chat, Without media. Save the .txt file and pick it here.", onClick = a.import); Rule() }
                LinkRow("Export this chat", detail = "Saves messages and memories as a JSON file", onClick = a.export)
            }
            Group(Modifier.padding(top = Space.snug)) { LinkRow("Delete everything about this chat", danger = true) { confirm = true } }
            if (confirm) Confirm("Delete this chat?", "Wingman forgets the messages, summary and memories for ${chat.title}. The chat in ${chat.platform.label} is not touched.", "Delete", { confirm = false }, a.delete)
        }
    } }
  } }
}

private fun coverageText(s: ChatDetailState): String = (if (s.total == 1) "1 message" else "%,d messages".format(s.total)).let { kept ->
    val app = s.chat?.platform?.label.orEmpty()
    when (s.coverage) {
        HistoryCoverage.NONE -> "$app, nothing kept yet"
        HistoryCoverage.NOTIFICATIONS_ONLY -> "$kept from $app notifications, so your own messages are missing"
        HistoryCoverage.OBSERVED -> "$kept from $app, seen on screen since you turned Wingman on. There may be gaps."
        HistoryCoverage.IMPORTED -> "$kept from $app, including imported history"
    }
}

@Composable
private fun Messages(s: ChatDetailState, a: DetailActions) {
    val c = LocalWing.current
    var picked by remember { mutableStateOf<MessageEntity?>(null) }
    if (s.messages.isEmpty()) return Empty("Nothing here yet", "Open this chat with Wingman on, or import its history from Options.", Modifier.padding(horizontal = Space.edge).inset())
    // Worked out once for the whole list. Asking for the date of every message while scrolling would cost frames.
    val lines = remember(s.messages) { s.messages.asReversed().let { all -> all.mapIndexed { i, m -> m to day(m.timestamp).takeIf { d -> all.getOrNull(i + 1)?.let { day(it.timestamp) } != d } } } }
    val list = rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize().underTitle { if (list.canScrollForward) Int.MAX_VALUE else 0 }, list, pageEnds(Space.base), reverseLayout = true) {
        items(lines, key = { it.first.id }, contentType = { "message" }) { (m, first) ->
            Column {
                if (first != null) Text(first, Modifier.fillMaxWidth().padding(top = Space.edge, bottom = Space.tight), style = Type.small, color = c.muted, textAlign = TextAlign.Center)
                val mine = m.direction == Direction.OUTGOING
                Box(Modifier.fillMaxWidth().padding(vertical = 3.dp), if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                    Column(Modifier.widthIn(max = 300.dp).then(if (mine) Modifier.clip(Soft.reply).background(if (c.dark) c.raised else c.text) else Modifier.pane(Soft.reply)).clickable(onClickLabel = "Message options") { picked = m }.padding(horizontal = Space.inset, vertical = 10.dp)) {
                        m.sender?.let { Text(it, style = Type.label, color = c.accentText) }
                        Text(m.text, style = Type.body, color = if (mine && !c.dark) c.ground else c.text)
                    }
                }
            }
        }
        if (s.total > s.messages.size) item { Box(Modifier.fillMaxWidth(), Alignment.Center) { TextAction("Show older", strong = true, onClick = a.more) } }
    }
    picked?.let { m -> Confirm("Forget this message?", "“${m.text.take(200)}”\n\nIt is removed from Wingman only.", "Forget", { picked = null }) { a.deleteMessage(m) } }
}

private fun day(at: Long): String = DateUtils.getRelativeTimeSpanString(at, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS, DateUtils.FORMAT_SHOW_DATE).toString()

@Composable
private fun Memory(s: ChatDetailState, busy: Boolean, a: DetailActions) {
    val c = LocalWing.current
    var editing by remember { mutableStateOf<MemoryEntity?>(null) }
    var adding by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize().imePadding().underTitle { list.scrolled() }, list, pageEnds(0.dp)) {
        item {
            SectionTitle("The story so far")
            val summary = s.chat?.summary
            Group {
                Text(summary ?: "No summary yet. Writing one sends recent messages from this chat to your AI provider.", Modifier.inset().padding(top = Space.base), style = Type.body, color = if (summary == null) c.muted else c.text)
                Row(Modifier.inset().padding(vertical = Space.hair), horizontalArrangement = Arrangement.spacedBy(Space.wide)) {
                    TextAction(if (busy) "Working…" else if (summary == null) "Write summary" else "Update", strong = true, enabled = !busy, onClick = a.summarize)
                    if (summary != null) TextAction("Clear", onClick = a.clearSummary)
                }
            }
            val style = s.style.describe()
            if (style.isNotEmpty()) {
                SectionTitle("How you write here")
                Group {
                    Text(style.joinToString(". ") { it.replaceFirstChar(Char::uppercase) } + ".", Modifier.inset().padding(vertical = Space.base), style = Type.body)
                    if (!s.style.reliable) Text("Based on only ${s.style.sampleSize} of your messages, so this is a rough guess.", Modifier.inset().padding(bottom = Space.base), style = Type.small, color = c.muted)
                }
            }
            SectionTitle("Things to remember")
            Field(adding, { adding = it }, "", placeholder = "Add something, e.g. allergic to nuts", trailing = { if (adding.isNotBlank()) TextAction("Add", Modifier.padding(start = Space.snug), strong = true) { a.addMemory(adding); adding = "" } })
        }
        items(s.memories, key = { it.id }) { m ->
            Column(Modifier.animateItem().padding(top = Space.tight).fillMaxWidth().pane(Soft.card).clickable(onClickLabel = "Edit") { editing = m }.padding(horizontal = Space.inset, vertical = 14.dp)) {
                Text(m.text, style = Type.body)
                Text(kind(m), Modifier.padding(top = 2.dp), style = Type.small, color = c.muted)
            }
        }
    }
    editing?.let { m ->
        var text by remember(m.id) { mutableStateOf(m.text) }
        Sheet(
            "Edit memory", { editing = null },
            { ButtonPair(first = { QuietButton("Delete", it) { a.deleteMemory(m); editing = null } }, second = { PrimaryButton("Save", it) { a.editMemory(m, text); editing = null } }) },
        ) { Field(text, { text = it }, "", singleLine = false) }
    }
}

private fun kind(m: MemoryEntity): String = when (m.kind) {
    MemoryKind.FACT -> "Fact"
    MemoryKind.PREFERENCE -> "Preference"
    MemoryKind.COMMITMENT -> "Plan or promise"
    MemoryKind.TOPIC -> "Topic"
    MemoryKind.VOICE -> "How you talk here"
    MemoryKind.CORRECTION -> "Told by you"
} + if (m.userEdited && m.kind != MemoryKind.CORRECTION) ", edited by you" else ""

@Composable
private fun ImportDialog(p: PendingImport, onDismiss: () -> Unit, onPick: (String) -> Unit) = Sheet(
    "Which one is you?", onDismiss, { QuietButton("Cancel", Modifier.fillMaxWidth(), onClick = onDismiss) },
) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Text("%,d messages in %s. Check that the file belongs to this chat, then pick your own name.".format(p.export.lines.size, p.fileName.ifEmpty { "this file" }), Modifier.padding(bottom = Space.base), style = Type.body)
        Group { p.export.participants.take(60).forEachIndexed { i, name -> if (i > 0) Rule(); LinkRow(name) { onPick(name) } } }
    }
}

@Composable
fun ContextScreen(onBack: () -> Unit, vm: ContextViewModel = hiltViewModel()) {
    val preview by vm.preview.collectAsStateWithLifecycle()
    Screen("What is sent", onBack) {
        Arriving(preview, Modifier.weight(1f)) { p -> Page {
            val to = p.firstProvider?.label ?: "the first provider you set up"
            Text("If you asked for a reply now, this would go to $to. Nothing has been sent by opening this page.", Modifier.inset().padding(top = Space.tight), style = Type.body)
            Text(
                "About ${p.context.estimatedTokens} tokens of chat: ${p.context.recent.size} recent messages, ${p.context.related.size} older related ones, ${p.context.memories.size} memories." +
                    if (p.context.droppedMessages > 0) " ${p.context.droppedMessages} others were left out to stay within your limit." else "",
                Modifier.inset().padding(top = Space.tight), style = Type.small, color = LocalWing.current.muted,
            )
            p.messages.forEach { m ->
                SectionTitle(if (m.role == PromptMessage.Role.SYSTEM) "Instructions" else "Chat context")
                Text(m.text, Modifier.fillMaxWidth().pane(Soft.card).padding(Space.inset), style = Type.small)
            }
        } }
    }
}
