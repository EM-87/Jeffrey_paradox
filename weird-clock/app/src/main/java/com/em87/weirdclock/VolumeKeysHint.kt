package com.em87.weirdclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

/**
 * The phone's volume keys, drawn against the edge of the glass where the
 * phone's own are, pressed in turn — and beside each the sign for what it
 * does to the watch on the screen.
 *
 * "En todos los cronómetros deberíamos mostrar algún tipo de señalización,
 * al menos durante los primeros usos, dando a entender que los botones de
 * volumen también accionan el cronómetro, lo ideal sería evitar usar
 * lenguaje." The keys have worked the watches for a long time and nothing
 * said so. This says it with no words: a rocker of two keys half off the
 * right-hand edge, a quarter to two fifths of the way down, which is where
 * the phone's own are on most phones; the upper key pressed in and beside
 * it the start-and-stop sign, then the lower one and beside it the lap's
 * flag or the reset's turning arrow, whichever that key does just then.
 * Three times over, and gone. The words are for whoever cannot see it —
 * see [getContentDescription].
 *
 * Never in the way: it takes no touch, and the watch under it is worked
 * as if it were not there.
 */
class VolumeKeysHint(context: Context) : View(context) {

    /** The ink it is drawn in: the face's own. */
    var ink: Int = Color.WHITE
        set(value) {
            field = value
            invalidate()
        }

    /** Whether the lower key takes a lap just now, rather than putting the watch back to nought. */
    var downLaps = false
        set(value) {
            field = value
            invalidate()
        }

    private var shownAt = -1L

    private val leave = Runnable { hide() }

    init {
        isClickable = false
        isFocusable = false
        visibility = GONE
        contentDescription = context.getString(R.string.volume_keys_hint)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    /** Says it, from the beginning, for [SHOWN_MS]. */
    fun show() {
        shownAt = SystemClock.uptimeMillis()
        visibility = VISIBLE
        removeCallbacks(leave)
        postDelayed(leave, SHOWN_MS)
        invalidate()
    }

    /** Stops saying it. */
    fun hide() {
        shownAt = -1L
        removeCallbacks(leave)
        visibility = GONE
    }

    /** For the tests: whether it is being said. */
    internal fun showingForTest(): Boolean = shownAt >= 0 && visibility == VISIBLE

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean = false

    private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val key = RectF()
    private val sign = Path()

    override fun onDraw(canvas: Canvas) {
        if (shownAt < 0) return
        val t = SystemClock.uptimeMillis() - shownAt
        if (t >= SHOWN_MS) return
        // In and out softly: a quarter of a second to arrive, half a
        // second to go.
        val there = min(1f, t / FADE_IN_MS.toFloat()) * min(1f, (SHOWN_MS - t) / FADE_OUT_MS.toFloat())
        val w = width.toFloat()
        val h = height.toFloat()
        val unit = min(w, h)
        val top = h * TOP
        val bottom = h * BOTTOM
        val middle = (top + bottom) / 2f
        val thick = unit * 0.045f
        // Which key is down, and how far: each half of a cycle presses one,
        // in and out on a sine, so the press has no corners.
        val phase = (t % CYCLE_MS) / CYCLE_MS.toFloat()
        val upper = phase < 0.5f
        val press = Math.sin(Math.PI * ((phase % 0.5f) / 0.5f)).toFloat()
        val inBy = thick * 0.45f * press
        edge.strokeWidth = unit * 0.006f
        body.color = ink
        edge.color = ink
        for (k in 0..1) {
            val down = (k == 0) == upper
            val from = if (k == 0) top else middle + thick * 0.15f
            val to = if (k == 0) middle - thick * 0.15f else bottom
            val left = w - thick - (if (down) inBy else 0f)
            key.set(left, from, w + thick, to)
            body.alpha = (255 * there * if (down) 0.55f else 0.22f).toInt()
            canvas.drawRoundRect(key, thick * 0.5f, thick * 0.5f, body)
            edge.alpha = (255 * there * 0.85f).toInt()
            canvas.drawRoundRect(key, thick * 0.5f, thick * 0.5f, edge)
            // And what it does, beside it, lit while it is pressed.
            val cx = w - thick * 2.6f
            val cy = (from + to) / 2f
            val s = thick * 0.55f
            body.alpha = (255 * there * (0.35f + 0.65f * if (down) press else 0f)).toInt()
            edge.alpha = body.alpha
            if (k == 0) drawStartStop(canvas, cx, cy, s) else if (downLaps) drawFlag(canvas, cx, cy, s) else drawReset(canvas, cx, cy, s)
        }
        postInvalidateOnAnimation()
    }

    // ▶ and ❙❙ side by side: the sign for start and stop on every player.
    private fun drawStartStop(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        sign.reset()
        sign.moveTo(cx - s * 1.3f, cy - s * 0.8f)
        sign.lineTo(cx - s * 0.1f, cy)
        sign.lineTo(cx - s * 1.3f, cy + s * 0.8f)
        sign.close()
        canvas.drawPath(sign, body)
        canvas.drawRect(cx + s * 0.25f, cy - s * 0.8f, cx + s * 0.6f, cy + s * 0.8f, body)
        canvas.drawRect(cx + s * 0.85f, cy - s * 0.8f, cx + s * 1.2f, cy + s * 0.8f, body)
    }

    // A flag on a pole: the lap, as a race marks one.
    private fun drawFlag(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        canvas.drawLine(cx - s * 0.7f, cy - s, cx - s * 0.7f, cy + s, edge)
        sign.reset()
        sign.moveTo(cx - s * 0.7f, cy - s)
        sign.lineTo(cx + s * 0.9f, cy - s * 0.55f)
        sign.lineTo(cx - s * 0.7f, cy - s * 0.1f)
        sign.close()
        canvas.drawPath(sign, body)
    }

    // A turning arrow, most of a circle and a head: back to nought.
    private fun drawReset(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        key.set(cx - s, cy - s, cx + s, cy + s)
        canvas.drawArc(key, -60f, 300f, false, edge)
        val a = Math.toRadians(-60.0)
        val hx = cx + (Math.cos(a) * s).toFloat()
        val hy = cy + (Math.sin(a) * s).toFloat()
        sign.reset()
        sign.moveTo(hx + s * 0.45f, hy - s * 0.05f)
        sign.lineTo(hx - s * 0.15f, hy - s * 0.45f)
        sign.lineTo(hx - s * 0.05f, hy + s * 0.25f)
        sign.close()
        canvas.drawPath(sign, body)
    }

    companion object {
        /** How many times a watch is arrived at before the keys stop being shown. */
        const val TIMES = 3

        /** How long it is said for each time: three presses of each key. */
        const val SHOWN_MS = 4200L

        /** One press of each key. */
        const val CYCLE_MS = 1400L

        const val FADE_IN_MS = 250L
        const val FADE_OUT_MS = 500L

        /**
         * Where the keys are drawn, as shares of the height: on the right
         * edge, a quarter to two fifths of the way down, which is where
         * the volume keys of most phones are. A phone cannot say where its
         * own are, and the drawing is near enough to be read as them.
         */
        const val TOP = 0.24f
        const val BOTTOM = 0.40f
    }
}
