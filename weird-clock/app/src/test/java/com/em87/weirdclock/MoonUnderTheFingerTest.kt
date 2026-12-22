package com.em87.weirdclock

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "La Luna salta unos 7° al soltarla."
 *
 * A finger carrying the Moon round the Earth turns its angle into time,
 * and the Moon is then drawn where the ephemeris puts it at that time —
 * its true longitude, which runs unevenly: the equation of the centre
 * swings it ±6.3° either side of its mean place, the evection ±1.3°, the
 * variation ±0.7°. The angle was taken as the mean longitude, which runs
 * evenly, so the Moon slid off the finger by the difference: measured
 * over sixty dates, a median of 7.5° on a quarter turn, and 11.7° at
 * worst.
 *
 * Carried in small steps, as a finger moves it, a quarter turn either
 * way: the Moon under the finger, to a tenth of a degree, all the way.
 */
class MoonUnderTheFingerTest {

    private fun start(day: Int): Long = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
        set(2026, java.util.Calendar.DECEMBER, 22, 3, 17, 0)
        set(java.util.Calendar.MILLISECOND, 0)
        add(java.util.Calendar.HOUR_OF_DAY, day * 147)
    }.timeInMillis

    @Test
    fun `the Moon stays under the finger the whole way round a quarter, either way`() {
        var worst = 0.0
        var worstAt = 0
        for (date in 0 until 60) for (way in listOf(1.0, -1.0)) {
            var at = start(date)
            // Where the finger comes down: on the Moon.
            var finger = Orrery.longitude(Orrery.Body.MOON, at)
            repeat(45) {
                val to = Orrery.wrap(finger + way * 2.0)
                at += Orrery.stepMs(Orrery.Body.MOON, finger, to, at)
                finger = to
                val off = Math.abs(Orrery.shortWay(finger, Orrery.longitude(Orrery.Body.MOON, at)))
                if (off > worst) {
                    worst = off
                    worstAt = date
                }
            }
        }
        println("MEASURE the Moon carried a quarter turn either way on 60 dates: at worst %.2e° from the finger (date %d)".format(worst, worstAt))
        // A hundred-thousandth of a degree: a thirtieth of a second of arc.
        assertTrue("the Moon slid %.2e° off the finger".format(worst), worst < 1e-5)
    }

    /**
     * And it takes as long as the Moon does: a quarter turn carried forward
     * lands on the instant the ephemeris has it a quarter turn on — between
     * five and eight days, as the Moon hurries or dawdles.
     */
    @Test
    fun `a quarter turn takes the Moon's own time`() {
        for (date in 0 until 60 step 7) {
            val at = start(date)
            val from = Orrery.longitude(Orrery.Body.MOON, at)
            val step = Orrery.stepMs(Orrery.Body.MOON, from, Orrery.wrap(from + 90.0), at)
            val days = step / 86_400_000.0
            val off = Orrery.shortWay(Orrery.wrap(from + 90.0), Orrery.longitude(Orrery.Body.MOON, at + step))
            println("MEASURE a quarter turn of the Moon from date $date: %.3f days, landing %.2e° off".format(days, off))
            assertTrue("a quarter turn in $days days", days in 5.0..8.0)
            assertTrue("landing $off° off", Math.abs(off) < 1e-5)
        }
    }

    /**
     * Or as far round as one step can go, a hair short of half a turn
     * either way: the landing as exact, which it is only from a first
     * guess at the Moon's mean pace — from a standing start, three rounds
     * leave it four seconds of arc out.
     */
    @Test
    fun `half a turn at once lands as exactly`() {
        var worst = 0.0
        for (date in 0 until 60 step 3) for (by in listOf(179.0, -179.0)) {
            val at = start(date)
            val from = Orrery.longitude(Orrery.Body.MOON, at)
            val step = Orrery.stepMs(Orrery.Body.MOON, from, Orrery.wrap(from + by), at)
            worst = maxOf(worst, Math.abs(Orrery.shortWay(Orrery.wrap(from + by), Orrery.longitude(Orrery.Body.MOON, at + step))))
        }
        println("MEASURE half a turn of the Moon at once, on 20 dates either way: landing at worst %.2e° off".format(worst))
        assertTrue("landing $worst° off", worst < 1e-5)
    }
}
