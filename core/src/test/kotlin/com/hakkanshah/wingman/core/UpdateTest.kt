package com.hakkanshah.wingman.core

import com.hakkanshah.wingman.core.ai.HttpClients
import com.hakkanshah.wingman.core.update.Release
import com.hakkanshah.wingman.core.update.ReleaseFeed
import com.hakkanshah.wingman.core.update.compareVersions
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UpdateTest {
    private val server = MockWebServer()
    private val feed by lazy { ReleaseFeed(server.url("/repos/a/b").toString(), HttpClients.create()) }
    private val apk = ByteArray(300_000) { (it % 251).toByte() }
    private val sum = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }
    private val file = File.createTempFile("wingman", ".apk")

    @Before fun start() = server.start()
    @After fun stop() { server.close(); file.delete() }

    private fun page(digest: String? = "\"sha256:$sum\"", name: String = "Wingman-1.10.0.apk", extra: String = "") =
        """{"tag_name":"v1.10.0","body":"Hello\n\n- **Faster** pages\n* See [this](https://x.y)\nplain","html_url":"x",$extra"assets":[{"name":"notes.txt","size":3,"browser_download_url":"x"},{"name":"$name","size":${apk.size},"digest":$digest,"browser_download_url":"${server.url("/file")}"}]}"""
    private fun answer(body: String, code: Int = 200) = server.enqueue(MockResponse(code = code, body = body))
    private fun release(sha: String = sum, size: Long = apk.size.toLong()) = Release("1.10.0", emptyList(), server.url("/file").toString(), size, sha)
    private fun failure(block: suspend () -> Unit): Throwable? { var e: Throwable? = null; runTest { e = runCatching { block() }.exceptionOrNull() }; return e }

    @Test fun versionsCompareByNumber() {
        assertTrue(compareVersions("1.10.0", "1.9.2") > 0)
        assertTrue(compareVersions("v2.0", "1.99.99") > 0)
        assertEquals(0, compareVersions("1.5", "1.5.0"))
        assertTrue(compareVersions("1.4.9", "1.5.0") < 0)
    }

    @Test fun readsTheNewestRelease() = runTest {
        answer(page())
        val r = feed.latest()!!
        assertEquals("1.10.0", r.version)
        assertEquals(listOf("Faster pages", "See this"), r.notes)
        assertEquals(sum, r.sha256)
        assertTrue(r.newerThan("1.9.0"))
        assertFalse(r.newerThan("1.10.0"))
        assertEquals("/repos/a/b/releases/latest", server.takeRequest().url.encodedPath)
    }

    @Test fun ignoresReleasesThatCannotBeInstalledSafely() = runTest {
        answer(page(digest = null)); assertNull(feed.latest())
        answer(page(name = "source.zip")); assertNull(feed.latest())
        answer(page(extra = "\"prerelease\":true,")); assertNull(feed.latest())
        answer("{}", 404); assertNull(feed.latest())
    }

    @Test fun troubleIsReportedAsTrouble() {
        answer("busy", 503); assertTrue(failure { feed.latest() } is IOException)
        answer("<html>"); assertTrue(failure { feed.latest() } is IOException)
    }

    @Test fun downloadFollowsTheRedirectAndChecksTheFile() = runTest {
        server.enqueue(MockResponse.Builder().code(302).addHeader("Location", server.url("/real")).build())
        server.enqueue(MockResponse.Builder().body(Buffer().write(apk)).build())
        var last = 0f
        feed.download(release(), file) { last = it }
        assertEquals(1f, last)
        assertTrue(ReleaseFeed.matches(file, release()))
    }

    @Test fun aWrongFileIsThrownAway() {
        file.delete()
        for (r in listOf(release(sha = "0".repeat(64)), release(size = 1000))) {
            server.enqueue(MockResponse.Builder().body(Buffer().write(apk)).build())
            assertTrue(failure { feed.download(r, file) {} } is IOException)
            assertFalse(file.exists())
            assertFalse(File(file.path + ".part").exists())
        }
    }

    @Test fun cancellingDoesNotWaitForTheNetwork() = runBlocking {
        server.enqueue(MockResponse.Builder().body(Buffer().write(apk)).throttleBody(1000, 1, TimeUnit.SECONDS).build())
        val job = launch(Dispatchers.Default) { feed.download(release(), file) {} }
        delay(700)
        val before = System.nanoTime()
        job.cancelAndJoin()
        assertTrue(System.nanoTime() - before < 1_000_000_000)
        assertFalse(File(file.path + ".part").exists())
    }
}
