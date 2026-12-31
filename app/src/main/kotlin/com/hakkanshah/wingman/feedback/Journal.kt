package com.hakkanshah.wingman.feedback

import android.content.Context
import com.hakkanshah.wingman.BuildConfig
import com.hakkanshah.wingman.core.report.History
import com.hakkanshah.wingman.core.report.Trace
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * What Wingman was doing lately, so that a problem can be explained when the user writes to the developer. It stays on
 * the phone until they do.
 *
 * Only what the app itself did belongs here, in fixed words. Never a message, a name, a key or the text of an error.
 */
object Journal {
    private val history = History()
    private val writer = Executors.newSingleThreadExecutor { Thread(it, "journal").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
    private val waiting = AtomicBoolean()
    @Volatile private var file: File? = null

    fun open(context: Context) {
        val f = File(context.noBackupFilesDir, "journal.txt")
        file = f
        writer.execute { try { if (f.exists()) history.load(f.readText()) } catch (_: IOException) { } }
        note("Started ${BuildConfig.VERSION_NAME}")
        val system = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            // Written at once, because nothing runs after this.
            runCatching { history.add(System.currentTimeMillis(), "Crashed\n${Trace.of(e)}"); f.writeText(history.save()) }
            system?.uncaughtException(thread, e)
        }
    }

    fun note(text: String) {
        history.add(System.currentTimeMillis(), text)
        if (!waiting.getAndSet(true)) writer.execute { waiting.set(false); try { file?.writeText(history.save()) } catch (_: IOException) { } }
    }

    fun entries(): List<History.Entry> = history.all()

    fun clear() { history.clear(); writer.execute { file?.delete() } }
}
