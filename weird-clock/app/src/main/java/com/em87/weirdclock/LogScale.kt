package com.em87.weirdclock

import kotlin.math.abs
import kotlin.math.log10

/**
 * A length of time on a logarithmic scale: where along a bar a second is,
 * and a minute, and an hour.
 *
 * For the chronographs of the face that is a turning world, which are
 * charts and not instruments — see [ClockView.flatChrono]. A bar that
 * fills in proportion to the time gone has to be told how long it is
 * for, and a stopwatch has not been: whatever length is chosen, it is
 * either full after a minute or has not visibly moved in one. On a
 * logarithmic scale every tenfold is the same distance, so the first ten
 * seconds are as much bar as the first ten hours less the first one, and
 * a lap of forty seconds and one of forty minutes are both somewhere
 * that can be pointed at.
 *
 * And a countdown read on the same scale runs the other way along it:
 * slowly while there are hours left and faster as there are fewer, with
 * its last ten seconds taking a fifth of the bar.
 *
 * From a second to a day. Under a second there is nothing to show that
 * the rings round it are not showing better, and over a day the digits
 * are counting.
 */
object LogScale {

    /** The two ends of the scale. */
    const val FIRST_MS = 1_000L
    const val LAST_MS = 86_400_000L

    /**
     * How far along the scale [ms] is: nought at a second and under,
     * one at a day and over. A length is a length whichever way it is
     * being counted, so the sign is not looked at.
     */
    fun along(ms: Long): Float {
        val held = abs(ms).coerceIn(FIRST_MS, LAST_MS)
        return (log10(held.toDouble() / FIRST_MS) / DECADES).toFloat()
    }

    /** And the length that is [share] of the way along it: the other way round. */
    fun at(share: Float): Long =
        Math.round(FIRST_MS * Math.pow(10.0, share.coerceIn(0f, 1f) * DECADES))

    /**
     * The lengths that have names, and are written under the bar.
     *
     * Ten of each unit and one of the next, because that is how lengths
     * of time are said: nobody has ever timed anything at a hundred
     * seconds. So the marks are not evenly spaced, and are not meant to
     * be — from ten seconds to a minute is a sixfold and from a minute
     * to ten is a tenfold.
     */
    val NAMED: List<Pair<Long, String>> = listOf(
        1_000L to "1s",
        10_000L to "10s",
        60_000L to "1m",
        600_000L to "10m",
        3_600_000L to "1h",
        36_000_000L to "10h"
    )

    /**
     * Every length a ruler would notch between them: each whole one up
     * to nine, and each ten up to fifty, of seconds and of minutes; and
     * of hours as far as the day goes.
     */
    val NOTCHES: LongArray = buildList {
        for (unit in longArrayOf(1_000L, 60_000L, 3_600_000L)) {
            for (n in 2..9) add(unit * n)
            for (n in 20..50 step 10) add(unit * n)
        }
    }.filter { it < LAST_MS }.sorted().toLongArray()

    private val DECADES = log10(LAST_MS.toDouble() / FIRST_MS)
}
