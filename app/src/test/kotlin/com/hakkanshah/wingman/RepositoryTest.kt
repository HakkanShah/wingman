package com.hakkanshah.wingman

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.hakkanshah.wingman.core.capture.ObservedMessage
import com.hakkanshah.wingman.core.capture.ScreenReading
import com.hakkanshah.wingman.core.capture.WhatsAppExportParser
import com.hakkanshah.wingman.core.memory.TextTokens
import com.hakkanshah.wingman.core.model.ChatMessage
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.MessageSource
import com.hakkanshah.wingman.core.model.Platform
import com.hakkanshah.wingman.data.ConversationRepository
import com.hakkanshah.wingman.data.Exporter
import com.hakkanshah.wingman.data.Located
import com.hakkanshah.wingman.data.NotificationBatch
import com.hakkanshah.wingman.data.db.WingmanDatabase
import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class RepositoryTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private var now = LocalDateTime.of(2026, 5, 10, 18, 0).atZone(zone).toInstant().toEpochMilli()
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), WingmanDatabase::class.java).allowMainThreadQueries().build()
    private val repo = ConversationRepository(db, { now }, { zone })

    @After fun close() = db.close()

    private fun msg(text: String, minute: Int, out: Boolean = false) = ObservedMessage(text, if (out) Direction.OUTGOING else Direction.INCOMING, null, 17 * 60 + minute, null)
    private fun screen(title: String, vararg m: ObservedMessage, platform: Platform = Platform.WHATSAPP) = ScreenReading(platform, "com.whatsapp", title, false, m.toList(), null, true)
    private fun note(title: String, key: String?, vararg texts: String) = NotificationBatch(
        Platform.WHATSAPP, "com.whatsapp", title, key, false,
        texts.mapIndexed { i, t -> ChatMessage(text = t, direction = Direction.INCOMING, timestamp = now - 60_000L * (texts.size - i), source = MessageSource.NOTIFICATION) },
    )

    @Test fun `scrolling back and forth stores each message once`() = runBlocking {
        val a = msg("hey", 10); val b = msg("free tonight?", 11); val c = msg("yes, 8 works", 12, true)
        val id = (repo.ingestScreen(screen("Rohan", a, b)) as Located.Found).id
        repo.ingestScreen(screen("Rohan", b, c))
        repo.ingestScreen(screen("Rohan", a, b, c))
        assertEquals(listOf("hey", "free tonight?", "yes, 8 works"), db.messages().allOf(id).map { it.text })
    }

    @Test fun `a message seen in a notification and then on screen is one message`() = runBlocking {
        repo.ingestNotification(note("Rohan", "k1", "are you coming?"))
        val id = (repo.ingestScreen(screen("Rohan", ObservedMessage("are you coming?", Direction.INCOMING, null, 17 * 60 + 59, null))) as Located.Found).id
        assertEquals(1, db.messages().allOf(id).size)
        assertEquals(1, db.conversations().all().size)
    }

    @Test fun `two contacts with the same name never share history`() = runBlocking {
        val one = repo.ingestNotification(note("Amit", "k1", "the invoice is ready")) as Located.Found
        val two = repo.ingestNotification(note("Amit", "k2", "happy birthday bhai")) as Located.Found
        assertNotEquals(one.id, two.id)
        assertEquals(Located.Ambiguous, repo.ingestScreen(screen("Amit", msg("something unrelated", 1))))
        assertEquals(one.id, (repo.ingestScreen(screen("Amit", msg("the invoice is ready", 59))) as Located.Found).id)
        assertEquals(listOf("happy birthday bhai"), db.messages().allOf(two.id).map { it.text })
    }

    @Test fun `the same name on two apps is two chats`() = runBlocking {
        repo.ingestScreen(screen("Rohan", msg("hi", 1)))
        repo.ingestScreen(screen("Rohan", msg("hi", 1), platform = Platform.TELEGRAM))
        assertEquals(2, db.conversations().all().size)
    }

    @Test fun `codes are not stored and a chat with memory off stores nothing`() = runBlocking {
        val id = (repo.ingestScreen(screen("Bank", msg("Your OTP is 482913. Do not share it.", 1), msg("Lunch at 2?", 2))) as Located.Found).id
        assertEquals(listOf("Lunch at 2?"), db.messages().allOf(id).map { it.text })
        db.conversations().setCapture(id, false)
        repo.ingestScreen(screen("Bank", msg("Lunch at 2?", 2), msg("new one", 3)))
        assertEquals(1, db.messages().allOf(id).size)
    }

    @Test fun `search finds old messages and stays inside one chat`() = runBlocking {
        val a = (repo.ingestScreen(screen("A", msg("the Goa hotel is booked", 1))) as Located.Found).id
        repo.ingestScreen(screen("B", msg("Goa was great", 1)))
        val hits = db.messages().search(a, TextTokens.ftsQuery("when is goa hotel")!!, 10)
        assertEquals(listOf("the Goa hotel is booked"), hits.map { it.text })
        db.messages().delete(hits.single().id)
        assertTrue(db.messages().search(a, TextTokens.ftsQuery("goa hotel")!!, 10).isEmpty())
    }

    @Test fun `import overlaps with what was already seen`() = runBlocking {
        val id = (repo.ingestScreen(screen("Rohan", msg("free tonight?", 11), msg("yes, 8 works", 12, true))) as Located.Found).id
        val export = WhatsAppExportParser.parse(sequenceOf("09/05/2026, 9:00 am - Rohan: old one", "10/05/2026, 5:11 pm - Rohan: free tonight?", "10/05/2026, 5:12 pm - Me: yes, 8 works"))
        assertEquals(1, repo.import(id, export, "Me"))
        assertEquals(0, repo.import(id, export, "Me"))
        assertEquals(listOf("old one", "free tonight?", "yes, 8 works"), db.messages().recent(id, 10).map { it.text })
    }

    @Test fun `retention deletes old messages and keeps what the user wrote`() = runBlocking {
        val id = (repo.ingestScreen(screen("Rohan", msg("hello", 1))) as Located.Found).id
        repo.addCorrection(id, "is vegetarian")
        now += 100L * 86_400_000
        repo.applyRetention(90)
        assertTrue(db.messages().allOf(id).isEmpty())
        assertEquals(listOf("is vegetarian"), db.memories().of(id).map { it.text })
        assertEquals("", db.conversations().get(id)!!.preview)
    }

    @Test fun `deleting a chat removes everything that belongs to it`() = runBlocking {
        val id = (repo.ingestScreen(screen("Rohan", msg("I moved to Pune last week", 1))) as Located.Found).id
        repo.addCorrection(id, "note")
        repo.delete(id)
        assertNull(db.conversations().get(id))
        assertTrue(db.memories().of(id).isEmpty())
        assertEquals(0, db.messages().observeCount(id).first())
    }

    @Test fun `export is valid JSON and has the messages`() = runBlocking {
        repo.ingestScreen(screen("Rohan \"Ro\"", msg("line one\nline two", 1)))
        val out = ByteArrayOutputStream()
        Exporter(db).export(out)
        val root = org.json.JSONObject(out.toString())
        assertEquals("line one\nline two", root.getJSONArray("conversations").getJSONObject(0).getJSONArray("messages").getJSONObject(0).getString("text"))
        assertFalse(out.toString().contains("apiKey"))
    }
}
