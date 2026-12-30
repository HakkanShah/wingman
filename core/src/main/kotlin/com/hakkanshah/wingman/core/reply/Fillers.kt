package com.hakkanshah.wingman.core.reply

import com.hakkanshah.wingman.core.context.Tone
import com.hakkanshah.wingman.core.memory.Exchanges
import com.hakkanshah.wingman.core.memory.StyleProfile

/**
 * Keeps "lol" and "bro" from ending every reply. Models love to copy them, and once one has been sent it stands in
 * the chat as proof that this is how the user talks. Asking nicely does not stop that, so it is settled here.
 */
class Fillers(private val style: StyleProfile, private val tone: Tone, /** What the user sent last, newest last. */ own: List<String>, theirs: String?) {
    private val laughing = !tone.formal && tone != Tone.DIRECT && own.takeLast(3).none(LAUGH::containsMatchIn) &&
        (style.reliable && style.habits.laughRate >= 0.15 || tone in playful || theirs != null && LAUGH.containsMatchIn(theirs))
    private val calling = !tone.formal && own.takeLast(2).none(CALL::containsMatchIn)

    /** At most one of the replies keeps its laugh, and one its "bro". The same items give the same result while more stream in. */
    fun apply(items: List<Suggestion>): List<Suggestion> {
        var laughs = if (laughing) 1 else 0
        var calls = if (calling) 1 else 0
        val out = items.map { s ->
            var t = s.text
            if (LAUGH.containsMatchIn(t) && laughs-- <= 0) t = calm(t)
            if (CALL.containsMatchIn(t) && calls-- <= 0) t = plain(t)
            s.copy(text = t)
        }
        return out.filter { s -> s.text.any(Char::isLetterOrDigit) }.distinctBy { Exchanges.key(it.text) }.ifEmpty { items }
    }

    companion object {
        private const val WORDS = "(?:lol|lmao|lmfao|rofl|xd|(?:ha){2,}h?|(?:he){2,}h?)"
        private const val FACES = "[\\x{1F602}\\x{1F923}\\x{1F480}\\x{1F62D}\\x{1F605}\\x{1F606}]"
        private val playful = setOf(Tone.FUNNY, Tone.SARCASTIC, Tone.SAVAGE)
        private val LAUGH = Regex("(?i)(?<![\\p{L}\\p{N}])$WORDS(?![\\p{L}\\p{N}])|$FACES")
        private val laughAndGap = Regex("(?i)[ ,]*(?:(?<![\\p{L}\\p{N}])$WORDS(?![\\p{L}\\p{N}])|$FACES)")

        /** Only where it calls someone, at the end or before a comma. "Mera bhai" is about a brother. */
        private val CALL = Regex("(?i)^(?:bro|bruh|bhai|yaar|yar|yr|dude)\\s*,\\s*|(?<!\\b(?:my|your|his|her|a|the|mera|tera|uska|iska|apna|ka))[ ,]+(?<=[^ ,][ ,]{1,3})(?:bro|bruh|bhai|yaar|yar|yr|dude)(?=[ .!?…]*$)")

        /** Without the laughing. */
        fun calm(text: String): String = text.replace(laughAndGap, "").trimStart(' ', ',', '.', '!').trim()

        private fun plain(text: String): String = text.replace(CALL, "").trim()
    }
}
