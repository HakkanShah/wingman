package com.hakkanshah.wingman.overlay

import com.hakkanshah.wingman.capture.ActiveChat
import com.hakkanshah.wingman.core.ai.NoProviderException
import com.hakkanshah.wingman.core.capture.MessageMerger
import com.hakkanshah.wingman.core.context.ReplyTask
import com.hakkanshah.wingman.core.context.Tone
import com.hakkanshah.wingman.core.context.Twist
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.reply.InsertionTicket
import com.hakkanshah.wingman.core.reply.ReplyNeed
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

enum class Mode(val label: String) { REPLY("Reply"), GRAMMAR("Fix my text"), REWRITE("Say it better"), TRANSLATE("Translate") }

data class PanelState(
    val title: String,
    val draft: String? = null,
    val mode: Mode = Mode.REPLY,
    val tone: Tone = Tone.NATURAL,
    val instruction: String = "",
    val language: String = "English",
    val suggestions: List<Suggestion> = emptyList(),
    val working: Boolean = false,
    val problem: Problem? = null,
    /** The user is telling Wingman what to say. */
    val typing: Boolean = false,
    /** The reply being held, whose own changes the strip then offers. */
    val held: String? = null,
    /** A message came in after these replies were written. */
    val stale: Boolean = false,
    /** Explains the gestures. Shown once in the life of the app. */
    val tip: Boolean = false,
    /** The reply on show. */
    val at: Int = 0,
    /** Whether the last move was to the next reply, so it can come in from the right side. */
    val forward: Boolean = true,
    /** The modes are open. */
    val modes: Boolean = false,
    /** Counts the sets of replies, so that each is announced once and not with every word that streams in. */
    val set: Int = 0,
    /** These replies had been written before and came back without a request. */
    val ready: Boolean = false,
) {
    val now: String? get() = suggestions.getOrNull(at)?.text
    /** A reply is on screen, and not behind the wheel, the typing line or a message. */
    val readable: Boolean get() = now != null && !stale && !modes && !typing && held == null && problem == null
    /** Nothing to go back to when the modes close. */
    val blank: Boolean get() = suggestions.isEmpty() && !working && problem == null
}

data class Problem(val text: String, val fix: Fix)
enum class Fix { RETRY, PROVIDERS, NONE }

/** One opening of the replies. Bound to a single chat for its whole life. */
class ReplySession(
    private val chat: ActiveChat,
    private val engine: ReplyEngine,
    private val db: WingmanDatabase,
    private val scope: CoroutineScope,
    defaultTone: Tone,
    tip: Boolean = false,
    /** Opens the modes and writes nothing until one is picked. */
    private val modesFirst: Boolean = false,
    /** With "Suggest before I ask" on, new messages get new replies without a tap. */
    private val auto: Boolean = false,
) {
    val ticket: InsertionTicket? = chat.conversationId?.let { InsertionTicket(it, chat.reading.packageName, chat.reading.title) }
    val state = MutableStateFlow(
        PanelState(title = chat.reading.title, draft = chat.reading.draft, tone = defaultTone, working = !modesFirst, tip = tip, modes = modesFirst),
    )
    private var job: Job? = null
    private val shown = mutableListOf<String>()
    private var change: ReplyTask.Change? = null
    /** The newest message the replies on screen take into account. */
    var answered: Long? = null
        private set

    init {
        scope.launch {
            val id = ticket?.conversationId
            if (id == null) {
                val why = if (chat.ambiguous) "You have more than one contact called ${chat.reading.title}, and Wingman can't tell which one this is yet. Scroll up a little so it can recognise the chat."
                else "Wingman couldn't open its memory for this chat."
                state.update { it.copy(working = false, modes = false, problem = Problem(why, Fix.NONE)) }
                return@launch
            }
            val c = db.conversations().get(id)
            c?.tone?.let { saved -> Tone.entries.firstOrNull { it.name == saved } }?.let { t -> state.update { it.copy(tone = t) } }
            val count = db.messages().observeCount(id).first()
            if (!chat.captureEnabled && count == 0) state.update { it.copy(working = false, modes = false, problem = Problem("Memory is off for this chat, so there is nothing to base a reply on. Turn it on from Wingman's chat list.", Fix.NONE)) }
            else if (!restore(id) && !modesFirst) generate()
        }
    }

    /** Opened again with nothing new in the chat: the same replies come straight back, without a request. */
    private suspend fun restore(id: Long): Boolean {
        // Picking another mode in the app since then means these are no longer what was asked for.
        val b = engine.board(id)?.takeIf { it.options.tone == state.value.tone } ?: return false
        change = b.options.task as? ReplyTask.Change
        shown += b.options.avoid
        answered = db.messages().recent(id, 1).lastOrNull()?.id
        state.update { it.copy(tone = b.options.tone, instruction = b.options.instruction.orEmpty(), suggestions = b.suggestions, working = false, ready = true) }
        return true
    }

    fun setTone(t: Tone) {
        val s = state.value
        state.update { it.copy(modes = false) }
        if (t == s.tone && s.mode == Mode.REPLY && change == null && !s.blank && s.problem == null) return
        change = null
        state.update { it.copy(tone = t, mode = Mode.REPLY) }
        // The choice stays with this chat, so a boss can be Professional while a friend stays Savage.
        ticket?.let { scope.launch { db.conversations().setTone(it.conversationId, t.name) } }
        generate(settle = true)
    }
    fun setMode(m: Mode) { change = null; state.update { it.copy(mode = m, modes = false) }; generate(settle = true) }
    fun setInstruction(s: String) = state.update { it.copy(instruction = s.take(500)) }
    fun setLanguage(s: String) { state.update { it.copy(language = s, modes = false) }; if (state.value.mode == Mode.TRANSLATE) generate() }
    fun setTyping(on: Boolean) = state.update { it.copy(typing = on, modes = !on && it.blank, instruction = if (on) it.instruction else "") }
    fun setModes(on: Boolean) = state.update { it.copy(modes = on, tip = false) }
    fun step(by: Int) = state.update { s -> if (s.suggestions.size < 2) s else s.copy(at = (s.at + by).mod(s.suggestions.size), forward = by > 0, tip = false) }
    fun hold(text: String?) = state.update { it.copy(held = text, tip = false) }
    fun change(twist: Twist) {
        val text = state.value.held ?: return
        change = ReplyTask.Change(text, twist)
        generate()
    }

    /**
     * Called when the chat on screen changed. Scrolling changes it too, so only a message that is
     * really the newest one counts.
     * @return true when the user has sent something themselves and the replies are no longer needed.
     */
    suspend fun chatMoved(lastOnScreen: String?): Boolean {
        val id = ticket?.conversationId ?: return false
        val seen = answered ?: return false
        val newest = db.messages().recent(id, 1).lastOrNull() ?: return false
        if (newest.id == seen || lastOnScreen == null || !MessageMerger.sameText(newest.text, lastOnScreen)) return false
        if (newest.direction == Direction.OUTGOING) return true
        answered = newest.id
        // Someone in the middle of saying what they want should not have the ground move under them.
        // Replies still being written would answer the message before this one.
        val s = state.value
        if ((s.working && !s.modes || auto && ReplyNeed.worthAsking(newest.text)) && !s.typing && !s.modes && s.held == null) { change = null; generate() } else state.update { it.copy(stale = true) }
        return false
    }

    fun refresh() { change = null; generate() }
    fun write() { change = null; state.update { it.copy(typing = false, mode = Mode.REPLY) }; generate() }
    fun regenerate() = generate(fresh = true)

    fun generate(fresh: Boolean = false, settle: Boolean = false) {
        val id = ticket?.conversationId ?: return
        job?.cancel()
        val s = state.value
        val draft = s.draft.orEmpty()
        fun task(last: Direction?) = when (s.mode) {
            // When the user spoke last there is nothing to answer, so carry the conversation on instead.
            Mode.REPLY -> change ?: if (s.instruction.isBlank() && last == Direction.OUTGOING) ReplyTask.Continue else ReplyTask.Reply
            Mode.REWRITE -> ReplyTask.Rewrite(draft)
            Mode.GRAMMAR -> ReplyTask.FixGrammar(draft)
            Mode.TRANSLATE -> ReplyTask.Translate(draft, s.language)
        }
        if (fresh) shown += s.suggestions.map { it.text } else shown.clear()
        state.update { it.copy(working = true, problem = null, suggestions = emptyList(), at = 0, forward = true, held = null, stale = false, modes = false, set = it.set + 1, ready = false) }
        job = scope.launch {
            try {
                // Scrolled up, the last message on screen is an old one, so ask the memory when there is one.
                val newest = if (chat.captureEnabled) db.messages().recent(id, 1).lastOrNull() else null
                answered = newest?.id
                val options = ReplyOptions(s.tone, s.instruction.ifBlank { null }, task(newest?.direction ?: chat.reading.messages.lastOrNull()?.direction), shown.toList())
                val result = engine.generate(id, options, if (settle) 350 else 0) { ready -> state.update { it.copy(suggestions = ready) } }
                state.update { it.copy(working = false, ready = result.cached, suggestions = result.suggestions, at = it.at.coerceAtMost((result.suggestions.size - 1).coerceAtLeast(0))) }
                if (s.mode == Mode.REPLY) engine.remember(id, options, result)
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

    fun rememberUse(used: String) { ticket?.let { engine.used(it.conversationId, used) } }

    fun close() { job?.cancel() }
}
