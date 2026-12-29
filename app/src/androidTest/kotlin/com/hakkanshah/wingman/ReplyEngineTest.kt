package com.hakkanshah.wingman

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hakkanshah.wingman.core.ai.HealthTracker
import com.hakkanshah.wingman.core.ai.LlmError
import com.hakkanshah.wingman.core.ai.LlmProvider
import com.hakkanshah.wingman.core.ai.LlmRequest
import com.hakkanshah.wingman.core.ai.NoProviderException
import com.hakkanshah.wingman.core.ai.ProviderConfig
import com.hakkanshah.wingman.core.ai.ProviderId
import com.hakkanshah.wingman.core.ai.ProviderRouter
import com.hakkanshah.wingman.core.capture.ObservedMessage
import com.hakkanshah.wingman.core.capture.ScreenReading
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.Platform
import com.hakkanshah.wingman.data.ConversationRepository
import com.hakkanshah.wingman.data.Located
import com.hakkanshah.wingman.data.ProviderStore
import com.hakkanshah.wingman.data.SettingsStore
import com.hakkanshah.wingman.data.db.WingmanDatabase
import com.hakkanshah.wingman.data.security.SecretStore
import com.hakkanshah.wingman.engine.ReplyEngine
import com.hakkanshah.wingman.engine.ReplyOptions
import javax.crypto.KeyGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The whole path from a chat on screen to three replies, with only the network replaced. */
@RunWith(AndroidJUnit4::class)
class ReplyEngineTest {
    private class Fake : LlmProvider {
        val requests = mutableListOf<LlmRequest>()
        var answer = """{"replies":[{"text":"yes, 8 works"},{"text":"sure"},{"text":"can we do 9?"}]}"""
        var error: LlmError? = null
        override fun stream(config: ProviderConfig, request: LlmRequest): Flow<String> = flow { requests += request; error?.let { throw it }; answer.chunked(20).forEach { emit(it) } }
        override suspend fun models(config: ProviderConfig) = emptyList<String>()
    }

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val db = Room.inMemoryDatabaseBuilder(context, WingmanDatabase::class.java).allowMainThreadQueries().build()
    private val repo = ConversationRepository(db)
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val health = HealthTracker()
    private val providers = ProviderStore(context, SecretStore(context, { key }, "secrets-test"), health)
    private val fake = Fake()
    private val engine = ReplyEngine(db, repo, providers, SettingsStore(context), ProviderRouter({ fake }, health, repo), CoroutineScope(Dispatchers.Default))

    @Before fun clean() = runBlocking { providers.clear() }
    @After fun close() { runBlocking { providers.clear() }; db.close() }

    private suspend fun chat(vararg texts: String): Long = (repo.ingestScreen(
        ScreenReading(Platform.WHATSAPP, "com.whatsapp", "Rohan", false, texts.map { ObservedMessage(it, Direction.INCOMING) }, null, true),
    ) as Located.Found).id

    private suspend fun ready() = providers.save(ProviderConfig(ProviderId.GROQ, enabled = true, apiKey = "k", consented = true))

    @Test fun aChatBecomesThreeRepliesAndARepeatIsServedFromCache() = runBlocking {
        ready()
        val id = chat("dinner at 8 tonight?")
        val first = engine.generate(id, ReplyOptions()) {}
        assertEquals(listOf("yes, 8 works", "sure", "can we do 9?"), first.suggestions.map { it.text })
        assertTrue(fake.requests.single().messages.any { "dinner at 8 tonight?" in it.text })
        assertTrue(engine.generate(id, ReplyOptions()) {}.cached)
        assertEquals(1, fake.requests.size)
        engine.generate(id, ReplyOptions(avoid = first.suggestions.map { it.text })) {}
        assertEquals(2, fake.requests.size)
    }

    @Test fun nothingLeavesThePhoneWithoutConsent() = runBlocking {
        providers.save(ProviderConfig(ProviderId.GROQ, enabled = true, apiKey = "k", consented = false))
        val id = chat("hello")
        try { engine.generate(id, ReplyOptions()) {}; fail() } catch (e: NoProviderException) { assertEquals(NoProviderException.Kind.NOT_CONFIGURED, e.kind) }
        assertTrue(fake.requests.isEmpty())
    }

    @Test fun aBadKeyIsReportedByName() = runBlocking {
        ready(); fake.error = LlmError.InvalidKey()
        try { engine.generate(chat("hello"), ReplyOptions()) {}; fail() } catch (e: NoProviderException) {
            assertEquals(ProviderId.GROQ, e.attempts.single().provider)
            assertTrue("API key" in e.attempts.single().reason)
        }
        assertTrue(health.of(ProviderId.GROQ).needsAttention)
    }

    @Test fun thePreviewShowsTheChatSendsNothingAndHidesTheKey() = runBlocking {
        ready()
        val p = engine.preview(chat("dinner at 8 tonight?"))
        assertTrue(p.messages.any { "dinner at 8 tonight?" in it.text })
        assertFalse(p.messages.any { "\"k\"" in it.text })
        assertTrue(fake.requests.isEmpty())
    }

    @Test fun aSummaryIsStoredOnceAndThenOnlyNewMessagesAreSent() = runBlocking {
        ready()
        fake.answer = """{"summary":"They are planning dinner.","facts":["Rohan lives in Pune"],"preferences":[],"commitments":[],"topics":[]}"""
        val id = chat("I live in Pune now", "dinner?")
        assertTrue(engine.summarizeNow(id))
        assertEquals("They are planning dinner.", db.conversations().get(id)!!.summary)
        assertTrue(db.memories().of(id).any { it.text == "Rohan lives in Pune" })
        assertFalse(engine.summarizeNow(id))
    }
}
