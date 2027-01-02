package com.hakkanshah.wingman.core.context

import com.hakkanshah.wingman.core.memory.Edit
import com.hakkanshah.wingman.core.memory.Exchange
import com.hakkanshah.wingman.core.memory.Exchanges
import com.hakkanshah.wingman.core.memory.LanguageGuesser
import com.hakkanshah.wingman.core.memory.LocalExtractor
import com.hakkanshah.wingman.core.memory.MemoryRanker
import com.hakkanshah.wingman.core.memory.StyleProfile
import com.hakkanshah.wingman.core.model.ChatMessage
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.HistoryCoverage
import com.hakkanshah.wingman.core.model.MemoryItem
import com.hakkanshah.wingman.core.model.MemoryKind
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

data class ContextInput(
    val contact: String,
    val isGroup: Boolean,
    /** Oldest first. */
    val recent: List<ChatMessage>,
    /** Older messages returned by local search. */
    val searchHits: List<ChatMessage> = emptyList(),
    val summary: String? = null,
    val memories: List<MemoryItem> = emptyList(),
    val style: StyleProfile = StyleProfile(),
    val styleSamples: List<String> = emptyList(),
    val preferences: String? = null,
    val coverage: HistoryCoverage = HistoryCoverage.OBSERVED,
    val now: Long,
    /** How the user changed earlier suggestions, newest first. */
    val edits: List<Edit> = emptyList(),
    /** Every answer the user is known to have given in this chat. The most fitting ones are picked here. */
    val exchanges: List<Exchange> = emptyList(),
    val zone: ZoneId = ZoneId.systemDefault(),
)

data class AssembledContext(
    val contact: String,
    val isGroup: Boolean,
    val recent: List<ChatMessage>,
    val related: List<ChatMessage>,
    val summary: String?,
    val memories: List<MemoryItem>,
    val style: StyleProfile,
    val styleSamples: List<String>,
    val preferences: String?,
    val pendingQuestions: List<String>,
    val language: String?,
    val coverage: HistoryCoverage,
    val estimatedTokens: Int,
    val droppedMessages: Int,
    val edits: List<Edit> = emptyList(),
    val moment: String = "",
    val exchanges: List<Exchange> = emptyList(),
    /** How the user talks to this person, in words. */
    val voice: String? = null,
) {
    val latestIncoming: ChatMessage? get() = recent.lastOrNull { it.direction == Direction.INCOMING }
}

/**
 * Fits the most useful context into a fixed budget. Recent messages come first because a reply
 * without them is useless; each later layer only spends what is left.
 */
class ContextAssembler(private val budget: Int = 1800) {
    fun assemble(input: ContextInput): AssembledContext {
        var left = budget.coerceAtLeast(300)
        fun spend(text: String): Boolean {
            val cost = TokenEstimator.estimate(text) + 4
            if (cost > left) return false
            left -= cost
            return true
        }

        val preferences = input.preferences?.trim()?.take(400)?.takeIf { it.isNotEmpty() && spend(it) }

        val voice = input.memories.filter { it.kind == MemoryKind.VOICE }.maxByOrNull { it.createdAt }?.text?.takeIf(::spend)

        // Up to 60% goes to the live conversation, newest first. What was said before a long break rarely matters word for word:
        // the summary, the search and the moments below bring back what does, for a fraction of the tokens.
        val floor = (left * 0.4).toInt()
        val most = (budget / 90).coerceIn(10, 40); val least = most / 2
        val recent = ArrayDeque<ChatMessage>()
        for (m in input.recent.asReversed()) {
            val clipped = m.copy(text = clip(m.text, if (recent.isEmpty()) 1200 else 500))
            val cost = TokenEstimator.estimate(clipped.text) + 4
            if (recent.isNotEmpty() && left - cost < floor || recent.size >= most) break
            if (recent.size >= least && recent.first().timestamp - m.timestamp > BREAK_MS) break
            left -= cost
            recent.addFirst(clipped)
        }

        val edits = input.edits.take(4).map { Edit(clip(it.suggested, 160), clip(it.sent, 160)) }.takeWhile { spend(it.suggested + it.sent) }
        // What is on show above already teaches by itself, so only older moments are added.
        val asked = recent.takeLastWhile { it.direction != Direction.OUTGOING }.takeLast(3).joinToString(" / ") { it.text }.ifEmpty { recent.lastOrNull()?.text.orEmpty() }
        val visible = recent.firstOrNull()?.timestamp ?: Long.MAX_VALUE
        val exchanges = Exchanges.pick(input.exchanges.filter { it.at < visible }, asked, input.now).let { best ->
            var share = left / 3
            best.filter { e -> (TokenEstimator.estimate(e.them + e.you) + 4).let { it <= share && spend(e.them + e.you).also { ok -> if (ok) share -= it } } }.sortedBy { it.at }
        }
        val known = (recent.map { it.text } + exchanges.flatMap { it.you.split(" / ") }).map(Exchanges::key).toSet()
        val samples = input.styleSamples.filter { Exchanges.key(it) !in known }.takeLast(if (exchanges.size >= 4) 5 else 10).map { clip(it, 160) }.takeWhile { spend(it) }
        val summary = input.summary?.takeIf { it.isNotBlank() && spend(it) }
        val query = query(input.recent)
        val memories = MemoryRanker.rankMemories(query, input.memories.filter { it.kind != MemoryKind.VOICE }, input.now, 8).filter { spend(it.text) }

        val shown = recent.map { it.id to it.text }.toSet()
        val related = MemoryRanker.rankMessages(query, input.searchHits.filter { (it.id to it.text) !in shown && it.timestamp < (recent.firstOrNull()?.timestamp ?: Long.MAX_VALUE) }, input.now, 6)
            .map { it.item.copy(text = clip(it.item.text, 300)) }
            .filter { spend(it.text) }
            .sortedBy { it.timestamp }

        return AssembledContext(
            contact = input.contact,
            isGroup = input.isGroup,
            recent = recent.toList(),
            related = related,
            summary = summary,
            memories = memories,
            style = input.style,
            styleSamples = samples,
            preferences = preferences,
            pendingQuestions = LocalExtractor.pendingQuestions(recent.toList()),
            language = LanguageGuesser.ofConversation(recent.toList()),
            coverage = input.coverage,
            estimatedTokens = budget.coerceAtLeast(300) - left,
            droppedMessages = input.recent.size - recent.size,
            edits = edits,
            exchanges = exchanges,
            voice = voice,
            moment = moment(input.now, input.recent.lastOrNull()?.timestamp, input.zone),
        )
    }

    companion object {
        /** After this long a chat starts anew. */
        const val BREAK_MS = 5 * 3_600_000L

        /** What to search old messages for: the last few incoming messages, the newest most of all. */
        fun query(recent: List<ChatMessage>): String =
            recent.takeLast(6).filter { it.direction != Direction.OUTGOING }.takeLast(3).joinToString(" ") { it.text }
                .ifBlank { recent.lastOrNull()?.text.orEmpty() }

        /** Rough on purpose: an exact time would make every prompt unique and spoil the cache. */
        internal fun moment(now: Long, last: Long?, zone: ZoneId): String {
            val t = Instant.ofEpochMilli(now).atZone(zone)
            val part = when (t.hour) { in 5..11 -> "morning"; in 12..16 -> "afternoon"; in 17..20 -> "evening"; in 21..23 -> "late evening"; else -> "the middle of the night" }
            val hours = last?.let { (now - it) / 3_600_000 } ?: 0
            val gap = when {
                hours < 1 -> ""
                hours < 24 -> " The last message is about $hours ${if (hours == 1L) "hour" else "hours"} old."
                else -> " The last message is ${hours / 24} ${if (hours < 48) "day" else "days"} old."
            }
            return "${t.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}, $part.$gap"
        }

        private fun clip(s: String, max: Int) = if (s.length <= max) s else s.take(max).trimEnd() + "…"
    }
}
