package com.hakkanshah.wingman.capture

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.hakkanshah.wingman.core.capture.AdapterRegistry
import com.hakkanshah.wingman.core.capture.ScreenReading
import com.hakkanshah.wingman.core.reply.InsertionCheck
import com.hakkanshah.wingman.core.reply.InsertionGuard
import com.hakkanshah.wingman.core.reply.InsertionTicket
import com.hakkanshah.wingman.data.ConversationRepository
import com.hakkanshah.wingman.data.Located
import com.hakkanshah.wingman.data.Settings
import com.hakkanshah.wingman.data.SettingsStore
import com.hakkanshah.wingman.overlay.OverlayController
import com.hakkanshah.wingman.overlay.OverlayHost
import dagger.Lazy
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Reads the open conversation in apps the user switched on, and types a reply the user picked.
 *
 * While no such app is open the system only delivers events from those apps. While one is open the
 * filter is widened so the service can notice the user leaving, but other apps' content is ignored:
 * [readScreen] only ever touches windows whose package is enabled.
 */
@AndroidEntryPoint
class WingmanAccessibilityService : AccessibilityService(), OverlayHost {
    @Inject lateinit var settingsStore: SettingsStore
    @Inject lateinit var adapters: AdapterRegistry
    /** Lazy, so the encrypted database is opened on a background thread and not while the service starts. */
    @Inject lateinit var repo: Lazy<ConversationRepository>
    @Inject lateinit var state: CaptureState
    @Inject lateinit var overlay: OverlayController

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val trigger = Channel<Unit>(Channel.CONFLATED)
    @Volatile private var settings = Settings()
    private var wide: Boolean? = null
    private var lastReading: ScreenReading? = null

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = leaveChat()
    }

    override val context: Context get() = this

    override fun onServiceConnected() {
        state.accessibilityRunning.value = true
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
        overlay.attach(this)
        scope.launch {
            settingsStore.settings.collect {
                settings = it
                wide = null
                filterEvents(state.chat.value != null)
                trigger.trySend(Unit)
            }
        }
        scope.launch {
            trigger.receiveAsFlow().collect {
                // Lets a burst of layout events settle, then reads once.
                delay(DEBOUNCE_MS)
                runCatching { refresh() }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it else leaveChat() }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString()
        val relevant = pkg == null || pkg in settings.enabledPackages ||
            event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED
        if (relevant) trigger.trySend(Unit)
    }

    private suspend fun refresh() {
        val s = settings
        if (s.paused || s.enabledPackages.isEmpty() || locked()) return leaveChat()
        val root = messagingRoot(s) ?: return leaveChat()
        val pkg = root.packageName.toString()
        val adapter = adapters.forPackage(pkg) ?: return leaveChat()
        filterEvents(true)

        val (reading, inputTop) = withContext(Dispatchers.Default) {
            val snapshot = NodeSnapshot.of(root)
            adapter.read(snapshot, pkg) to snapshot.walk().firstOrNull(adapter::isInput)?.bounds?.top
        }
        if (reading == null || !reading.hasInput) {
            state.unreadableSince.value = if (inputTop != null) System.currentTimeMillis() else null
            state.chat.value = null
            lastReading = null
            return
        }
        state.unreadableSince.value = null
        val floor = minOf(inputTop ?: Int.MAX_VALUE, keyboardTop() ?: Int.MAX_VALUE)
        val previous = state.chat.value
        if (reading == lastReading && previous != null) {
            state.chat.value = previous.copy(floorY = floor)
            return
        }
        val located = withContext(Dispatchers.IO) { repo.get().ingestScreen(reading) }
        lastReading = reading
        state.chat.value = ActiveChat(
            reading, (located as? Located.Found)?.id, (located as? Located.Found)?.captureEnabled ?: false, located is Located.Ambiguous, floor,
        )
    }

    private fun leaveChat() {
        lastReading = null
        state.chat.value = null
        filterEvents(false)
    }

    private fun locked() = getSystemService(KeyguardManager::class.java).isKeyguardLocked

    /** The front-most app window, but only if it belongs to an app the user enabled. */
    private fun messagingRoot(s: Settings): AccessibilityNodeInfo? {
        val apps = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        val front = apps.firstOrNull { it.isActive } ?: apps.maxByOrNull { it.layer } ?: return rootInActiveWindow?.takeIf { it.packageName?.toString() in s.enabledPackages }
        return front.root?.takeIf { it.packageName?.toString() in s.enabledPackages }
    }

    private fun keyboardTop(): Int? = windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }?.let { w ->
        Rect().also(w::getBoundsInScreen).takeIf { it.height() > 0 }?.top
    }

    private fun filterEvents(inChat: Boolean) {
        if (wide == inChat) return
        wide = inChat
        val info = serviceInfo ?: return
        info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or
            AccessibilityEvent.TYPE_VIEW_SCROLLED or AccessibilityEvent.TYPE_WINDOWS_CHANGED
        info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
        info.flags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        info.notificationTimeout = 150
        info.packageNames = if (inChat) null else settings.enabledPackages.ifEmpty { setOf(packageName) }.toTypedArray()
        serviceInfo = info
    }

    override suspend fun insert(ticket: InsertionTicket, text: String, overDraft: Boolean, append: Boolean): InsertResult {
        val adapter = adapters.forPackage(ticket.packageName) ?: return copy(text)
        // The panel has just closed; give the messaging app a moment to become the front window again.
        var root: AccessibilityNodeInfo? = null
        for (attempt in 0 until 10) {
            root = messagingRoot(settings)?.takeIf { it.packageName?.toString() == ticket.packageName }
            if (root != null) break
            delay(80)
        }
        val live = root ?: return InsertResult.WrongChat
        val reading = withContext(Dispatchers.Default) { adapter.read(NodeSnapshot.of(live), ticket.packageName) }
        val id = reading?.let { withContext(Dispatchers.IO) { repo.get().identify(it) } }
        val existing = when (val check = InsertionGuard.check(ticket, id, reading)) {
            InsertionCheck.WrongConversation -> return InsertResult.WrongChat
            InsertionCheck.NoInput -> return copy(text)
            is InsertionCheck.NeedsDraftDecision -> if (overDraft || append) check.draft else return InsertResult.DraftExists(check.draft)
            InsertionCheck.Ok -> null
        }
        val value = if (append && existing != null) "${existing.trimEnd()} $text" else text
        val input = NodeSnapshot.find(live, adapter::isInput) ?: return copy(text)
        input.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val typed = input.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT,
            Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value) },
        )
        delay(120)
        // Some apps report success and change nothing, so trust only what the field now says.
        val confirmed = typed && (!input.refresh() || input.text?.toString()?.trim() == value.trim())
        return if (confirmed) InsertResult.Inserted else copy(text)
    }

    private fun copy(text: String): InsertResult {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Wingman reply", text))
        return InsertResult.Copied
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlay.onConfigurationChanged()
        trigger.trySend(Unit)
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        shutDown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        shutDown()
        super.onDestroy()
    }

    private fun shutDown() {
        if (!state.accessibilityRunning.value) return
        state.accessibilityRunning.value = false
        state.chat.value = null
        overlay.detach()
        runCatching { unregisterReceiver(screenOff) }
        scope.cancel()
    }

    private companion object { const val DEBOUNCE_MS = 220L }
}
