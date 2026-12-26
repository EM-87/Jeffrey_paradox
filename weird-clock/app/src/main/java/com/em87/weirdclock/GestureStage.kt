package com.em87.weirdclock

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.util.AttributeSet
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.view.children
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * A clock with a drawn finger on it: the help shows a gesture by making it.
 *
 * What stands here is the thing itself, the same view the clock's own screen
 * is made of, and the finger's touches are given to it as a hand's would be.
 * So nothing here says what a gesture does: the clock does it. A gesture that
 * was changed and not told of would be seen to do something else, and a test
 * asks of every one that it does what the words under it say.
 *
 * "Lo ideal sería evitar usar lenguaje", he said of the volume keys' sign, and
 * it goes for all of them: a ring where the finger is, that closes on the
 * glass as it comes down and leaves where it has been behind it.
 *
 * And it is there to be tried. A hand that comes down on it has it: the finger
 * goes, and the clock answers the hand, and what was being shown is shown again
 * a while after the hand has gone.
 */
internal class GestureStage @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    FrameLayout(context, attrs) {

    private val over = Fingers(context)

    /** The clock on it. */
    var thing: View? = null
        private set

    private var script: (() -> GestureScript)? = null
    private var putBack: (() -> Unit)? = null

    private var playing: GestureScript? = null
    private var beganAt = 0L
    private var next = 0
    private var acted = 0
    private var stroke: GestureScript.Stroke? = null
    private var way: ((Float) -> List<Spot>)? = null
    private var downAt = 0L

    /** Whether a hand is on it, or has been a moment ago. */
    private var taken = false

    private val again = Runnable {
        taken = false
        begin()
    }

    init {
        addView(over, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    /** Puts [view] on it, and takes off what there was. */
    fun put(view: View) {
        stop()
        thing?.let { removeView(it) }
        thing = view
        addView(view, 0, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    /** Shows [how], over and over, each time from [from] — how the clock was before it. */
    fun play(from: () -> Unit, how: () -> GestureScript) {
        stop()
        putBack = from
        script = how
        taken = false
        if (width > 0) begin() else post { if (script === how && playing == null) begin() }
    }

    /** Nothing more, and no finger left on the glass. */
    fun stop() {
        removeCallbacks(again)
        removeCallbacks(frame)
        lift(cancelled = true)
        playing = null
        over.clear()
    }

    private fun begin() {
        val make = script ?: return
        if (!isAttachedToWindow) return
        // A finger that is only drawn is not felt.
        felt(thing, false)
        putBack?.invoke()
        playing = make()
        beganAt = SystemClock.uptimeMillis()
        next = 0
        acted = 0
        removeCallbacks(frame)
        postOnAnimation(frame)
    }

    /** Whether what answers a finger on [who], or on anything in it, answers it in the hand as well. */
    private fun felt(who: View?, so: Boolean) {
        who?.isHapticFeedbackEnabled = so
        (who as? ViewGroup)?.children?.forEach { felt(it, so) }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (script != null && playing == null && !taken) begin()
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    /** Nobody is looking: no finger goes on by itself behind another screen. */
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) stop() else if (script != null && playing == null && !taken) begin()
    }

    private val frame = object : Runnable {
        override fun run() {
            val on = playing ?: return
            val now = SystemClock.uptimeMillis()
            val at = now - beganAt
            follow(on, at, now)
            if (at < on.lastsMs) {
                postOnAnimation(this)
            } else {
                playing = null
                over.clear()
                begin()
            }
        }
    }

    /** All that is done by [at] into it: whatever began and ended between two frames is done whole. */
    private fun follow(on: GestureScript, at: Long, now: Long) {
        while (acted < on.acts.size && on.acts[acted].fromMs <= at) {
            val act = on.acts[acted]
            over.sign = act.sign
            over.signAt = if (at < act.untilMs) act.fromMs + beganAt else over.signAt
            act.step(((at - act.fromMs).toFloat() / act.lastsMs.coerceAtLeast(1L)).coerceIn(0f, 1f))
            if (at < act.untilMs) break
            over.sign = GestureScript.Sign.NONE
            acted++
        }
        while (next < on.strokes.size) {
            val coming = on.strokes[next]
            if (at < coming.fromMs) {
                // On its way down: over the place, and not on it yet.
                val near = 1f - (coming.fromMs - at) / COMES_MS
                if (near > 0f) over.near(aimed(coming)(0f), near)
                break
            }
            if (stroke == null) {
                stroke = coming
                way = coming.aim()
                comeDown(way!!(0f), now)
            }
            val t = ((at - coming.fromMs).toFloat() / coming.lastsMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
            goTo(way!!(t), now)
            if (at < coming.untilMs) break
            lift(cancelled = false)
            next++
        }
        over.invalidate()
    }

    /** Where the finger on its way is going to come down, asked once and kept till it has. */
    private var aimedFor: GestureScript.Stroke? = null
    private var aimedAt: ((Float) -> List<Spot>)? = null

    private fun aimed(coming: GestureScript.Stroke): (Float) -> List<Spot> {
        if (aimedFor !== coming) {
            aimedFor = coming
            aimedAt = coming.aim()
        }
        return aimedAt!!
    }

    // ------------------------------------------------- the touches themselves

    private var at: List<Spot> = emptyList()

    private fun comeDown(spots: List<Spot>, now: Long) {
        downAt = now
        at = spots
        send(MotionEvent.ACTION_DOWN, spots.take(1), now)
        if (spots.size > 1) send(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), spots, now)
        over.down(spots)
    }

    private fun goTo(spots: List<Spot>, now: Long) {
        if (spots.indices.all { hypot(spots[it].x - at[it].x, spots[it].y - at[it].y) < 0.5f }) return
        at = spots
        send(MotionEvent.ACTION_MOVE, spots, now)
        over.move(spots)
    }

    private fun lift(cancelled: Boolean) {
        if (stroke == null) return
        val now = SystemClock.uptimeMillis()
        stroke = null
        way = null
        if (cancelled) {
            send(MotionEvent.ACTION_CANCEL, at, now)
        } else {
            if (at.size > 1) send(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), at, now)
            send(MotionEvent.ACTION_UP, at.take(1), now)
        }
        over.up()
    }

    private fun send(action: Int, spots: List<Spot>, now: Long) {
        val who = thing ?: return
        val properties = Array(spots.size) { i ->
            MotionEvent.PointerProperties().apply {
                id = i
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        }
        val places = Array(spots.size) { i ->
            MotionEvent.PointerCoords().apply {
                x = spots[i].x - who.left
                y = spots[i].y - who.top
                pressure = 1f
                size = 1f
            }
        }
        val event = MotionEvent.obtain(
            downAt, now, action, spots.size, properties, places, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
        )
        who.dispatchTouchEvent(event)
        event.recycle()
    }

    // ---------------------------------------------------------- and a hand's

    /** A hand on it has it, from the moment it comes down and for a while after it has gone. */
    @SuppressLint("ClickableViewAccessibility")
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (script == null) return super.dispatchTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            stop()
            taken = true
            felt(thing, true)
        }
        parent?.requestDisallowInterceptTouchEvent(true)
        super.dispatchTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            removeCallbacks(again)
            postDelayed(again, AGAIN_MS)
        }
        return true
    }

    /** For the tests: whether a finger is being drawn on the glass, and whether something is being shown. */
    internal fun fingerDownForTest(): Boolean = stroke != null
    internal fun playingForTest(): GestureScript? = playing

    /**
     * The fingers, over the clock and never in the way of it: a ring round
     * where each is about to come down, that closes to a dot on the glass; the
     * way each has gone; and, for what is done to the phone and not to its
     * glass, a phone in the corner doing it.
     */
    private class Fingers(context: Context) : View(context) {

        private val density = resources.displayMetrics.density
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val disc = Paint(Paint.ANTI_ALIAS_FLAG)
        private val trail = Path()

        /** Where they are, how nearly down, and when they left. */
        private var spots: List<Spot> = emptyList()
        private var pressed = 0f
        private var leftAt = -1L

        /** The ways they have gone in this touch. */
        private val gone = ArrayList<ArrayList<Spot>>()

        var sign = GestureScript.Sign.NONE
        var signAt = 0L

        init {
            isClickable = false
            isFocusable = false
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        fun near(at: List<Spot>, how: Float) {
            spots = at
            pressed = how.coerceIn(0f, 1f) * 0.6f
            leftAt = -1L
            gone.clear()
        }

        fun down(at: List<Spot>) {
            spots = at
            pressed = 1f
            leftAt = -1L
            gone.clear()
            at.forEach { gone.add(arrayListOf(it)) }
        }

        fun move(at: List<Spot>) {
            spots = at
            for (i in at.indices) if (i < gone.size) gone[i].add(at[i])
        }

        fun up() {
            leftAt = SystemClock.uptimeMillis()
        }

        fun clear() {
            spots = emptyList()
            gone.clear()
            leftAt = -1L
            sign = GestureScript.Sign.NONE
            invalidate()
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean = false

        override fun onDraw(canvas: Canvas) {
            if (sign != GestureScript.Sign.NONE) drawPhone(canvas)
            if (spots.isEmpty()) return
            val fade = if (leftAt < 0) 1f else 1f - (SystemClock.uptimeMillis() - leftAt) / GOES_MS
            if (fade <= 0f) return
            val r = FINGER_DP * density
            // The way it went, fainter the longer ago.
            ring.strokeWidth = r * 0.36f
            for (line in gone) {
                if (line.size < 2) continue
                trail.rewind()
                trail.moveTo(line[0].x, line[0].y)
                for (k in 1 until line.size) trail.lineTo(line[k].x, line[k].y)
                ring.color = WARM
                ring.alpha = (105 * fade).toInt()
                canvas.drawPath(trail, ring)
            }
            for (spot in spots) {
                val down = if (leftAt < 0) pressed else pressed * fade
                val wide = r * (1.75f - 0.75f * down)
                disc.color = WARM
                disc.alpha = (120 * down * fade).toInt()
                canvas.drawCircle(spot.x, spot.y, wide, disc)
                // Of no clock's colour, and dark round it: it is seen on a white dial, on the night and on brass.
                ring.strokeWidth = 4.5f * density
                ring.color = 0xFF000000.toInt()
                ring.alpha = (90 * fade * min(1f, down * 1.6f)).toInt()
                canvas.drawCircle(spot.x, spot.y, wide, ring)
                ring.strokeWidth = 2.4f * density
                ring.color = WARM
                ring.alpha = (255 * fade * min(1f, down * 1.6f)).toInt()
                canvas.drawCircle(spot.x, spot.y, wide, ring)
            }
        }

        /** The phone in the corner: knocked to and fro, turned, or one of its keys pressed. */
        private fun drawPhone(canvas: Canvas) {
            val t = (SystemClock.uptimeMillis() - signAt) / 1000f
            val h = 46f * density
            val w = h * 0.5f
            val cx = width - 34f * density
            val cy = height - 42f * density
            canvas.save()
            when (sign) {
                GestureScript.Sign.KNOCK -> canvas.translate(sin(t * 34f) * 4f * density, 0f)
                GestureScript.Sign.TURNED -> canvas.rotate(sin(t * 2.4f) * 24f, cx, cy)
                else -> Unit
            }
            val body = RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
            disc.color = 0xFF000000.toInt()
            disc.alpha = 150
            canvas.drawRoundRect(body, 6f * density, 6f * density, disc)
            ring.color = WARM
            ring.alpha = 255
            ring.strokeWidth = 2f * density
            canvas.drawRoundRect(body, 6f * density, 6f * density, ring)
            canvas.restore()
            if (sign == GestureScript.Sign.KEY_UP || sign == GestureScript.Sign.KEY_DOWN) {
                // The rocker on its right-hand edge, where most phones have it, and the half of it that is pressed.
                ring.strokeWidth = 4f * density
                for ((which, at) in arrayOf(GestureScript.Sign.KEY_UP to -0.26f, GestureScript.Sign.KEY_DOWN to -0.02f)) {
                    val on = which == sign
                    val x = cx + w / 2f + (if (on) 2.5f else 5f) * density
                    ring.alpha = if (on) 255 else 110
                    canvas.drawLine(x, cy + at * h - 3.4f * density, x, cy + at * h + 3.4f * density, ring)
                }
            }
            if (sign == GestureScript.Sign.KNOCK) {
                // And the air it shakes, either side.
                for (side in floatArrayOf(-1f, 1f)) for (k in 0..1) {
                    val x = cx + side * (w / 2f + (9f + 6f * k) * density)
                    val half = h * (0.20f - 0.05f * k)
                    ring.alpha = if (k == 0) 200 else 120
                    canvas.drawLine(x, cy - half, x, cy + half, ring)
                }
            }
        }

        private companion object {
            const val WARM = 0xFFFF7A1A.toInt()
        }
    }

    private companion object {
        /** How long a finger is seen coming, and going. */
        const val COMES_MS = 320f
        const val GOES_MS = 260f

        /** The finger's width on the glass, from its middle. */
        const val FINGER_DP = 15f

        /** How long after a hand has gone it is shown again. */
        const val AGAIN_MS = 6000L
    }
}
