package com.em87.weirdclock

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.widget.FrameLayout

/**
 * The help's dial with other cities' clocks floating over it, as they do over
 * the clock's own: the same bubbles, of two cities that are nobody's.
 *
 * They are there only while they are being told of — see [come] — and nothing
 * steps them when they are not.
 */
@SuppressLint("ViewConstructor")
internal class HelpCities(context: Context, prefs: SharedPreferences, val dial: ClockView) : FrameLayout(context) {

    private val air = FrameLayout(context)
    private var going = false

    private val bubbles = WorldBubbles(
        host = context,
        prefs = prefs,
        chimePlayer = null,
        mainDial = { dial },
        dialIsObstacle = { true },
        // A phone that stands up in the hand: let go of, they rise.
        gravityX = { 0f },
        gravityY = { 1f },
        wake = ::wake,
        cities = { listOf("America/New_York", "Asia/Tokyo") }
    )

    private val step = object : Runnable {
        override fun run() {
            going = false
            if (!shown) return
            bubbles.step()
            wake()
        }
    }

    private val shown: Boolean get() = air.visibility == VISIBLE

    init {
        addView(dial)
        addView(air)
        air.visibility = INVISIBLE
        bubbles.layer = air
    }

    /** The clock drawn in to make them room — one of them can go by over it — and each in its place. */
    fun come() {
        val size = resources.displayMetrics.density * CITY_DP
        dial.dialScale = 1f
        dial.dialScale = ((height / 2f - size) / dial.currentDialRadius()).coerceIn(0.3f, 0.6f)
        bubbles.rebuild()
        bubbles.applyStyle(dial)
        bubbles.reassembleAll()
        bubbles.heal()
        bubbles.dock()
        air.visibility = VISIBLE
    }

    fun go() {
        air.visibility = INVISIBLE
    }

    private fun wake() {
        if (going || !shown || !isAttachedToWindow || !bubbles.needsFrames()) return
        going = true
        postDelayed(step, FRAME_MS)
    }

    /** Where the [i]th of them is: the middle of it. */
    fun spotOf(i: Int): Spot = air.getChildAt(i).let { Spot(it.x + it.width / 2f, it.y + it.height / 2f) }

    /** For the tests: whether they are to be seen, and how fast each is going. */
    internal fun shownForTest(): Boolean = shown
    internal fun speedsForTest(): List<Float> = bubbles.velocitiesForTest().map { Math.hypot(it[0].toDouble(), it[1].toDouble()).toFloat() }

    private companion object {
        /** What the bubbles' step is reckoned for — see [WorldBubbles.step]. */
        const val FRAME_MS = 16L

        /** One of them and the air round it. */
        const val CITY_DP = 108f + 8f + 4f
    }
}
