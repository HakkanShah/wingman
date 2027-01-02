package com.hakkanshah.wingman.core.memory

import com.hakkanshah.wingman.core.capture.Media
import com.hakkanshah.wingman.core.model.ChatMessage
import com.hakkanshah.wingman.core.model.Direction
import kotlinx.serialization.Serializable

@Serializable
data class StyleProfile(
    val sampleSize: Int = 0,
    val medianWords: Int = 0,
    val lowercaseStarts: Double = 0.0,
    val endsWithPeriod: Double = 0.0,
    val emojiRate: Double = 0.0,
    val topEmojis: List<String> = emptyList(),
    val language: String? = null,
    val mixesLanguages: Boolean = false,
    val formality: Double = 0.5,
    val expressions: List<String> = emptyList(),
    /** Taken from all of the user's chats, because this one has too little to go on. */
    val general: Boolean = false,
    val habits: Habits = Habits(),
) {
    /** Below this the profile says more about chance than about the person. */
    val reliable: Boolean get() = sampleSize >= 8

    /** Someone with enough messages here who never once said "bro" to them. */
    val strangerToCalls: Boolean get() = reliable && sampleSize >= 12 && habits.calls == 0.0 && habits.address.isEmpty()

    fun describe(): List<String> = buildList {
        if (sampleSize == 0) return@buildList
        val h = habits
        add("usual length: about $medianWords words" + if (h.long > h.short) ", from ${h.short} to ${h.long}" else "")
        if (h.burst >= 1.6) add("often sends a thought as several short messages")
        if (lowercaseStarts > 0.6) add("usually starts in lowercase")
        else if (lowercaseStarts < 0.2) add("capitalises normally")
        if (endsWithPeriod < 0.15) add("rarely ends with a full stop") else if (endsWithPeriod > 0.6) add("ends sentences with full stops")
        if (emojiRate < 0.05) add("almost never uses emoji")
        else add("uses emoji in about ${(emojiRate * 100).toInt()}% of messages" + if (topEmojis.isEmpty()) "" else ", mostly ${topEmojis.joinToString(" ")}")
        language?.takeUnless { it.startsWith("Latin-script") }?.let { add("writes in $it") }
        if (mixesLanguages) add("switches between languages")
        // How formal someone is depends on whom they talk to, so other chats say nothing about it here.
        if (!general) add(if (formality > 0.65) "formal and polite" else if (formality < 0.35) "very casual" else "relaxed but clear")
        if (h.laughRate >= 0.08) h.laugh?.let { add("laughs with “$it”, in about ${(h.laughRate * 100).toInt()}% of messages and not in the others") }
        if (h.spellings.isNotEmpty()) add("spells " + h.spellings.entries.take(8).joinToString(", ") { "${it.key} as “${it.value}”" })
        if (h.dropsApostrophes) add("leaves out apostrophes, as in “dont”")
        if (h.stretches) add("stretches words for feeling, as in “sooo”")
        if (h.exclaims < 0.04 && reliable) add("hardly ever uses exclamation marks")
        if (h.asks > 0.35) add("asks a lot of questions back") else if (h.asks < 0.08 && reliable) add("rarely asks something back")
        if (h.address.isNotEmpty()) add("calls them ${h.address.joinToString(", ") { "“$it”" }}")
        if (h.yes.isNotEmpty()) add("agrees with ${h.yes.joinToString(", ") { "“$it”" }}")
        if (h.no.isNotEmpty()) add("refuses with ${h.no.joinToString(", ") { "“$it”" }}")
        if (h.hello.isNotEmpty()) add("opens with ${h.hello.joinToString(", ") { "“$it”" }}")
        h.closeness?.let { add(it.guidance) }
        h.self?.let { add("speaks as $it") }
        if (h.cuss.isNotEmpty()) add("swears in about ${(h.cussRate * 100).toInt()}% of messages, with ${h.cuss.joinToString(", ") { "“$it”" }}")
        if (expressions.isNotEmpty()) add("often says: ${expressions.joinToString(", ") { "“$it”" }}")
    }
}

/** Builds a per-conversation picture of how the user writes, from their own sent messages only. */
object StyleAnalyzer {
    internal val emoji = Regex("""[\x{1F300}-\x{1FAFF}\x{2600}-\x{27BF}]\x{FE0F}?[\x{1F3FB}-\x{1F3FF}]?""")
    private val casual = setOf("lol", "haha", "hahaha", "lmao", "bro", "bruh", "yaar", "bhai", "dude", "gonna", "wanna", "ya", "yep", "nah", "u", "ur", "k", "omg", "btw", "idk", "arre", "abe", "re", "dost", "vai")
    private val formal = setOf("please", "kindly", "regards", "thank", "thanks", "sir", "madam", "maam", "sincerely", "appreciate", "apologies", "confirm", "regarding", "attached", "ji", "dhanyavaad", "dhonnobad")

    /** Habits only. What was said in other chats, and in which language, stays out. */
    fun general(messages: List<ChatMessage>): StyleProfile =
        analyze(messages).let { s ->
            // What they call people, how they agree and how loosely they spell depends on who it is.
            s.copy(expressions = emptyList(), language = null, mixesLanguages = false, general = true, habits = Habits(s.habits.short, s.habits.long, s.habits.burst, asks = s.habits.asks, exclaims = s.habits.exclaims, dropsApostrophes = s.habits.dropsApostrophes))
        }

    fun analyze(messages: List<ChatMessage>): StyleProfile {
        val sent = messages.filter { it.direction == Direction.OUTGOING && it.text.isNotBlank() && !Media.only(it.text) }.map { it.text.trim() }.takeLast(300)
        if (sent.isEmpty()) return StyleProfile()
        val lengths = sent.map { it.split(Regex("\\s+")).size }.sorted()
        val cased = sent.mapNotNull { s -> s.firstOrNull(Char::isLetter)?.takeIf { it.isUpperCase() || it.isLowerCase() } }
        val emojis = sent.flatMap { s -> emoji.findAll(s).map { it.value } }
        val words = sent.map(TextTokens::words)
        val casualHits = words.count { w -> w.any { it in casual } }
        val formalHits = words.count { w -> w.any { it in formal } }
        val languages = sent.mapNotNull(LanguageGuesser::guess).groupingBy { it }.eachCount()
        val punctuation = sent.count { it.last() in ".!" }.toDouble() / sent.size
        val lower = if (cased.isEmpty()) 0.0 else cased.count { it.isLowerCase() }.toDouble() / cased.size
        return StyleProfile(
            sampleSize = sent.size,
            medianWords = lengths[lengths.size / 2],
            lowercaseStarts = lower,
            endsWithPeriod = sent.count { it.last() == '.' }.toDouble() / sent.size,
            emojiRate = sent.count { emoji.containsMatchIn(it) }.toDouble() / sent.size,
            topEmojis = emojis.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(4).map { it.key },
            language = languages.maxByOrNull { it.value }?.key,
            mixesLanguages = languages.size > 1 && languages.values.sorted().let { it[it.size - 2] } * 5 >= sent.size,
            formality = (0.45 + 0.6 * formalHits / sent.size - 0.8 * casualHits / sent.size + 0.15 * punctuation - 0.2 * lower).coerceIn(0.0, 1.0),
            expressions = expressions(words),
            habits = HabitReader.read(sent, words, turns(messages)),
        )
    }

    private fun turns(messages: List<ChatMessage>): List<Int> {
        // Without the other side there is no telling where a turn ends.
        if (messages.none { it.direction == Direction.INCOMING }) return emptyList()
        val out = mutableListOf<Int>(); var run = 0
        for (m in messages) if (m.direction == Direction.OUTGOING) run++ else { if (run > 0) out += run; run = 0 }
        return if (run > 0) out + run else out
    }

    private fun expressions(messages: List<List<String>>): List<String> {
        val counts = HashMap<String, Int>()
        for (w in messages) {
            val seen = HashSet<String>()
            for (n in 1..3) for (i in 0..w.size - n) {
                val g = w.subList(i, i + n)
                if (g.any { it.any(Char::isDigit) }) continue
                if (n == 1 && (g[0].length < 3 || TextTokens.keywords(g[0]).isEmpty())) continue
                seen += g.joinToString(" ")
            }
            seen.forEach { counts.merge(it, 1, Int::plus) }
        }
        val floor = maxOf(3, messages.size / 25)
        val ranked = counts.filter { it.value >= floor }.entries.sortedByDescending { it.value * it.key.count { c -> c == ' ' }.plus(1) }
        val picked = mutableListOf<String>()
        for (e in ranked) {
            if (picked.none { it.contains(e.key) || e.key.contains(it) }) picked += e.key
            if (picked.size == 6) break
        }
        return picked
    }
}
