package com.hakkanshah.wingman.overlay

import com.hakkanshah.wingman.capture.ActiveChat
import com.hakkanshah.wingman.core.ai.NoProviderException
import com.hakkanshah.wingman.core.context.ReplyTask
import com.hakkanshah.wingman.core.context.Tone
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.HistoryCoverage
import com.hakkanshah.wingman.core.reply.InsertionTicket
import com.hakkanshah.wingman.core.reply.Suggestion
import com.hakkanshah.wingman.data.db.WingmanDatabase
import com.hakkanshah.wingman.engine.ReplyEngine
import com.hakkanshah.wingman.engine.ReplyOptions
import kotlin.math.ceil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Mode(val label: String) { REPLY("Reply"), CONTINUE("Keep it going"), REWRITE("Rewrite draft"), GRAMMAR("Fix draft"), TRANSLATE("Translate draft") }

data class PanelState(
    val title: String,
    val memory: String = "",
    val latest: String? = null,
    val draft: String? = null,
    val mode: Mode = Mode.REPLY,
    val tone: Tone = Tone.NATURAL,
    val instruction: String = "",
    val language: String = "English",
    val suggestions: List<Suggestion> = emptyList(),
    val working: Boolean = false,
    val source: String? = null,
    val problem: Problem? = null,
    /** Index of the suggestion being edited, and its text so far. */
    val editing: Pair<Int, String>? = null,
    /** A reply waiting for the user to say what happens to the text already in the message box. */
    val conflict: Conflict? = null,
)

data class Conflict(val reply: String, val draft: String)
data class Problem(val text: String, val fix: Fix)
enum class Fix { RETRY, PROVIDERS, NONE }

/** One opening of the reply panel. Bound to a single chat for its whole life. */
class ReplySession(
    private val chat: ActiveChat,
    private val engine: ReplyEngine,
    private val db: WingmanDatabase,
    private val scope: CoroutineScope,
    defaultTone: Tone,
) {
    val ticket: InsertionTicket? = chat.conversationId?.let { InsertionTicket(it, chat.reading.packageName, chat.reading.title) }
    val state = MutableStateFlow(
        PanelState(
            title = chat.reading.title, draft = chat.reading.draft, tone = defaultTone,
            latest = chat.reading.messages.lastOrNull { it.direction == Direction.INCOMING }?.text,
        ),
    )
    private var job: Job? = null
    private val shown = mutableListOf<String>()

    init {
        scope.launch {
            val id = ticket?.conversationId
            if (id == null) {
                val why = if (chat.ambiguous) "You have more than one contact called ${chat.reading.title}, and Wingman can't tell which one this is yet. Scroll up a little so it can recognise the chat."
                else "Wingman couldn't open its memory for this chat."
                state.update { it.copy(problem = Problem(why, Fix.NONE)) }
                return@launch
            }
            val c = db.conversations().get(id)
            c?.tone?.let { saved -> Tone.entries.firstOrNull { it.name == saved } }?.let { t -> state.update { it.copy(tone = t) } }
            val count = db.messages().observeCount(id).first()
            val coverage = HistoryCoverage.of(db.messages().sources(id).toSet())
            state.update { it.copy(memory = memoryLine(count, coverage, chat.captureEnabled)) }
            if (!chat.captureEnabled && count == 0) state.update { it.copy(problem = Problem("Memory is off for this chat, so there is nothing to base a reply on. Turn it on from Wingman's chat list.", Fix.NONE)) }
            else generate()
        }
    }

    private fun memoryLine(count: Int, coverage: HistoryCoverage, enabled: Boolean): String {
        val n = if (count == 1) "1 message" else "%,d messages".format(count)
        return when {
            !enabled -> "Memory is off for this chat"
            coverage == HistoryCoverage.NONE -> "Nothing remembered yet"
            coverage == HistoryCoverage.IMPORTED -> "Remembers $n, imported history included"
            coverage == HistoryCoverage.NOTIFICATIONS_ONLY -> "$n from notifications, your side is missing"
            else -> "Remembers $n seen on screen"
        }
    }

    fun setTone(t: Tone) { if (t != state.value.tone) { state.update { it.copy(tone = t) }; generate() } }
    fun setMode(m: Mode) { state.update { it.copy(mode = m) }; generate() }
    fun setInstruction(s: String) = state.update { it.copy(instruction = s.take(500)) }
    fun setLanguage(s: String) { state.update { it.copy(language = s) }; if (state.value.mode == Mode.TRANSLATE) generate() }
    fun regenerate() = generate(fresh = true)

    fun edit(i: Int) = state.update { s -> s.suggestions.getOrNull(i)?.let { s.copy(editing = i to it.text) } ?: s }
    fun editText(text: String) = state.update { s -> s.copy(editing = s.editing?.copy(second = text)) }
    fun cancelEdit() = state.update { it.copy(editing = null) }

    fun generate(fresh: Boolean = false) {
        val id = ticket?.conversationId ?: return
        job?.cancel()
        val s = state.value
        val draft = s.draft.orEmpty()
        val task = when (s.mode) {
            Mode.REPLY -> ReplyTask.Reply
            Mode.CONTINUE -> ReplyTask.Continue
            Mode.REWRITE -> ReplyTask.Rewrite(draft)
            Mode.GRAMMAR -> ReplyTask.FixGrammar(draft)
            Mode.TRANSLATE -> ReplyTask.Translate(draft, s.language)
        }
        if (fresh) shown += s.suggestions.map { it.text } else shown.clear()
        state.update { it.copy(working = true, problem = null, suggestions = emptyList(), editing = null, source = null) }
        job = scope.launch {
            try {
                val options = ReplyOptions(s.tone, s.instruction.ifBlank { null }, task, shown.toList())
                val result = engine.generate(id, options) { ready -> state.update { it.copy(suggestions = ready) } }
                state.update { it.copy(working = false, suggestions = result.suggestions, source = "${result.provider.label}, ${result.model.substringAfterLast('/')}") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: NoProviderException) {
                state.update { it.copy(working = false, suggestions = emptyList(), problem = explain(e)) }
            } catch (e: Exception) {
                state.update { it.copy(working = false, suggestions = emptyList(), problem = Problem("Something went wrong while writing replies.", Fix.RETRY)) }
            }
        }
    }

    private fun explain(e: NoProviderException): Problem {
        val last = e.attempts.lastOrNull()
        return when (e.kind) {
            NoProviderException.Kind.NOT_CONFIGURED -> Problem("Add an AI provider to get replies. Groq and Gemini both have free keys.", Fix.PROVIDERS)
            NoProviderException.Kind.DAILY_LIMIT -> Problem("You've reached the daily limit you set. You can raise it in Providers.", Fix.PROVIDERS)
            NoProviderException.Kind.COOLING_DOWN -> {
                val seconds = e.retryAt?.let { ceil((it - System.currentTimeMillis()) / 1000.0).toInt().coerceAtLeast(1) }
                val wait = when { seconds == null -> "shortly"; seconds < 90 -> "in $seconds seconds"; seconds < 5400 -> "in ${(seconds + 30) / 60} minutes"; else -> "in ${(seconds + 1800) / 3600} hours" }
                Problem("Your providers are at their limit. Try again $wait.", Fix.RETRY)
            }
            NoProviderException.Kind.ALL_FAILED -> {
                val key = e.attempts.any { it.reason.contains("API key") || it.reason.contains("address") || it.reason.contains("model \"") }
                Problem(listOfNotNull(last?.provider?.label, last?.reason).joinToString(": "), if (key) Fix.PROVIDERS else Fix.RETRY)
            }
        }
    }

    fun rememberUse(used: String) {
        val id = ticket?.conversationId ?: return
        val s = state.value
        val original = s.editing?.let { s.suggestions.getOrNull(it.first)?.text } ?: used
        engine.feedback(id, original, used)
    }

    fun close() { job?.cancel() }
}
