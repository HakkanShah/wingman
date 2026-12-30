package com.hakkanshah.wingman.update

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.hakkanshah.wingman.R
import com.hakkanshah.wingman.core.update.Release
import com.hakkanshah.wingman.ui.MainActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** The notifications about new versions. Everything Wingman ever says outside its own screens is here. */
@Singleton
class UpdateNotices @Inject constructor(@ApplicationContext private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    fun available(r: Release) = post("Wingman ${r.version} is here", "Tap to see what's new.", r, "Update now")

    fun ready(r: Release) = post("Wingman ${r.version} is ready", "It's downloaded. Tap to install it.", r, "Install")

    fun updated(r: Release) = post("Wingman is up to date", "You now have version ${r.version}. Your chats and keys are where you left them.", r, null)

    fun clear() = manager.cancel(ID)

    /** Opens the app at one of its screens. */
    fun open(screen: String): Intent = Intent(context, MainActivity::class.java).putExtra(MainActivity.OPEN, screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun post(title: String, text: String, r: Release, action: String?) {
        if (!manager.areNotificationsEnabled()) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && android.os.Build.VERSION.SDK_INT >= 33) return
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT).setName("Updates").setDescription("When a new version of Wingman is out or has been installed").build(),
        )
        val news = r.notes.take(4).joinToString("\n") { "• $it" }
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.flare))
            .setLargeIcon(ContextCompat.getDrawable(context, R.mipmap.ic_launcher)?.toBitmap(192, 192))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (news.isEmpty()) text else "$text\n\n$news"))
            .setContentIntent(tap(MainActivity.UPDATES))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
        if (action != null) n.addAction(0, action, tap(MainActivity.UPDATE_NOW))
        manager.notify(ID, n.build())
    }

    private fun tap(screen: String) = PendingIntent.getActivity(context, screen.hashCode(), open(screen), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private companion object { const val ID = 1; const val CHANNEL = "updates" }
}
