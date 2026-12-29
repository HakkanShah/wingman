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

    @Test fun `config never prints its key`() = assertFalse(cfg(ProviderId.GROQ).toString().contains("secret"))

    // Router
    private class Fake(val script: MutableList<Any>) : LlmProvider {
        var calls = 0
        override fun stream(config: ProviderConfig, request: LlmRequest) = flow {
            calls++
            when (val s = script.removeAt(0)) { is Throwable -> throw s; else -> { delay(50); emit(s as String) } }
        }
        override suspend fun models(config: ProviderConfig) = emptyList<String>()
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
}
