package com.hakkanshah.wingman.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.OvershootInterpolator
import com.hakkanshah.wingman.R
import com.hakkanshah.wingman.ui.brand.Spring
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * The floating button. A plain View rather than Compose: it stays on screen for hours on phones with
 * little memory, and all it does is draw one shape and follow a finger. The W in it is solid, seen from [TURNS] sides that
 * were drawn beforehand. While nobody touches it, it does not move and costs nothing.
 */
@SuppressLint("ViewConstructor")
class BubbleView(context: Context, private val events: Events) : View(context) {
    interface Events {
        fun tap()
        fun hold()
        /** The finger moves, or lets go, after holding: how far it is from where it landed. */
        fun slide(y: Float)
        fun letGo(y: Float)
        fun dragStart()
        fun drag(dx: Float, dy: Float)
        fun drop()
    }

    private val density = resources.displayMetrics.density
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val sides = BitmapFactory.decodeResource(resources, R.drawable.w_turns, BitmapFactory.Options().apply { inScaled = false })
    private val from = Rect()
    private val to = RectF()
    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lively = ValueAnimator.areAnimatorsEnabled()
    /** In full turns. Drags lean it, a tap sends it once around. */
    private val turn = Spring(38f, 7f)
    private var last = 0L
    private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xB8101012.toInt() }
    // Light from above and a bright rim make it glass. It also keeps the shape visible on a dark chat.
    private val shine = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.8f * density }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f * density }
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var dragging = false
    private var held = false
    private val onHold = Runnable { held = true; performLongClick() }

    init {
        contentDescription = "Wingman, suggest a reply. Hold to choose the mode"
        isClickable = true
        setOnClickListener { spin(); events.tap() }
        setOnLongClickListener { events.hold(); true }
    }

    /** Once around. */
    fun spin() { if (lively) { turn.goal = 1f + floor(turn.v + .5f); invalidate() } }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); spin() }

    /** Follows the finger like something with weight. */
    private fun sway(dx: Float) { if (lively) { turn.speed = (turn.speed + dx / density * .035f).coerceIn(-2.2f, 2.2f); invalidate() } }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        // The same light as on the open glass: a glow at the edge, a rim bright at two corners, one glint on top.
        val r = minOf(w, h) / 2f
        shine.shader = RadialGradient(w / 2f, h / 2f, r, intArrayOf(0, 0, 0x33FFFFFF), floatArrayOf(0f, .68f, 1f), Shader.TileMode.CLAMP)
        rim.shader = LinearGradient(w * .15f, h * .1f, w * .85f, h * .9f, intArrayOf(0xCCFFFFFF.toInt(), 0x2EFFFFFF, 0x1AFFFFFF, 0x80FFFFFF.toInt()), floatArrayOf(0f, .35f, .65f, 1f), Shader.TileMode.CLAMP)
        glint.shader = RadialGradient(w * .32f, h * .1f, r * .8f, 0xF2FFFFFF.toInt(), 0, Shader.TileMode.CLAMP)
        shade.shader = RadialGradient(w / 2f, h * .74f, r * .62f, 0x73000000, 0, Shader.TileMode.CLAMP)
        val m = w * .66f; val tall = m * SIDE_HIGH / SIDE_WIDE
        to.set((w - m) / 2, (h - tall) / 2, (w + m) / 2, (h + tall) / 2)
    }

    override fun onDraw(canvas: Canvas) {
        val r = minOf(width, height) / 2f - 2 * density
        canvas.drawCircle(width / 2f, height / 2f, r, body)
        canvas.drawCircle(width / 2f, height / 2f, r, shine)
        canvas.drawCircle(width / 2f, height / 2f, r, rim)
        canvas.drawCircle(width / 2f, height / 2f, r, glint)
        // Its shadow on the glass.
        canvas.drawCircle(width / 2f, height / 2f, r, shade)
        val now = SystemClock.uptimeMillis()
        if (!turn.still) {
            val dt = if (last == 0L) .016f else ((now - last) / 1000f).coerceAtMost(.05f)
            repeat(4) { turn.step(dt / 4) }
            last = now
            postInvalidateOnAnimation()
        } else { turn.rest(); last = 0L }
        val side = Math.floorMod((turn.v * TURNS).roundToInt(), TURNS)
        from.set(0, 0, SIDE_WIDE, SIDE_HIGH); from.offset(side % ACROSS * SIDE_WIDE, side / ACROSS * SIDE_HIGH)
        canvas.drawBitmap(sides, from, to, smooth)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX; downY = e.rawY; lastX = downX; lastY = downY; dragging = false; held = false
                postDelayed(onHold, ViewConfiguration.getLongPressTimeout().toLong())
                animate().scaleX(.9f).scaleY(.9f).setInterpolator(null).setDuration(90).start()
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && !held && hypot(e.rawX - downX, e.rawY - downY) > slop) { dragging = true; removeCallbacks(onHold); events.dragStart() }
                if (dragging) { sway(e.rawX - lastX); events.drag(e.rawX - lastX, e.rawY - lastY) }
                if (held) events.slide(e.rawY - downY)
                lastX = e.rawX; lastY = e.rawY
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(onHold)
                if (held) events.letGo(e.rawY - downY)
                animate().scaleX(1f).scaleY(1f).setInterpolator(OvershootInterpolator(3f)).setDuration(320).start()
                // A quick flick can end without a last move event.
                if (dragging && e.actionMasked == MotionEvent.ACTION_UP) events.drag(e.rawX - lastX, e.rawY - lastY)
                if (dragging) events.drop() else if (!held && e.actionMasked == MotionEvent.ACTION_UP) performClick()
            }
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    private companion object {
        /** How w_turns is laid out. */
        const val TURNS = 48
        const val ACROSS = 8
        const val SIDE_WIDE = 132
        const val SIDE_HIGH = 104
    }
}
