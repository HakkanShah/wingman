package com.hakkanshah.wingman.core.update

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/** A published version, with everything needed to fetch it and to tell whether the right file arrived. */
@Serializable
data class Release(val version: String, val notes: List<String>, val url: String, val size: Long, val sha256: String) {
    fun newerThan(current: String): Boolean = compareVersions(version, current) > 0
}

/** Compares 1.10.0 with 1.9.2 by number, not by letter. */
fun compareVersions(a: String, b: String): Int {
    fun parts(v: String) = v.trim().removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    val x = parts(a)
    val y = parts(b)
    for (i in 0 until maxOf(x.size, y.size)) (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 }).let { if (it != 0) return it }
    return 0
}

/** Reads the newest release of a GitHub repository and downloads its APK. Sends nothing about the user or the phone. */
class ReleaseFeed(private val repository: String, http: OkHttpClient) {
    // GitHub hands the file out through a redirect. The length of a download depends on the network, so only silence ends it.
    private val http = http.newBuilder().followRedirects(true).followSslRedirects(false).callTimeout(0, TimeUnit.SECONDS).build()

    /** The newest release, or null if there is none that a phone can install. */
    suspend fun latest(): Release? = runInterruptible(Dispatchers.IO) {
        val request = Request.Builder().url("$repository/releases/latest").header("Accept", "application/vnd.github+json").header("User-Agent", "Wingman").build()
        http.newCall(request).execute().use { r ->
            if (r.code == 404) return@use null
            if (!r.isSuccessful) throw IOException("The release page answered ${r.code}")
            parse(r.body.string())
        }
    }

    /** Fetches the APK into [to]. A file that is not exactly the published one is thrown away. */
    suspend fun download(release: Release, to: File, progress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val part = File(to.path + ".part")
        val call = http.newCall(Request.Builder().url(release.url).header("User-Agent", "Wingman").build())
        // Reading waits for the network and does not notice a cancellation by itself. Closing the call wakes it.
        val watch = launch { try { awaitCancellation() } finally { call.cancel() } }
        try {
            val sum = MessageDigest.getInstance("SHA-256")
            call.execute().use { r ->
                if (!r.isSuccessful) throw IOException("The download answered ${r.code}")
                r.body.byteStream().use { input ->
                    part.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            done += n
                            if (done > release.size) throw IOException("The file is larger than published")
                            sum.update(buffer, 0, n)
                            out.write(buffer, 0, n)
                            progress(done.toFloat() / release.size)
                        }
                    }
                }
            }
            if (hex(sum) != release.sha256) throw IOException("The file is not the one that was published")
            if (!part.renameTo(to)) throw IOException("The file could not be saved")
        } catch (e: IOException) {
            ensureActive()
            throw e
        } finally {
            watch.cancel()
            part.delete()
        }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun matches(file: File, release: Release): Boolean {
            if (file.length() != release.size) return false
            val sum = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input -> val b = ByteArray(64 * 1024); while (true) { val n = input.read(b); if (n < 0) break; sum.update(b, 0, n) } }
            return hex(sum) == release.sha256
        }

        private fun hex(d: MessageDigest) = d.digest().joinToString("") { "%02x".format(it) }

        internal fun parse(body: String): Release? {
            val r = try { json.decodeFromString<Page>(body) } catch (e: IllegalArgumentException) { throw IOException("The release page could not be read", e) }
            if (r.draft || r.prerelease) return null
            val apk = r.assets.firstOrNull { it.name.endsWith(".apk") } ?: return null
            // Without a checksum there is no telling whether the right file arrived.
            val sum = apk.digest?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase() ?: return null
            if (apk.size <= 0) return null
            return Release(r.tag.removePrefix("v"), notes(r.body.orEmpty()), apk.url, apk.size, sum)
        }

        /** The bullet points of the release text, as plain words. */
        private fun notes(text: String): List<String> = text.lineSequence().map { it.trim() }.filter { it.startsWith("- ") || it.startsWith("* ") }
            .map { it.drop(2).replace("**", "").replace("`", "").replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "$1").trim().take(240) }
            .filter { it.isNotEmpty() }.take(12).toList()
    }

    @Serializable
    private data class Page(@SerialName("tag_name") val tag: String, val body: String? = null, val draft: Boolean = false, val prerelease: Boolean = false, val assets: List<Asset> = emptyList())

    @Serializable
    private data class Asset(val name: String, val size: Long = 0, val digest: String? = null, @SerialName("browser_download_url") val url: String)
}
