package com.hakkanshah.wingman.core

import com.hakkanshah.wingman.core.ai.*
import com.hakkanshah.wingman.core.context.PromptMessage
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.*
import org.junit.Assert.*

class ProviderTest {
    private val server = MockWebServer()
    private val http = HttpClients.create()
    private val req = LlmRequest(listOf(PromptMessage(PromptMessage.Role.SYSTEM, "sys"), PromptMessage(PromptMessage.Role.USER, "hi")))

    @Before fun up() = server.start()
    @After fun down() = server.close()

    private fun cfg(id: ProviderId, limit: Int = 0) = ProviderConfig(id, true, "k-secret", consented = true, dailyLimit = limit, accountId = "acc", baseUrl = "http://x")
    private fun sse(vararg d: String) = MockResponse.Builder().addHeader("Content-Type", "text/event-stream").body(d.joinToString("") { "data: $it\n\n" }).build()
    private fun err(code: Int, body: String = "", vararg h: Pair<String, String>) = MockResponse.Builder().code(code).body(body).apply { h.forEach { addHeader(it.first, it.second) } }.build()
    private fun openAi() = OpenAiCompatibleProvider(http, server.url("/v1").toString())
    private fun gemini() = GeminiProvider(http, server.url("/v1beta").toString().trimEnd('/'))

    @Test fun `groq streams deltas and authenticates by header`() = runBlocking {
        server.enqueue(sse("""{"choices":[{"delta":{"content":"he"}}]}""", """{"choices":[{"delta":{"content":"y"}}]}""", "[DONE]"))
        assertEquals("hey", openAi().stream(cfg(ProviderId.GROQ), req).toList().joinToString(""))
        val r = server.takeRequest()
        assertEquals("Bearer k-secret", r.headers["Authorization"])
        val body = r.body!!.utf8()
        assertTrue(body.contains("\"stream\":true") && body.contains("reasoning_effort"))
    }

    @Test fun `unsupported options are dropped and retried once`() = runBlocking {
        server.enqueue(err(400, """{"error":{"message":"response_format not supported"}}"""))
        server.enqueue(sse("""{"choices":[{"delta":{"content":"ok"}}]}"""))
        assertEquals("ok", openAi().stream(cfg(ProviderId.GROQ), req).toList().joinToString(""))
        server.takeRequest()
        assertFalse(server.takeRequest().body!!.utf8().contains("response_format"))
    }

    @Test fun `gemini streams, skips thoughts and keeps the key out of the url`() = runBlocking {
        server.enqueue(sse("""{"candidates":[{"content":{"parts":[{"text":"plan","thought":true},{"text":"hel"}]}}]}""", """{"candidates":[{"content":{"parts":[{"text":"lo"}]},"finishReason":"STOP"}]}"""))
        assertEquals("hello", gemini().stream(cfg(ProviderId.GEMINI), req).toList().joinToString(""))
        val r = server.takeRequest()
        assertEquals("k-secret", r.headers["x-goog-api-key"])
        assertFalse(r.url.toString().contains("k-secret"))
        assertTrue(r.url.toString().contains(":streamGenerateContent?alt=sse"))
    }

    private suspend fun failure(p: LlmProvider, id: ProviderId) = runCatching { p.stream(cfg(id), req).collect() }.exceptionOrNull()

    @Test fun `errors are typed`() = runBlocking {
        server.enqueue(err(401)); assertTrue(failure(openAi(), ProviderId.GROQ) is LlmError.InvalidKey)
        server.enqueue(err(429, "", "retry-after" to "7")); assertEquals(7000L, (failure(openAi(), ProviderId.GROQ) as LlmError.RateLimited).retryAfterMs)
        server.enqueue(err(429, """{"error":{"details":[{"retryDelay": "17s"}]}}""")); assertEquals(17000L, (failure(gemini(), ProviderId.GEMINI) as LlmError.RateLimited).retryAfterMs)
        server.enqueue(err(400, """{"error":{"message":"API key not valid."}}""")); assertTrue(failure(gemini(), ProviderId.GEMINI) is LlmError.InvalidKey)
        server.enqueue(err(404)); assertTrue(failure(openAi(), ProviderId.GROQ) is LlmError.ModelUnavailable)
        server.enqueue(err(503)); assertTrue(failure(openAi(), ProviderId.GROQ) is LlmError.Server)
        server.enqueue(sse("""{"promptFeedback":{"blockReason":"SAFETY"}}""")); assertTrue(failure(gemini(), ProviderId.GEMINI) is LlmError.Blocked)
    }

    @Test fun `cancelling aborts the call`() = runBlocking {
        server.enqueue(MockResponse.Builder().headersDelay(20, TimeUnit.SECONDS).body("x").build())
        val job = launch(Dispatchers.IO) { openAi().stream(cfg(ProviderId.GROQ), req).collect() }
        server.takeRequest(5, TimeUnit.SECONDS)
        withTimeout(3000) { job.cancelAndJoin() }
        // The HTTP client ticks the call off on a thread of its own.
        repeat(100) { if (http.dispatcher.runningCallsCount() > 0) Thread.sleep(20) }
        assertEquals(0, http.dispatcher.runningCallsCount())
    }

    @Test fun `model lists are filtered`() = runBlocking {
        server.enqueue(MockResponse.Builder().body("""{"data":[{"id":"whisper-large-v3"},{"id":"openai/gpt-oss-20b"}]}""").build())
        assertEquals(listOf("openai/gpt-oss-20b"), openAi().models(cfg(ProviderId.GROQ)))
        server.enqueue(MockResponse.Builder().body("""{"data":[{"id":"a/paid","pricing":{"prompt":"0.1","completion":"0.2"}},{"id":"b/x:free","pricing":{"prompt":"0","completion":"0"}}]}""").build())
        assertEquals(listOf("b/x:free"), openAi().models(cfg(ProviderId.OPENROUTER)))
        server.enqueue(MockResponse.Builder().body("""{"models":[{"name":"models/gemini-x-flash","supportedGenerationMethods":["generateContent"]},{"name":"models/embed","supportedGenerationMethods":["embedContent"]}]}""").build())
        assertEquals(listOf("gemini-x-flash"), gemini().models(cfg(ProviderId.GEMINI)))
    }

    @Test fun `a former default is replaced once and a choice is kept`() {
        assertEquals(ProviderId.GROQ.defaultModel, ProviderId.GROQ.settled("openai/gpt-oss-120b", 0))
        assertEquals("openai/gpt-oss-120b", ProviderId.GROQ.settled("openai/gpt-oss-120b", ProviderId.ERA))
        assertEquals("openai/gpt-oss-20b", ProviderId.GROQ.settled("openai/gpt-oss-20b", 0))
        assertEquals("openai/gpt-oss-120b", ProviderId.CUSTOM.settled("openai/gpt-oss-120b", 0))
    }

    @Test fun `config never prints its key`() = assertFalse(cfg(ProviderId.GROQ).toString().contains("secret"))

    @Test fun `a model that turns the options down is asked plainly from then on`() = runBlocking {
        val p = openAi()
        server.enqueue(err(400, """{"error":{"message":"unknown field reasoning_effort"}}""")); repeat(2) { server.enqueue(sse(fine)) }
        repeat(2) { p.stream(cfg(ProviderId.GROQ), req).collect() }
        assertEquals(3, server.requestCount)
        server.enqueue(err(400, """{"error":{"message":"Failed to generate JSON"}}""")); repeat(2) { server.enqueue(sse(fine)) }
        repeat(2) { p.stream(oss, req).collect() }
        repeat(5) { server.takeRequest() }
        assertTrue("one bad answer is no reason to give them up", server.takeRequest().body!!.utf8().contains("reasoning_effort"))
    }

    @Test fun `models are told to think as little as they can`() = runBlocking {
        suspend fun body(p: LlmProvider, c: ProviderConfig): String { server.enqueue(sse("{}")); p.stream(c, req).collect(); return server.takeRequest().body!!.utf8() }
        fun gem(m: String) = cfg(ProviderId.GEMINI).copy(model = m)
        assertTrue("\"thinkingLevel\":\"minimal\"" in body(gemini(), gem("gemini-3.5-flash-lite")))
        assertTrue("\"thinkingLevel\":\"low\"" in body(gemini(), gem("gemini-3.8-flash")))
        assertTrue("\"thinkingBudget\":0" in body(gemini(), gem("gemini-2.5-flash")))
        assertFalse("thinking" in body(gemini(), gem("gemma-3")))
        assertTrue("\"enable_thinking\":false" in body(openAi(), cfg(ProviderId.CLOUDFLARE)))
        assertTrue(body(openAi(), cfg(ProviderId.OPENROUTER)).let { "\"sort\":\"latency\"" in it && "\"effort\":\"minimal\"" in it })
        server.enqueue(err(400, "{}")); server.enqueue(sse("""{"candidates":[{"content":{"parts":[{"text":"ok"}]}}]}"""))
        assertEquals("ok", gemini().stream(gem("gemini-3.8-flash"), req).toList().joinToString(""))
        server.takeRequest(); assertFalse("thinking" in server.takeRequest().body!!.utf8())
    }

    // Router
    private class Fake(val script: MutableList<Any>) : LlmProvider {
        var calls = 0
        override fun stream(config: ProviderConfig, request: LlmRequest) = flow {
            calls++
            when (val s = script.removeAt(0)) { is Throwable -> throw s; else -> { delay(50); emit(s as String) } }
        }
        override suspend fun models(config: ProviderConfig) = emptyList<String>()
    }
    /** Says its first word after [wait], and the rest after [rest]. */
    private class Slow(val wait: Long, val rest: Long = 0, val text: String = "slow") : LlmProvider {
        var calls = 0
        override fun stream(config: ProviderConfig, request: LlmRequest) = flow { calls++; delay(wait); emit(text.take(2)); delay(rest); emit(text.drop(2)) }
        override suspend fun models(config: ProviderConfig) = emptyList<String>()
    }
    private fun racing(a: LlmProvider, b: LlmProvider) = ProviderRouter({ if (it == ProviderId.GROQ) a else b }, health, usage, { time }, pause = {})

    @Test fun `a silent provider is overtaken by the next one, sooner the next time`() = runTest {
        val a = Slow(20_000); val b = Slow(500, text = "quick"); val r = racing(a, b)
        assertEquals("quick", r.run("1", order, req) { it }.value)
        assertEquals(4_000, testScheduler.currentTime)
        assertEquals("quick", r.run("2", order, req) { it }.value)
        assertEquals(5_700, testScheduler.currentTime)
        assertTrue("slow is not broken", health.of(ProviderId.GROQ).available(time))
    }

    @Test fun `one that has begun to answer is left to finish`() = runTest {
        val a = Slow(1_000, 9_000); val b = Slow(10)
        val seen = mutableListOf<String>()
        assertEquals(ProviderId.GROQ, racing(a, b).run("1", order, req, onPartial = { seen += it }) { it }.provider)
        assertEquals(0, b.calls)
        assertEquals(listOf("sl", "slow"), seen)
    }

    @Test fun `without fallback or in the background nobody else is asked`() = runTest {
        val b = Slow(10)
        racing(Slow(20_000), b).run("1", order, req, allowFallback = false) { it }
        racing(Slow(20_000), b).run("2", order, req, background = true) { it }
        assertEquals(0, b.calls)
    }

    @Test fun `both are waited for when the second one fails`() = runTest {
        assertEquals("slow", racing(Slow(6_000), Fake(mutableListOf(LlmError.InvalidKey()))).run("1", order, req) { it }.value)
    }

    private class Usage : UsageStore { val n = HashMap<ProviderId, Int>(); override suspend fun usedToday(id: ProviderId) = n[id] ?: 0; override suspend fun record(id: ProviderId) { n.merge(id, 1, Int::plus) } }

    private var time = 1000L
    private val health = HealthTracker { time }
    private val usage = Usage()
    private fun router(m: Map<ProviderId, Fake>) = ProviderRouter({ m.getValue(it) }, health, usage, { time }, pause = {})
    private val order = listOf(cfg(ProviderId.GROQ), cfg(ProviderId.GEMINI))

    @Test fun `rate limited provider falls back, cools down and recovers`() = runTest {
        val groq = Fake(mutableListOf(LlmError.RateLimited(5000), "back")); val gem = Fake(mutableListOf("a", "b"))
        val r = router(mapOf(ProviderId.GROQ to groq, ProviderId.GEMINI to gem))
        assertEquals(ProviderId.GEMINI, r.run("1", order, req) { it }.provider)
        assertEquals(ProviderId.GEMINI, r.run("2", order, req) { it }.provider)
        assertEquals(1, groq.calls)
        time += 6000
        assertEquals(ProviderId.GROQ, r.run("3", order, req) { it }.provider)
    }

    @Test fun `server errors retry once then fall back`() = runTest {
        val groq = Fake(mutableListOf(LlmError.Server(503), "ok"))
        assertEquals("ok", router(mapOf(ProviderId.GROQ to groq)).run("1", order, req) { it }.value)
        assertEquals(2, groq.calls)
    }

    // Free limits
    private val short = req.copy(answerTokens = 290)
    private suspend fun asked(p: OpenAiCompatibleProvider, c: ProviderConfig, r: LlmRequest = short): Int {
        p.stream(c, r).collect()
        return Regex(""""max_tokens":(\d+)""").find(server.takeRequest().body!!.utf8())!!.groupValues[1].toInt()
    }
    private val oss = cfg(ProviderId.GROQ).copy(model = "openai/gpt-oss-120b")
    private val fine = """{"choices":[{"delta":{"content":"ok"},"finish_reason":"stop"}]}"""

    @Test fun `groq is asked for no more than three replies need`() = runBlocking {
        val p = openAi()
        repeat(5) { server.enqueue(sse(fine)) }
        assertEquals(890, asked(p, oss))
        assertEquals("other requests keep their own limit", 1500, asked(p, oss, req))
        assertEquals("a model that may think at length", 1500, asked(p, oss.copy(model = "qwen/some-model")))
        assertEquals("one that does not think", 490, asked(p, cfg(ProviderId.GROQ)))
        assertEquals("another provider", 1500, asked(p, cfg(ProviderId.OPENROUTER)))
    }

    @Test fun `an answer that was cut off gets the full limit from then on`() = runBlocking {
        val p = openAi()
        server.enqueue(sse("""{"choices":[{"delta":{},"finish_reason":"length"}]}""")); server.enqueue(sse(fine))
        assertEquals(890, asked(p, oss))
        assertEquals(1500, asked(p, oss))
        server.enqueue(sse(fine))
        assertEquals("a long draft still gets more", 2600, asked(p, oss, req.copy(answerTokens = 2000)))
    }

    @Test fun `without its options the model gets the full limit`() = runBlocking {
        server.enqueue(err(400, """{"error":{"message":"response_format not supported"}}""")); server.enqueue(sse(fine))
        openAi().stream(cfg(ProviderId.GROQ), short).collect()
        server.takeRequest()
        assertTrue(server.takeRequest().body!!.utf8().contains("\"max_tokens\":1500"))
    }

    private val waits = mutableListOf<Long>()
    private fun waiting(m: Map<ProviderId, Fake>) = ProviderRouter({ m.getValue(it) }, health, usage, { time }, pause = { waits += it; time += it })

    @Test fun `a short limit is waited out once`() = runTest {
        val groq = Fake(mutableListOf(LlmError.RateLimited(4_000), "ok"))
        assertEquals("ok", waiting(mapOf(ProviderId.GROQ to groq)).run("1", order.take(1), req) { it }.value)
        assertEquals(listOf(4_250L), waits)
        assertEquals(2, groq.calls)
    }

    @Test fun `a second limit is passed on instead of asking again and again`() = runTest {
        val groq = Fake(mutableListOf(LlmError.RateLimited(4_000), LlmError.RateLimited(9_000), "never"))
        val e = runCatching { waiting(mapOf(ProviderId.GROQ to groq)).run("1", order.take(1), req) { it } }.exceptionOrNull() as NoProviderException
        assertEquals(time + 9_000, e.retryAt)
        assertEquals(2, groq.calls)
    }

    @Test fun `a provider that is still cooling down is waited for without a wasted call`() = runTest {
        health.failure(ProviderId.GROQ, LlmError.RateLimited(5_000))
        val groq = Fake(mutableListOf("ok"))
        assertEquals("ok", waiting(mapOf(ProviderId.GROQ to groq)).run("1", order.take(1), req) { it }.value)
        assertEquals(1, groq.calls)
    }

    @Test fun `a long limit is not waited for`() = runTest {
        val groq = Fake(mutableListOf(LlmError.RateLimited(60_000)))
        assertTrue(runCatching { waiting(mapOf(ProviderId.GROQ to groq)).run("1", order.take(1), req) { it } }.exceptionOrNull() is NoProviderException)
        assertTrue(waits.isEmpty())
    }

    @Test fun `nothing is sent after the wait when nobody wants it any more`() = runTest {
        val groq = Fake(mutableListOf(LlmError.RateLimited(4_000), "stale"))
        assertTrue(runCatching { waiting(mapOf(ProviderId.GROQ to groq)).run("1", order.take(1), req, wanted = { false }) { it } }.exceptionOrNull() is NoProviderException)
        assertEquals(1, groq.calls)
    }

    @Test fun `a limited background request neither waits nor holds up a reply`() = runTest {
        val groq = Fake(mutableListOf(LlmError.RateLimited(4_000), "reply")); val r = waiting(mapOf(ProviderId.GROQ to groq))
        assertTrue(runCatching { r.run("summary", order.take(1), req, background = true) { it } }.exceptionOrNull() is NoProviderException)
        assertEquals("reply", r.run("reply", order.take(1), req) { it }.value)
        assertTrue(waits.isEmpty())
    }

    @Test fun `a lull starts over with every request`() {
        val lull = Lull(75_000) { time }
        time = 1_000_000
        assertEquals(0, lull.remaining())
        lull.busy(); time += 50_000
        assertEquals(25_000, lull.remaining())
        lull.busy()
        assertEquals(75_000, lull.remaining())
        time -= 3_600_000
        assertEquals("the clock was set back", 75_000, lull.remaining())
        time += 3_600_000 + 75_000
        assertEquals(0, lull.remaining())
    }

    @Test fun `unusable output falls back`() = runTest {
        val r = router(mapOf(ProviderId.GROQ to Fake(mutableListOf("junk")), ProviderId.GEMINI to Fake(mutableListOf("good"))))
        assertEquals("good", r.run("1", order, req) { it.takeIf { s -> s == "good" } }.value)
    }

    @Test fun `unconsented or disabled providers are never contacted`() = runTest {
        val gem = Fake(mutableListOf("x"))
        val r = router(mapOf(ProviderId.GROQ to Fake(mutableListOf(LlmError.InvalidKey())), ProviderId.GEMINI to gem))
        val e = runCatching { r.run("1", listOf(order[0], order[1].copy(consented = false)), req) { it } }.exceptionOrNull() as NoProviderException
        assertEquals(NoProviderException.Kind.ALL_FAILED, e.kind)
        assertEquals(0, gem.calls)
        val none = runCatching { r.run("2", emptyList(), req) { it } }.exceptionOrNull() as NoProviderException
        assertEquals(NoProviderException.Kind.NOT_CONFIGURED, none.kind)
    }

    @Test fun `fallback can be switched off`() = runTest {
        val gem = Fake(mutableListOf("x"))
        runCatching { router(mapOf(ProviderId.GROQ to Fake(mutableListOf(LlmError.RateLimited(null))), ProviderId.GEMINI to gem)).run("1", order, req, allowFallback = false) { it } }
        assertEquals(0, gem.calls)
    }

    @Test fun `daily limit holds`() = runTest {
        val r = router(mapOf(ProviderId.GROQ to Fake(mutableListOf("a", "b"))))
        val one = listOf(cfg(ProviderId.GROQ, limit = 1))
        r.run("1", one, req) { it }
        assertEquals(NoProviderException.Kind.DAILY_LIMIT, (runCatching { r.run("2", one, req) { it } }.exceptionOrNull() as NoProviderException).kind)
    }

    @Test fun `identical requests share one call`() = runTest {
        val groq = Fake(mutableListOf("a", "b")); val r = router(mapOf(ProviderId.GROQ to groq))
        val both = listOf(async { r.run("same", order, req) { it }.value }, async { r.run("same", order, req) { it }.value }).awaitAll()
        assertEquals(listOf("a", "a"), both)
        assertEquals(1, groq.calls)
    }

    @Test fun `follower takes over when leader is cancelled`() = runTest {
        val groq = Fake(mutableListOf("a", "b")); val r = router(mapOf(ProviderId.GROQ to groq))
        val leader = async { r.run("same", order, req) { it }.value }
        val follower = async { r.run("same", order, req) { it }.value }
        testScheduler.advanceTimeBy(10); leader.cancel()
        assertEquals("b", follower.await())
    }

    @Test fun `several keys are kept and one is in use`() {
        val one = Keys.settle(emptyList(), "aaaa1111bbbb", "")
        assertEquals(listOf(SavedKey("Key 1", "aaaa1111bbbb")), one)
        val two = Keys.add(one, " Work ", " cccc2222dddd ")!!
        assertEquals(SavedKey("Work", "cccc2222dddd"), two[1])
        assertNull(Keys.add(two, "again", "aaaa1111bbbb")); assertNull(Keys.add(two, "empty", " "))
        assertEquals("changing to another one keeps both", two, Keys.settle(two, "cccc2222dddd", "aaaa1111bbbb"))
        assertEquals("typing a new one replaces the one in use", listOf("eeee3333ffff", "cccc2222dddd"), Keys.settle(two, "eeee3333ffff", "aaaa1111bbbb").map { it.key })
        assertEquals(listOf("cccc2222dddd"), Keys.settle(two, "", "aaaa1111bbbb").map { it.key })
        assertEquals("Key 2", Keys.freeName(two)); assertEquals("aaaa••••bbbb", one[0].masked); assertFalse("aaaa" in one[0].toString())
    }
}
