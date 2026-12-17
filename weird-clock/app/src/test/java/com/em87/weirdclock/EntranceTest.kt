package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The curve the faces come in on — see [Entrance]: evenly as a ratio, and
 * without a jerk at either end.
 */
class EntranceTest {

    @Test
    fun `it goes from where it was to where it goes, a ratio at a time`() {
        assertEquals(1f, Entrance.scale(1f, 2.23f, 0f), 0f)
        assertEquals(2.23f, Entrance.scale(1f, 2.23f, 1f), 1e-5f)
        // Half the time, half the way as a ratio: the geometric mean.
        assertEquals(Math.sqrt(2.23).toFloat(), Entrance.scale(1f, 2.23f, 0.5f), 1e-5f)
        assertEquals(2f, Entrance.scale(4f, 1f, 0.5f), 1e-5f)
        var was = 0f
        for (i in 0..1000) {
            val z = Entrance.scale(1f, 2.23f, i / 1000f)
            assertTrue("went back at $i", z >= was - 1e-6f)
            was = z
        }
    }

    /**
     * Neither speed nor acceleration as it sets off or arrives, and never
     * more than 15/8 of its average pace — measured on the logarithm of
     * the zoom, which is what the eye reads.
     */
    @Test
    fun `it starts and stops without a jerk, and is never in a hurry`() {
        fun lnAt(f: Double) = Math.log(Entrance.scale(1f, 2.23f, f.toFloat()).toDouble())
        val total = Math.log(2.23)
        val h = 1e-3
        val startSpeed = (lnAt(h) - lnAt(0.0)) / h / total
        val endSpeed = (lnAt(1.0) - lnAt(1.0 - h)) / h / total
        var fastest = 0.0
        var f = 0.0
        while (f < 1.0) {
            fastest = maxOf(fastest, (lnAt(f + h) - lnAt(f)) / h / total)
            f += h
        }
        println("MEASURE as a ratio: %.5f of the average pace setting off, %.5f arriving, %.3f at the most".format(startSpeed, endSpeed, fastest))
        assertTrue("set off at a jump: $startSpeed", startSpeed < 0.01)
        assertTrue("arrived with a bump: $endSpeed", endSpeed < 0.01)
        assertEquals("in a hurry", 1.875, fastest, 0.01)
    }
}
