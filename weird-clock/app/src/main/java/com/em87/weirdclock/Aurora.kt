package com.em87.weirdclock

/**
 * Which aurora the globe wears at an instant: the one the satellite
 * photographed, the one worked out from the magnetic index, or some of
 * each.
 *
 * The photograph's wherever there is one to be read — see
 * [NightLights.believed] — because it is what was there, with its arcs and
 * its folds. But it is a photograph of last night, and of no other: until
 * version 40.29 the last night the phone had was worn on every date the
 * world was turned to, a year back and a year ahead. So:
 *
 *  - on a night there is no photograph of, the one worked out by that
 *    night's index: any of the last year;
 *  - at now itself, when there is a storm that there was not last night,
 *    the storm;
 *  - and ahead of now what there is at now, going as the clouds go — see
 *    [WeatherAhead] — and nothing that is not there now. There is a
 *    forecast for three days, and until version 40.37 the globe wore it:
 *    a world turned to the morning after grew a ring of light round its
 *    pole that it had not had, "si tiro al futuro con el globo aparecen
 *    auroras", and nothing on it said that somebody had foretold it.
 */
object Aurora {

    /** How much of the photograph's there is, where it can be read; the index the other is worked out by and how much of it there is, where it is worn; and how much is [left] of both. */
    class Worn(val photographed: Float, val kp: Double, val worked: Float, val left: Float) {

        /** How much there is of the one worked out where the photograph is to be believed by this much, before any of it has gone. */
        fun workedWhere(believed: Float): Float = worked * (1f - photographed * believed)
    }

    /**
     * What there is of each at [atMs], which is [aheadMs] ahead of now, or
     * behind it: with that night's [photograph], by the day it is filed
     * under, if there is one, and [activity] as far as it is known.
     */
    fun worn(photograph: String?, activity: KpSeries?, atMs: Long, aheadMs: Long): Worn {
        val whose = atMs - maxOf(aheadMs, 0L)
        val kp = activity?.at(whose)
        val taken = photograph?.let { NightLights.dayMs(it) }?.let { minOf(it + DailyImageStore.DAY_MS, atMs - aheadMs) }
        val then = if (taken == null) null else activity?.mean(taken - DailyImageStore.DAY_MS, taken)
        val storm = if (kp == null || then == null) 0f else smooth((kp - then - STORM_FROM) / STORM_OVER)
        return Worn(
            photographed = if (taken == null) 0f else 1f - storm,
            kp = kp ?: 0.0,
            worked = if (kp == null) 0f else smooth((activity.untilMs - whose).toDouble() / GOING_MS),
            left = WeatherAhead.left(aheadMs)
        )
    }

    private fun smooth(x: Double): Float {
        val t = x.coerceIn(0.0, 1.0)
        return (t * t * (3.0 - 2.0 * t)).toFloat()
    }

    /**
     * How much more active than on the day of the photograph it has to be
     * for the photograph to go: it begins to at a unit and a half, and at
     * two and a half it has gone. By the paper the oval has moved two
     * degrees by then, and by the photographs it is forty greys brighter.
     */
    const val STORM_FROM = 1.5
    const val STORM_OVER = 1.0

    /** How long before the end of what is known the one worked out begins to go. */
    const val GOING_MS = 6L * 60L * 60L * 1000L

    /**
     * How the one worked out is painted: the photograph's own curve above a
     * floor of its own, and this much of it.
     *
     * So that for the same activity the two are as much to be seen. The
     * photographs' is in arcs with the dark between them and this is
     * spread, so it is not the average of the light that has to be the same
     * but how much it stands out: its root mean square, over the same
     * places, sixty-three times over the nights of 2026. The photographs'
     * came to 15, 34, 40, 53, 59 and 85 of 255 for an index of nought to
     * one, one to two and so on, the last of five and more; and this to 15,
     * 31, 41, 55, 63 and 77.
     */
    const val FLOOR = 10
    const val SHARE = 0.88f

    /** Eight to the grey, which is as near as makes no difference to what is seen, up to the most there can be of it. */
    private const val FINE = 8
    private val PAINTED = FloatArray((AuroraOval.top(9.0) * FINE).toInt() + 2) { SHARE * NightLights.residue(it.toFloat() / FINE, FLOOR) }

    /** How solid the one worked out is painted, out of 255, where the satellite would have read this many [greys] of it — see [AuroraOval.Field]. Off a table, since every point of every frame of a turn asks. */
    fun painted(greys: Float): Float = PAINTED[Math.round(greys * FINE)]
}
