package com.em87.weirdclock

/**
 * What is left of the sky over the world ahead of now.
 *
 * "Yendo al futuro también saltaban nubes… no hay nubes en el futuro."
 * Every picture the globe wears is of a day that has been. Turned ahead of
 * now it went on asking for one, and was given whatever the phone had: the
 * hour's cloud for three hours, then the day's photograph, and past a week
 * the oldest picture on the disc — a different sky each time, jumping on
 * and off the world under the finger.
 *
 * Ahead of now it wears the present's, and less and less of it, until six
 * hours ahead there is none and the world is the month's map by itself: a
 * quarter of a turn under the finger, in which it goes and does not jump,
 * and about as long as the weather is much like what it was. It was a day,
 * and half way round the world into tomorrow there was half of today's
 * cloud on it still.
 */
object WeatherAhead {

    /** How far ahead of now the last of the present's weather has gone. */
    const val GONE_MS = 6L * 60L * 60L * 1000L

    /** How much of the present's weather is left [aheadMs] ahead of now: all of it up to now, none from [GONE_MS] on, and no corner between. */
    fun left(aheadMs: Long): Float {
        val t = (aheadMs.toDouble() / GONE_MS).coerceIn(0.0, 1.0)
        return (1.0 - t * t * (3.0 - 2.0 * t)).toFloat()
    }

    /**
     * Whose weather a world showing [atMs] wears, now being [nowMs]: that
     * instant's own up to now, now's while any of it is left, and nobody's
     * — null — after.
     */
    fun whose(atMs: Long, nowMs: Long): Long? = when {
        atMs <= nowMs -> atMs
        atMs - nowMs < GONE_MS -> nowMs
        else -> null
    }
}
