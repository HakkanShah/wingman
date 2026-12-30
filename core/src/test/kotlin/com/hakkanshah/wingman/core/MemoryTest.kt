package com.hakkanshah.wingman.core

import com.hakkanshah.wingman.core.Fixtures.msg
import com.hakkanshah.wingman.core.context.*
import com.hakkanshah.wingman.core.memory.*
import com.hakkanshah.wingman.core.model.*
import com.hakkanshah.wingman.core.privacy.SensitiveFilter
import org.junit.Assert.*
import org.junit.Test

class MemoryTest {
    private val day = 86_400_000L
    private val now = 400 * day

    @Test fun `old precise match beats recent vague one`() {
        val hits = MemoryRanker.rankMessages(
            "did you book the goa hotel?",
            listOf(msg("goa hotel is booked near baga beach", at = now - 90 * day, id = 1), msg("lunch was great today", at = now, id = 2), msg("hotel food is bad always", at = now - day, id = 3)), now, 5,
        )
        assertEquals(1L, hits.first().item.id)
        assertFalse(hits.any { it.item.id == 2L })
    }

    @Test fun `fts query is safe and drops filler`() {
        val q = TextTokens.ftsQuery("where's the \"passport\" OR visa* NEAR/2 -doc?")!!
        assertFalse(q.contains('"') || q.contains('/') || q.contains('-'))
        assertTrue(q.contains("passport*"))
        assertNull(TextTokens.ftsQuery("ok haan is the"))
    }

    @Test fun `rules pick up commitments but not questions or maybes`() {
        val out = LocalExtractor.extract(listOf(msg("I'll send the files tonight", true), msg("kal bhej dunga pakka"), msg("will you send it?"), msg("if I can I'll send it"), msg("I'm allergic to peanuts")), "Rohan")
        assertEquals(listOf(MemoryKind.COMMITMENT, MemoryKind.COMMITMENT, MemoryKind.PREFERENCE), out.map { it.kind })
        assertTrue(out[0].text.startsWith("You said"))
        assertTrue(out[1].text.startsWith("Rohan said"))
    }

    @Test fun `pending questions stop at the last reply`() {
        assertEquals(listOf("7 ya 9?"), LocalExtractor.pendingQuestions(listOf(msg("where?"), msg("home", true), msg("7 ya 9?"))))
    }

    @Test fun `languages`() {
        assertTrue(LanguageGuesser.guess("kal milte hain bhai")!!.startsWith("Hinglish"))
        assertTrue(LanguageGuesser.guess("ami ekhon jabo na")!!.startsWith("Banglish"))
        assertTrue(LanguageGuesser.guess("कल मिलते हैं")!!.startsWith("Hindi"))
        assertTrue(LanguageGuesser.guess("কাল দেখা হবে")!!.startsWith("Bengali"))
        assertTrue(LanguageGuesser.guess("see you tomorrow")!!.startsWith("Latin"))
    }

    @Test fun `styles differ between friend and manager`() {
        val friend = StyleAnalyzer.analyze(List(12) { msg("haan bro done 😂", true) } + msg("IGNORED.", false))
        val boss = StyleAnalyzer.analyze(List(12) { msg("Thank you, I will confirm the schedule shortly.", true) })
        assertEquals(12, friend.sampleSize)
        assertTrue(friend.formality < 0.35 && boss.formality > 0.65)
        assertEquals(listOf("😂"), friend.topEmojis)
        assertTrue(boss.endsWithPeriod == 1.0 && boss.emojiRate == 0.0)
    }

    @Test fun `long history stays inside the budget and keeps the newest`() {
        val recent = (1..500).map { msg("message number $it about the project deadline and the client", it % 2 == 0, it * 1000L, it.toLong()) }
        val c = ContextAssembler(800).assemble(ContextInput("R", false, recent, searchHits = recent.take(50), summary = "They work together.", now = now))
        assertTrue(c.estimatedTokens <= 800)
        assertEquals(500L, c.recent.last().id)
        assertTrue(c.droppedMessages > 400)
        assertEquals("They work together.", c.summary)
        assertTrue(c.related.none { r -> c.recent.any { it.id == r.id } })
    }

    @Test fun `summary parsing tolerates noise and rejects junk`() {
        val r = Summarizer.parse("Sure! {\"summary\":\"You and Rohan plan a movie.\",\"facts\":[\"Rohan lives in Pune\"],\"commitments\":null} done", 5)!!
        assertEquals("Rohan lives in Pune", r.memories.single().text)
        assertNull(Summarizer.parse("no json here", 5))
    }

    @Test fun `codes are dropped and card numbers masked`() {
        assertNull(SensitiveFilter.sanitize("123456 is your OTP for login. Do not share it."))
        assertNull(SensitiveFilter.sanitize("Your code is 8841. Valid for 10 min"))
        assertEquals("card [card number hidden] ok", SensitiveFilter.sanitize("card 4111 1111 1111 1111 ok"))
        assertEquals("wifi password is [hidden] use it", SensitiveFilter.sanitize("wifi password is hunter2 use it"))
        assertEquals("call me on 9876543210", SensitiveFilter.sanitize("call me on 9876543210"))
        assertEquals("meet at 1930", SensitiveFilter.sanitize("meet at 1930"))
    }

    private val min = 60_000L
    @Test fun `changed suggestions are found among sent messages`() {
        val used = listOf(UsedReply("yes, 8 works. meet you outside the station?", 100 * min + 40_000), UsedReply("in! see you", 200 * min), UsedReply("haha no way", 300 * min), UsedReply("ok sure", 900 * min))
        val chat = listOf(
            msg("8 works, meet outside", out = true, at = 100 * min), // edited, stamped with the minute only
            msg("in! see you", out = true, at = 201 * min), // sent as it was
            msg("call me", out = true, at = 301 * min), // written from scratch
            msg("ok sure bro", out = true, at = 950 * min), // far too late
            msg("ok sure bro", at = 900 * min), // not the user's
        )
        assertEquals(listOf(Edit(used[0].text, "8 works, meet outside")), EditLearner.edits(used, chat))
    }
    @Test fun `one sent message explains only one suggestion`() {
        val chat = listOf(msg("see you at 8 bro", out = true, at = 10 * min))
        assertEquals(1, EditLearner.edits(listOf(UsedReply("see you at 8", 10 * min), UsedReply("see you at 8!", 10 * min + 1)), chat).size)
    }
    @Test fun `a general style carries habits but no words from other chats`() {
        val g = StyleAnalyzer.general((1..12).map { msg("secret surprise party bro", out = true) })
        assertTrue(g.reliable && g.general && g.expressions.isEmpty() && g.language == null)
        assertFalse(g.describe().joinToString().contains("secret"))
    }
}
