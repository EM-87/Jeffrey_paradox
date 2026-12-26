package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * "Si el movimiento es rapido y suelta el planeta… si es lento y preciso…
 * se ancla apropiadamente": what of a finger is a throw, and how what is
 * thrown goes on. On the glass it is [SkyThrownTest]'s.
 */
class MomentumTest {

    private val dayMs = 86_400_000.0
    private val year = 365.256 * dayMs

    /**
     * A finger that goes round at [dpS] for so many frames of a phone — the
     * glass is one dp to a pixel — taking the sky [yearsS] years a second
     * with it, and is lifted [liftsMs] after the last of them.
     */
    private fun thrown(dpS: (Int) -> Double, frames: Int = 20, liftsMs: Long = 8, yearsPerDp: Double = 1 / 500.0, turnMs: Double = year): Coast? {
        val it = Momentum(1f)
        var ms = 5_000L
        it.taken(ms)
        for (i in 1..frames) {
            ms += 16
            val dp = dpS(i) * 0.016
            it.carried(ms, dp.toFloat(), (dp * yearsPerDp * year).toLong())
        }
        return it.letGo(ms + liftsMs, turnMs)
    }

    private fun Coast.goes() = at(lastsMs) / year

    @Test
    fun `put somewhere it stays, and thrown it goes on`() {
        for (slow in listOf(0.0, 20.0, 60.0, 119.0)) assertNull("at $slow", thrown({ slow }))
        for (fast in listOf(600.0, 1500.0, 4000.0)) assertNotNull("at $fast", thrown({ fast }))
        println("MEASURE " + listOf(150, 200, 300, 450, 600, 1000, 2000, 3000).joinToString("; ") { v ->
            thrown({ v.toDouble() })?.let { "%d dp/s goes on %.0f dp in %.1f s".format(v, it.goes() * 500, it.lastsMs / 1000.0) } ?: "$v stays"
        })
    }

    /** A finger that was fast and slows down is putting it somewhere, and one that has stopped has put it. */
    @Test
    fun `it is how fast it was as it was lifted that counts`() {
        val steady = thrown({ 900.0 })!!
        val slowing = thrown({ i -> if (i > 17) 900.0 - (i - 17) * 280 else 900.0 })
        assertNull("it was going at a tenth of it when it was lifted", slowing)
        assertNull("it had stood for fifty milliseconds", thrown({ 900.0 }, liftsMs = 50))
        assertNull("and for two frames of moving nowhere", thrown({ i -> if (i > 17) 0.0 else 900.0 }))
        // Slowing to a third of it is less of a throw than having gone at that all along would be a throw at all.
        val eased = thrown({ i -> if (i > 14) 900.0 - (i - 14) * 100 else 900.0 })!!
        assertTrue("${eased.goes()} of ${steady.goes()}", eased.goes() < steady.goes() * 0.2)
        // Quickening is a flick, and it leaves as fast as it had got to be.
        val flicked = thrown({ i -> i * 60.0 })!!
        assertEquals(1134.0, flicked.at(10) / 10 / year * 1000 * 500, 30.0)
        // But a finger rolls as it is lifted, and three dp in the last frame of one that was putting it down are not a throw.
        assertNull(thrown({ i -> if (i == 20) 190.0 else 40.0 }))
        // Nor six of them, which over two frames is as fast as a little throw: it is as much of one as it had been going for.
        assertNull(thrown({ i -> if (i == 20) 400.0 else 40.0 }))
        // And back and forth is no direction to go on in.
        assertNull(thrown({ i -> if (i > 18) -900.0 else 900.0 }))
    }

    /** There is no speed at which a hair more sends it round. */
    @Test
    fun `from staying to going there is no step`() {
        var last = 0.0
        for (v in 100..1500 step 5) {
            val goes = (thrown({ v.toDouble() })?.goes() ?: 0.0) * 500
            assertTrue("from ${v - 5} to $v dp/s it goes on ${goes - last} dp more", goes - last in -1e-6..12.0)
            last = goes
        }
        assertTrue(last > 600)
    }

    /** It leaves the hand at the pace the hand had it going, the way it was going. */
    @Test
    fun `it goes on as fast as it was going`() {
        for (way in listOf(1, -1)) for (v in listOf(400.0, 900.0, 1900.0)) {
            val coast = thrown({ way * v })!!
            val leaves = coast.at(20) / 20 / year * 1000 * 500
            assertEquals("at $v", way * v, leaves, v * 0.04)
        }
        // A finger across the Sun is half a turn in a frame: no planet leaves faster than four a second.
        val across = thrown({ 4000.0 }, yearsPerDp = 1 / 60.0)!!
        assertEquals(Momentum.MOST_TURNS_S, across.at(10) / 10 / year * 1000, 0.1)
    }

    /** Slower and slower, never back, and it stands in less than five seconds however far the planet's year takes the sky. */
    @Test
    fun `it slows down and stands`() {
        for ((days, dp) in listOf(87.97 to 38, 365.256 to 80, 4332.6 to 114, 60_190.0 to 180)) for (v in listOf(300.0, 900.0, 3000.0)) {
            val turn = days * dayMs
            val coast = thrown({ v }, yearsPerDp = turn / year / (2 * Math.PI * dp), turnMs = turn)!!
            assertTrue("${coast.lastsMs} ms", coast.lastsMs in 100..Coast.MOST_MS.toLong())
            var pace = Double.MAX_VALUE
            for (ms in 0 until coast.lastsMs step 16) {
                val now = coast.at(minOf(ms + 16, coast.lastsMs)) - coast.at(ms)
                assertTrue("back at $ms", now >= 0)
                assertTrue("faster at $ms", now <= pace * (1 + 1e-6) + 1)
                pace = now
            }
            // As it stands it was going at less than two days a frame's tenth: nothing is seen to stop dead.
            val end = (coast.at(coast.lastsMs) - coast.at(coast.lastsMs - 50)) / 50 * 1000 / dayMs
            assertTrue("it stops dead at $end days a second", end < 4)
            println("MEASURE %.0f days to a turn, thrown at %.0f dp/s: %.2f turns in %.1f s".format(days, v, coast.at(coast.lastsMs) / turn, coast.lastsMs / 1000.0))
            assertEquals("it goes on past its end", coast.at(coast.lastsMs), coast.at(coast.lastsMs + 5_000), 0.0)
        }
    }

    @Test
    fun `nothing to go by, nothing to throw`() {
        assertNull("never taken", Momentum(1f).letGo(100, year))
        assertNull("a tap", Momentum(1f).run { taken(0); letGo(60, year) })
        // Lifted in the very frame it moved in: there is no telling how fast.
        assertNull(Momentum(1f).run { taken(100); carried(100, 40f, 1_000_000); letGo(100, year) })
        val pinched = Momentum(1f).run {
            taken(0)
            for (i in 1L..10L) carried(i * 16, 20f, 10_000_000)
            forget()
            carried(176, 20f, 10_000_000)
            carried(192, 20f, 10_000_000)
            letGo(200, year)
        }
        assertNull("what is left of a pinch", pinched)
        // More of them than are kept: the last of them are what counts.
        val long = Momentum(1f).run {
            taken(0)
            for (i in 1L..400L) carried(i * 8, if (i < 380) 0.1f else 8f, if (i < 380) 1_000 else 100_000_000)
            letGo(400L * 8 + 4, year)
        }
        assertTrue(abs(long!!.at(10) / 10 - 100_000_000 / 8.0) < 100_000_000 / 8.0 * 0.05)
    }
}
