package com.em87.weirdclock

import android.annotation.SuppressLint
import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration

/**
 * The clock's card, which on a phone on its side is a stage — see
 * [Stage] — and takes the sideways swipes the pager would otherwise have.
 *
 * As the pager takes them: a finger that has gone further sideways than
 * the paging slop, and more sideways than up or down, is the stage's from
 * then on, whatever it began on — unless what it began on has asked for it
 * first, as the month's title and the dial's hands do, by the same
 * request they make of the pager. Up and down are left alone: the alarms
 * scroll that way. With no [listener] it is a plain frame.
 */
class StageLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : HalvesLayout(context, attrs) {

    /** What the stage is told: a swipe begun, how far it has gone, and let go. */
    interface Listener {
        fun onStageStart()
        fun onStageMove(dx: Float)
        fun onStageRelease(dx: Float, speed: Float)
        fun onStageTap()
    }

    var listener: Listener? = null
        set(value) {
            field = value
            dragging = false
        }

    /**
     * Told when it comes to be another size — the bars going out of the
     * screen, or coming back — so that what stands on it can be put where
     * that width has it, in the same layout.
     */
    var resized: (() -> Unit)? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        resized?.invoke()
    }

    private val slop = ViewConfiguration.get(context).scaledPagingTouchSlop
    private var downX = 0f
    private var downY = 0f

    /**
     * Where the swipe is measured from once it is the stage's: where the
     * finger went down, and the slop it had to go before it was — so that
     * the stage moves on from where it stood as the finger goes on, rather
     * than jumping the slop the moment it is taken up.
     */
    private var originX = 0f
    private var dragging = false
    private var tracker: VelocityTracker? = null

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (listener == null) return false
        follow(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> if (!dragging && sideways(event)) {
                takeUp(event)
                listener?.onStageStart()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                forget()
            }
        }
        return dragging
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val stage = listener ?: return super.onTouchEvent(event)
        follow(event)
        when (event.actionMasked) {
            // Down on nothing — beside the dial, or under the alarms' empty
            // half — is the stage's to watch: a swipe from there is as good
            // as one from anywhere, and a tap there brings the buttons back.
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && sideways(event)) {
                    takeUp(event)
                    stage.onStageStart()
                }
                if (dragging) stage.onStageMove(event.x - originX)
            }
            MotionEvent.ACTION_UP -> {
                if (dragging) {
                    val speed = tracker?.let {
                        it.computeCurrentVelocity(1000)
                        it.xVelocity
                    } ?: 0f
                    stage.onStageRelease(event.x - originX, speed)
                } else {
                    stage.onStageTap()
                }
                dragging = false
                forget()
            }
            MotionEvent.ACTION_CANCEL -> {
                if (dragging) stage.onStageRelease(event.x - originX, 0f)
                dragging = false
                forget()
            }
        }
        return true
    }

    /** The swipe the stage's from here: measured from past the slop, the way the finger went. */
    private fun takeUp(event: MotionEvent) {
        dragging = true
        originX = downX + if (event.x < downX) -slop.toFloat() else slop.toFloat()
    }

    private fun sideways(event: MotionEvent): Boolean {
        val dx = Math.abs(event.x - downX)
        val dy = Math.abs(event.y - downY)
        return dx > slop && dx > dy * 1.5f
    }

    private fun follow(event: MotionEvent) {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) forget()
        val t = tracker ?: VelocityTracker.obtain().also { tracker = it }
        t.addMovement(event)
    }

    private fun forget() {
        tracker?.recycle()
        tracker = null
    }

    /** For the tests: whether a swipe is the stage's now. */
    internal fun draggingForTest(): Boolean = dragging
}
