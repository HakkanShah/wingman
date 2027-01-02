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
    /** Someone who says "bhai" in every other message sounds like someone else without it. */
    private val often = style.reliable && style.habits.calls >= 0.25
    private val calling = !tone.formal && !style.strangerToCalls && (often || own.takeLast(2).none(CALL::containsMatchIn))

    /** At most one of the replies keeps its laugh, and one its "bro". The same items give the same result while more stream in. */
    fun apply(items: List<Suggestion>): List<Suggestion> {
        var laughs = if (laughing) 1 else 0
        var calls = if (!calling) 0 else if (often) 2 else 1
        val out = items.mapNotNull { s ->
            var t = s.text
            if (LAUGH.containsMatchIn(t) && laughs-- <= 0) t = calm(t)
            if (CALL.containsMatchIn(t) && calls-- <= 0) t = t.replace(CALL, "").trim()
            s.copy(text = t).takeIf { t == s.text || t.any(Char::isLetterOrDigit) }
        }.distinctBy { Exchanges.key(it.text) }
        // A proper tone would rather have no answer, and ask again, than one that only laughs.
        return if (tone.formal) out else out.ifEmpty { items }
    }

    companion object {
        private const val WORDS = "(?:lo+l[sz]?|lmf?ao+|rofl|xd|a?(?:ha){2,}[ha]*|(?:he){2,}[he]*)"
        private const val FACES = "[\\x{1F602}\\x{1F923}\\x{1F480}\\x{1F605}\\x{1F606}]"
        private const val ANY = "(?:(?<![\\p{L}\\p{N}])$WORDS(?![\\p{L}\\p{N}])|$FACES\\x{FE0F}?)"
        private val playful = setOf(Tone.FUNNY, Tone.SARCASTIC, Tone.SAVAGE)
        private val LAUGH = Regex("(?i)$ANY")
        private val bracketed = Regex("(?i) *[(\\[] *$ANY *[)\\]]")
        private val laughAndGap = Regex("(?i)([ ,]*)$ANY([.!,]*)")
        /** Here the word is what is being talked about. */
        private val quoted = Regex("(?i)\\b(?:say|says|saying|said|type|typing|write|writing|means?|word|the|a|your|my)$")

        private const val NAMES = "(?:bro|bruh|bhai|yaar|yar|yr|dude)(?![\\p{L}\\p{N}])"
        /** Words after which these can only be calling someone. "Mera bhai", "1 yr" and "a nice dude" are about something. */
        private const val BEFORE = "yes|yeah|yep|yup|haan|han|ha|hn|ok|okay|okk|sure|thanks|thx|sorry|please|pls|no|nah|nope|nahi|nhi|hai|hoon|hu|raha|rha|rahi|gaya|gya|karo|kar|chal|chalo|aaja|hi|hey|hello|done|way|now|soon|you|u"
        private val CALL = Regex("(?i)^$NAMES *, *|, *$NAMES(?= *(?:[,.!?…]|$))|(?<=(?<![\\p{L}])(?:$BEFORE)) +$NAMES")

        /** Whether a message calls the other one "bro" or the like. */
        internal fun calls(text: String) = CALL.containsMatchIn(text)

        /** Without the laughing. */
        fun calm(text: String): String {
            val t = text.replace(bracketed, "")
            val out = t.replace(laughAndGap) { m ->
                val before = t.substring(0, m.range.first).trimEnd()
                when {
                    quoted.containsMatchIn(before) -> m.value
                    // The mark after the laugh goes with it when the sentence before already has one.
                    before.isEmpty() || before.last() in ".!?…" -> ""
                    else -> m.groupValues[2]
                }
            }.trim()
            return if (text.trimStart().firstOrNull()?.isUpperCase() == true) out.replaceFirstChar(Char::uppercaseChar) else out
        }
    }
}
