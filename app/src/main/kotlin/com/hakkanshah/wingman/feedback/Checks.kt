package com.hakkanshah.wingman.feedback

import android.content.Context
import android.os.Build
import com.hakkanshah.wingman.BuildConfig
import com.hakkanshah.wingman.capture.CaptureState
import com.hakkanshah.wingman.data.Settings
import com.hakkanshah.wingman.ui.Access
import com.hakkanshah.wingman.ui.SystemAccess
import com.hakkanshah.wingman.ui.onboarding.SUPPORTED_APPS

data class Finding(val name: String, val text: String, val problem: Boolean = false)

/** What is working and what isn't, for the Diagnostics page and for the report. */
object Checks {
    fun of(context: Context, access: Access, s: Settings, state: CaptureState) = of(access, s, state.accessibilityRunning.value, state.notificationsRunning.value, state.unreadableSince.value != null, versions(context))

    fun versions(context: Context) = SUPPORTED_APPS.mapNotNull { app -> app.second.firstNotNullOfOrNull { SystemAccess.version(context, it) }?.let { app to it } }

    fun of(access: Access, s: Settings, screen: Boolean, notifications: Boolean, unreadable: Boolean, versions: List<Pair<Pair<String, Set<String>>, String>>): List<Finding> = buildList {
        add(when {
            screen -> Finding("Screen reading", "Running")
            access.screen -> Finding("Screen reading", "Turned on, but Android has stopped it. Turn it off and on again in Accessibility.", true)
            else -> Finding("Screen reading", "Off", true)
        })
        add(when {
            notifications -> Finding("Notifications", "Connected")
            access.notifications -> Finding("Notifications", "Allowed, but not connected. Turn the access off and on again.", true)
            else -> Finding("Notifications", "Off. Only messages you see on screen are remembered.")
        })
        add(Finding("Button", if (access.overlay) "Shown over other apps" else "Shown through the accessibility service"))
        if (unreadable) add(Finding("Chat layout", "The last screen had a message box, but Wingman could not read the chat around it. The app may have changed its design.", true))
        if (s.paused) add(Finding("Status", "Paused", true))
        versions.forEach { (app, v) -> add(Finding(app.first, "Version $v, " + if (s.enabledPackages.containsAll(app.second)) "turned on" else "turned off")) }
        add(Finding("Phone", "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}"))
        add(Finding("Wingman", BuildConfig.VERSION_NAME))
    }
}
