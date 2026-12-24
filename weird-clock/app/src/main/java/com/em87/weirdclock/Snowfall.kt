package com.em87.weirdclock

import android.graphics.Canvas
import android.graphics.ColorFilter

/**
 * The snow of the last day of a year as a clock has it: when it comes and
 * when it goes, how hard it is falling, how much of it lies by that hour,
 * and whether there is anything of it to be drawn again. What it does is
 * [SnowGlobe]'s affair, and what it looks like [SnowArt]'s.
 *
 * As much of it lies as the day has gone by. It falls for a minute and a
 * half for whoever opens the clock, touches it or gives it a shake; a
 * little at the beginning of every minute; and all of the time from ten to
 * twelve, about. In between it lies there, and asks for nothing.
 *
 * All of it goes by [NewYear.air], and it is moved on when it is drawn:
 * snow on a clock nobody is looking at stays where it was.
 */
class Snowfall(private val deepest: Double) {

    /** What there is in the case, from when there is any until it has gone. */
    var globe: SnowGlobe? = null
        private set

    /** How much of it is to be seen, as it comes and goes. */
    var seen = 0f
        private set

    private val art = SnowArt()
    private var drawnAt = 0L
    private var wokenAt = 0L
    private var stirredAt = 0L
    private var case: Any? = null

    /** Somebody has touched the clock: it snows for them. */
    fun wake(now: Long) {
        wokenAt = now
    }

    /** The clock has been given a jolt of so many m/s²: whether it was enough for snow, that is less than it takes for the hands. */
    fun jolted(jolt: Float, now: Long): Boolean {
        val snow = globe ?: return false
        if (jolt < STIRS || now - stirredAt < STIRS_EVERY_MS) return false
        stirredAt = now
        wokenAt = now
        snow.stir(((jolt - STIRS) / (STIRS_ALL - STIRS)).toDouble().coerceIn(LEAST_STIR, 1.0))
        return true
    }

    /** Whether there is something to be drawn at the next frame, on a clock that shows [since] the year began and is being looked at. */
    fun moving(since: Long?, now: Long): Boolean {
        val snow = globe ?: return false
        if (now - drawnAt > LOOKED_AT_MS) return false
        if (!there(since)) return true
        return seen < 1f || snow.moving || falling(since!!, now) || paperDue(snow, since)
    }

    /**
     * It is moved on to [now] and drawn, about ([cx], [cy]), in a case that
     * is [unit] from its middle to the nearest of its wall. [shape] says
     * which case it is, and [walls] what it is like, asked when it is
     * another. False when there is none, and none coming.
     */
    fun draw(
        canvas: Canvas, cx: Float, cy: Float, unit: Float, since: Long?, now: Long,
        shape: Any, walls: () -> DoubleArray, tiltX: Float, tiltY: Float,
        pale: Boolean, dimmed: Boolean, through: ColorFilter? = null
    ): Boolean {
        val there = there(since)
        val first = globe == null
        val snow = globe ?: if (!there) return false else SnowGlobe().also {
            globe = it
            it.deepest = deepest
            seen = 0f
            drawnAt = now
            wokenAt = now
            case = null
        }
        val gone = ((now - drawnAt) / 1000f).coerceIn(0f, 1f)
        drawnAt = now
        if (there) snow.level = NewYear.lying(since!!)
        snow.lean(tiltX.toDouble(), tiltY.toDouble())
        if (case != shape) {
            case = shape
            snow.shape(walls())
            if (first) {
                snow.settle()
                if (falling(since!!, now)) snow.snowing()
            }
        }
        seen = (seen + (if (there) gone else -gone) / COMES_S).coerceIn(0f, 1f)
        if (!there && seen <= 0f) {
            globe = null
            return false
        }
        snow.falling = if (there && falling(since!!, now)) 1.0 else 0.0
        if (there && paperDue(snow, since!!)) snow.burst(PAPERS)
        snow.go(gone.toDouble())
        art.through = through
        art.draw(canvas, snow, cx, cy, unit, seen, pale, dimmed)
        return true
    }

    private fun falling(since: Long, now: Long): Boolean =
        NewYear.air(since) == NewYear.Air.SNOW && (now - wokenAt < FALLS_FOR_MS || NewYear.snows(since))

    /** Thrown once, at the last stroke or when the clock is opened after it: it lies there until it is all over, and is taken up by a shake. */
    private fun paperDue(snow: SnowGlobe, since: Long): Boolean =
        NewYear.air(since) == NewYear.Air.CONFETTI && snow.papers() == 0

    companion object {
        /** Whether there is anything of this at all, [since] the year began. */
        fun there(since: Long?): Boolean = since != null && NewYear.air(since) != NewYear.Air.CLEAR

        /** What is jolt enough for snow, in m/s²: less is a phone taken up from a table. And what takes all of it up, that takes the hands off as well. */
        private const val STIRS = 5f
        private const val STIRS_ALL = 25f
        private const val STIRS_EVERY_MS = 300L
        private const val LEAST_STIR = 0.12

        /** How long it goes on falling for whoever opens the clock, or touches it. */
        private const val FALLS_FOR_MS = 90_000L

        /** How long all of it takes to come or to go, in seconds; and how long after it was last drawn somebody is still looking. */
        private const val COMES_S = 1.2f
        private const val LOOKED_AT_MS = 1_500L

        /** How many bits of paper are thrown. */
        private const val PAPERS = 130
    }
}
