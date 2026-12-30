package com.hakkanshah.wingman.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Hears from Android how an install went, and starts once in the new version after it. */
@AndroidEntryPoint
class UpdateReceiver : BroadcastReceiver() {
    @Inject lateinit var updater: Updater

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) return updater.replaced()
        if (!updater.owns(intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1))) return
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> Unit // The new version speaks for itself.
            PackageInstaller.STATUS_PENDING_USER_ACTION -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)?.let(updater::confirm)
            PackageInstaller.STATUS_FAILURE_ABORTED -> updater.failed(message, cancelled = message == null || message.startsWith("INSTALL_FAILED_ABORTED")) // Play Protect answers with this status too.
            else -> updater.failed(message)
        }
    }
}
