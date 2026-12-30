package com.hakkanshah.wingman.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import kotlinx.coroutines.delay
import com.hakkanshah.wingman.ui.theme.Motion
import android.widget.LinearLayout
import android.view.inputmethod.InputMethodManager
import android.util.DisplayMetrics
import android.graphics.Typeface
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.ComposeView
import com.hakkanshah.wingman.capture.ActiveChat
import com.hakkanshah.wingman.capture.CaptureState
import com.hakkanshah.wingman.capture.InsertResult
import com.hakkanshah.wingman.core.context.Tone
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.reply.InsertionTicket
import com.hakkanshah.wingman.core.reply.ReplyNeed
import com.hakkanshah.wingman.data.ThemeMode
import com.hakkanshah.wingman.data.Settings
import com.hakkanshah.wingman.data.SettingsStore
import com.hakkanshah.wingman.data.db.WingmanDatabase
import com.hakkanshah.wingman.engine.ReplyEngine
import com.hakkanshah.wingman.engine.ReplyOptions
import com.hakkanshah.wingman.ui.MainActivity
import com.hakkanshah.wingman.ui.theme.WingmanTheme
import dagger.Lazy
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Owns the floating button and the replies that fan out from it. Uses an ordinary overlay window when the user granted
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
    private var opening = false
    private class Panel(val chat: ActiveChat, val root: View, val params: LayoutParams, val owner: OverlayOwner, val session: ReplySession, val scope: CoroutineScope) {
        var unregisterBack: () -> Unit = {}
        /** The messages on screen when they were last looked at. */
        var seen = chat.reading.messages
    }

    /** True while replies are on screen. */
    val open get() = panel != null || peek != null

    private var peek: Peek? = null
    private class Peek(val chat: ActiveChat, val root: View, val params: LayoutParams, val owner: OverlayOwner)
    private var peekJob: Job? = null
    private var peekKey = ""
    /** The newest message already offered a reply, per chat, so that nothing is asked for twice. */
    private val peeked = HashMap<Long, Long>()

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
        closePeek()
        peekJob?.cancel()
        hideBubble()
        dropNotice()
        scope?.cancel()
        scope = null
        host = null
    }

    fun onConfigurationChanged() { if (host != null) { hideBubble(); sync() } }

    private fun sync() {
        val c = chat
        if (c == null) dismissed = false
        // The message box grows with the reply that was just put in, so the strip has to move with it.
        notice?.let { n -> if (c != null) lift(n, n.layoutParams as LayoutParams, c.floorY) }
        panel?.let { p ->
            when {
                c == null -> closeIfGone()
                c.conversationId != p.chat.conversationId || c.reading.title != p.chat.reading.title -> closePanel()
                else -> {
                    lift(p.root, p.params, c.floorY)
                    val now = c.reading.messages
                    if (now != p.seen) { p.seen = now; p.scope.launch { if (p.session.chatMoved(now.lastOrNull()?.text) && panel === p) closePanel() } }
                }
            }
            return
        }
        peek?.let { p ->
            when {
                c == null -> closeIfGone()
                c.conversationId != p.chat.conversationId || c.reading.title != p.chat.reading.title || c.reading.draft != null || c.reading.messages.lastOrNull()?.text != p.chat.reading.messages.lastOrNull()?.text || !settings.peek -> closePeek()
                else -> lift(p.root, p.params, c.floorY)
            }
            return
        }
        if (c == null || !settings.bubble || dismissed) { peekJob?.cancel(); hideBubble() } else { showBubble(); keepClear(c.floorY); considerPeek(c) }
    }

    private fun params(width: Int, height: Int, flags: Int): LayoutParams {
        val type = if (canDrawOverlays(context)) LayoutParams.TYPE_APPLICATION_OVERLAY else LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        return LayoutParams(width, height, type, flags, PixelFormat.TRANSLUCENT)
    }

    /** Permissions can be revoked between the check and the call, so adding a window must not crash. */
    private fun add(view: View, params: LayoutParams): Boolean = runCatching { windows.addView(view, params) }.isSuccess

    private fun screen(): Pair<Int, Int> = context.resources.displayMetrics.let { it.widthPixels to it.heightPixels }

    private fun displayHeight(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) windows.maximumWindowMetrics.bounds.height()
    else @Suppress("DEPRECATION") DisplayMetrics().also { windows.defaultDisplay.getRealMetrics(it) }.heightPixels

    /** Distance from the bottom of the screen to just above the message box or the keyboard. */
    private fun above(floorY: Int): Int = (displayHeight() - floorY).coerceIn(0, displayHeight() * 2 / 3) + (6 * density).toInt()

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

    /** Asks for a reply on its own, but only for a fresh message nobody has answered or started answering. */
    private fun considerPeek(c: ActiveChat) {
        val id = c.conversationId
        val last = c.reading.messages.lastOrNull()
        if (id == null || last == null || !settings.peek || !c.captureEnabled || c.reading.draft != null || last.direction != Direction.INCOMING) { peekJob?.cancel(); return }
        // The chat redraws all the time. Only a new last message starts over, or a paid-for request would be thrown away.
        val key = "$id ${last.text}"
        if (peekJob?.isActive == true && key == peekKey) return
        peekJob?.cancel()
        peekKey = key
        peekJob = scope?.launch {
            // People often send a few messages in a row. Wait for the last one.
            delay(2500)
            // Scrolled up, the last message on screen is an old one.
            val newest = db.get().messages().recent(id, 1).lastOrNull() ?: return@launch
            if (newest.text != last.text || newest.direction != Direction.INCOMING || peeked[id] == newest.id) return@launch
            if (System.currentTimeMillis() - newest.timestamp > PEEK_FRESH_MS) return@launch
            peeked[id] = newest.id
            // A bare "ok" or thumbs up is not worth a request. The button still answers it.
            if (!ReplyNeed.worthAsking(newest.text)) return@launch
            val tone = db.get().conversations().get(id)?.tone?.let { t -> Tone.entries.firstOrNull { it.name == t } } ?: settings.tone
            // The answer stays cached, so opening all three afterwards costs nothing. A failure is silent: nobody asked.
            val reply = try { engine.get().generate(id, ReplyOptions(tone)) {}.suggestions.firstOrNull() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            if (reply != null && panel == null && peek == null && chat?.conversationId == id) showPeek(chat ?: c, reply.text)
        }
    }

    private fun showPeek(c: ActiveChat, text: String) {
        val h = host ?: return
        val ticket = InsertionTicket(c.conversationId ?: return, c.reading.packageName, c.reading.title)
        hideBubble()
        val owner = OverlayOwner()
        val root = FrameLayout(context)
        val theme = overChat(settings.theme)
        val compose = ComposeView(context).apply {
            setContent { WingmanTheme(theme) {
                // Counted from when it can be seen, not from when it was asked for.
                LaunchedEffect(Unit) { delay(PEEK_STAYS_MS); closePeek() }
                PeekLayout(text, onUse = { closePeek(); tick(root); engine.get().used(ticket.conversationId, text); insert(h, ticket, text) }, onMore = { closePeek(); openPanel() }, onDismiss = ::closePeek)
            } }
        }
        root.addView(compose)
        owner.install(root, compose)
        val p = params(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, PANEL_FLAGS or LayoutParams.FLAG_NOT_FOCUSABLE)
        p.gravity = Gravity.BOTTOM or Gravity.END
        p.y = above((chat ?: c).floorY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) p.fitInsetsTypes = 0
        if (!add(root, p)) { owner.destroy(); sync(); return }
        peek = Peek(c, root, p, owner)
    }

    /** A chat app can be dark on a light phone, and white cards glare there. Dark ones, like the button, sit well on both. */
    private fun overChat(chosen: ThemeMode) = if (chosen == ThemeMode.LIGHT) ThemeMode.LIGHT else ThemeMode.DARK

    private fun closePeek() {
        val p = peek ?: return
        peek = null
        runCatching { windows.removeViewImmediate(p.root) }
        p.owner.destroy()
        if (host != null) sync()
    }

    private fun openPanel() {
        val h = host ?: return
        if (panel != null || opening) return
        peekJob?.cancel()
        bubble?.let { tick(it) }
        opening = true
        scope?.launch {
            // The chat may have changed since it was last read, and replies for the previous one are worse than none.
            try { withTimeoutOrNull(2000) { h.current() } } finally { opening = false }
            val c = state.chat.value
            if (c != null && host === h && panel == null) openPanel(h, c)
        }
    }

    private fun openPanel(h: OverlayHost, c: ActiveChat) {
        closePeek()
        hideBubble()

        val panelScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val session = ReplySession(c, engine.get(), db.get(), panelScope, settings.tone, tip = settings.opens < TIPS, auto = settings.peek)
        if (settings.opens < TIPS) scope?.launch { settingsStore.update { it.copy(opens = it.opens + 1) } }
        val owner = OverlayOwner()
        val root = object : FrameLayout(context) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK) { if (event.action == KeyEvent.ACTION_UP) setTyping(false); return true }
                return super.dispatchKeyEvent(event)
            }
        }
        val actions = PanelActions(
            close = ::closePanel, use = { use(h, session, it) }, copy = { copy(session, it) }, providers = ::openProviders,
            tone = session::setTone, mode = session::setMode, language = session::setLanguage,
            typing = ::setTyping, instruction = session::setInstruction, write = { focusable(false); session.write() },
            retry = { session.generate() }, others = session::regenerate, refresh = session::refresh,
            hold = { t -> if (t != null) tick(root, HapticFeedbackConstants.LONG_PRESS); session.hold(t) }, twist = session::change,
        )
        val theme = overChat(settings.theme)
        val compose = ComposeView(context).apply { setContent { WingmanTheme(theme) { ReplyPanel(session, actions) } } }
        root.addView(compose)
        owner.install(root, compose)

        // Not focusable, so the chat underneath keeps working and its keyboard stays where it is.
        val p = params(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, PANEL_FLAGS or LayoutParams.FLAG_NOT_FOCUSABLE)
        p.gravity = Gravity.BOTTOM
        p.y = above(c.floorY)
        p.softInputMode = LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) p.fitInsetsTypes = 0
        if (!add(root, p)) {
            owner.destroy(); panelScope.cancel()
            say("Android blocked Wingman's replies. Check its permissions.")
            sync()
            return
        }
        panel = Panel(c, root, p, owner, session, panelScope).also { it.unregisterBack = registerBack(root) }
    }

    private fun tick(view: View, kind: Int = HapticFeedbackConstants.VIRTUAL_KEY) { if (settings.haptics) view.performHapticFeedback(kind) }

    private fun lift(view: View, p: LayoutParams, floorY: Int) {
        val y = above(floorY)
        if (y != p.y) { p.y = y; runCatching { windows.updateViewLayout(view, p) } }
    }

    /** Screens can read as empty for an instant while they redraw, so wait before giving up on the chat. */
    private fun closeIfGone() { scope?.launch { delay(600); if (chat == null) { closePanel(); closePeek() } } }

    private fun setTyping(on: Boolean) {
        val p = panel ?: return
        p.session.setTyping(on)
        focusable(on)
    }

    private fun focusable(on: Boolean) {
        val p = panel ?: return
        p.params.flags = if (on) p.params.flags and LayoutParams.FLAG_NOT_FOCUSABLE.inv() else p.params.flags or LayoutParams.FLAG_NOT_FOCUSABLE
        if (!on) context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(p.root.windowToken, 0)
        runCatching { windows.updateViewLayout(p.root, p.params) }
    }

    /** From Android 13 the back gesture goes to a callback instead of arriving as a key press. */
    private fun registerBack(root: View): () -> Unit {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return {}
        val dispatcher = root.findOnBackInvokedDispatcher() ?: return {}
        val callback = OnBackInvokedCallback { setTyping(false) }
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

    private fun use(host: OverlayHost, session: ReplySession, text: String) {
        val ticket = session.ticket ?: return
        val open = panel
        if (session.state.value.typing) setTyping(false)
        open?.let { tick(it.root) }
        session.rememberUse(text)
        insert(host, ticket, text)
        // Leaves the card time to drop into the message box.
        scope?.launch { delay(Motion.QUICK + 30L); if (panel === open) closePanel() }
    }

    private fun insert(host: OverlayHost, ticket: InsertionTicket, text: String) {
        scope?.launch {
            val result = host.insert(ticket, text)
            when (result) {
                is InsertResult.Inserted -> result.replaced?.let { before -> say("Replaced what you had typed", "Undo") { scope?.launch { host.insert(ticket, before) } } }
                InsertResult.Copied -> say("Couldn't type into this app. The reply is copied, long-press to paste.")
                InsertResult.WrongChat -> say("That reply was for ${ticket.title}, and a different chat is open. Nothing was inserted.")
            }
        }
    }

    private fun copy(session: ReplySession, text: String) {
        val clip = ClipData.newPlainText("Wingman reply", text)
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        // Android 13 shows its own confirmation.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) say("Copied")
    }

    /** A strip of our own: Android 13 hides toasts from apps that may not post notifications. */
    private fun say(message: String, action: String? = null, onAction: () -> Unit = {}) {
        dropNotice()
        val pad = (18 * density).toInt()
        fun label(s: String, color: Int) = TextView(context).apply { text = s; textSize = 15f; setTextColor(color); setPadding(pad, pad * 3 / 4, pad, pad * 3 / 4) }
        val view = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xFF0B0B0C.toInt())
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            addView(label(message, 0xFFF6F6F4.toInt()), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            if (action != null) addView(label(action, 0xFFFF6147.toInt()).apply { typeface = Typeface.DEFAULT_BOLD; isClickable = true; setOnClickListener { dropNotice(); onAction() } })
        }
        val touch = if (action == null) LayoutParams.FLAG_NOT_TOUCHABLE else LayoutParams.FLAG_NOT_TOUCH_MODAL
        val p = params(screen().first - 2 * pad, LayoutParams.WRAP_CONTENT, LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS or touch)
        p.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        p.y = chat?.let { above(it.floorY) } ?: (96 * density).toInt()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) p.fitInsetsTypes = 0
        if (!add(view, p)) return
        notice = view
        view.postDelayed({ if (notice === view) dropNotice() }, if (action == null) 5000 else 7000)
    }

    private fun dropNotice() { notice?.let { runCatching { windows.removeViewImmediate(it) } }; notice = null }

    private fun openProviders() {
        val c: Context = context
        closePanel()
        c.startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(MainActivity.OPEN, "providers"))
    }

    private companion object {
        const val DISMISS_DP = 84
        const val TIPS = 3
        const val PEEK_STAYS_MS = 10_000L
        const val PEEK_FRESH_MS = 6 * 3_600_000L
        const val PANEL_FLAGS = LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS or LayoutParams.FLAG_HARDWARE_ACCELERATED
    }
}
