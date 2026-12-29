package com.hakkanshah.wingman.engine

import android.util.LruCache
import com.hakkanshah.wingman.core.ai.LlmRequest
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
import com.hakkanshah.wingman.core.memory.StyleAnalyzer
import com.hakkanshah.wingman.core.memory.StyleProfile
import com.hakkanshah.wingman.core.memory.Summarizer
import com.hakkanshah.wingman.core.memory.TextTokens
import com.hakkanshah.wingman.core.model.HistoryCoverage
import com.hakkanshah.wingman.core.reply.ReplyParser
import com.hakkanshah.wingman.core.reply.Suggestion
import com.hakkanshah.wingman.data.ConversationRepository
import com.hakkanshah.wingman.data.ProviderStore
import com.hakkanshah.wingman.data.Settings
import com.hakkanshah.wingman.data.SettingsStore
import com.hakkanshah.wingman.data.db.FeedbackEntity
import com.hakkanshah.wingman.data.db.WingmanDatabase
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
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

data class GeneratedReplies(val suggestions: List<Suggestion>, val provider: ProviderId, val model: String, val context: AssembledContext, val cached: Boolean = false)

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
    private data class CacheKey(val conversation: Long, val prompt: String)
    private class Cached(val at: Long, val replies: GeneratedReplies)

    private val cache = LruCache<CacheKey, Cached>(12)
    private val styles = LruCache<Long, Pair<Int, StyleProfile>>(24)
    private val summarizing = Mutex()

    suspend fun generate(conversationId: Long, options: ReplyOptions, onPartial: (List<Suggestion>) -> Unit): GeneratedReplies = withContext(Dispatchers.Default) {
        val s = settings.settings.first()
        val context = assemble(conversationId, s.tokenBudget)
        val request = request(context, options, s)
        // The random fence differs per request, so the key is built with a fixed one.
        val key = CacheKey(conversationId, PromptBuilder.build(request, "<<KEY>>").joinToString("\n") { it.text })
        cache.get(key)?.takeIf { System.currentTimeMillis() - it.at < CACHE_MS }?.let { return@withContext it.replies.copy(cached = true) }

        var shown = 0
        val answer = router.run(
            key = "reply:${key.prompt.hashCode()}:$conversationId",
            order = providers.current(),
            request = LlmRequest(PromptBuilder.build(request, PromptBuilder.newBoundary())),
            allowFallback = s.allowFallback,
            onPartial = { text ->
                val ready = ReplyParser.partial(text)
                if (ready.size != shown) { shown = ready.size; onPartial(ready) }
            },
            accept = { raw -> ReplyParser.parse(raw).takeIf { it.isNotEmpty() } },
        )
        GeneratedReplies(answer.value, answer.provider, answer.model, context).also {
            cache.put(key, Cached(System.currentTimeMillis(), it))
            // The chat can be deleted while this runs, and a missed summary is not worth a crash.
            if (s.autoSummary) scope.launch { runCatching { summarize(conversationId, minimum = SUMMARY_THRESHOLD) } }
        }
    }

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
        val recent = db.messages().recent(id, 50).map { it.toModel() }
        val query = ContextAssembler.query(recent)
        val hits = TextTokens.ftsQuery(query)?.let { q -> db.messages().search(id, q, 80).map { it.toModel() } }.orEmpty()
        val style = style(id)
        // Texts the user corrected by hand say more about their style than anything else.
        val samples = (db.feedback().corrections(id) + db.messages().outgoing(id, 40).map { it.text }.filter { it.length in 3..160 }.takeLast(8)).distinct().take(8)
        return ContextAssembler(budget).assemble(
            ContextInput(
                contact = c.title, isGroup = c.isGroup, recent = recent, searchHits = hits, summary = c.summary,
                memories = db.memories().of(id).map { it.toModel() }, style = style, styleSamples = samples,
                preferences = c.preferences, coverage = HistoryCoverage.of(db.messages().sources(id).toSet()), now = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun style(id: Long): StyleProfile {
        val count = db.messages().outgoingCount(id)
        styles.get(id)?.takeIf { it.first == count }?.let { return it.second }
        return StyleAnalyzer.analyze(db.messages().outgoing(id, 300).map { it.toModel() }).also { styles.put(id, count to it) }
    }

    /** Records what was used, which also teaches the style samples when the user edited it first. */
    fun feedback(conversationId: Long, suggested: String, used: String) {
        scope.launch { runCatching { db.feedback().insert(FeedbackEntity(conversationId = conversationId, suggested = suggested, used = used, at = System.currentTimeMillis())) } }
    }

    /** @return false when there was nothing new to fold in. Throws [NoProviderException] on failure. */
    suspend fun summarizeNow(id: Long): Boolean = summarize(id, minimum = 1, quiet = false)

    private suspend fun summarize(id: Long, minimum: Int, quiet: Boolean = true): Boolean {
        if (!summarizing.tryLock()) return false
        try {
            val c = db.conversations().get(id) ?: return false
            if (db.messages().countAfter(id, c.summarizedTo) < minimum) return false
            // After a large import only the newest stretch is worth paying for.
            val upTo = db.messages().maxId(id) ?: return false
            val fresh = db.messages().newestAfter(id, c.summarizedTo, Summarizer.BATCH)
            val boundary = PromptBuilder.newBoundary()
            val answer = router.run(
                key = "summary:$id:$upTo",
                order = providers.current(),
                request = LlmRequest(Summarizer.prompt(c.title, c.summary, fresh.map { it.toModel() }, boundary), maxTokens = 700, temperature = 0.2),
                allowFallback = settings.settings.first().allowFallback,
                accept = { Summarizer.parse(it, System.currentTimeMillis()) },
            )
            db.conversations().setSummary(id, answer.value.summary, upTo)
            repo.addMemories(id, answer.value.memories)
            return true
        } catch (e: NoProviderException) {
            // Background summaries are a bonus. The next reply tries again.
            if (quiet) return false else throw e
        } finally {
            summarizing.unlock()
        }
    }

    fun forget() { cache.evictAll(); styles.evictAll() }

    private companion object {
        const val CACHE_MS = 10 * 60_000L
        const val SUMMARY_THRESHOLD = 40
    }
}
