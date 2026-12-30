package com.hakkanshah.wingman

import android.app.Notification
import android.app.Person
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hakkanshah.wingman.capture.NotificationParser
import com.hakkanshah.wingman.core.ai.HealthTracker
import com.hakkanshah.wingman.core.ai.ProviderConfig
import com.hakkanshah.wingman.core.ai.ProviderId
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.Platform
import com.hakkanshah.wingman.data.ProviderStore
import com.hakkanshah.wingman.data.security.DatabaseKey
import com.hakkanshah.wingman.data.security.SecretStore
import java.io.File
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SecurityAndCaptureTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private var key = newKey()
    private val secrets = SecretStore(context, { key }, "secrets-test")

    @Before fun clean() { secrets.clear() }

    @Test fun secretsSurviveARestartAndAreUnreadableWithoutTheKey() {
        secrets.putString("a", "gsk_secret")
        assertEquals("gsk_secret", SecretStore(context, { key }, "secrets-test").getString("a"))
        assertFalse(context.getSharedPreferences("secrets-test", 0).getString("a", "")!!.contains("gsk"))
        key = newKey()
        assertNull(secrets.getString("a"))
    }

    @Test fun oneStoredSecretCannotStandInForAnother() {
        secrets.putString("a", "one")
        val prefs = context.getSharedPreferences("secrets-test", 0)
        prefs.edit().putString("b", prefs.getString("a", null)).commit()
        assertNull(secrets.getString("b"))
    }

    @Test fun theDatabaseKeyIsStable() = assertArrayEquals(DatabaseKey(secrets).getOrCreate(), DatabaseKey(secrets).getOrCreate())

    @Test fun theDatabaseKeyUsesTheRawNotation() = assertTrue(Regex("x'[0-9a-f]{64}'").matches(DatabaseKey(secrets).raw().decodeToString()))

    @Test fun providerKeysNeverReachTheSettingsFile() = runBlocking {
        val store = ProviderStore(context, secrets, HealthTracker()).also { it.clear() }
        store.save(ProviderConfig(ProviderId.GROQ, enabled = true, apiKey = " gsk_topsecret ", consented = true, dailyLimit = 40))
        val groq = store.current().first { it.id == ProviderId.GROQ }
        assertEquals("gsk_topsecret", groq.apiKey)
        assertTrue(groq.usable)
        assertEquals(40, groq.dailyLimit)
        val files = context.filesDir.walkTopDown().filter(File::isFile).toList()
        assertTrue(files.isNotEmpty())
        assertTrue(files.none { it.readBytes().decodeToString().contains("gsk_topsecret") })

        // A second key waits until the user picks it, and is as secret as the first.
        assertTrue(store.addKey(ProviderId.GROQ, "Work", "gsk_othersecret"))
        assertFalse(store.addKey(ProviderId.GROQ, "", "gsk_topsecret"))
        suspend fun now() = store.current().first { it.id == ProviderId.GROQ }
        assertEquals("gsk_topsecret", now().apiKey); assertEquals(listOf("Key 1", "Work"), now().keys.map { it.name })
        store.useKey(ProviderId.GROQ, "gsk_othersecret")
        assertEquals("gsk_othersecret", now().apiKey); assertEquals(2, now().keys.size); assertEquals(40, now().dailyLimit)
        store.removeKey(ProviderId.GROQ, "gsk_othersecret"); assertEquals("the key in use stays", 2, now().keys.size)
        store.removeKey(ProviderId.GROQ, "gsk_topsecret"); assertEquals(listOf("Work"), now().keys.map { it.name })
        assertTrue(context.filesDir.walkTopDown().filter(File::isFile).none { it.readBytes().decodeToString().contains("gsk_othersecret") })

        // Nothing else is set up, so there is nothing to move past.
        store.move(ProviderId.GROQ, up = false)
        assertEquals(ProviderId.GROQ, store.current()[0].id)
        store.remove(ProviderId.GROQ)
        assertEquals("", store.current().first { it.id == ProviderId.GROQ }.apiKey)
        assertFalse(secrets.contains("provider_groq")); assertFalse(secrets.contains("provider_groq_keys"))
        store.clear()
    }

    private fun person(name: String) = Person.Builder().setName(name).build()

    @Test fun messagingNotificationsGiveSenderSideAndChat() {
        val style = Notification.MessagingStyle(person("You")).setConversationTitle("Trip (3 messages)").setGroupConversation(true)
            .addMessage("tickets booked", 1000, person("Priya")).addMessage("great", 2000, null as Person?)
        val n = Notification.Builder(context, "c").setSmallIcon(android.R.drawable.ic_dialog_email).setStyle(style).setShortcutId("chat-9").build()
        val batch = NotificationParser.parse(n, Platform.WHATSAPP, "com.whatsapp")!!
        assertEquals("Trip", batch.title)
        assertEquals("chat-9", batch.externalKey)
        assertTrue(batch.isGroup)
        assertEquals(listOf(Direction.INCOMING, Direction.OUTGOING), batch.messages.map { it.direction })
        assertEquals("Priya", batch.messages[0].sender)
    }

    @Test fun summariesDigestsAndCallsAreIgnored() {
        fun plain(title: String, text: String, edit: Notification.Builder.() -> Unit = {}) = NotificationParser.parse(
            Notification.Builder(context, "c").setSmallIcon(android.R.drawable.ic_dialog_email).setContentTitle(title).setContentText(text).setCategory(Notification.CATEGORY_MESSAGE).apply(edit).build(),
            Platform.WHATSAPP, "com.whatsapp",
        )
        assertEquals("hello", plain("Rohan", "hello")!!.messages.single().text)
        assertNull(plain("WhatsApp", "5 messages from 2 chats"))
        assertNull(plain("Rohan", "hi") { setGroup("g").setGroupSummary(true) })
        assertNull(plain("Rohan", "Ongoing call") { setOngoing(true) })
        assertNull(plain("Rohan", "Ringing") { setCategory(Notification.CATEGORY_CALL) })
    }
}
