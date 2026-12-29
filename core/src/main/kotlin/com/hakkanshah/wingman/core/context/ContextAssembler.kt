package com.hakkanshah.wingman.core.context

import com.hakkanshah.wingman.core.memory.LanguageGuesser
import com.hakkanshah.wingman.core.memory.LocalExtractor
import com.hakkanshah.wingman.core.memory.MemoryRanker
import com.hakkanshah.wingman.core.memory.StyleProfile
import com.hakkanshah.wingman.core.model.ChatMessage
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.HistoryCoverage
import com.hakkanshah.wingman.core.model.MemoryItem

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

        // Up to 60% goes to the live conversation, newest first.
        val floor = (left * 0.4).toInt()
        val recent = ArrayDeque<ChatMessage>()
        for (m in input.recent.asReversed()) {
            val clipped = m.copy(text = clip(m.text, if (recent.isEmpty()) 1200 else 500))
            val cost = TokenEstimator.estimate(clipped.text) + 4
            if (recent.isNotEmpty() && left - cost < floor) break
            left -= cost
            recent.addFirst(clipped)
        }

        val samples = input.styleSamples.map { clip(it, 160) }.takeWhile { spend(it) }
        val summary = input.summary?.takeIf { it.isNotBlank() && spend(it) }
        val query = query(input.recent)
        val memories = MemoryRanker.rankMemories(query, input.memories, input.now, 8).filter { spend(it.text) }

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
        )
    }

    companion object {
        /** What to search old messages for: the last few incoming messages, the newest most of all. */
        fun query(recent: List<ChatMessage>): String =
            recent.takeLast(6).filter { it.direction != Direction.OUTGOING }.takeLast(3).joinToString(" ") { it.text }
                .ifBlank { recent.lastOrNull()?.text.orEmpty() }

        private fun clip(s: String, max: Int) = if (s.length <= max) s else s.take(max).trimEnd() + "…"
    }
}
