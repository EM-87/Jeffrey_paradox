package com.em87.weirdclock

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.tan

/**
 * Which day of which month it was at Uruk, by the Moon that stood over it.
 *
 * The date in clay was ours in their numbers: the day, the month and the
 * year of a calendar Caesar made three thousand years later. What a scribe
 * of Uruk would have put is a month and a day of it, and this is where
 * those come from.
 *
 * **What is on the tablets.** That time was counted in days, months and
 * years, with a sign for each — see [ProtoCuneiform]. That for reckoning
 * barley a month was thirty days and a year twelve of them, which was for
 * reckoning with and not for dating: "never for dating", says L.
 * Brack-Bernsen (*The 360-Day Year in Mesopotamia*, 2007). And one tablet
 * that counts thirty-seven months, which is three years and one over, and
 * which H. Nissen has wondered might be the one put in.
 *
 * **What is supposed**, from what was written down in the same country
 * later, there being nobody to ask:
 *  - That the month was the Moon's, from the evening its first crescent is
 *    seen in the west, so of twenty-nine days or thirty. It is what most of
 *    those who read the tablets believe, and there is "no textual evidence
 *    for this conviction" (the same); there is from about 2600 BC. The
 *    thirty days of the accounts are a round number for something.
 *  - That the year began in spring, "on the day of the first new moon after
 *    the spring equinox", as it did in Babylon (R. Pruzsinszky,
 *    *Mesopotamian Chronology of the 2nd Millennium BC*, 2009).
 *  - And that a month was put in when it was wanted, some three years in
 *    eight, to keep the harvest in its own. The first that is known to have
 *    been is from Lagash in the twenty-fourth century. Here it is the
 *    thirteenth, for want of a better name.
 *  - That a day began when the Sun went down — see [dayAt] — as a month did,
 *    with its crescent. From the third millennium there are offerings set
 *    down from the evening on to the morning (LMU Munich, *Mesopotamia*,
 *    in its research magazine, 1/2026).
 *
 * It is the Babylonian calendar carried back, then, and it is held against
 * that where the days were written down: the fall of Babylon on the 16th of
 * the seventh month, the death of Alexander on the 29th of the second. The
 * Moon is the one the dial draws, so that the first of a month has a new
 * crescent beside the Earth and the middle of it a full moon.
 *
 * There is no year in it. Nobody is known to have numbered them at Uruk;
 * at Jemdet Nasr, towards the end, there are tablets of a first, a second, a
 * third and a fourth, which R. Englund thinks may be the years of some
 * ruler, and nobody knows of whom.
 *
 * Days are days since 1970, as [CivilDays] counts them, by their daylight:
 * the first of a month is the one after the evening the crescent was seen,
 * and it is that evening that it began.
 */
object UrukCalendar {

    /** A day: the month of the year it is in, from one, and which day of that. */
    data class Date(val month: Int, val day: Int)

    /** Where the mound is that was Uruk. */
    private const val LATITUDE = 31.322
    private const val LONGITUDE = 45.636

    /** From one new moon to the next, on the average. */
    private const val SYNODIC_DAYS = 29.530589

    /** How far through its phases a Moon can be and its crescent still be the first: some four days and a half. */
    private const val YOUNG = 0.16

    /**
     * Which day it is there at an instant: once the Sun has gone down, the
     * next, whose daylight is still to come. "Que en el planetario el día
     * empiece al atardecer en Mesopotamia."
     */
    fun dayAt(atMs: Long): Int {
        // Greenwich's day, for the Sun goes down there at some three in its afternoon.
        val day = CivilDays.dayOf(atMs, 0)
        return if (atMs < sunset(day)) day else day + 1
    }

    /** What day of what month a day is. */
    fun dateOf(day: Int): Date {
        val months = yearOf(day)
        val month = months.indexOfLast { it <= day }
        return Date(month + 1, day - months[month] + 1)
    }

    /**
     * The year a day is in, by the first day of each of its months, and
     * after them the first of the next year's: thirteen in all, or fourteen
     * when it has a month put in.
     */
    fun yearOf(day: Int): IntArray {
        kept.firstOrNull { day >= it.first() && day < it.last() }?.let { return it }
        return Evenings().yearOf(day).also { kept = (listOf(it) + kept).take(KEPT) }
    }

    /** The last few that were asked for: a dial standing still asks for one of them on every frame. */
    @Volatile
    private var kept: List<IntArray> = emptyList()
    private const val KEPT = 4

    /**
     * The evenings of a year and a bit, as they were from Uruk: each looked
     * at once, for one month asks about the evenings of the last two, and
     * the centuries can go by at some years a frame.
     */
    private class Evenings {

        private val looked = HashMap<Int, Boolean>()

        fun yearOf(day: Int): IntArray {
            var spring = Ephemeris.sunReached(0.0, day)
            if (monthAfter(spring) > day) spring = Ephemeris.sunReached(0.0, spring - 1)
            val next = monthAfter(Ephemeris.sunReached(0.0, spring + 370))
            val months = ArrayList<Int>()
            var first = monthAfter(spring)
            while (first < next) {
                months += first
                first = monthAfter(first + 26)
            }
            return (months + next).toIntArray()
        }

        /** The first day of the first month to begin with a crescent seen on an evening from [evening] on: the day after it was. */
        private fun monthAfter(evening: Int): Int {
            var at = evening
            while (true) {
                val phase = Ephemeris.moonPhase(sixOClock(at))
                when {
                    // Past its first days, or not new yet: on to the evening of the next.
                    phase > YOUNG -> at += maxOf(1, ((1.0 - phase) * SYNODIC_DAYS).toInt())
                    !seen(at) -> at++
                    // Seen already the evening before: this one's first has been.
                    seen(at - 1) -> at += 20
                    else -> return if (late(at)) at else at + 1
                }
            }
        }

        /**
         * Whether a crescent first seen on an evening is seen a day after
         * the month before it had its thirty: it has no more, seen or not,
         * and the new one has begun. Once in five hundred months the last
         * crescent is thirty-one evenings back; and after one that was late
         * itself, thirty are too many.
         */
        private fun late(evening: Int): Boolean =
            isFirst(evening - 31) || isFirst(evening - 30) && late(evening - 30)

        private fun isFirst(evening: Int): Boolean = seen(evening) && !seen(evening - 1)

        /**
         * Whether the new crescent can be seen on an evening: whether it
         * stands high enough over where the Sun has gone down, and less high
         * the further it is to one side. Schoch's rule, as B. Yallop gives
         * it (*NAO Technical Note 69*, 1997, 3.2).
         */
        private fun seen(evening: Int): Boolean = looked.getOrPut(evening) {
            val at = sunset(evening)
            val sun = SolarTime.position(LATITUDE, LONGITUDE, at)
            val moon = SolarTime.moonPosition(LATITUDE, LONGITUDE, at)
            val aside = abs(Orrery.wrapSigned(sun.azimuthDeg - moon.azimuthDeg))
            moon.altitudeDeg - sun.altitudeDeg > 10.3743 - 0.0137 * aside - 0.0097 * aside * aside
        }
    }

    private const val HOUR_MS = 3_600_000.0

    /** Six in the evening there on a day, by a clock that kept its mean time. */
    private fun sixOClock(day: Int): Long = day * CivilDays.DAY_MS + ((18.0 - LONGITUDE / 15.0) * HOUR_MS).toLong()

    /** And when the Sun goes down: at six by the Sun, or as much later as it is up longer than half a day. */
    private fun sunset(day: Int): Long {
        val six = sixOClock(day)
        val round = acos(-tan(Math.toRadians(LATITUDE)) * tan(Math.toRadians(Ephemeris.sunDeclinationDeg(six))))
        val later = (Math.toDegrees(round) - 90.0) / 15.0 - Ephemeris.equationOfTimeMinutes(six) / 60.0
        return six + (later * HOUR_MS).toLong()
    }
}
