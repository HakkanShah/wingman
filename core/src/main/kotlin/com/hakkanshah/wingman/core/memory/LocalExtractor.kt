package com.hakkanshah.wingman.core.memory

import com.hakkanshah.wingman.core.model.ChatMessage
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.MemoryItem
import com.hakkanshah.wingman.core.model.MemoryKind

/**
 * Finds commitments, preferences and open questions with plain rules, so memory works before any AI
 * provider is set up. It is deliberately conservative: a missed memory is cheaper than a wrong one.
 */
object LocalExtractor {
    private val commitment = Regex(
        """(?i)\b(i'?ll|i will|i'm going to|im going to|i promise|let me)\s+(send|call|bring|pay|share|check|finish|do|book|come|meet|give|return|get|pick|drop|submit|update|mail|email|text|help|buy|arrange|fix|be there)\b""" +
            """|\b(bhej|kar|le aa|de|bata|aa|mil|call kar)\s*(dunga|dungi|doonga|doongi|lunga|lungi|unga|ungi|jaunga|jaungi|loonga|loongi)\b""" +
            """|\b(pathabo|korbo|debo|ashbo|bolbo|janabo|pathiye debo|kore debo)\b""",
    )
    private val preference = Regex(
        """(?i)\b(i|main|mujhe|amar|ami)\b.{0,20}\b(love|hate|prefer|can't stand|cant stand|allergic|favou?rite|don't like|dont like|don't eat|dont eat|pasand|bhalo lage|bhalobashi)\b""",
    )
    private val fact = Regex(
        """(?i)\bmy (birthday|anniversary|address|flight|train|exam|interview|appointment|new number|office|flat|house|son|daughter|wife|husband|brother|sister|mother|father|mom|dad|boss|manager|dog|cat)\b.{0,12}\b(is|are|was|will be|on|at|'s)\b""" +
            """|\bi (work|live|study|moved|joined|shifted|started)\b.{0,12}\b(at|in|to|with|as)\b""",
    )
    private val hypothetical = Regex("""(?i)\b(if|maybe|might|would|kya|agar|shayad)\b""")

    fun extract(messages: List<ChatMessage>, contact: String): List<MemoryItem> = messages.mapNotNull { m ->
        val text = m.text.replace(Regex("\\s+"), " ").trim()
        if (text.length !in 8..240 || m.direction == Direction.UNKNOWN) return@mapNotNull null
        if (text.endsWith("?") || hypothetical.containsMatchIn(text)) return@mapNotNull null
        val kind = when {
            commitment.containsMatchIn(text) -> MemoryKind.COMMITMENT
            preference.containsMatchIn(text) -> MemoryKind.PREFERENCE
            fact.containsMatchIn(text) -> MemoryKind.FACT
            else -> return@mapNotNull null
        }
        val who = if (m.direction == Direction.OUTGOING) "You" else m.sender ?: contact
        MemoryItem(kind = kind, text = "$who said: “$text”", createdAt = m.timestamp)
    }

    private val questionWord = Regex(
        """(?i)^(what|when|where|who|why|how|which|can|could|will|would|are|is|do|did|does|have|should|kya|kab|kahan|kaun|kyu|kyun|kaise|kitna|kitne|ki|kobe|kothay|keno|kemon|koto)\b.{6,}""",
    )

    fun isQuestion(text: String): Boolean {
        val t = text.trim()
        return t.contains('?') || t.contains('？') || questionWord.containsMatchIn(t) && t.split(' ').size >= 3
    }

    /** Incoming questions since the user last wrote something. */
    fun pendingQuestions(recent: List<ChatMessage>): List<String> =
        recent.takeLastWhile { it.direction != Direction.OUTGOING }
            .filter { it.direction == Direction.INCOMING && isQuestion(it.text) }
            .map { it.text }.takeLast(4)
}
