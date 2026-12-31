package com.hakkanshah.wingman.capture

import android.app.Notification
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.hakkanshah.wingman.core.capture.AdapterRegistry
import com.hakkanshah.wingman.core.model.ChatMessage
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.MessageSource
import com.hakkanshah.wingman.core.model.Platform
import com.hakkanshah.wingman.core.report.Trace
import com.hakkanshah.wingman.feedback.Journal
import com.hakkanshah.wingman.data.ConversationRepository
import com.hakkanshah.wingman.data.NotificationBatch
import com.hakkanshah.wingman.data.SettingsStore
import dagger.Lazy
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Pulls messages out of messaging-style notifications. Separate from the service so it can be tested. */
object NotificationParser {
    // "Rohan (3 messages)" and "3 messages from 2 chats"
    private val counter = Regex("""\s*\(\d+ (new )?messages?\)\s*$""")
    private val digest = Regex("""(?i)^\d+ (new )?messages?( from \d+ chats?)?$|^checking for new messages.*""")

    fun parse(notification: Notification, platform: Platform, packageName: String): NotificationBatch? {
        // The group summary repeats what the individual notifications already said.
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        if (notification.flags and Notification.FLAG_ONGOING_EVENT != 0) return null
        val extras = notification.extras ?: return null
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        return if (style != null) fromStyle(style, extras, notification, platform, packageName) else fromPlain(extras, notification, platform, packageName)
    }

    private fun fromStyle(style: NotificationCompat.MessagingStyle, extras: Bundle, n: Notification, platform: Platform, pkg: String): NotificationBatch? {
        val group = style.isGroupConversation || !style.conversationTitle.isNullOrBlank()
        val title = (style.conversationTitle ?: extras.getCharSequence(Notification.EXTRA_TITLE) ?: style.messages.lastOrNull { it.person != null }?.person?.name)
            ?.toString()?.replace(counter, "")?.trim()
        if (title.isNullOrEmpty()) return null
        val messages = style.messages.mapNotNull { m ->
            val text = m.text?.toString()?.trim()
            if (text.isNullOrEmpty() || digest.matches(text)) return@mapNotNull null
            // By convention a message without a person was written by the phone's owner.
            val own = m.person == null || m.person?.name?.toString() == style.user.name?.toString()
            ChatMessage(
                text = text, direction = if (own) Direction.OUTGOING else Direction.INCOMING,
                sender = m.person?.name?.toString()?.takeIf { group && !own }, timestamp = m.timestamp, source = MessageSource.NOTIFICATION,
            )
        }
        if (messages.isEmpty()) return null
        return NotificationBatch(platform, pkg, title, n.shortcutId, group, messages)
    }

    private fun fromPlain(extras: Bundle, n: Notification, platform: Platform, pkg: String): NotificationBatch? {
        if (n.category != Notification.CATEGORY_MESSAGE) return null
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.replace(counter, "")?.trim()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim()
        if (title.isNullOrEmpty() || text.isNullOrEmpty() || digest.matches(text) || title == platform.label) return null
        val at = n.`when`.takeIf { it > 0 } ?: System.currentTimeMillis()
        return NotificationBatch(platform, pkg, title, n.shortcutId, false, listOf(ChatMessage(text = text, direction = Direction.INCOMING, timestamp = at, source = MessageSource.NOTIFICATION)))
    }
}

@AndroidEntryPoint
class NotificationCaptureService : NotificationListenerService() {
    @Inject lateinit var adapters: AdapterRegistry
    @Inject lateinit var settings: SettingsStore
    @Inject lateinit var repo: Lazy<ConversationRepository>
    @Inject lateinit var state: CaptureState

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<NotificationBatch>(64, kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST)

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            for (batch in queue) {
                val s = settings.settings.first()
                if (s.paused || !s.readNotifications || batch.packageName !in s.enabledPackages) continue
                // One bad notification must not stop the ones after it.
                runCatching { repo.get().ingestNotification(batch) }.onFailure { Journal.note("Notification not kept: ${Trace.brief(it)}") }
            }
        }
    }

    override fun onListenerConnected() {
        state.notificationsRunning.value = true
        Journal.note("Notifications on")
        // Picks up what arrived while the service was not running, such as after a restart.
        runCatching { activeNotifications?.forEach(::handle) }
    }

    override fun onListenerDisconnected() { state.notificationsRunning.value = false; Journal.note("Notifications off") }

    override fun onNotificationPosted(sbn: StatusBarNotification) = handle(sbn)

    private fun handle(sbn: StatusBarNotification) {
        val adapter = adapters.forPackage(sbn.packageName) ?: return
        runCatching { NotificationParser.parse(sbn.notification, adapter.platform, sbn.packageName) }.getOrNull()?.let(queue::trySend)
    }

    override fun onDestroy() {
        state.notificationsRunning.value = false
        scope.cancel()
        super.onDestroy()
    }
}
