package com.hakkanshah.wingman.core

import com.hakkanshah.wingman.core.Fixtures.msg
import com.hakkanshah.wingman.core.context.*
import com.hakkanshah.wingman.core.memory.*
import com.hakkanshah.wingman.core.model.ChatMessage
import com.hakkanshah.wingman.core.reply.*
import org.junit.Assert.*
import org.junit.Test

class RegisterTest {
    private fun chat(vararg lines: String): List<ChatMessage> = lines.mapIndexed { i, l -> msg(l.drop(2), l.startsWith("Y"), (i + 1) * 60_000L, i + 1L) }
    private val rough = chat(
        "T tu kaha hai bc", "Y ghar pe hu bc", "T aa ja", "Y abe itni dhoop me kon aayega bsdk", "T paise de mere", "Y mil jayenge tujhe rota kyu hai", "T match dekha", "Y umpire chutiya tha",
        "T chal", "Y haan kal karunga bhai", "T pakka", "Y tera kya plan hai bc", "T kuch nahi", "Y to aa ja na saale", "T ok", "Y haan aata hu", "T tu le aa", "Y nahi tu la bkl",
    )
    private val soft = chat(
        "T tum kaha ho", "Y ghar pe hu", "T khana khaya", "Y haan tumne khaya kya", "T nahi", "Y kha lo na please", "T miss you", "Y miss you too ❤️", "T tum late ho", "Y sorry na kaam me tha",
        "T hmm", "Y naraz mat ho tum", "T theek hai", "Y kal milte hain na", "T haan", "Y tum batao kaha", "T cafe", "Y haan wahi chalte hain", "T ok", "Y so jao ab tum", "T gn", "Y good night ❤️", "T uthe", "Y haan abhi utha", "T acha", "Y haan",
    )

    @Test fun `swear words are found, and because is not one`() {
        for (t in listOf("kya hua bc", "abe BSDK sun", "chutiya hai wo", "what the fuck", "bhenchod yaar", "साले सुन")) assertTrue(t, Swearing.isIn(t))
        for (t in listOf("i cant come bc im sick", "chutti kab hai", "big sale today", "class at 5", "I assume so", "lund university".drop(5))) assertFalse(t, Swearing.isIn(t))
    }

    @Test fun `masked words become the user's own`() {
        assertEquals("kya hua bsdk", Swearing.unmask("kya hua b***", listOf("bsdk")))
        assertEquals("fucking hell", Swearing.unmask("f***ing hell", emptyList()))
        assertEquals("5 * 3 and a*", Swearing.unmask("5 * 3 and a*", emptyList()))
    }

    @Test fun `the way two people address each other is read from the chat`() {
        val a = StyleAnalyzer.analyze(rough).habits; val b = StyleAnalyzer.analyze(soft).habits
        assertEquals(Closeness.TU, a.closeness); assertEquals(Closeness.TUM, b.closeness)
        assertTrue(a.cussRate > .3 && "bc" in a.cuss); assertTrue(b.cuss.isEmpty())
    }

    private fun prompt(past: List<ChatMessage>, ask: String, spice: Spice = Spice.FITS, tone: Tone = Tone.NATURAL): String {
        val t = Twin.of(past); val all = past + msg(ask, at = 9_000_000, id = 99)
        return PromptBuilder.build(ReplyRequest(ContextAssembler().assemble(ContextInput("A", false, all, style = t.style, styleSamples = t.samples, exchanges = t.exchanges, now = 9_100_000)), spice = spice, tone = tone), "<<B>>")[1].text
    }

    @Test fun `the last words of the prompt say how they talk to this one`() {
        val p = prompt(rough, "aa raha hai?").substringAfter("## Task")
        assertTrue("“tu/tera”" in p && "the replies does" !in p && "“bc”" in p)
        assertFalse("“bc”" in prompt(rough, "aa raha hai?", Spice.CLEAN).substringAfter("## Task"))
        assertFalse("Remember" in prompt(rough, "aa raha hai?", tone = Tone.PROFESSIONAL))
        val s = prompt(soft, "tum kaha ho").substringAfter("## Task")
        assertTrue("“tum/tumhara”" in s && "never calls them “bhai”" in s && "swears" !in s)
    }

    @Test fun `a partner is never called bro`() {
        val f = Fillers(Twin.of(soft).style, Tone.NATURAL, emptyList(), "yaad aati hai?")
        assertEquals(listOf("haan, roz aati hai"), f.apply(listOf(Suggestion("natural", "haan bhai, roz aati hai"))).map { it.text })
    }

    @Test fun `a new chat borrows habits only from chats of its kind`() {
        val t = Twin.of(chat("T tu aa raha hai na bc"), listOf(soft, rough))
        assertTrue(t.style.general && t.style.habits.closeness == Closeness.TU && "bc" in t.style.habits.cuss)
        val quiet = Twin.of(chat("T tum aa rahe ho"), listOf(rough, soft))

        assertTrue(quiet.style.habits.cuss.isEmpty() && quiet.style.habits.closeness == Closeness.TUM)
        assertTrue(Twin.of(chat("T Good morning. Please confirm the meeting."), listOf(rough)).style.habits.cuss.isEmpty())
    }

    @Test fun `nothing told to one person turns up in another chat`() {
        val secret = rough + chat("Y riya se breakup ho gaya", "Y mera pin batana mat", "Y loan le liya maine")
        val t = Twin.of(chat("T tu aa raha hai na bc"), listOf(secret, secret, soft))
        for (w in listOf("riya", "breakup", "loan", "pin", "umpire", "dhoop")) assertFalse(w, (t.samples + t.style.describe()).any { w in it })
        assertTrue(t.exchanges.isEmpty())
    }

    @Test fun `spelling does not hide a moment like this one`() {
        assertEquals(TextTokens.sound("nahi"), TextTokens.sound("nhi")); assertEquals(TextTokens.sound("bahut"), TextTokens.sound("bohot"))
        val all = listOf(Exchange("kidhar hai abhi", "ghar", 1), Exchange("charger dega mera", "kal le lena", 2), Exchange("paisa kab dega", "mil jayega", 3))
        assertEquals("mil jayega", Exchanges.pick(all, "bhai paise kb degaa", 4, 1).single().you)
    }

    @Test fun `talk from before a long break is left out`() {
        val old = (1..30).map { msg("old $it", out = it % 2 == 0, at = it * 1000L, id = it.toLong()) }
        val new = (31..42).map { msg("new $it", out = it % 2 == 0, at = 90_000_000L + it * 1000, id = it.toLong()) }
        val r = ContextAssembler().assemble(ContextInput("A", false, old + new, now = 91_000_000)).recent
        assertTrue(r.all { it.text.startsWith("new") }); assertEquals(12, r.size)
    }

    @Test fun `three thousand messages are searched in no time`() {
        val all = (1..1500).map { Exchange("kya kar raha hai number $it aaj shaam ko", "kuch nahi $it", it.toLong()) }
        Exchanges.pick(all, "aaj kya kar raha", 2000); val t = System.nanoTime(); Exchanges.pick(all, "aaj kya kar raha", 2000)
        val ms = (System.nanoTime() - t) / 1_000_000; println("PICK $ms ms"); assertTrue("$ms", ms < 400)
    }
}
