package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The clock with one electron in it: what is found by whoever looks, and what comes of it. */
class ElectronClockTest {

    private val oClock = 1_767_000_000_000L / 3_600_000 * 3_600_000

    private fun clock() = ElectronClock().apply { setRight(0, oClock, 22) }

    /** Right, it is on the minute's mark at each second nought, and the muon on the hour's number. */
    @Test
    fun `set right it is on its minute and on its hour`() {
        val clock = clock()
        for (minute in listOf(0, 1, 20, 59)) assertEquals(minute / 60.0, clock.minute.places((oClock + minute * 60_000L).toDouble()).single().at, 1e-3)
        assertEquals(10 / 12.0, clock.hour.places(oClock.toDouble()).single().at, 1e-3)
        assertEquals(11 / 12.0, clock.hour.places((oClock + 3_600_000L).toDouble()).single().at, 1e-3)
        // And at the half hour it is whole too, and across the ring.
        assertEquals(10 / 12.0 + 1 / 24.0 - 0.5, clock.hour.places((oClock + 1_800_000L).toDouble()).single().at, 1e-3)
        assertFalse(clock.looked)
    }

    /**
     * On the dot it is where it should be, and has not been spoilt. It is
     * whole for very little: two hundredths of a second off, seven times in
     * ten; five, one in three; and a third of a second off it is not, wherever
     * it is found.
     */
    @Test
    fun `on the dot it can be looked at`() {
        fun unspoilt(ms: Long): Double {
            val past = 1_200_000L + ms
            val looks = (0 until 200).map { clock().look(oClock + past, false, 22, (past / 60_000).toInt(), past % 60_000 / 1000.0, (it + 0.5) / 200) }
            for (look in looks) if (look.whole) assertEquals(20, look.mark)
            return looks.count { it.whole } / 200.0
        }
        val measured = listOf(-20L, -10L, 0L, 10L, 20L, 50L, 330L).associateWith(::unspoilt)
        println("MEASURE looked at so many thousandths of a second off the dot, it is unspoilt so often: $measured")
        assertTrue(measured.getValue(0) > 0.95)
        assertEquals(0.70, measured.getValue(20), 0.1)
        assertEquals(measured.getValue(20), measured.getValue(-20), 0.06)
        assertEquals(0.34, measured.getValue(50), 0.1)
        assertEquals(0.0, measured.getValue(330), 0.0)
    }

    /** In the middle of a minute it is in one place of many, so many minutes fast or slow; and from then on it is spoilt, until it is set right. */
    @Test
    fun `any other time it is spoilt`() {
        val clock = clock()
        val seen = (0 until 40).map { i -> clock().look(oClock + 1_223_000, false, 22, 20, 23.0, (i + 0.5) / 40) }
        assertTrue("only at ${seen.map { it.mark }.toSet()}", seen.map { it.mark }.toSet().size > 15)
        for (look in seen) {
            assertTrue("${look.off}", look.off >= -30 && look.off < 30)
            val slow = ((look.at * 60 - 20 - 23 / 60.0) % 60 + 60) % 60
            assertEquals("found at ${look.at * 60}", if (slow >= 30) slow - 60 else slow, look.off, 2e-3)
            assertFalse(look.whole)
        }
        val look = clock.look(oClock + 1_223_000, false, 22, 20, 23.0, 0.2)
        assertTrue(clock.looked)
        assertEquals(look.at + 1 / 60.0, clock.minute.places((oClock + 1_283_000).toDouble()).single().at, 1e-3)
        assertTrue("it goes on as if nobody had", clock.minute.places((oClock + 1_260_000).toDouble()).size > 1)
        clock.setRight(oClock + 1_290_000, oClock, 22)
        assertFalse(clock.looked)
        assertEquals(22 / 60.0, clock.minute.places((oClock + 1_320_000).toDouble()).single().at, 1e-3)
        assertTrue("what it was while it was wrong is what it was", clock.minute.places((oClock + 1_283_000).toDouble()).size == 1)
    }

    /** At second thirty it is whole and across the ring, half an hour out. */
    @Test
    fun `at half past the minute it is found across the ring`() {
        val look = clock().look(oClock + 1_230_000, false, 22, 20, 30.0, 0.5)
        assertTrue("${look.off}", look.acrossTheRing)
        assertFalse(look.whole)
        assertFalse(clock().look(oClock + 1_223_000, false, 22, 20, 23.0, 0.5).acrossTheRing)
    }

    /** The muon is looked at the same way, and it is the hour that is wrong. */
    @Test
    fun `the hour is spoilt by itself`() {
        val clock = clock()
        val seen = (0 until 40).map { i -> clock().look(oClock + 1_223_000, true, 22, 20, 23.0, (i + 0.5) / 40) }
        assertTrue(seen.all { it.hours && it.off >= -6 && it.off < 6 && !it.whole && !it.acrossTheRing })
        assertTrue(seen.map { it.by }.toSet().size > 3)
        clock.look(oClock + 1_223_000, true, 22, 20, 23.0, 0.2)
        assertEquals("the minutes are as they were", 21 / 60.0, clock.minute.places((oClock + 1_260_000).toDouble()).single().at, 1e-3)
    }
}
