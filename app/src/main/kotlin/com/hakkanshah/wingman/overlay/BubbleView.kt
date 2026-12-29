package com.hakkanshah.wingman.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.content.ContextCompat
import com.hakkanshah.wingman.R
import com.hakkanshah.wingman.ui.theme.LEAN
import kotlin.math.hypot

/**
 * The floating button. A plain View rather than Compose: it stays on screen for hours on phones with
 * little memory, and all it does is draw one shape and follow a finger.
 */
@SuppressLint("ViewConstructor")
class BubbleView(context: Context, private val events: Events) : View(context) {
    interface Events {
        fun tap()
        fun dragStart()
        fun drag(dx: Float, dy: Float)
        fun drop()
    }

    private val density = resources.displayMetrics.density
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val mark = ContextCompat.getDrawable(context, R.drawable.ic_mark)!!
    private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0B0B0C.toInt() }
    // Without a rim the black shape would vanish on a dark chat background.
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFF48484C.toInt(); strokeWidth = 1.5f * density }
    private val shape = Path()
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var dragging = false

    init {
        contentDescription = "Wingman, suggest replies"
        isClickable = true
        setOnClickListener { events.tap() }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val pad = 2 * density
        val cut = h * LEAN
        shape.reset()
        shape.moveTo(cut + pad, pad); shape.lineTo(w - pad, pad); shape.lineTo(w - cut - pad, h - pad); shape.lineTo(pad, h - pad); shape.close()
        val m = (w * 0.56f).toInt()
        mark.setBounds((w - m) / 2, (h - m) / 2, (w + m) / 2, (h + m) / 2)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawPath(shape, body)
        canvas.drawPath(shape, rim)
        mark.draw(canvas)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX; downY = e.rawY; lastX = downX; lastY = downY; dragging = false
                animate().scaleX(.92f).scaleY(.92f).setDuration(90).start()
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && hypot(e.rawX - downX, e.rawY - downY) > slop) { dragging = true; events.dragStart() }
                if (dragging) events.drag(e.rawX - lastX, e.rawY - lastY)
                lastX = e.rawX; lastY = e.rawY
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                animate().scaleX(1f).scaleY(1f).setDuration(140).start()
                // A quick flick can end without a last move event.
                if (dragging && e.actionMasked == MotionEvent.ACTION_UP) events.drag(e.rawX - lastX, e.rawY - lastY)
                if (dragging) events.drop() else if (e.actionMasked == MotionEvent.ACTION_UP) performClick()
            }
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()
}
