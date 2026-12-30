package com.hakkanshah.wingman.core.memory

import com.hakkanshah.wingman.core.model.ChatMessage
import com.hakkanshah.wingman.core.model.MemoryItem
import com.hakkanshah.wingman.core.model.MemoryKind
import kotlin.math.exp
import kotlin.math.ln

data class Ranked<T>(val item: T, val score: Double)

/**
 * Orders candidates already narrowed down by the local full-text index. Rare shared words count for
 * more than common ones, and recency breaks ties without hiding an old but precise match.
 */
object MemoryRanker {
    private const val DAY = 86_400_000.0

    fun rankMessages(query: String, candidates: List<ChatMessage>, now: Long, limit: Int): List<Ranked<ChatMessage>> {
        val q = TextTokens.keywords(query)
        if (q.isEmpty() || candidates.isEmpty()) return emptyList()
        val tokens = candidates.map { TextTokens.words(it.text).toSet() }
        val idf = q.associateWith { term -> ln(1.0 + candidates.size / (1.0 + tokens.count { t -> t.any { matches(term, it) } })) + 0.2 }
        return candidates.mapIndexed { i, msg ->
            val hit = q.sumOf { term -> if (tokens[i].any { matches(term, it) }) idf.getValue(term) else 0.0 }
            val relevance = hit / idf.values.sum()
            val recency = exp(-(now - msg.timestamp).coerceAtLeast(0) / (45 * DAY))
            // One-word messages rarely help the model even when they match.
            val substance = if (tokens[i].size < 3) 0.6 else 1.0
            Ranked(msg, if (relevance == 0.0) 0.0 else substance * (0.8 * relevance + 0.2 * recency))
        }.filter { it.score > 0.12 }.sortedByDescending { it.score }.distinctBy { it.item.text.lowercase() }.take(limit)
    }

    fun rankMemories(query: String, items: List<MemoryItem>, now: Long, limit: Int): List<MemoryItem> {
        val q = TextTokens.keywords(query)
        return items.map { item ->
            val words = TextTokens.words(item.text).toSet()
            val relevance = if (q.isEmpty()) 0.0 else q.count { t -> words.any { matches(t, it) } }.toDouble() / q.size
            val base = when (item.kind) {
                MemoryKind.CORRECTION -> 0.9
                MemoryKind.COMMITMENT -> 0.45 * exp(-(now - item.createdAt).coerceAtLeast(0) / (21 * DAY))
                MemoryKind.PREFERENCE -> 0.3
                MemoryKind.FACT -> 0.25
                MemoryKind.TOPIC -> 0.1
                // Never ranked: it has a place of its own in the prompt.
                MemoryKind.VOICE -> 0.0
            }
            Ranked(item, relevance + base + if (item.userEdited) 0.2 else 0.0)
        }.sortedByDescending { it.score }.take(limit).map { it.item }
    }

    private fun matches(term: String, word: String): Boolean =
        term == word || term.length >= 4 && word.length >= 4 && (word.startsWith(term) || term.startsWith(word))
}
