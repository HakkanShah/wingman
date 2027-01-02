package com.hakkanshah.wingman.core.memory

import com.hakkanshah.wingman.core.capture.Media
import com.hakkanshah.wingman.core.model.ChatMessage
import com.hakkanshah.wingman.core.model.Direction
import kotlin.math.exp
import kotlin.math.ln

/** Something said to the user and what they really wrote back. [at] is the time of the answer. */
data class Exchange(val them: String, val you: String, val at: Long)

/**
 * The heart of the twin. Rules about someone's style only go so far; seeing what they answered the last
 * time somebody said a thing like this goes much further. Everything here runs on the phone.
 */
object Exchanges {
    private const val GAP_MS = 6 * 3_600_000L
    private const val MONTH_MS = 30 * 86_400_000.0

    /** @param written replies that came from Wingman and were sent unchanged. Learning from those would be copying itself. */
    fun of(messages: List<ChatMessage>, written: (ChatMessage) -> Boolean = { false }): List<Exchange> {
        val out = mutableListOf<Exchange>()
        var i = 0
        while (i < messages.size) {
            val them = messages.subList(i, messages.size).takeWhile { it.direction == Direction.INCOMING }
            i += them.size
            val you = messages.subList(i, messages.size).takeWhile { it.direction == Direction.OUTGOING }
            i += you.size
            if (them.isEmpty() && you.isEmpty()) { i++; continue }
            if (them.isEmpty() || you.isEmpty()) continue
            if (you.first().timestamp - them.last().timestamp > GAP_MS) continue
            if (you.any { written(it) || Media.only(it.text) } || them.all { Media.only(it.text) }) continue
            // Two messages in a row are part of how someone writes, so the break between them is kept.
            out += Exchange(them.takeLast(2).joinToString(" / ") { it.text }.takeLast(220), you.take(4).joinToString(" / ") { it.text }.take(220), you.first().timestamp)
        }
        return out
    }

    /**
     * The moments most like this one, best first. Words count by how they sound, because "kaha ho" and "kahan hai" ask the same,
     * and a rare word two messages share says more than one that is in every second message.
     */
    fun pick(all: List<Exchange>, asked: String, now: Long, limit: Int = 6): List<Exchange> {
        if (all.isEmpty()) return emptyList()
        val move = Move.of(asked); val rough = Swearing.isIn(asked)
        val words = sounds(asked); val theirs = all.map { sounds(it.them) }
        val weight = words.associateWith { w -> ln(1.0 + all.size / (1.0 + theirs.count { w in it })) + 0.1 }
        val most = weight.values.sum()
        val ranked = all.mapIndexed { i, e ->
            val shared = if (most == 0.0) 0.0 else theirs[i].sumOf { weight[it] ?: 0.0 } / most
            e to (if (Move.of(e.them) == move) 1.5 else 0.0) + 3.5 * shared + (if (rough && Swearing.isIn(e.them)) 0.5 else 0.0) + 0.8 * exp(-(now - e.at).coerceAtLeast(0) / (3 * MONTH_MS))
        }.sortedByDescending { it.second }
        val picked = mutableListOf<Exchange>()
        for ((e, _) in ranked) {
            if (picked.none { key(it.you) == key(e.you) }) picked += e
            if (picked.size == limit) break
        }
        return picked
    }

    /** With the small words of Hindi and Bengali left in: "kaha", "kab" and "kyu" are what such a question is about. */
    private fun sounds(text: String): Set<String> = TextTokens.words(text).filter { it.length > 1 && it !in common }.map(TextTokens::sound).toSet()
    private val common = "a an the and to of in on is it i you u me my hai h ho hu hun hoon to toh ki ka ke ko se na bhi hi ye yeh wo woh bhai bro yaar yr".split(' ').toSet()

    fun key(text: String): String = text.lowercase().replace(Regex("\\s+"), " ").trim()
}

/** What a message does, roughly. "8 or 9?" and "tea or coffee?" want the same kind of answer. */
enum class Move {
    CHOICE, QUESTION, GREETING, LAUGH, THANKS, SHORT, STATEMENT;

    companion object {
        private val choice = Regex("(?i)\\b(or|ya|naki|ki na)\\b[^?]*\\?")
        private val greeting = Regex("(?i)^(hi+|hey+|hello+|yo+|sup|wass?up|what'?s up|good (morning|evening|night)|gm|gn|namaste|kaise ho|kya haal|kemon acho)\\b")
        private val laugh = Regex("(?i)\\b(lol|lmao|(ha){2,}h?|(he){2,}|rofl)\\b|😂|🤣")
        private val thanks = Regex("(?i)\\b(thanks?|thx|ty|shukriya|dhanyavaad|dhonnobad)\\b")

        fun of(text: String): Move = when {
            choice.containsMatchIn(text) -> CHOICE
            LocalExtractor.isQuestion(text) || text.split(" / ").any(LocalExtractor::isQuestion) -> QUESTION
            greeting.containsMatchIn(text.trim()) -> GREETING
            thanks.containsMatchIn(text) -> THANKS
            laugh.containsMatchIn(text) -> LAUGH
            text.split(' ').size <= 3 -> SHORT
            else -> STATEMENT
        }
    }
}
