package com.hakkanshah.wingman.core.memory

import com.hakkanshah.wingman.core.model.ChatMessage
import com.hakkanshah.wingman.core.model.Direction

/** Names the language of a chat well enough to stop a model from drifting into formal English. */
object LanguageGuesser {
    private val hinglish = "hai hain nahi nhi kya kyu kyun kaise kab kahan kaha acha accha theek thik haan bhai yaar mein mai tum aap tera mera kar karo karna raha rahi hoga gaya gya chal chalo abhi kal bol bata matlab sahi bas wala wali aaj toh koi kuch hu hun hoon tha thi kon kaun tu tujhe tereko mujhe mera mere tere teri meri abe saala saale jayega jayenge karunga karungi dekha dekho lena dena dega dunga aata aaja batao bolo suno phir kitna kitne unko usko isko apna apni ghar pe rha rhi kaam raat shaam subah paise wahi yahi aur lekin magar".split(' ').toSet()
    private val banglish = "ami tumi apni achi acho ache bhalo valo kemon kothay kobe keno hobe hoyeche korbo korchi korche jabo jachi asbo ashbo bolo bolchi thik amar tomar amader khub ekhon ajke kalke nai nei ki dada didi bujhlam accha kichu kothai ekhane ekhaney okhane korchis achis jabi asbi kene hobek parbo parchi lagche dekha hocche".split(' ').toSet()

    fun guess(text: String): String? {
        var deva = 0; var beng = 0; var latin = 0; var other = 0
        for (c in text) if (c.isLetter()) when (Character.UnicodeBlock.of(c)) {
            Character.UnicodeBlock.DEVANAGARI -> deva++
            Character.UnicodeBlock.BENGALI -> beng++
            Character.UnicodeBlock.BASIC_LATIN, Character.UnicodeBlock.LATIN_1_SUPPLEMENT, Character.UnicodeBlock.LATIN_EXTENDED_A -> latin++
            else -> other++
        }
        val total = deva + beng + latin + other
        if (total < 2) return null
        if (deva * 2 > total) return "Hindi (Devanagari script)"
        if (beng * 2 > total) return "Bengali (Bengali script)"
        if (other * 2 > total) return "the same non-Latin language and script as the chat"
        val words = TextTokens.words(text)
        val hi = words.count { it in hinglish }
        val bn = words.count { it in banglish }
        return when {
            hi >= 1 && hi >= bn && hi * 6 >= words.size -> "Hinglish (Hindi written in Latin letters, mixed with English)"
            bn >= 1 && bn * 6 >= words.size -> "Banglish (Bengali written in Latin letters, mixed with English)"
            else -> "Latin-script (match the chat's own language; plain English if it is English)"
        }
    }

    /** The newest messages weigh the most, and the user's own count double: the reply has to sound like them. */
    fun ofConversation(recent: List<ChatMessage>): String? =
        recent.takeLast(8).mapIndexedNotNull { i, m -> guess(m.text)?.let { it to (i + 1) * if (m.direction == Direction.OUTGOING) 2 else 1 } }
            .groupBy({ it.first }, { it.second }).maxByOrNull { it.value.sum() }?.key
}
