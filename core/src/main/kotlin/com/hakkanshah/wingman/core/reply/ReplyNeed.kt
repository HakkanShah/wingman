package com.hakkanshah.wingman.core.reply

import com.hakkanshah.wingman.core.capture.Media
import com.hakkanshah.wingman.core.memory.TextTokens

/** Decides whether an incoming message is worth an unasked-for request to a provider. */
object ReplyNeed {
    private val closers = setOf(
        "ok", "okay", "okk", "okie", "k", "kk", "hmm", "hm", "hmmm", "yes", "yeah", "yep", "yup", "no", "nope", "sure", "cool", "nice", "great", "done", "fine", "right", "true",
        "lol", "lmao", "haha", "hahaha", "hehe", "thanks", "thank", "you", "thx", "ty", "welcome", "good", "alright",
        "haan", "han", "ha", "nahi", "accha", "acha", "achha", "theek", "thik", "hai", "sahi", "ji", "bhai", "bro", "chalo", "shukriya", "dhanyavaad", "accha", "hoon", "thik", "ache",
    )

    /** False for a bare "ok", "haha" or thumbs up. The button still works for those. */
    fun worthAsking(text: String): Boolean {
        if (Media.only(text)) return false
        if ('?' in text) return true
        val words = TextTokens.words(text)
        if (words.isEmpty()) return false
        return words.size > 4 || words.any { it !in closers }
    }
}
