package com.hakkanshah.wingman

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hakkanshah.wingman.capture.CaptureState
import com.hakkanshah.wingman.core.ai.HealthTracker
import com.hakkanshah.wingman.core.ai.LlmError
import com.hakkanshah.wingman.core.ai.ProviderConfig
import com.hakkanshah.wingman.core.ai.ProviderId
import com.hakkanshah.wingman.data.ProviderStore
import com.hakkanshah.wingman.data.SettingsStore
import com.hakkanshah.wingman.data.security.SecretStore
import com.hakkanshah.wingman.feedback.Feedback
import com.hakkanshah.wingman.feedback.Journal
import com.hakkanshah.wingman.feedback.Mail
import com.hakkanshah.wingman.feedback.Reporter
import java.io.File
import javax.crypto.KeyGenerator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReporterTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun theReportHelpsAndTellsNothingPrivate() = runBlocking {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val health = HealthTracker()
        val store = ProviderStore(context, SecretStore(context, { key }, "report-test"), health).also { it.clear() }
        store.save(ProviderConfig(ProviderId.GROQ, enabled = true, apiKey = "plain secret", consented = true))
        store.save(ProviderConfig(ProviderId.CUSTOM, enabled = true, model = "my-model", baseUrl = "https://home.example/v1", consented = true))
        health.failure(ProviderId.GROQ, LlmError.InvalidKey()); health.failure(ProviderId.CUSTOM, LlmError.ModelUnavailable("my-model"))
        // Even if someone writes a key into the log one day.
        Journal.note("Bad line with plain secret in it"); Journal.note("Could not type into com.whatsapp")
        val reporter = Reporter(context, SettingsStore(context), store, health, CaptureState())
        val file = reporter.file(); val text = file.readText()
        for (word in listOf("CHECKS", "PHONE", "SETTINGS", "PROVIDERS", "LOG", "Android: ", "Started ${BuildConfig.VERSION_NAME}", "Groq", "rejected this API key", "Could not type into com.whatsapp")) assertTrue(word, word in text)
        for (word in listOf("plain secret", "home.example", "my-model")) assertFalse(word, word in text)
        reporter.forget(); assertFalse(file.exists()); store.clear()
    }

    @Test fun theMailIsReadyToSendAndOnlyTheReportCanBeShared() {
        val folder = File(context.cacheDir, "report").apply { mkdirs() }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.report", File(folder, "wingman-report.txt"))
        val mail = Mail.intent(Feedback.PROBLEM, uri)
        assertEquals(listOf(Mail.DEVELOPER), mail.getStringArrayExtra(Intent.EXTRA_EMAIL)!!.toList())
        assertEquals("text/plain", mail.type)
        assertTrue(mail.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertThrows(IllegalArgumentException::class.java) { FileProvider.getUriForFile(context, "${context.packageName}.report", context.getDatabasePath("wingman.db")) }
    }
}
