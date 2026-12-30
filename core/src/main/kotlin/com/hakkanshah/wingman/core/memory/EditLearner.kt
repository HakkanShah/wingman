package com.hakkanshah.wingman.core.memory

import com.hakkanshah.wingman.core.model.ChatMessage
import com.hakkanshah.wingman.core.model.Direction

/** A suggestion the user put in the message box, and when. */
data class UsedReply(val text: String, val at: Long)

data class Edit(val suggested: String, val sent: String)

/**
 * Finds out how the user changed suggestions before sending them, by comparing what was put in the
 * message box with what then appeared in the chat. Nothing extra is recorded for this.
 */
object EditLearner {
    private const val WINDOW_MS = 15 * 60_000L

    /** Messages on screen only carry the minute they were sent in. */
    private const val SLACK_MS = 60_000L

    /** Newest first. */
    fun edits(used: List<UsedReply>, messages: List<ChatMessage>): List<Edit> {
        val sent = messages.filter { it.direction == Direction.OUTGOING }
        val taken = HashSet<ChatMessage>()
        return used.sortedByDescending { it.at }.mapNotNull { u ->
            val near = sent.filter { it !in taken && it.timestamp in u.at - SLACK_MS..u.at + WINDOW_MS }
            val best = near.maxByOrNull { overlap(u.text, it.text) } ?: return@mapNotNull null
            // Too little in common means the user threw the suggestion away and wrote something else.
            if (overlap(u.text, best.text) < 0.3) return@mapNotNull null
            taken += best
            if (best.text.trim() == u.text.trim()) null else Edit(u.text, best.text)
        }
    }

    /** Shared words, measured against the shorter text, so that cutting a long reply down still counts. */
    private fun overlap(a: String, b: String): Double {
        val x = TextTokens.words(a).toSet()
        val y = TextTokens.words(b).toSet()
        if (x.isEmpty() || y.isEmpty()) return if (a.trim() == b.trim()) 1.0 else 0.0
        return x.intersect(y).size.toDouble() / minOf(x.size, y.size)
    }
}
