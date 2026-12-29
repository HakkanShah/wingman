package com.hakkanshah.wingman.core.memory

/** Tokenising shared by search, ranking and extraction. Works across Latin, Devanagari and Bengali. */
object TextTokens {
    private val word = Regex("""[\p{L}\p{M}\p{N}]+""")

    private val stop: Set<String> = (
        "a an the and or but if so of to in on at for from with by as is are was were be been am do does did done have has had " +
            "i you he she it we they me him her us them my your his its our their this that these those there here what when where who why how " +
            "will would can could should may might not no yes ok okay just also then than too very really get got go going come about now up out all any some " +
            "im ill ive dont didnt cant wont its thats lets hey hi hello hmm haan ha han nahi nhi na ka ki ke ko se me mein main mai tu tum aap hai hain ho hu hun hoon tha thi the kya kyu kyun " +
            "to bhi hi toh wo woh ye yeh ek aur kar karo raha rahi rahe ami tumi apni ki na ta te er ache achhe kore korche " +
            "है हैं का की के को से में मैं तुम आप और यह वह क्या नहीं हाँ तो भी ही আমি তুমি আপনি কি না এই ওই আর হ্যাঁ তো"
        ).split(' ').toSet()

    fun words(text: String): List<String> =
        word.findAll(text.lowercase().replace("'", "").replace("’", "")).map { it.value }.toList()

    fun keywords(text: String): List<String> = words(text).filter { it.length > 1 && it !in stop }.distinct()

    /** Builds an FTS4 MATCH expression. Terms are bare word characters, so nothing needs escaping. */
    fun ftsQuery(text: String, limit: Int = 8): String? =
        keywords(text).sortedByDescending { it.length }.take(limit)
            .map { if (it.length >= 4) "$it*" else it }
            .takeIf { it.isNotEmpty() }?.joinToString(" OR ")
}
