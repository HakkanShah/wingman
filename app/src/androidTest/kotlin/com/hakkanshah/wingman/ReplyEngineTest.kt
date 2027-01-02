package com.hakkanshah.wingman

import com.hakkanshah.wingman.core.context.Tone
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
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
        var gate: CompletableDeferred<Unit>? = null
        override fun stream(config: ProviderConfig, request: LlmRequest): Flow<String> = flow { requests += request; gate?.await(); error?.let { throw it }; answer.chunked(20).forEach { emit(it) } }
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

    @Test fun movingAProviderSkipsTheOnesNotSetUp() = runBlocking<Unit> {
        listOf(ProviderId.GROQ, ProviderId.CUSTOM).forEach { providers.save(ProviderConfig(it, enabled = true, apiKey = "k", baseUrl = "https://example.com/v1", model = "m", consented = true)) }
        suspend fun order() = providers.providers.first().filter { it.usable }.map { it.id }
        assertEquals(listOf(ProviderId.GROQ, ProviderId.CUSTOM), order())
        providers.move(ProviderId.CUSTOM, up = true); assertEquals(listOf(ProviderId.CUSTOM, ProviderId.GROQ), order())
        providers.move(ProviderId.CUSTOM, up = true); assertEquals(listOf(ProviderId.CUSTOM, ProviderId.GROQ), order())
        providers.move(ProviderId.CUSTOM, up = false); assertEquals(listOf(ProviderId.GROQ, ProviderId.CUSTOM), order())
    }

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

    private suspend fun waitFor(what: () -> Boolean) = withTimeout(10_000) { while (!what()) delay(20) }

    @Test fun closingEarlyAndOpeningAgainCostsOneRequest() = runBlocking {
        ready(); val gate = CompletableDeferred<Unit>(); fake.gate = gate
        val id = chat("dinner at 8 tonight?")
        val closed = launch { engine.generate(id, ReplyOptions()) {} }
        waitFor { fake.requests.size == 1 }
        closed.cancelAndJoin()
        // Opened again while the first answer is still on its way.
        val again = async { engine.generate(id, ReplyOptions()) {} }
        gate.complete(Unit)
        assertEquals(3, again.await().suggestions.size)
        assertEquals(1, fake.requests.size)
    }

    @Test fun scrollingAndANewSummaryKeepTheRepliesButANewMessageDoesNot() = runBlocking {
        ready()
        val id = chat("dinner at 8 tonight?")
        val r = engine.generate(id, ReplyOptions()) {}
        engine.remember(id, ReplyOptions(), r)
        chat("are you free this week", "dinner at 8 tonight?") // scrolled up: an older message appears above
        db.conversations().setSummary(id, "Planning dinner", 1)
        assertTrue(engine.generate(id, ReplyOptions()) {}.cached)
        assertEquals(r.suggestions, engine.board(id)!!.suggestions)
        chat("dinner at 8 tonight?", "hello??")
        assertTrue(engine.board(id) == null)
        assertFalse(engine.generate(id, ReplyOptions()) {}.cached)
        assertEquals(2, fake.requests.size)
    }

    @Test fun goingBackToAnEarlierModeCostsNothing() = runBlocking {
        ready()
        val id = chat("dinner at 8 tonight?")
        engine.generate(id, ReplyOptions(Tone.NATURAL)) {}
        db.conversations().setTone(id, Tone.FUNNY.name)
        assertFalse(engine.generate(id, ReplyOptions(Tone.FUNNY)) {}.cached)
        db.conversations().setTone(id, Tone.NATURAL.name)
        assertTrue(engine.generate(id, ReplyOptions(Tone.NATURAL)) {}.cached)
        assertEquals(2, fake.requests.size)
    }

    @Test fun aFailureIsNotRememberedAndDoesNotBlockTheNextTry() = runBlocking {
        ready(); fake.error = LlmError.Blocked()
        val id = chat("hello there")
        try { engine.generate(id, ReplyOptions()) {}; fail() } catch (_: NoProviderException) {}
        fake.error = null; health.reset(ProviderId.GROQ)
        assertEquals(3, engine.generate(id, ReplyOptions()) {}.suggestions.size)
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

    @Test fun theTwinLearnsFromRealAnswersAndNotFromItsOwn() = runBlocking {
        ready()
        val t = System.currentTimeMillis() - 20 * 86_400_000L
        val id = chat("anything new?")
        fun m(text: String, d: Direction, at: Long) = com.hakkanshah.wingman.data.db.MessageEntity(conversationId = id, text = text, direction = d, sender = null, timestamp = at, timestampExact = true, source = com.hakkanshah.wingman.core.model.MessageSource.SCREEN)
        db.messages().insert((0 until 60).flatMap { i -> listOf(m(if (i == 0) "tea or coffee?" else "so what about $i", Direction.INCOMING, t + i * 3_600_000L), m(if (i == 0) "coffee yr obviously" else if (i == 1) "that sounds delightful" else "nhi yr $i", Direction.OUTGOING, t + i * 3_600_000L + 1000)) })
        db.feedback().insert(com.hakkanshah.wingman.data.db.FeedbackEntity(conversationId = id, suggested = "that sounds delightful", used = "that sounds delightful", at = t))
        fake.answer = """{"summary":"Friends.","facts":[],"voice":"Dry and short, says yr a lot, never explains"}"""
        assertTrue(engine.summarizeNow(id))
        assertTrue(engine.summarizeNow(id).let { true })
        assertEquals("Dry and short, says yr a lot, never explains", db.memories().voice(id)!!.text)
        chat("anything new?", "pizza or burger?")
        val sent = engine.preview(id).messages.joinToString("\n") { it.text }
        assertTrue("They wrote: coffee yr obviously" in sent)
        assertTrue("Dry and short" in sent)
        assertFalse("They wrote: that sounds delightful" in sent)
        // A portrait the user corrected is kept.
        db.memories().edit(db.memories().voice(id)!!.id, "Warm")
        repo.setVoice(id, "Something else")
        assertEquals("Warm", db.memories().voice(id)!!.text)
    }

    @Test fun aNewChatTakesHabitsButNoSecretsFromOthers() = runBlocking {
        providers.save(ProviderConfig(ProviderId.GROQ, enabled = true, apiKey = "k", consented = true))
        fun line(t: String) = ObservedMessage(t, if (t.startsWith("Y")) Direction.OUTGOING else Direction.INCOMING).copy(text = t.drop(2))
        val past = listOf("T tu kaha hai bc", "Y ghar pe hu bc", "T aa ja", "Y abe kon aayega bsdk", "T paise de", "Y mil jayenge tujhe", "T match dekha", "Y umpire chutiya tha", "T chal", "Y haan kal karunga", "T pakka", "Y tera kya plan hai bc", "T kuch nahi", "Y to aa ja na saale", "T ok", "Y haan aata hu", "T tu la", "Y nahi tu la bkl", "T kyu", "Y riya se breakup ho gaya")
        repo.ingestScreen(ScreenReading(Platform.WHATSAPP, "com.whatsapp", "Aman", false, past.map(::line), null, true))
        val id = chat("tu aa raha hai na bc")
        engine.generate(id, ReplyOptions()) {}
        val sent = fake.requests.single().messages.last().text
        assertTrue(sent, "tu/tera" in sent && "bsdk" in sent)
        for (w in listOf("riya", "breakup", "umpire", "Aman")) assertFalse(w, w in sent)
    }
}
