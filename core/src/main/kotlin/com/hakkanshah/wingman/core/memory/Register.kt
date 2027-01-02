package com.hakkanshah.wingman.core.memory

import com.hakkanshah.wingman.core.model.ChatMessage
import com.hakkanshah.wingman.core.model.Direction

/** The swear words people really type, short forms included. Only what someone uses themselves is ever given to a model. */
object Swearing {
    private const val LATIN =
        // "chutti" is a holiday and "sale" is a sale, so nothing shorter than these.
        "bc|mc|bkl|bsdk|bsdiwale|bklol|tmkc|mkc|bkc|bhosd\\w+|bhosr\\w+|b(?:eh|he|e|hai|ahe)n\\s?chod\\w*|ma+da?r\\s?chod\\w*|mader\\s?chod\\w*|ch(?:u|oo)tiy\\w*|lodu|lod[aeu]|laud\\w+|lawd\\w+|lund|ga+ndu?|gaand\\w*|saal[aei]|harami\\w*|kamin[aei]y?[ae]?|kutte|bakchod\\w*|chodu|jha+nt\\w*|jhatu" +
            "|bokachoda|banchod|khankir\\w*|shala|sala" +
            "|(?:mother)?fuck\\w*|fck|fkn|mf|(?:bull)?shit\\w*|damn|goddamn|wtf|stfu|tf|bitch\\w*|(?:dumb|jack)?ass|(?:ass|arse)holes?|bastards?|dick\\w*|cunts?|pricks?|crap|pissed" +
            "|mierda|joder|pendej\\w+|cabr[oó]n\\w*|porra|caralho|merde|putain|scheiße|scheisse"
    private const val INDIC = "चूतिय[\\p{L}\\p{M}]*|भोस[\\p{L}\\p{M}]*|मादरचोद|बहनचोद|बेनचोद|साला|साले|गांड[\\p{L}\\p{M}]*|लंड|लौड[\\p{L}\\p{M}]*|हरामी|कमीने|বোকাচোদা|খানকি[\\p{L}\\p{M}]*|শালা|শালী|বাল"
    private val any = Regex("(?i)(?<![\\p{L}\\p{M}\\p{N}])(?:$LATIN|$INDIC)(?![\\p{L}\\p{M}\\p{N}])")
    private val masked = Regex("(?<![\\p{L}*])(\\p{L}{1,3})[*@#]{1,}(\\p{L}{0,4})(?![\\p{L}*])")
    private val common = listOf("fuck", "fucking", "shit", "bitch", "asshole")

    /** In English these two mean "because" and a host. */
    private val short = setOf("bc", "mc")
    private val english = "i im ive u you ur he she it its we they the is was are my me that this dont cant".split(' ').toSet()

    fun isIn(text: String) = words(text).isNotEmpty()
    fun words(text: String): List<String> {
        val found = any.findAll(text).map { it.value.lowercase() }.toList()
        return if (found.any { it in short } && TextTokens.words(text).any { it in english }) found - short else found
    }

    /** Models like to write "f***". Nobody who swears does, so the word is put back, the user's own first. */
    fun unmask(text: String, own: List<String>): String = masked.replace(text) { m ->
        val (a, z) = m.destructured
        // A single star at the end is a footnote or a correction.
        if (z.isEmpty() && m.value.length - a.length < 2) return@replace m.value
        (own + common).firstOrNull { it.length >= a.length + z.length && it.startsWith(a.lowercase()) && it.endsWith(z.lowercase()) } ?: m.value
    }
}

/** How close two people are in the words they use for each other. The wrong one is the quickest way to sound like someone else. */
enum class Closeness(val forms: Set<String>, val guidance: String) {
    TU("tu tera teri tere tujhe tujhko tereko tune tujhse".words(), "says “tu/tera” to them, never “tum” or “aap”"),
    TUM("tum tumhara tumhari tumhare tumhe tumko tumse tumne".words(), "says “tum/tumhara” to them, never “tu” or “aap”"),
    AAP("aap aapka aapki aapke aapko aapse aapne".words(), "says “aap/aapka” to them, never “tu” or “tum”"),
    TUI("tui tor toke tora toder".words(), "says “tui/tor” to them, never “tumi” or “apni”"),
    TUMI("tumi tomar tomake tomra tomader".words(), "says “tumi/tomar” to them, never “tui” or “apni”"),
    APNI("apnar apnake apnara apnader".words(), "says “apni/apnar” to them, never “tui” or “tumi”"),
    ;

    companion object {
        fun of(messages: List<List<String>>): Closeness? {
            val hits = entries.associateWith { c -> messages.count { w -> w.any { it in c.forms } } }.filterValues { it > 0 }
            val (best, n) = hits.maxByOrNull { it.value } ?: return null
            return best.takeIf { n * 3 >= hits.values.sum() * 2 }
        }
    }
}

private fun String.words() = split(' ').toSet()

/** What kind of chat this is, as far as its words tell, so that habits are only borrowed from chats of the same kind. */
data class Register(val closeness: Closeness?, val swears: Boolean, val formal: Boolean, val language: String?) {
    /** Higher is more alike, 0 is another kind of chat. */
    fun likeness(o: Register): Int {
        if (formal != o.formal || swears && !o.swears || language != null && o.language != null && language != o.language) return 0
        if (closeness != null && o.closeness != null && closeness != o.closeness) return 0
        return 1 + (if (closeness != null && closeness == o.closeness) 2 else 0) + (if (swears == o.swears) 1 else 0) + if (language != null && language == o.language) 1 else 0
    }

    companion object {
        /** Both sides count: people mostly talk to each other the same way. */
        fun of(messages: List<ChatMessage>): Register {
            val texts = messages.filter { it.direction != Direction.UNKNOWN }.takeLast(200).map { it.text }
            val words = texts.map(TextTokens::words)
            val sent = messages.filter { it.direction == Direction.OUTGOING }
            return Register(
                Closeness.of(words), texts.count(Swearing::isIn).let { it > 0 && it * 25 >= texts.size },
                (if (sent.size >= 3) StyleAnalyzer.analyze(sent) else StyleAnalyzer.analyze(messages.map { it.copy(direction = Direction.OUTGOING) })).formality > 0.6,
                // Many short lines have no telling word, so a language that shows up now and then is the one they use.
                texts.mapNotNull(LanguageGuesser::guess).groupingBy { it }.eachCount().let { all -> (all.filter { !it.key.startsWith("Latin-script") && it.value * 5 >= texts.size }.ifEmpty { all }).maxByOrNull { it.value }?.key },
            )
        }
    }
}
