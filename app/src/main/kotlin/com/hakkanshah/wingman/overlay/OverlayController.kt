package com.hakkanshah.wingman.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Dialog
import android.view.ViewGroup
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import android.os.SystemClock
import com.hakkanshah.wingman.ui.theme.Motion
import android.widget.LinearLayout
import android.view.inputmethod.InputMethodManager
import android.util.DisplayMetrics
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.hakkanshah.wingman.capture.SendResult
import com.hakkanshah.wingman.core.ai.NoProviderException
import com.hakkanshah.wingman.core.capture.MessageMerger
import com.hakkanshah.wingman.core.context.Tone
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.reply.InsertionTicket
import com.hakkanshah.wingman.core.reply.ReplyNeed
import com.hakkanshah.wingman.core.reply.SendRule
import com.hakkanshah.wingman.core.sound.Arrival
import com.hakkanshah.wingman.feedback.Journal
import com.hakkanshah.wingman.data.SoundStyle
import com.hakkanshah.wingman.data.ThemeMode
import com.hakkanshah.wingman.data.Settings
import com.hakkanshah.wingman.data.SettingsStore
import com.hakkanshah.wingman.data.db.WingmanDatabase
import com.hakkanshah.wingman.engine.GeneratedReplies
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
 * Owns the floating button and the one line a reply is shown in. Uses an ordinary overlay window when the user granted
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

    /** A finger is still down on the button after holding it, and what it is doing. */
    private var holding = false
    private var veiled = false
    private val thumb = mutableStateOf<Thumb?>(null)
    /** How far down the screen the button's own coordinates start. */
    private var statusBar = 0

    private var panel: Panel? = null
    private var opening = false
    private class Panel(val chat: ActiveChat, val root: View, val params: LayoutParams, val owner: OverlayOwner, val session: ReplySession, val scope: CoroutineScope, val glass: Dialog) {
        var place = Place.BUTTON
        var frost: ValueAnimator? = null
        var unregisterBack: () -> Unit = {}
        /** The messages on screen when they were last looked at. */
        var seen = chat.reading.messages
        /** Since when the reply on show has been there. */
        var shownAt = 0L
        /** One of the replies was taken. */
        var used = false
    }

    /** True while replies are on screen. */
    val open get() = panel != null

    /** Loaded when replies first open and kept until the service stops. At rest they cost nothing. */
    private var sounds: Sounds? = null

    private var peekJob: Job? = null
    /** A reply on its way into the message box, or out of it. Only ever one. */
    private var inserting: Job? = null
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
        peekJob?.cancel()
        hideBubble()
        dropNotice()
        sounds?.release()
        sounds = null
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
                // The user started typing, so the message box is theirs.
                c.reading.draft != null && p.session.state.value.draft == null -> closePanel()
                else -> {
                    settle(p)
                    val now = c.reading.messages
                    if (now != p.seen) { p.seen = now; p.scope.launch { if (p.session.chatMoved(now.lastOrNull()?.text) && panel === p) closePanel() } }
                }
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

    /** Learns where the button's coordinates start. It differs between phones, and only the button itself can tell. */
    private fun measure() {
        val b = bubble ?: return
        val p = bubbleParams ?: return
        if (!b.isAttachedToWindow || b.height == 0) return
        val at = IntArray(2)
        b.rootView.getLocationOnScreen(at)
        // Pressing shrinks the button around its middle, which would count as an offset.
        statusBar = (at[1] - p.y - (b.height * (1 - b.scaleY) / 2).toInt()).coerceIn(0, (120 * density).toInt())
    }

    @SuppressLint("RtlHardcoded")
    private fun showBubble() {
        bubble?.let { b ->
            if (veiled && !holding) { veiled = false; b.alpha = 1f }
            return
        }
        val size = (settings.bubbleSizeDp * density).toInt()
        val (w, h) = screen()
        val p = params(size, size, LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_NO_LIMITS).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = restX(w, size)
            y = (settings.bubbleY * h).toInt().coerceIn((48 * density).toInt(), h - size)
        }
        val view = BubbleView(context, object : BubbleView.Events {
            override fun tap() = openPanel()
            override fun hold() { holding = true; openPanel(modes = true) }
            override fun slide(y: Float) { thumb.value = Thumb(y, false) }
            override fun letGo(y: Float) {
                holding = false
                thumb.value = Thumb(y, true)
                if (panel != null) hideBubble()
            }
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
        val y = clearY(floorY, p.height)
        if (y != p.y) { p.y = y; runCatching { windows.updateViewLayout(view, p) } }
    }

    private fun clearY(floorY: Int, size: Int): Int {
        val (_, h) = screen()
        val limit = (minOf(floorY, h) - size - 12 * density).toInt()
        return (settings.bubbleY * h).toInt().coerceAtMost(limit).coerceAtLeast((48 * density).toInt())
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
            (dismissTarget?.background as? GradientDrawable)?.setColor(if (over) 0xFFFF3B1F.toInt() else 0xF00B0B0C.toInt())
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
            val r = 32 * density
            background = GradientDrawable().apply { setColor(0xF00B0B0C.toInt()); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }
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
        veiled = false
    }

    /** Asks for a reply on its own, but only for a fresh message nobody has answered or started answering. */
    private fun considerPeek(c: ActiveChat) {
        val id = c.conversationId
        val last = c.reading.messages.lastOrNull()
        if (id == null || last == null || !settings.peek || !c.captureEnabled || c.reading.draft != null || last.direction != Direction.INCOMING) { peekJob?.cancel(); return }
        // The chat redraws all the time. Only a new last message starts over, or a paid-for request would be thrown away.
        val key = "$id ${last.text}"
        if (peekJob?.isActive == true && key == peekKey) return
        // Just opened, the messages are all there. In a chat that is going on, more may follow in a moment.
        val opened = !peekKey.startsWith("$id ")
        peekJob?.cancel()
        peekKey = key
        peekJob = scope?.launch {
            delay(if (opened) 500 else 1800)
            // Scrolled up, the last message on screen is an old one.
            val newest = db.get().messages().recent(id, 1).lastOrNull() ?: return@launch
            if (!MessageMerger.sameText(newest.text, last.text) || newest.direction != Direction.INCOMING || peeked[id] == newest.id) return@launch
            // A bare "ok" or thumbs up is not worth a request. The button still answers it.
            if (System.currentTimeMillis() - newest.timestamp > PEEK_FRESH_MS || !ReplyNeed.worthAsking(newest.text)) return@launch
            val tone = db.get().conversations().get(id)?.tone?.let { t -> Tone.entries.firstOrNull { it.name == t } } ?: settings.tone
            // All three are remembered, so the line that opens has them without another request.
            val options = ReplyOptions(tone)
            val written = unasked(id, options)
            val now = chat
            val h = host
            if (panel != null || h == null || now?.conversationId != id || now.reading.draft != null) return@launch
            // Only now is this message done with. Marked any earlier, a redraw of the chat would lose its reply for good.
            peeked[id] = newest.id
            if (written == null || written.suggestions.isEmpty()) return@launch
            engine.get().remember(id, options, written)
            openPanel(h, now, unasked = true)
        }
    }

    /** Failures stay silent, because nobody asked. A free plan is often only busy for a few seconds, so that is waited out. */
    private suspend fun unasked(id: Long, options: ReplyOptions): GeneratedReplies? {
        repeat(3) { attempt ->
            try {
                return engine.get().generate(id, options) {}
            } catch (e: CancellationException) {
                throw e
            } catch (e: NoProviderException) {
                if (e.kind == NoProviderException.Kind.NOT_CONFIGURED || e.kind == NoProviderException.Kind.DAILY_LIMIT) return null
                // Without a time, it was the connection or one odd answer.
                val wait = e.retryAt?.let { it - System.currentTimeMillis() } ?: (5_000L shl attempt)
                if (wait > PEEK_WAIT_MS) return null
                delay(wait.coerceAtLeast(1_000))
            } catch (_: Exception) {
                return null
            }
        }
        return null
    }

    private fun openPanel(modes: Boolean = false) {
        val h = host ?: return
        if (panel != null || opening) return
        peekJob?.cancel()
        bubble?.let { tick(it, if (modes) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.VIRTUAL_KEY) }
        opening = true
        scope?.launch {
            // The chat may have changed since it was last read, and replies for the previous one are worse than none.
            try { withTimeoutOrNull(2000) { h.current() } } finally { opening = false }
            val c = state.chat.value
            if (c != null && host === h && panel == null) openPanel(h, c, modes)
        }
    }

    /** @param unasked shown because of "Suggest before I ask", so it leaves by itself unless it is touched. */
    private fun openPanel(h: OverlayHost, c: ActiveChat, modes: Boolean = false, unasked: Boolean = false) {
        measure()
        if (sounds?.style != settings.sounds) { sounds?.release(); sounds = if (settings.sounds == SoundStyle.OFF) null else Sounds(context.applicationContext, settings.sounds) }
        // A finger that holds the button and is about to turn the wheel must keep the view it landed on.
        if (holding) bubble?.let { veiled = true; it.animate().cancel(); it.alpha = 0f } else hideBubble()

        val panelScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val session = ReplySession(c, engine.get(), db.get(), panelScope, settings.tone, tip = !settings.guided, modesFirst = modes, auto = settings.peek)
        val owner = OverlayOwner()
        var touched = !unasked
        val root = object : FrameLayout(context) {
            override fun dispatchTouchEvent(e: MotionEvent): Boolean { touched = true; return super.dispatchTouchEvent(e) }
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK) { if (event.action == KeyEvent.ACTION_UP) setTyping(false); return true }
                return super.dispatchKeyEvent(event)
            }
        }
        val placed = mutableStateOf<Place?>(null)
        val blurred = mutableStateOf(false)
        thumb.value = if (holding) Thumb(0f, false) else null
        val actions = LineActions(
            close = { closePanel(onPurpose = true) }, use = { use(h, session, it) }, copy = { copy(session, it) }, open = ::openApp,
            tone = { picked(root); session.setTone(it) }, mode = { picked(root); session.setMode(it) }, language = { picked(root); session.setLanguage(it) },
            typing = ::setTyping, instruction = session::setInstruction, write = { focusable(false); session.write() },
            retry = session::retry, others = session::regenerate, refresh = session::refresh,
            hold = { t -> if (t != null) tick(root, HapticFeedbackConstants.LONG_PRESS); session.hold(t) }, twist = { picked(root); session.change(it) },
            step = { by -> tick(root, HapticFeedbackConstants.CLOCK_TICK); session.step(by) }, modes = session::setModes,
            tick = { tick(root, HapticFeedbackConstants.CLOCK_TICK); sound(Sound.TICK) },
            place = { at -> panel?.let { frost(it, false); blurred.value = false; it.place = at; settle(it); placed.value = at } },
            settled = { still -> panel?.let { blurred.value = frost(it, still) } },
        )
        val right = settings.bubbleRight
        val compose = ComposeView(context).apply {
            setContent {
                // Always the dark glass, like the button. White panels glare, on a light chat as well as on a dark one.
                WingmanTheme(ThemeMode.DARK) {
                    val s by session.state.collectAsState()
                    // Counted from when it can be read, not from when it was asked for.
                    // A message that comes in meanwhile starts the time again, or its reply would vanish half written.
                    if (unasked && !s.working) LaunchedEffect(s.suggestions) { delay(PEEK_STAYS_MS); if (!touched) closePanel() }
                    if (s.tip && s.now != null) LaunchedEffect(Unit) { settingsStore.update { it.copy(guided = true) } }
                    LineLayout(s, actions, right, thumb.value, shown = { it == placed.value }, blurred = blurred.value)
                }
            }
        }
        root.addView(compose)
        owner.install(root, compose)

        // Not focusable, so the chat underneath keeps working and its keyboard stays where it is.
        val p = params(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, PANEL_FLAGS or LayoutParams.FLAG_NOT_FOCUSABLE)
        p.gravity = Gravity.BOTTOM
        p.y = above(c.floorY)
        p.softInputMode = LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) p.fitInsetsTypes = 0
        val glass = glass(root, p)
        if (glass == null) {
            owner.destroy(); panelScope.cancel()
            if (!unasked) say("Android blocked Wingman's replies. Check its permissions.")
            sync()
            return
        }
        panel = Panel(c, root, p, owner, session, panelScope, glass).also { it.unregisterBack = registerBack(root) }
        val arrival = Arrival(unasked)
        panelScope.launch { session.state.map { it.now.takeIf { _ -> it.readable } }.distinctUntilChanged().collect { panel?.shownAt = SystemClock.uptimeMillis() } }
        panelScope.launch { session.state.collect { if (arrival.due(it.set, it.readable, it.ready)) sound(Sound.READY) } }
    }

    /**
     * A bare window for the glass. It is a [Dialog] because only that lets an app ask for the screen behind its window
     * to be blurred, and only within the window's own rounded outline.
     */
    private fun glass(root: View, p: LayoutParams): Dialog? = runCatching {
        Dialog(context, android.R.style.Theme_Translucent_NoTitleBar).apply {
            setCancelable(false)
            setContentView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            window!!.apply {
                setBackgroundDrawable(GradientDrawable().apply { setColor(0); cornerRadius = 28 * density })
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) setDecorFitsSystemWindows(false)
                attributes = p
            }
            show()
        }
    }.getOrNull()

    /** @return whether this phone blurs behind windows. Many do not, and battery saver switches it off. */
    private fun frost(p: Panel, on: Boolean): Boolean {
        p.frost?.cancel()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !windows.isCrossWindowBlurEnabled) return false
        val w = p.glass.window ?: return false
        if (!on) { w.setBackgroundBlurRadius(0); return false }
        p.frost = ValueAnimator.ofInt(1, (22 * density).toInt()).apply {
            duration = Motion.QUICK.toLong()
            addUpdateListener { a -> if (panel === p) runCatching { w.setBackgroundBlurRadius(a.animatedValue as Int) } }
            start()
        }
        return true
    }

    /** Puts the window where its content belongs, now and whenever the chat underneath moves. */
    @SuppressLint("RtlHardcoded")
    private fun settle(p: Panel) {
        val c = chat ?: p.chat
        val q = p.params
        val before = listOf(q.width, q.gravity, q.x, q.y)
        val size = (settings.bubbleSizeDp * density).toInt()
        val side = if (settings.bubbleRight) Gravity.RIGHT else Gravity.LEFT
        val top = clearY(c.floorY, size)
        q.x = (4 * density).toInt()
        q.width = LayoutParams.WRAP_CONTENT
        when (p.place) {
            // Grows upwards from where the button was.
            Place.BUTTON -> { q.gravity = Gravity.BOTTOM or side; q.y = displayHeight() - onScreen(top) - size }
            // The middle line of the wheel sits where the button was, as far as the screen allows.
            Place.WHEEL -> {
                val height = (WHEEL_HEIGHT.value * density).toInt()
                val lens = onScreen(top) + size / 2 - height / 2
                q.gravity = Gravity.BOTTOM or side
                q.y = displayHeight() - lens.coerceAtMost(minOf(c.floorY, displayHeight()) - height - (8 * density).toInt()).coerceAtLeast((36 * density).toInt()) - height
            }
            Place.ABOVE -> { q.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; q.x = 0; q.width = screen().first - (16 * density).toInt(); q.y = above(c.floorY) }
        }
        if (before != listOf(q.width, q.gravity, q.x, q.y)) p.glass.window?.attributes = q
    }

    /** The button's window is placed below the status bar and the glass from the top of the screen. */
    private fun onScreen(y: Int): Int = y + statusBar

    private fun tick(view: View, kind: Int = HapticFeedbackConstants.VIRTUAL_KEY) { if (settings.haptics) view.performHapticFeedback(kind) }

    private fun sound(sound: Sound) { if (settings.sounds != SoundStyle.OFF) sounds?.play(sound) }

    /** Something on the wheel was chosen. Felt more clearly than the lines that only passed by. */
    private fun picked(view: View) { tick(view); sound(Sound.CHOSEN) }

    private fun lift(view: View, p: LayoutParams, floorY: Int) {
        val y = above(floorY)
        if (y != p.y) { p.y = y; runCatching { windows.updateViewLayout(view, p) } }
    }

    /** Screens can read as empty for an instant while they redraw, so wait before giving up on the chat. */
    private fun closeIfGone() { scope?.launch { delay(600); if (chat == null) { closePanel() } } }

    private fun setTyping(on: Boolean) {
        val p = panel ?: return
        p.session.setTyping(on)
        focusable(on)
    }

    private fun focusable(on: Boolean) {
        val p = panel ?: return
        p.params.flags = if (on) p.params.flags and LayoutParams.FLAG_NOT_FOCUSABLE.inv() else p.params.flags or LayoutParams.FLAG_NOT_FOCUSABLE
        if (!on) context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(p.root.windowToken, 0)
        p.glass.window?.attributes = p.params
    }

    /** From Android 13 the back gesture goes to a callback instead of arriving as a key press. */
    private fun registerBack(root: View): () -> Unit {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return {}
        val dispatcher = root.findOnBackInvokedDispatcher() ?: return {}
        val callback = OnBackInvokedCallback { setTyping(false) }
        dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
        return { dispatcher.unregisterOnBackInvokedCallback(callback) }
    }

    private fun closePanel(onPurpose: Boolean = false) {
        val p = panel ?: return
        panel = null
        // Seen or closed on purpose, so the same message should not bring it back by itself.
        if (onPurpose || p.session.state.value.suggestions.isNotEmpty()) p.chat.conversationId?.let { id -> p.session.answered?.let { peeked[id] = it } }
        p.session.close()
        p.unregisterBack()
        p.frost?.cancel()
        runCatching { p.glass.dismiss() }
        p.owner.destroy()
        p.scope.cancel()
        if (host != null) sync()
    }

    private fun use(host: OverlayHost, session: ReplySession, text: String) {
        val ticket = session.ticket ?: return
        val open = panel ?: return
        // The glass stays for a moment, and a second tap must not type or send again.
        if (open.used || inserting?.isActive == true) return
        open.used = true
        val state = session.state.value
        // The user's own draft, made better or translated, is theirs to send.
        val send = settings.sendOnTap && state.mode == Mode.REPLY && state.draft == null
        val settled = SendRule.settled(SystemClock.uptimeMillis() - open.shownAt)
        if (state.typing) setTyping(false)
        tick(open.root)
        sound(Sound.USED)
        session.rememberUse(text)
        inserting = scope?.launch { insert(host, ticket, text, send, settled) }
        // Leaves the card time to drop into the message box.
        scope?.launch { delay(Motion.QUICK + 30L); if (panel === open) closePanel() }
    }

    private suspend fun insert(host: OverlayHost, ticket: InsertionTicket, text: String, send: Boolean = false, settled: Boolean = true) {
        val result = host.insert(ticket, text)
        if (result !is InsertResult.Inserted) Journal.note(if (result == InsertResult.Copied) "Could not type into ${ticket.packageName}" else "Another chat was open, nothing inserted")
        when (result) {
            is InsertResult.Inserted -> when {
                send && SendRule.allows(text, result.hadDraft) ->
                    if (!settled) say("That reply had only just appeared, so it wasn't sent. It's in the message box.")
                    else when (host.send(ticket, text).also { if (it != SendResult.SENT) Journal.note("Send button: ${it.name.lowercase()}") }) {
                        SendResult.SENT -> Unit
                        SendResult.WAITING -> say("Wingman couldn't press send. Your reply is in the message box.")
                        SendResult.WRONG_CHAT -> say("The chat changed, so nothing was sent. The reply is in the message box of ${ticket.title}.")
                        SendResult.UNSURE -> say("Check ${ticket.title}: Wingman couldn't see whether your reply was sent.")
                    }
                else -> result.replaced?.let { before -> say("Replaced what you had typed", "Undo") { inserting = scope?.launch { host.insert(ticket, before) } } }
            }
            InsertResult.Copied -> say("Couldn't type into this app. The reply is copied, long-press to paste.")
            InsertResult.WrongChat -> say("That reply was for ${ticket.title}, and a different chat is open. Nothing was inserted.")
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
            background = GradientDrawable().apply { setColor(0xE6141417.toInt()); cornerRadius = 28 * density; setStroke(density.toInt().coerceAtLeast(1), 0x40FFFFFF) }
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

    /** Straight to the screen where the problem can be solved. Going back from there leads to the chat again. */
    private fun openApp(link: String) {
        val c: Context = context
        closePanel()
        c.startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(MainActivity.OPEN, link).putExtra(MainActivity.FROM_CHAT, true))
    }

    private companion object {
        const val DISMISS_DP = 84
        const val PEEK_STAYS_MS = 15_000L
        const val PEEK_FRESH_MS = 24 * 3_600_000L
        const val PEEK_WAIT_MS = 180_000L
        const val PANEL_FLAGS = LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS or LayoutParams.FLAG_HARDWARE_ACCELERATED
    }
}
