package com.hakkanshah.wingman.feedback

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.hakkanshah.wingman.BuildConfig
import java.io.File

enum class Feedback(val subject: String, val question: String) {
    PROBLEM("Something went wrong", "What happened, and what did you do just before?"),
    IDEA("Feature request", "What should Wingman be able to do?"),
}

/** Opens Gmail with everything filled in. The user reads it, and they press send. */
object Mail {
    const val DEVELOPER = "hakkanparbej@gmail.com"
    private const val GMAIL = "com.google.android.gm"

    /** Straight into Gmail. Only on a phone without it, another mail app. @return false when there is neither. */
    fun write(context: Context, what: Feedback, report: File): Boolean {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.report", report)
        for (page in pages(context)) try { context.startActivity(intent(what, uri).setComponent(page)); return true } catch (_: ActivityNotFoundException) { } catch (_: SecurityException) { }
        // Gmail is there, but its page for writing goes by another name.
        return try { context.startActivity(intent(what, uri).setPackage(GMAIL)); true } catch (_: ActivityNotFoundException) { false }
    }

    /**
     * The pages for writing a mail, Gmail's first. They are found by "mailto:", which cannot carry a file, and then opened
     * by name with one. A plain "share" would list every app, and a selector is refused from Android 13.
     */
    private fun pages(context: Context): List<ComponentName> =
        context.packageManager.queryIntentActivities(Intent(Intent.ACTION_SENDTO, "mailto:".toUri()), PackageManager.MATCH_DEFAULT_ONLY)
            .map { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }.sortedByDescending { it.packageName == GMAIL }

    internal fun intent(what: Feedback, report: Uri) = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_EMAIL, arrayOf(DEVELOPER))
        putExtra(Intent.EXTRA_SUBJECT, "Wingman: ${what.subject}")
        putExtra(Intent.EXTRA_TEXT, "${what.question}\n\n\n\n\nWingman ${BuildConfig.VERSION_NAME}, ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
        putExtra(Intent.EXTRA_STREAM, report)
        clipData = ClipData.newRawUri(null, report)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
