package com.hakkanshah.wingman.core.reply

import com.hakkanshah.wingman.core.context.ReplyTask
import com.hakkanshah.wingman.core.context.Tone
import com.hakkanshah.wingman.core.memory.StyleAnalyzer
import com.hakkanshah.wingman.core.memory.StyleProfile
import com.hakkanshah.wingman.core.memory.TextTokens

/**
 * Makes sure the habits that give a ghostwriter away are really gone. Models are told how the user
 * types and still capitalise, add full stops and sprinkle emoji, so the clearest habits are applied here.
 */
class ReplyPolish(
    private val style: StyleProfile,
    private val contact: String,
    /** What the user, and then the other person, said last. Saying either again is never a good reply. */
    private val said: List<String> = emptyList(),
) {
    private val stock = Regex(
        """(?i)\b(that's a great question|great question|as an ai|feel free to|sounds like a plan|i (completely|totally|fully) understand|i hope this (helps|message)|hope this helps|thanks for (sharing|reaching out)|don't hesitate to|i'd be happy to|let me know if you (need|have) any|it's (completely|totally) understandable|at the end of the day|i appreciate you)\b""",
    )

    private val apostrophe = Regex("(?<=\\p{L})['’](?=(?:t|m|s)\\b)")

    fun apply(items: List<Suggestion>): List<Suggestion> {
        val natural = items.filterNot { s -> stock.containsMatchIn(s.text) || said.any { repeats(it, s.text) } }
        return natural.ifEmpty { items }.map { it.copy(text = fit(it.text)) }
    }

    /** One-word answers may come back: people say yes more than once. */
    private fun repeats(old: String, new: String) = TextTokens.words(new).size > 1 && ReplyParser.similar(old, new)

    fun fit(text: String): String {
        if (!style.reliable) return text
        var t = text
        if (style.emojiRate < 0.03) t = t.replace(StyleAnalyzer.emoji, "").replace(Regex(" {2,}"), " ").replace(Regex(" +([?!.,])"), "$1").trim()
        if (style.endsWithPeriod < 0.1 && t.endsWith('.') && !t.endsWith("..")) t = t.dropLast(1)
        val h = style.habits
        if (h.exclaims < 0.02 && t.endsWith('!')) t = t.trimEnd('!')
        if (h.dropsApostrophes) t = t.replace(apostrophe, "")
        for ((full, own) in h.spellings) t = t.replace(Regex("(?i)(?<![\\p{L}\\p{M}'’])$full(?![\\p{L}\\p{M}'’])")) { m -> if (m.value.first().isUpperCase()) own.replaceFirstChar(Char::uppercaseChar) else own }
        if (style.lowercaseStarts > 0.8) t = lowerStart(t)
        return t.ifBlank { text }
    }

    private fun lowerStart(t: String): String {
        val first = t.takeWhile { it.isLetter() }
        val name = contact.trim().substringBefore(' ')
        // "I", "OMG" and the contact's own name keep their capitals.
        if (first.isEmpty() || first == "I" || first.length > 1 && first == first.uppercase() || first.equals(name, ignoreCase = true)) return t
        return t.replaceFirstChar { it.lowercaseChar() }
    }

    companion object {
        /** Formal tones and work on the user's own draft keep their punctuation. */
        fun suits(tone: Tone, task: ReplyTask) = tone != Tone.PROFESSIONAL && tone != Tone.POLITE && (task is ReplyTask.Reply || task is ReplyTask.Continue || task is ReplyTask.Change)
    }
}
