package com.hakkanshah.wingman.ui

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.hakkanshah.wingman.capture.NotificationCaptureService
import com.hakkanshah.wingman.capture.WingmanAccessibilityService

data class Access(val screen: Boolean, val notifications: Boolean, val overlay: Boolean)

/** The system screens where the user grants access. None of these can be granted from inside the app. */
object SystemAccess {
    fun check(c: Context) = Access(accessibilityOn(c), c.packageName in NotificationManagerCompat.getEnabledListenerPackages(c), Settings.canDrawOverlays(c))

    private fun accessibilityOn(c: Context): Boolean {
        val mine = ComponentName(c, WingmanAccessibilityService::class.java)
        val on = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        return on.split(':').any { ComponentName.unflattenFromString(it) == mine }
    }

    fun openAccessibility(c: Context) = open(c, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    fun openNotifications(c: Context) {
        val list = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return open(c, list)
        val direct = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(c, NotificationCaptureService::class.java).flattenToString())
        open(c, direct, list)
    }

    fun openOverlay(c: Context) = open(c, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${c.packageName}".toUri()), Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
    /** Whether Android accepts an app file from Wingman, which it needs to update itself. */
    fun mayInstall(c: Context) = c.packageManager.canRequestPackageInstalls()
    fun mayNotify(c: Context) = NotificationManagerCompat.from(c).areNotificationsEnabled()
    fun openInstalls(c: Context) = open(c, Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${c.packageName}".toUri()), Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES))
    fun openOwnNotifications(c: Context) = open(c, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName))
    fun openAppInfo(c: Context) = open(c, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${c.packageName}".toUri()))
    fun openBattery(c: Context) = open(c, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), Intent(Settings.ACTION_SETTINGS))
    fun openWeb(c: Context, url: String) = open(c, Intent(Intent.ACTION_VIEW, url.toUri()))

    fun installed(c: Context, pkg: String) = runCatching { c.packageManager.getPackageInfo(pkg, 0) }.isSuccess
    fun version(c: Context, pkg: String): String? = runCatching { c.packageManager.getPackageInfo(pkg, 0).versionName }.getOrNull()

    /** Phone makers remove or rename some of these screens, so each has a fallback. */
    private fun open(c: Context, vararg intents: Intent) {
        for (i in intents) {
            try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: ActivityNotFoundException) { } catch (_: SecurityException) { }
        }
    }
}

/** Re-reads permissions each time the user comes back from a settings screen. */
@Composable
fun rememberAccess(): Access {
    val context = LocalContext.current
    var access by remember { mutableStateOf(SystemAccess.check(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { access = SystemAccess.check(context) }
    return access
}
