package com.hakkanshah.wingman.engine

import android.util.LruCache
import com.hakkanshah.wingman.core.ai.LlmRequest
import com.hakkanshah.wingman.core.ai.Lull
import com.hakkanshah.wingman.core.ai.NoProviderException
import com.hakkanshah.wingman.core.ai.ProviderId
import com.hakkanshah.wingman.core.ai.ProviderRouter
import com.hakkanshah.wingman.core.context.AssembledContext
import com.hakkanshah.wingman.core.context.ContextAssembler
import com.hakkanshah.wingman.core.context.ContextInput
import com.hakkanshah.wingman.core.context.PromptBuilder
import com.hakkanshah.wingman.core.context.PromptMessage
import com.hakkanshah.wingman.core.context.ReplyRequest
import com.hakkanshah.wingman.core.context.ReplyTask
import com.hakkanshah.wingman.core.context.Tone
import com.hakkanshah.wingman.core.capture.Media
import com.hakkanshah.wingman.core.memory.EditLearner
import com.hakkanshah.wingman.core.memory.Exchange
import com.hakkanshah.wingman.core.memory.Exchanges
import com.hakkanshah.wingman.core.memory.StyleAnalyzer
import com.hakkanshah.wingman.core.memory.StyleProfile
import com.hakkanshah.wingman.core.memory.Summarizer
import com.hakkanshah.wingman.core.memory.TextTokens
import com.hakkanshah.wingman.core.memory.UsedReply
import com.hakkanshah.wingman.core.model.ChatMessage
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.HistoryCoverage
import com.hakkanshah.wingman.core.reply.ReplyParser
import com.hakkanshah.wingman.core.reply.Fillers
import com.hakkanshah.wingman.core.reply.ReplyPolish
import com.hakkanshah.wingman.core.reply.Suggestion
import com.hakkanshah.wingman.core.report.Trace
import com.hakkanshah.wingman.feedback.Journal
import com.hakkanshah.wingman.data.ConversationRepository
import com.hakkanshah.wingman.data.ProviderStore
import com.hakkanshah.wingman.data.Settings
import com.hakkanshah.wingman.data.SettingsStore
import com.hakkanshah.wingman.data.db.FeedbackEntity
import com.hakkanshah.wingman.data.db.WingmanDatabase
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

data class ReplyOptions(
    val tone: Tone = Tone.NATURAL,
    val instruction: String? = null,
    val task: ReplyTask = ReplyTask.Reply,
    val avoid: List<String> = emptyList(),
)

data class GeneratedReplies(val suggestions: List<Suggestion>, val provider: ProviderId, val model: String, val context: AssembledContext, val stamp: String, val cached: Boolean = false)

/** The replies as they were last on screen for one chat, so that closing and opening again costs nothing. */
class Board(val stamp: String, val options: ReplyOptions, val suggestions: List<Suggestion>, val at: Long = System.currentTimeMillis())

/** What would be sent, exactly as it would be sent. Backs the "See what is sent" screen. */
data class ContextPreview(val context: AssembledContext, val messages: List<PromptMessage>, val firstProvider: ProviderId?)

/** Joins local memory with the provider router. Runs when the user asks for a reply, or has switched on "Suggest before I ask". */
@Singleton
class ReplyEngine @Inject constructor(
    private val db: WingmanDatabase,
    private val repo: ConversationRepository,
    private val providers: ProviderStore,
    private val settings: SettingsStore,
    private val router: ProviderRouter,
    private val scope: CoroutineScope,
) {
    private data class CacheKey(val conversation: Long, val stamp: String, val options: ReplyOptions)
    private class Cached(val at: Long, val replies: GeneratedReplies)

    private class Flight { val partial = MutableStateFlow<List<Suggestion>>(emptyList()); val result = CompletableDeferred<GeneratedReplies>(); var job: Job? = null; var waiting = 0 }

    private val cache = LruCache<CacheKey, Cached>(40)
    private val boards = LruCache<Long, Board>(40)
    private val flights = HashMap<CacheKey, Flight>()
    /** What is known about how the user talks in one chat. Worked out again only when they have written more. */
    private class Twin(val count: Int, val own: StyleProfile, val style: StyleProfile, val samples: List<String>, val exchanges: List<Exchange>)
    private val twins = LruCache<Long, Twin>(24)
    private val summarizing = Mutex()
    private val lull = Lull()
    /** Chats whose summary is due once it has been quiet for a while. */
    private val due = LinkedHashSet<Long>()
    private var summaries: Job? = null

    /**
     * Writes three replies, or returns the ones already written for the same question.
     *
     * The request runs on its own once it is sent. Closing the replies early does not throw it away, and
     * asking for the same thing again while it runs joins it, so no answer is ever paid for twice. Only a request
     * still held back by a busy provider is dropped when nobody waits for it any more.
     *
     * @param settleMs waits this long before a new request, so that tapping through tones sends only the last one.
     */
    suspend fun generate(conversationId: Long, options: ReplyOptions, settleMs: Long = 0, onPartial: (List<Suggestion>) -> Unit): GeneratedReplies = withContext(Dispatchers.Default) {
        val key = CacheKey(conversationId, stamp(conversationId), options)
        fresh(key)?.let { return@withContext it }
        if (settleMs > 0 && synchronized(flights) { key !in flights }) delay(settleMs)
        val flight = synchronized(flights) {
            // It may have landed between the first look and now.
            fresh(key)?.let { return@withContext it }
            flights.getOrPut(key) { Flight().also { f -> f.job = launchFlight(key, f) } }.also { it.waiting++ }
        }
        try {
            coroutineScope {
                val watch = launch { flight.partial.collect { if (it.isNotEmpty()) onPartial(it) } }
                try { flight.result.await() } finally { watch.cancel() }
            }
        } finally {
            synchronized(flights) { flight.waiting-- }
        }
    }

    private fun fresh(key: CacheKey) = cache.get(key)?.takeIf { System.currentTimeMillis() - it.at < CACHE_MS }?.replies?.copy(cached = true)

    /** Checked under the same lock that joins a flight, so a caller can never join one that has just been given up. */
    private fun wanted(key: CacheKey, f: Flight) = synchronized(flights) {
        (f.waiting > 0).also { if (!it && flights[key] === f) flights.remove(key) }
    }

    private fun launchFlight(key: CacheKey, f: Flight) = scope.launch(Dispatchers.Default) {
        val began = System.currentTimeMillis()
        try {
            val replies = write(key, { wanted(key, f) }) { f.partial.value = it }
            Journal.note("Replies from ${replies.provider.label} in ${(System.currentTimeMillis() - began + 500) / 1000} s")
            synchronized(flights) { if (flights[key] === f) { cache.put(key, Cached(System.currentTimeMillis(), replies)); flights.remove(key) } }
            f.result.complete(replies)
        } catch (e: Throwable) {
            synchronized(flights) { if (flights[key] === f) flights.remove(key) }
            f.result.completeExceptionally(e)
            if (e !is CancellationException) Journal.note(trouble("No replies", e))
            if (e is CancellationException) throw e
        }
    }

    private suspend fun write(key: CacheKey, wanted: () -> Boolean, onPartial: (List<Suggestion>) -> Unit): GeneratedReplies {
        val id = key.conversation
        val s = settings.settings.first()
        val context = assemble(id, s.tokenBudget)
        val polish = ReplyPolish(context.style, context.contact, context.recent.filter { it.direction == Direction.OUTGOING }.takeLast(8).map { it.text }, context.latestIncoming?.text).takeIf { ReplyPolish.suits(key.options.tone, key.options.task) }
        val o = key.options
        // What the user asked for in words, and their own draft, are left as they are.
        val fillers = if (!o.instruction.isNullOrBlank() && !o.tone.formal || o.task !is ReplyTask.Reply && o.task !is ReplyTask.Continue && o.task !is ReplyTask.Change) null
            else db.messages().outgoing(id, 3).map { it.text }.let { Fillers(context.style, o.tone, it, context.latestIncoming?.text) }
        fun clean(items: List<Suggestion>, done: Boolean = true) = (polish?.apply(items, done) ?: items).let { fillers?.apply(it) ?: it }
        var shown = emptyList<Suggestion>()
        val ask = request(context, key.options, s)
        lull.busy()
        val answer = router.run(
            key = "reply:$key",
            order = providers.current(),
            request = LlmRequest(PromptBuilder.build(ask, PromptBuilder.newBoundary()), answerTokens = PromptBuilder.answerTokens(ask)),
            allowFallback = s.allowFallback,
            wanted = { wanted().also { if (it) lull.busy() } },
            onPartial = { text ->
                val ready = clean(ReplyParser.partial(text), done = false)
                if (ready != shown) { shown = ready; onPartial(ready) }
            },
            accept = { raw -> clean(ReplyParser.parse(raw)).takeIf { it.isNotEmpty() } },
        )
        lull.busy()
        if (s.autoSummary) summarizeLater(id)
        return GeneratedReplies(answer.value, answer.provider, answer.model, context, key.stamp)
    }

    /** Waits until no reply has been asked for in a while, or the summary would use up what the next reply needs. One at a time. */
    private fun summarizeLater(id: Long) = synchronized(due) {
        due += id
        if (summaries?.isActive == true) return@synchronized
        summaries = scope.launch {
            while (true) {
                while (lull.remaining() > 0) delay(lull.remaining())
                val next = synchronized(due) { due.firstOrNull()?.also { due -= it } ?: run { summaries = null; null } } ?: break
                val s = settings.settings.first()
                // The chat can be deleted while this runs, and a missed summary is not worth a crash.
                val asked = s.autoSummary && !s.paused && runCatching { summarize(next, minimum = SUMMARY_THRESHOLD) }.getOrDefault(true)
                if (asked) lull.busy()
            }
        }
    }

    /**
     * Changes when the replies would have to change: a new message, or something the user set. The mode is
     * not part of it: it is in [ReplyOptions], so going back to an earlier mode finds its replies again. Scrolling
     * through old messages, a refreshed summary and the passing of time do not count.
     */
    private suspend fun stamp(id: Long): String {
        val s = settings.settings.first()
        val c = db.conversations().get(id)
        val last = db.messages().recent(id, 1).lastOrNull()
        val notes = db.memories().of(id).filter { it.userEdited }.map { it.text }
        val order = providers.current().filter { it.usable }.map { "${it.id.id}/${it.model}/${it.temperature}" }
        return listOf(last?.id, last?.text, c?.preferences, notes, HistoryCoverage.of(db.messages().sources(id).toSet()), s.spice, s.replyLanguage, s.tokenBudget, order).joinToString("|").let { "${it.length}:${it.hashCode()}:${last?.id}" }
    }

    fun remember(id: Long, options: ReplyOptions, r: GeneratedReplies) { boards.put(id, Board(r.stamp, options, r.suggestions)) }

    /** What was last on screen for this chat, unless something has happened since. */
    suspend fun board(id: Long): Board? = boards.get(id)?.takeIf { System.currentTimeMillis() - it.at < CACHE_MS && it.stamp == withContext(Dispatchers.Default) { stamp(id) } }

    suspend fun preview(conversationId: Long): ContextPreview = withContext(Dispatchers.Default) {
        val s = settings.settings.first()
        val context = assemble(conversationId, s.tokenBudget)
        ContextPreview(context, PromptBuilder.build(request(context, ReplyOptions(s.tone), s), "<<CHAT-EXAMPLE>>"), providers.current().firstOrNull { it.usable }?.id)
    }

    private fun request(context: AssembledContext, o: ReplyOptions, s: Settings) = ReplyRequest(
        if (s.replyLanguage.isBlank()) context else context.copy(language = s.replyLanguage), o.tone, o.instruction, s.spice, o.task, o.avoid,
    )

    private suspend fun assemble(id: Long, budget: Int): AssembledContext {
        val c = checkNotNull(db.conversations().get(id)) { "Conversation was deleted" }
        val written = written()
        // A laugh Wingman added is not shown to it as something the user says.
        val recent = db.messages().recent(id, 50).map { it.toModel() }.map { m ->
            if (m.direction == Direction.OUTGOING && written.has(id, m.text, m.timestamp)) m.copy(text = Fillers.calm(m.text).ifEmpty { m.text }) else m
        }
        val query = ContextAssembler.query(recent)
        val hits = TextTokens.ftsQuery(query)?.let { q -> db.messages().search(id, q, 80).map { it.toModel() } }.orEmpty()
        val twin = twin(id)
        val outgoing = db.messages().outgoing(id, 60).map { it.toModel() }
        val edits = EditLearner.edits(db.feedback().recent(id, 20).map { UsedReply(it.used, it.at) }, outgoing)
        return ContextAssembler(budget).assemble(
            ContextInput(
                contact = c.title, isGroup = c.isGroup, recent = recent, searchHits = hits, summary = c.summary,
                memories = db.memories().of(id).map { it.toModel() }, style = twin.style, styleSamples = twin.samples, exchanges = twin.exchanges,
                preferences = c.preferences, coverage = HistoryCoverage.of(db.messages().sources(id).toSet()), now = System.currentTimeMillis(), edits = edits,
            ),
        )
    }

    suspend fun style(id: Long): StyleProfile = twin(id).own

    /** Replies Wingman wrote, by chat, text and time. The same "haan" typed by hand another day is still the user's own. */
    private class Written(rows: List<FeedbackEntity>) {
        private val by = rows.groupBy({ it.conversationId to Exchanges.key(it.used) }, { it.at })
        fun has(chat: Long, text: String, at: Long) = by[chat to Exchanges.key(text)]?.any { at in it - 60_000L..it + 15 * 60_000L } == true
    }

    private suspend fun written() = Written(db.feedback().written())

    private suspend fun twin(id: Long): Twin {
        val count = db.messages().outgoingCount(id)
        twins.get(id)?.takeIf { it.count == count }?.let { return it }
        // Replies Wingman wrote are left out, or it would slowly learn to sound like itself.
        val written = written()
        fun theirs(m: ChatMessage) = m.direction != Direction.OUTGOING || !written.has(id, m.text, m.timestamp)
        val all = db.messages().recent(id, 800).map { it.toModel() }
        val own = StyleAnalyzer.analyze(all.filter(::theirs))
        val style = own.takeIf { it.reliable } ?: StyleAnalyzer.general(db.messages().outgoingAnywhere(200).filterNot { written.has(it.conversationId, it.text, it.timestamp) }.map { it.toModel() }).takeIf { it.reliable } ?: own
        val samples = all.filter { it.direction == Direction.OUTGOING && theirs(it) && it.text.length in 3..160 && !Media.only(it.text) }.map { it.text }.takeLast(10).distinct()
        return Twin(count, own, style, samples, Exchanges.of(all) { !theirs(it) }).also { twins.put(id, it) }
    }

    /** Remembers which suggestion was used, so that what was sent in the end can be compared with it. */
    fun used(conversationId: Long, text: String) {
        scope.launch { runCatching { db.feedback().insert(FeedbackEntity(conversationId = conversationId, suggested = text, used = text, at = System.currentTimeMillis())) } }
    }

    /** @return false when there was nothing new to fold in. Throws [NoProviderException] on failure. */
    suspend fun summarizeNow(id: Long): Boolean = summarize(id, minimum = 1, quiet = false)

    private suspend fun summarize(id: Long, minimum: Int, quiet: Boolean = true): Boolean {
        if (!summarizing.tryLock()) return false
        try {
            val c = db.conversations().get(id) ?: return false
            if (quiet && !c.captureEnabled) return false
            // The first portrait of how someone talks is worth having early.
            if (db.messages().countAfter(id, c.summarizedTo) < (if (c.summary == null) minOf(minimum, FIRST_SUMMARY) else minimum)) return false
            // After a large import only the newest stretch is worth paying for.
            val upTo = db.messages().maxId(id) ?: return false
            val written = written()
            val fresh = db.messages().newestAfter(id, c.summarizedTo, Summarizer.BATCH)
            val boundary = PromptBuilder.newBoundary()
            val answer = router.run(
                key = "summary:$id:$upTo",
                order = providers.current(),
                request = LlmRequest(Summarizer.prompt(c.title, c.summary, fresh.map { it.toModel() }, boundary, db.memories().voice(id)?.text) { written.has(id, it.text, it.timestamp) }, maxTokens = 700, temperature = 0.2),
                allowFallback = settings.settings.first().allowFallback,
                background = quiet,
                accept = { Summarizer.parse(it, System.currentTimeMillis()) },
            )
            db.conversations().setSummary(id, answer.value.summary, upTo)
            repo.addMemories(id, answer.value.memories)
            answer.value.voice?.let { repo.setVoice(id, it) }
            return true
        } catch (e: NoProviderException) {
            // Background summaries are a bonus. The next reply tries again.
            Journal.note(trouble("No summary", e))
            if (quiet) return false else throw e
        } finally {
            summarizing.unlock()
        }
    }

    /** Who failed and how. The names of models stay out, a user can type anything there. */
    private fun trouble(what: String, e: Throwable) = "$what: " + if (e !is NoProviderException) Trace.brief(e) else
        e.kind.name.lowercase().replace('_', ' ') + e.attempts.joinToString("") { "\n  ${it.provider.label}: ${it.reason.replace(Regex("\"[^\"]*\""), "it")}" }

    fun forget() {
        synchronized(due) { due.clear() }
        synchronized(flights) { flights.values.forEach { it.job?.cancel() }; flights.clear() }
        cache.evictAll(); boards.evictAll(); twins.evictAll()
    }

    private companion object {
        const val CACHE_MS = 6 * 3_600_000L
        const val SUMMARY_THRESHOLD = 40
        const val FIRST_SUMMARY = 16
    }
}
