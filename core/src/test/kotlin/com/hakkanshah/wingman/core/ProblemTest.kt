package com.hakkanshah.wingman.core

import com.hakkanshah.wingman.core.ai.Attempt
import com.hakkanshah.wingman.core.ai.LlmError
import com.hakkanshah.wingman.core.ai.NoProviderException
import com.hakkanshah.wingman.core.ai.ProviderId
import com.hakkanshah.wingman.core.reply.Links
import com.hakkanshah.wingman.core.reply.Problem
import com.hakkanshah.wingman.core.reply.Problem.Fix
import com.hakkanshah.wingman.core.reply.Problem.Kind
import org.junit.Assert.*
import org.junit.Test

class ProblemTest {
    private val now = 1_000_000L
    private fun of(kind: NoProviderException.Kind, vararg tried: Pair<ProviderId, LlmError>, inMs: Long? = null, again: Boolean = false) =
        Problem.of(NoProviderException(kind, tried.map { Attempt(it.first, it.second.message.orEmpty()) }, inMs?.let { now + it }), now, again)
    private val all = NoProviderException.Kind.ALL_FAILED
    private val resting = NoProviderException.Kind.COOLING_DOWN
    private val limited = LlmError.RateLimited(null)

    @Test fun `a short wait counts down and retries by itself`() {
        // The request that runs into the limit says ALL_FAILED, the ones after it COOLING_DOWN.
        for (kind in listOf(all, resting)) {
            val p = of(kind, ProviderId.GROQ to limited, inMs = 12_000)
            assertEquals(Kind.BUSY, p.kind); assertEquals("Busy right now", p.title); assertTrue(p.auto); assertNull(p.fix(now))
            assertEquals(12, p.seconds(now)); assertEquals(12, p.seconds(now + 1)); assertEquals(11, p.seconds(now + 1_000))
            assertEquals(1f, p.left(now), 0f); assertEquals(.5f, p.left(now + 6_000), .001f); assertEquals(0f, p.left(now + 20_000), 0f)
            assertEquals("Busy right now. Trying again for you in 12 seconds", p.spoken(now))
        }
    }
    @Test fun `it retries by itself only once`() {
        val p = of(resting, ProviderId.GROQ to limited, inMs = 5_000, again = true)
        assertEquals("Still busy", p.title); assertFalse(p.auto)
        assertNull(p.fix(now)); assertEquals(Fix.RETRY, p.fix(now + 5_000)); assertEquals("You can try again", p.detail(now + 5_000))
    }
    @Test fun `a long wait says when and offers another provider`() {
        assertEquals(Kind.BUSY, of(resting, inMs = Problem.WATCHABLE_MS).kind)
        val p = of(resting, ProviderId.GROQ to limited, inMs = 14 * 60_000L)
        assertEquals(Kind.LIMIT, p.kind); assertFalse(p.auto); assertFalse(p.counting(now))
        assertEquals("Back in 14 minutes", p.detail(now)); assertEquals("Back in 1 minute", p.detail(now + 13 * 60_000L))
        assertEquals(Fix.OPEN, p.fix(now)); assertEquals("Retry", p.action(now + 14 * 60_000L))
        assertEquals("Back in 3 hours", of(resting, inMs = 3 * 3_600_000L).detail(now))
    }
    @Test fun `ticks land on the change of the number`() {
        val short = of(resting, inMs = 2_500)
        assertEquals(500, short.tick(now)); assertEquals(1_000, short.tick(now + 500)); assertEquals(1, short.tick(now + 9_000))
        assertEquals(60_000, of(resting, inMs = 600_000).tick(now))
    }
    @Test fun `a rejected key names its provider`() {
        assertEquals("Groq key rejected", of(all, ProviderId.GROQ to LlmError.InvalidKey()).title)
        assertEquals("Gemini key rejected", of(all, ProviderId.GROQ to LlmError.Network(), ProviderId.GEMINI to LlmError.InvalidKey()).title)
        assertEquals("Key rejected", of(all, ProviderId.CUSTOM to LlmError.InvalidKey()).title)
        assertEquals("Fix", of(all, ProviderId.GROQ to LlmError.InvalidKey()).action(now))
    }
    @Test fun `a key can wait when another provider is back in seconds, but not when it takes long`() {
        val tried = arrayOf(ProviderId.GROQ to LlmError.InvalidKey(), ProviderId.GEMINI to limited)
        assertEquals(Kind.BUSY, of(all, *tried, inMs = 10_000).kind)
        assertEquals(Kind.KEY, of(all, *tried, inMs = 600_000).kind)
    }
    @Test fun `other things to set up`() {
        assertEquals("Pick another for Groq", of(all, ProviderId.GROQ to LlmError.ModelUnavailable("x")).detail(now))
        assertEquals("Wrong address", of(all, ProviderId.CUSTOM to LlmError.BadAddress("Use an https address.")).title)
        assertEquals("Set up", of(NoProviderException.Kind.NOT_CONFIGURED).action(now))
        assertEquals("Daily limit reached", of(NoProviderException.Kind.DAILY_LIMIT).title)
    }
    @Test fun `no connection only when nobody could be reached`() {
        assertEquals(Kind.OFFLINE, of(all, ProviderId.GROQ to LlmError.Network(), ProviderId.GEMINI to LlmError.Network()).kind)
        val p = of(all, ProviderId.GROQ to LlmError.Network(), ProviderId.GEMINI to LlmError.Unusable())
        assertEquals("Couldn't write a reply", p.title); assertNull(p.detail(now)); assertEquals(Fix.RETRY, p.fix(now))
        assertEquals("Groq took too long", of(all, ProviderId.GROQ to LlmError.Timeout()).detail(now))
    }
    @Test fun `a wait that is already over can be retried at once`() = assertEquals(Fix.RETRY, of(resting, inMs = -5).fix(now))
    @Test fun `every title is short`() {
        val some = listOf(Problem.memoryOff(1), Problem.sameName, Problem.noMemory, Problem.failed) + ProviderId.entries.map { of(all, it to LlmError.InvalidKey()) }
        some.forEach { assertTrue(it.title, it.title.length <= 23 && it.title.split(" ").size <= 4) }
    }

    @Test fun `every button leads to the screen that solves it`() {
        val links = listOf(
            "providers" to of(NoProviderException.Kind.NOT_CONFIGURED), "providers" to of(resting, ProviderId.GROQ to limited, inMs = 600_000),
            "provider/gemini?at=KEY" to of(all, ProviderId.GROQ to LlmError.Network(), ProviderId.GEMINI to LlmError.InvalidKey()),
            "provider/groq?at=MODEL" to of(all, ProviderId.GROQ to LlmError.ModelUnavailable("x")),
            "provider/custom?at=ADDRESS" to of(all, ProviderId.CUSTOM to LlmError.BadAddress("Use an https address.")),
            "provider/groq?at=LIMIT" to Problem.of(NoProviderException(NoProviderException.Kind.DAILY_LIMIT, listOf(Attempt(ProviderId.GROQ, "Your daily limit"))), now),
            "chat/7?tab=OPTIONS" to Problem.memoryOff(7),
        )
        for ((link, p) in links) { assertEquals(link, p.link); assertEquals(Fix.OPEN, p.fix(now)); assertEquals(link, Links.known(link)); assertNotNull(p.action(now)) }
        for (bad in listOf(null, "", "home", "provider/groq", "provider/nobody?at=KEY", "chat/7", "chat/x?tab=OPTIONS", "providers/../chat")) assertNull(Links.known(bad))
    }
}
