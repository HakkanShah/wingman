package com.hakkanshah.wingman.core.memory

import com.hakkanshah.wingman.core.reply.Fillers
import kotlinx.serialization.Serializable

/** How someone types, down to the spelling. Taken from fixed word lists, so it never holds anything private. */
@Serializable
data class Habits(
    /** The short and long end of their messages, in words. */
    val short: Int = 0,
    val long: Int = 0,
    /** Messages sent in a row before the other person answers. */
    val burst: Double = 1.0,
    val laugh: String? = null,
    /** How many of their messages laugh, out of 1. */
    val laughRate: Double = 0.0,
    /** Full spelling to the one they really use, such as "you" to "u". Only where they nearly always do it. */
    val spellings: Map<String, String> = emptyMap(),
    val address: List<String> = emptyList(),
    val yes: List<String> = emptyList(),
    val no: List<String> = emptyList(),
    val hello: List<String> = emptyList(),
    val asks: Double = 0.0,
    val exclaims: Double = 0.0,
    val dropsApostrophes: Boolean = false,
    val stretches: Boolean = false,
    val swears: Boolean = false,
    /** Their own swear words, most used first, and how many of their messages have one, out of 1. */
    val cuss: List<String> = emptyList(),
    val cussRate: Double = 0.0,
    /** How many of their messages call the other one something like "bro", out of 1. */
    val calls: Double = 0.0,
    val closeness: Closeness? = null,
    /** "karunga" or "karungi": how they speak of themselves, where a language makes them choose. */
    val self: String? = null,
)

internal object HabitReader {
    // Nothing that is also another common word: "me", "he" or a friend called Tom would prove nothing.
    private val spellings = mapOf(
        "you" to listOf("u"), "your" to listOf("ur"), "please" to listOf("pls", "plz"), "okay" to listOf("ok", "okk", "k"), "because" to listOf("cuz", "coz", "bcz"),
        "tomorrow" to listOf("tmrw", "tmr"), "tonight" to listOf("tonite", "2nite"), "though" to listOf("tho"), "about" to listOf("abt"), "message" to listOf("msg"), "people" to listOf("ppl"), "what" to listOf("wat", "wut"),
        "thanks" to listOf("thx", "tysm", "ty"), "right" to listOf("ryt"), "nothing" to listOf("nthng", "nthn"), "going" to listOf("goin"), "with" to listOf("wid"),
        "nahi" to listOf("nhi", "nai", "ni"), "hai" to listOf("h"), "hoon" to listOf("hu", "hun", "hoo"), "kar" to listOf("kr"), "raha" to listOf("rha"), "rahi" to listOf("rhi"), "kya" to listOf("kia"), "yaar" to listOf("yar", "yr"),
        "theek" to listOf("thik", "tk"), "accha" to listOf("acha", "achha"), "bhai" to listOf("bhaii", "bhy"), "kyun" to listOf("kyu", "q"), "bahut" to listOf("bohot", "bht"), "kuch" to listOf("kch", "kuchh"), "haan" to listOf("han", "hn"), "gaya" to listOf("gya"), "abhi" to listOf("abi"),
    )
    private val address = "bro bruh bhai yaar yar dude man buddy boss babe baby jaan dost sis bestie dada didi vai re".split(' ').toSet()
    private val yes = "yes yeah yep yup ya yess sure ok okay okk k haan han ha hn done cool bet hmm thik theek".split(' ').toSet()
    private val no = "no nah nope naah nahi nhi nai na never".split(' ').toSet()
    private val hello = "hi hii hey heyy heyyy hello yo sup oi oye oii arre abe".split(' ').toSet()
    private val he = Regex("(?i)\\b(?:\\w+(?:unga|oonga)|(?:raha|rha|gaya|gya|karta|krta|sakta|skta|aaya|jata|deta|leta) (?:hu|hun|hoon|hoo|tha))\\b")
    private val she = Regex("(?i)\\b(?:\\w+(?:ungi|oongi)|(?:rahi|rhi|gayi|gyi|karti|krti|sakti|skti|aayi|jati|deti|leti) (?:hu|hun|hoon|hoo|thi))\\b")
    private val laugh = Regex("(?i)\\b(?:lol|lmao|lmfao|rofl|(?:ha){2,}h?|(?:he){2,})\\b|😂|🤣|😭|💀")
    private val stretch = Regex("(\\p{L})\\1{2,}")
    private val apostrophe = Regex("(?i)\\b\\p{L}+['’](?:t|m|s|re|ll|ve|d)\\b")
    private val bare = Regex("(?i)\\b(?:dont|cant|wont|didnt|doesnt|isnt|wasnt|im|ive|thats|whats|youre|couldnt|shouldnt)\\b")

    /** @param turns how many messages the user sent each time it was their turn. */
    fun read(sent: List<String>, words: List<List<String>>, turns: List<Int>): Habits {
        val n = sent.size
        val counts = words.flatten().groupingBy { it }.eachCount()
        val lengths = sent.map { it.split(Regex("\\s+")).size }.sorted()
        fun top(set: Set<String>, from: Map<String, Int>, max: Int) = from.filter { it.key in set && it.value >= 2 }.entries.sortedByDescending { it.value }.take(max).map { it.key }
        val first = words.mapNotNull { it.firstOrNull() }.groupingBy { it }.eachCount()
        val cuss = sent.flatMap(Swearing::words).groupingBy { it }.eachCount(); val cussing = sent.count(Swearing::isIn)
        val laughs = sent.flatMap { s -> laugh.findAll(s).map { it.value.lowercase() } }.groupingBy { it }.eachCount()
        return Habits(
            short = lengths[n / 5], long = lengths[(n * 17 / 20).coerceAtMost(n - 1)],
            burst = if (turns.isEmpty()) 1.0 else turns.average(),
            laugh = laughs.maxByOrNull { it.value }?.takeIf { it.value >= 2 }?.key,
            laughRate = sent.count { laugh.containsMatchIn(it) }.toDouble() / n,
            spellings = spellings.mapNotNull { (full, forms) ->
                val best = forms.maxByOrNull { counts[it] ?: 0 }!!
                val hits = counts[best] ?: 0
                if (hits >= 3 && hits >= 5 * (counts[full] ?: 0)) full to best else null
            }.toMap(),
            address = top(address, counts, 3), yes = top(yes, first, 3), no = top(no, first, 2), hello = top(hello, first, 2),
            asks = sent.count { '?' in it }.toDouble() / n,
            exclaims = sent.count { '!' in it }.toDouble() / n,
            dropsApostrophes = sent.sumOf { bare.findAll(it).count() }.let { b -> b >= 3 && b >= 4 * sent.sumOf { apostrophe.findAll(it).count() } },
            stretches = sent.count { stretch.containsMatchIn(it) } * 20 >= n && n >= 8,
            swears = cussing >= 2, cuss = if (cussing < 2) emptyList() else cuss.entries.sortedByDescending { it.value }.take(6).map { it.key }, cussRate = cussing.toDouble() / n,
            calls = sent.count(Fillers::calls).toDouble() / n,
            closeness = Closeness.of(words),
            self = (sent.count(he::containsMatchIn) to sent.count(she::containsMatchIn)).let { (m, f) -> if (m >= 2 && m >= 4 * f) "a man (“karunga”, “raha hu”)" else if (f >= 2 && f >= 4 * m) "a woman (“karungi”, “rahi hu”)" else null },
        )
    }
}
