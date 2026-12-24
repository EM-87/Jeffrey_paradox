package com.em87.weirdclock

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone
import kotlin.math.abs

/**
 * The last night of the year, on the clock.
 *
 * "Si te apetece meterle nieve el día 31, o cualquier tontería que se te
 * ocurra, tienes vía libre." So: it snows on the clock all the
 * thirty-first. In the last twelve minutes the hours of the dial turn into
 * grapes, one a minute, the way they are counted out on a plate. The ball
 * comes down the hands, that are both on the twelve by then and make its
 * mast; the quarters go, that are not to be eaten to; and at each stroke
 * of the twelve there is a grape less. See [PuertaDelSol], which is whose
 * strokes they are.
 *
 * All of it goes by the time the clock is showing and by nothing else, so
 * hands wound to five to twelve on the thirty-first have their grapes, and
 * what is rehearsed is what there will be.
 */
object NewYear {

    /** When the hour of one turns into a grape; the others, a minute after one another, up to a minute to twelve. */
    const val FIRST_GRAPE_MS = -PuertaDelSol.STROKES * 60_000L

    /** How long a grape takes to come, and how long to be eaten. */
    const val COMES_MS = 700L
    const val EATEN_MS = 260L

    /** The ball is up on its mast from a minute before, and what it has come down to is clear again this long after the last stroke. */
    const val BALL_UP_MS = -60_000L
    private const val BALL_LEFT_MS = 4_000L

    /** Until when it is the new year, and said on the dial. */
    const val OVER_MS = 10 * 60_000L

    /** How long what is said takes to come, and to go. */
    const val SAID_MS = 500L

    /** What is said on the dial, and when. */
    enum class Words(internal val fromMs: Long, internal val toMs: Long) {
        /** That these are the quarters, and that it is not time yet. */
        QUARTERS(PuertaDelSol.HIGH_MS[0] - 200L, -400L),

        /** And that now it is: when the last one has been swallowed. */
        HAPPY(PuertaDelSol.LAST_STROKE_MS + 1_200L, OVER_MS)
    }

    /** What there is in the air. */
    enum class Air { CLEAR, SNOW, CONFETTI }

    /** The beginning of a year that is nearest to [ms], the one before or the one after. */
    fun midnightNear(ms: Long, zone: TimeZone = TimeZone.getDefault()): Long = GregorianCalendar(zone).run {
        timeInMillis = ms
        val year = get(Calendar.YEAR) + if (get(Calendar.MONTH) >= Calendar.JULY) 1 else 0
        clear()
        set(year, Calendar.JANUARY, 1)
        timeInMillis
    }

    /** The same for a clock that asks at every frame: worked out again when there is another nearer, or its midnight is another place's. */
    class Nearest {
        private var ms = 0L
        private var zone: TimeZone? = null

        fun to(shown: Long, zone: TimeZone): Long {
            if (this.zone != zone || !near(shown - ms)) {
                this.zone = zone
                ms = midnightNear(shown, zone)
            }
            return ms
        }
    }

    /** The year that begins at [midnightMs], or a little after. */
    fun yearOf(midnightMs: Long, zone: TimeZone = TimeZone.getDefault()): Int =
        GregorianCalendar(zone).run { timeInMillis = midnightMs; get(Calendar.YEAR) }

    /** Whether its bells are to be ringing, or about to: whoever opens the clock in the middle of them hears the rest. */
    fun rings(since: Long): Boolean = since > PuertaDelSol.STARTS_MS - READY_MS && since < PuertaDelSol.LAST_STROKE_MS

    /**
     * How far ahead a clock that shows [ms] is to go to have it rehearsed:
     * to a little before the ball of the next year there is to come, and by
     * whole seconds, so that nothing that ticks changes its step. And
     * whether, [since] it began, there is nothing more of it to rehearse.
     */
    fun ahead(ms: Long, zone: TimeZone = TimeZone.getDefault()): Long {
        var next = midnightNear(ms, zone)
        if (next <= ms) next = midnightNear(ms + HALF_A_YEAR_MS + 10 * DAY_MS, zone)
        return Math.floorDiv(next - REHEARSED_BEFORE_MS - ms, 1_000L) * 1_000L
    }

    fun rehearsed(since: Long): Boolean = since > PuertaDelSol.ENDS_MS + 1_000L || since < -REHEARSED_BEFORE_MS - 1_000L

    /** How much of the grape of the hour [k] there is, nought to one, [since] the new year began. */
    fun grape(k: Int, since: Long): Float {
        val came = since - (FIRST_GRAPE_MS + (k - 1) * 60_000L)
        val eaten = since - PuertaDelSol.strokeMs(k)
        return minOf(share(came, COMES_MS), 1f - share(eaten, EATEN_MS))
    }

    /** How much of the ball is to be seen; and how far down it is, nought on top of its mast and one at the foot of it. */
    fun ballSeen(since: Long): Float =
        minOf(share(since - BALL_UP_MS, COMES_MS), 1f - share(since - PuertaDelSol.LAST_STROKE_MS - BALL_LEFT_MS, COMES_MS))

    fun ballDown(since: Long): Float =
        share(since - PuertaDelSol.BALL_FROM_MS, PuertaDelSol.BALL_TO_MS - PuertaDelSol.BALL_FROM_MS)

    /** What is being said, and how much of it is to be seen. */
    fun words(since: Long): Words? = Words.entries.firstOrNull { since > it.fromMs && since < it.toMs }

    fun wordsSeen(since: Long): Float = words(since)?.let {
        minOf(share(since - it.fromMs, SAID_MS), share(it.toMs - since, SAID_MS))
    } ?: 0f

    /** What there is in the air, for the time it is: snow all the last day, and until the last grape; and then, for a while, what is thrown. */
    fun air(since: Long): Air = when {
        since < -DAY_MS || since >= OVER_MS -> Air.CLEAR
        since < PuertaDelSol.LAST_STROKE_MS + EATEN_MS -> Air.SNOW
        else -> Air.CONFETTI
    }

    /**
     * How much of the snow there is to be has come down by then, nought to
     * one: it is as deep as the last day of the year is long gone, and the
     * second hand touches it at midnight.
     */
    fun lying(since: Long): Double = ((since + DAY_MS).toDouble() / DAY_MS).coerceIn(0.0, 1.0)

    /**
     * Whether it is coming down with nobody having touched anything: a
     * little at the beginning of each minute, and all of the time from a
     * minute before the first grape.
     */
    fun snows(since: Long): Boolean = air(since) == Air.SNOW &&
        (since > FIRST_GRAPE_MS - 60_000L || Math.floorMod(since, 60_000L) < FLURRY_MS)

    /**
     * Whether anything on the dial is on the move, and is to be drawn at
     * every frame and not once a second: from just before the ball is let
     * go until it is all over, and as each thing comes and goes.
     */
    fun moving(since: Long): Boolean {
        if (since < FIRST_GRAPE_MS || since > OVER_MS) return false
        if (since in PuertaDelSol.BALL_FROM_MS - EARLY_MS..PuertaDelSol.LAST_STROKE_MS + BALL_LEFT_MS + COMES_MS) return true
        return (since < 0 && Math.floorMod(since, 60_000L) <= COMES_MS) || since > OVER_MS - SAID_MS - EARLY_MS
    }

    /** Whether [since] is within half a year of the midnight it is counted from: past that, there is another nearer. */
    fun near(since: Long): Boolean = abs(since) < HALF_A_YEAR_MS

    private fun share(ms: Long, of: Long): Float = (ms.toFloat() / of).coerceIn(0f, 1f)

    /** How long it snows for at the beginning of a minute. */
    private const val FLURRY_MS = 7_000L

    /** A dial that is drawn once a second is to be told before, and not when it begins. */
    private const val EARLY_MS = 1_100L

    /** And who rings it, a little before that: the bells are to be cast, and there is time to. */
    private const val READY_MS = 1_500L

    /** The hands take three seconds to go there, and there are to be a few more before anything happens. */
    private const val REHEARSED_BEFORE_MS = 34_000L
    private const val DAY_MS = 86_400_000L
    private const val HALF_A_YEAR_MS = 180 * DAY_MS
}
