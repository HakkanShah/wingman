package com.hakkanshah.wingman.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings.canDrawOverlays
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.compose.ui.platform.ComposeView
import com.hakkanshah.wingman.capture.ActiveChat
import com.hakkanshah.wingman.capture.CaptureState
import com.hakkanshah.wingman.capture.InsertResult
import com.hakkanshah.wingman.data.Settings
import com.hakkanshah.wingman.data.SettingsStore
import com.hakkanshah.wingman.data.db.WingmanDatabase
import com.hakkanshah.wingman.engine.ReplyEngine
import com.hakkanshah.wingman.ui.MainActivity
import com.hakkanshah.wingman.ui.theme.WingmanTheme
import dagger.Lazy
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Owns the floating button and the reply panel. Uses an ordinary overlay window when the user granted
 * "display over other apps", and the accessibility service's own overlay otherwise, so revoking that
 * permission changes the window type instead of breaking the feature.
 */
@Singleton
class OverlayController @Inject constructor(
    private val state: CaptureState,
    private val settingsStore: SettingsStore,
    private val engine: Lazy<ReplyEngine>,
    private val db: Lazy<WingmanDatabase>,
) {
    private var host: OverlayHost? = null
    private var scope: CoroutineScope? = null
    private var settings = Settings()
    private var chat: ActiveChat? = null

    private var bubble: BubbleView? = null
    private var bubbleParams: LayoutParams? = null
    private var dismissTarget: View? = null
    private var overTarget = false
    private var notice: View? = null
    /** Set when the user throws the bubble away. Cleared once they leave the messaging app. */
    private var dismissed = false

    private var panel: Panel? = null
    private class Panel(val root: View, val owner: OverlayOwner, val session: ReplySession, val scope: CoroutineScope, val unregisterBack: () -> Unit)

    private val context get() = host!!.context
    private val windows get() = context.getSystemService(WindowManager::class.java)
    private val density get() = context.resources.displayMetrics.density

    fun attach(host: OverlayHost) {
        this.host = host
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { s ->
            s.launch {
                combine(state.chat, settingsStore.settings) { c, st -> c to st }.collect { (c, st) ->
                    val resized = st.bubbleSizeDp != settings.bubbleSizeDp
                    chat = c
                    settings = st
                    if (resized) hideBubble()
                    sync()
                }
            }
        }
    }

    fun detach() {
        closePanel()
        hideBubble()
        notice?.let { runCatching { windows.removeViewImmediate(it) } }
        notice = null
        scope?.cancel()
        scope = null
        host = null
    }

    fun onConfigurationChanged() { if (host != null) { hideBubble(); sync() } }

    private fun sync() {
        val c = chat
        if (c == null) dismissed = false
        // The panel covers the chat, so the chat may briefly read as gone while it is open.
        if (panel != null) return
        if (c == null || !settings.bubble || dismissed) hideBubble() else { showBubble(); keepClear(c.floorY) }
    }

    private fun params(width: Int, height: Int, flags: Int): LayoutParams {
        val type = if (canDrawOverlays(context)) LayoutParams.TYPE_APPLICATION_OVERLAY else LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        return LayoutParams(width, height, type, flags, PixelFormat.TRANSLUCENT)
    }

    /** Permissions can be revoked between the check and the call, so adding a window must not crash. */
    private fun add(view: View, params: LayoutParams): Boolean = runCatching { windows.addView(view, params) }.isSuccess

    private fun screen(): Pair<Int, Int> = context.resources.displayMetrics.let { it.widthPixels to it.heightPixels }

    @SuppressLint("RtlHardcoded")
    private fun showBubble() {
        if (bubble != null) return
        val size = (settings.bubbleSizeDp * density).toInt()
        val (w, h) = screen()
        val p = params(size, size, LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_NO_LIMITS).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = restX(w, size)
            y = (settings.bubbleY * h).toInt().coerceIn((48 * density).toInt(), h - size)
        }
        val view = BubbleView(context, object : BubbleView.Events {
            override fun tap() = openPanel()
            override fun dragStart() = showDismissTarget()
            override fun drag(dx: Float, dy: Float) = moveBubble(dx, dy)
            override fun drop() = dropBubble()
        })
        if (add(view, p)) {
            bubble = view
            bubbleParams = p
            if (ValueAnimator.areAnimatorsEnabled()) {
                view.alpha = 0f
                view.translationX = if (settings.bubbleRight) size.toFloat() else -size.toFloat()
                view.animate().alpha(1f).translationX(0f).setDuration(220).setInterpolator(DecelerateInterpolator(2f)).start()
            }
        }
    }

    private fun restX(w: Int, size: Int): Int = (4 * density).toInt().let { if (settings.bubbleRight) w - size - it else it }

    /** Slides up when the keyboard or the message box would be underneath. The saved position is kept. */
    private fun keepClear(floorY: Int) {
        val p = bubbleParams ?: return
        val view = bubble ?: return
        val (_, h) = screen()
        val limit = (minOf(floorY, h) - p.height - 12 * density).toInt()
        val y = (settings.bubbleY * h).toInt().coerceAtMost(limit).coerceAtLeast((48 * density).toInt())
        if (y != p.y) { p.y = y; runCatching { windows.updateViewLayout(view, p) } }
    }

    private fun moveBubble(dx: Float, dy: Float) {
        val p = bubbleParams ?: return
        val view = bubble ?: return
        val (w, h) = screen()
        p.x = (p.x + dx).toInt().coerceIn(-p.width / 3, w - p.width * 2 / 3)
        p.y = (p.y + dy).toInt().coerceIn(0, h - p.height)
        runCatching { windows.updateViewLayout(view, p) }
        val over = p.y + p.height / 2 > h - DISMISS_DP * density
        if (over != overTarget) {
            overTarget = over
            if (settings.haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            dismissTarget?.setBackgroundColor(if (over) 0xFFFF3B1F.toInt() else 0xF00B0B0C.toInt())
            (dismissTarget as? TextView)?.setTextColor(if (over) 0xFF0B0B0C.toInt() else 0xFFF6F6F4.toInt())
        }
    }

    private fun dropBubble() {
        dismissTarget?.let { runCatching { windows.removeViewImmediate(it) } }
        dismissTarget = null
        val p = bubbleParams ?: return
        val view = bubble ?: return
        if (overTarget) {
            overTarget = false
            dismissed = true
            hideBubble()
            return
        }
        val (w, h) = screen()
        val right = p.x + p.width / 2 > w / 2
        val y = p.y.toFloat() / h
        settings = settings.copy(bubbleRight = right, bubbleY = y)
        ValueAnimator.ofInt(p.x, restX(w, p.width)).apply {
            duration = 260
            interpolator = DecelerateInterpolator(2.4f)
            addUpdateListener { a -> if (bubble === view) { p.x = a.animatedValue as Int; runCatching { windows.updateViewLayout(view, p) } } }
        }.start()
        scope?.launch { settingsStore.update { it.copy(bubbleRight = right, bubbleY = y) } }
    }

    private fun showDismissTarget() {
        val view = TextView(context).apply {
            text = "Drop here to hide until you reopen the app"
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(0xFFF6F6F4.toInt())
            setBackgroundColor(0xF00B0B0C.toInt())
        }
        val p = params(LayoutParams.MATCH_PARENT, (DISMISS_DP * density).toInt(), LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE or LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        p.gravity = Gravity.BOTTOM
        if (add(view, p)) dismissTarget = view
    }

    private fun hideBubble() {
        dismissTarget?.let { runCatching { windows.removeViewImmediate(it) } }
        dismissTarget = null
        bubble?.let { runCatching { windows.removeViewImmediate(it) } }
        bubble = null
        bubbleParams = null
    }

    private fun openPanel() {
        val c = chat ?: return
        val h = host ?: return
        if (panel != null) return
        if (settings.haptics) bubble?.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        hideBubble()

        val panelScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val session = ReplySession(c, engine.get(), db.get(), panelScope, settings.tone)
        val owner = OverlayOwner()
        val root = object : FrameLayout(context) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK) { if (event.action == KeyEvent.ACTION_UP) closePanel(); return true }
                return super.dispatchKeyEvent(event)
            }
        }
        val theme = settings.theme
        val compose = ComposeView(context).apply {
            setContent {
                WingmanTheme(theme) {
                    ReplyPanel(session, onClose = ::closePanel, onUse = { text, over, append -> use(h, session, text, over, append) }, onCopy = { copy(session, it) }, onProviders = ::openProviders)
                }
            }
        }
        root.addView(compose)
        owner.install(root, compose)

        val p = params(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_HARDWARE_ACCELERATED)
        @Suppress("DEPRECATION") // Still the switch that delivers keyboard insets to a raw window.
        p.softInputMode = LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) p.fitInsetsTypes = 0
        if (!add(root, p)) {
            owner.destroy(); panelScope.cancel()
            say("Android blocked the reply panel. Check Wingman's permissions.")
            sync()
            return
        }
        root.requestFocus()
        panel = Panel(root, owner, session, panelScope, registerBack(root))
    }

    /** From Android 13 the back gesture goes to a callback instead of arriving as a key press. */
    private fun registerBack(root: View): () -> Unit {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return {}
        val dispatcher = root.findOnBackInvokedDispatcher() ?: return {}
        val callback = OnBackInvokedCallback { closePanel() }
        dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
        return { dispatcher.unregisterOnBackInvokedCallback(callback) }
    }

    private fun closePanel() {
        val p = panel ?: return
        panel = null
        p.session.close()
        p.unregisterBack()
        runCatching { windows.removeViewImmediate(p.root) }
        p.owner.destroy()
        p.scope.cancel()
        if (host != null) sync()
    }

    private fun use(host: OverlayHost, session: ReplySession, text: String, overDraft: Boolean, append: Boolean) {
        val ticket = session.ticket ?: return
        val draft = session.state.value.draft
        val rewriting = session.state.value.mode.ordinal >= Mode.REWRITE.ordinal
        if (!draft.isNullOrBlank() && !overDraft && !append && !rewriting) {
            session.state.value = session.state.value.copy(conflict = Conflict(text, draft))
            return
        }
        session.rememberUse(text)
        // The messaging app cannot take focus back until the panel is gone.
        closePanel()
        scope?.launch {
            val message = when (val r = host.insert(ticket, text, overDraft || rewriting, append)) {
                InsertResult.Inserted -> null
                InsertResult.Copied -> "Couldn't type into this app. The reply is copied, long-press to paste."
                InsertResult.WrongChat -> "That reply was for ${ticket.title}, and a different chat is open. Nothing was inserted."
                is InsertResult.DraftExists -> "There is already text in the message box, so nothing was changed."
            }
            if (message != null) say(message)
        }
    }

    private fun copy(session: ReplySession, text: String) {
        session.rememberUse(text)
        val clip = ClipData.newPlainText("Wingman reply", text)
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        // Android 13 shows its own confirmation.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) say("Copied")
    }

    /** A strip of our own: Android 13 hides toasts from apps that may not post notifications. */
    private fun say(message: String) {
        notice?.let { runCatching { windows.removeViewImmediate(it) } }
        val pad = (18 * density).toInt()
        val view = TextView(context).apply {
            text = message
            textSize = 15f
            setTextColor(0xFFF6F6F4.toInt())
            setBackgroundColor(0xFF0B0B0C.toInt())
            setPadding(pad, pad * 3 / 4, pad, pad * 3 / 4)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        val p = params(screen().first - 2 * pad, LayoutParams.WRAP_CONTENT, LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE)
        p.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        p.y = (96 * density).toInt()
        if (!add(view, p)) return
        notice = view
        view.postDelayed({ if (notice === view) { runCatching { windows.removeViewImmediate(view) }; notice = null } }, 4500)
    }

    private fun openProviders() {
        val c: Context = context
        closePanel()
        c.startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(MainActivity.OPEN, "providers"))
    }

    private companion object { const val DISMISS_DP = 84 }
}
