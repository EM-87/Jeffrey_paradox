package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Getting about in all of time — see [DeepRoad]: by one, by all, after a
 * finger, and round past the end into the beginning.
 */
class DeepRoadTest {

    private var now = 5_000L
    private val road = DeepRoad { now }

    /** Every frame of it until it rests, and where it was at each. */
    private fun watch(most: Int = 1_000, until: () -> Boolean = { !road.moving() }): List<Double> {
        val seen = ArrayList<Double>()
        while (seen.size < most) {
            seen += road.at()
            if (until()) break
            now += 16L
        }
        return seen
    }

    /** The most it moves between two frames, over the seam as well. */
    private fun fastest(seen: List<Double>): Double = seen.zipWithNext { a, b ->
        val by = abs(b - a)
        minOf(by, DeepTime.ROUND - by)
    }.maxOrNull() ?: 0.0

    @Test
    fun `at the calendar it is nowhere, and a step is the next thing that happened`() {
        assertFalse(road.away())
        road.goOn(-1)
        assertTrue(road.away())
        val seen = watch()
        assertEquals(-1.0, road.at(), 0.0)
        assertFalse(road.moving())
        assertTrue("backwards all the way", seen.zipWithNext().all { (a, b) -> b <= a })
        assertTrue("and seen going: ${seen.size} frames", seen.size in 60..110)
    }

    @Test
    fun `five quick taps are five of them, without a stop`() {
        repeat(5) {
            road.goOn(-1)
            now += 120L
            road.at()
        }
        assertEquals(-5.0, road.goesTo(), 0.0)
        val seen = watch()
        assertEquals(-5.0, road.at(), 0.0)
        val still = seen.zipWithNext().dropLast(20).count { (a, b) -> abs(b - a) < 0.002 }
        assertTrue("it stood still for $still frames on the way", still == 0)
    }

    @Test
    fun `on from the last is the first, and back again`() {
        road.goTo(DeepTime.FUTURE.toDouble())
        watch()
        assertEquals(12.0, road.at(), 0.0)
        road.goOn(1)
        assertEquals("the beginning", -18.0, road.goesTo(), 0.0)
        val on = watch()
        assertEquals(-18.0, road.at(), 0.0)
        assertTrue("by the short way", fastest(on) < 0.05)
        assertTrue("out of the dark, and not back through everything", on.none { it in -17.9..11.9 })
        road.goOn(-1)
        val back = watch()
        assertEquals(12.0, road.at(), 0.0)
        assertTrue(back.none { it in -17.9..11.9 })
    }

    @Test
    fun `home is by way of all there was`() {
        road.goTo(-18.0, through = true)
        watch()
        road.goTo(0.0, through = true)
        val seen = watch()
        assertEquals(0.0, road.at(), 0.0)
        assertFalse(road.away())
        for (place in -17..-1) assertTrue("past $place", seen.zipWithNext().any { (a, b) -> a <= place && b >= place })
        // Not round by the end of everything, which from there is nearer.
        assertTrue("home by way of the end", seen.all { it in -18.0..0.0 })
        // And from the other end, though the seam is nearer to neither.
        road.goTo(12.0, through = true)
        watch()
        road.goTo(0.0, through = true)
        val down = watch()
        assertEquals(0.0, road.at(), 0.0)
        assertTrue(down.all { it in 0.0..12.0 })
    }

    @Test
    fun `held it goes on and on, and round, and slower at each`() {
        road.run(-1)
        val seen = watch(most = 3_000) { road.at() in 10.0..12.9 }
        assertTrue("it went past the beginning into the end", road.at() > 9.0)
        val took = seen.size * 16 / 1000.0
        assertTrue("through all of the past in $took s", took in 12.0..32.0)
        fun speedNear(offset: Double): Double {
            val steps = seen.zipWithNext().filter { (a, _) -> a < -2.0 && a > -17.0 && abs(DeepTime.wrapped(a) - Math.floor(a) - offset) < 0.08 }
            return steps.map { (a, b) -> abs(b - a) }.average()
        }
        assertTrue("half as fast at one of them as between two", speedNear(0.02) < 0.55 * speedNear(0.5))
    }

    @Test
    fun `let go of, it stops at one, and does not stand still first`() {
        for (hold in 700L..4_000L step 370L) {
            road.reset()
            road.run(-1)
            val end = now + hold
            watch { now >= end }
            val before = road.at()
            now += 16L
            val speed = abs(road.at() - before)
            road.letGo()
            val seen = watch()
            assertEquals("held for $hold ms", Math.rint(road.at()), road.at(), 0.0)
            assertTrue("back a little at the most: from $before to ${road.at()}", road.at() <= before + 0.2)
            assertTrue("no faster than it went: ${fastest(seen)} and $speed", fastest(seen) < speed * 1.9 + 0.02)
            // Unless it was as good as there.
            val left = abs(road.at() - before)
            if (left > 0.1) assertTrue("nor waiting first, $left from it: ${seen.take(4)} at $speed", abs(seen[2] - seen[1]) > speed * 0.4)
        }
    }

    @Test
    fun `running into the calendar it stops at it`() {
        road.goTo(-2.0)
        watch()
        road.run(1)
        watch()
        assertEquals(0.0, road.at(), 0.0)
        assertFalse(road.running())
        assertFalse(road.away())
        // From the other side as well.
        road.goTo(2.0)
        watch()
        road.run(-1)
        watch()
        assertEquals(0.0, road.at(), 0.0)
        assertFalse(road.away())
    }

    @Test
    fun `a finger is followed, and let go it settles on the nearest`() {
        road.goTo(-3.0)
        watch()
        // It comes down two further on, and goes round at three a second.
        var finger = -5.0
        val seen = ArrayList<Double>()
        repeat(120) {
            finger -= 3.0 * 0.016
            road.follow(finger)
            seen += road.at()
            now += 16L
        }
        assertTrue("without a leap: ${fastest(seen)}", fastest(seen) < 0.5)
        assertEquals("near behind it", finger, road.at(), 0.4)
        road.letGo()
        watch()
        assertEquals(Math.floor(finger + 0.5), road.at(), 1.0)
        assertEquals(Math.rint(road.at()), road.at(), 0.0)
    }

    @Test
    fun `a finger goes over the bottom of the ring by the short way`() {
        road.goTo(-17.0)
        watch()
        val seen = ArrayList<Double>()
        var finger = -17.0
        repeat(100) {
            finger -= 0.03
            road.follow(DeepTime.wrapped(finger))
            seen += road.at()
            now += 16L
        }
        assertTrue("into the end of it all", road.at() in 10.5..12.0)
        assertTrue("and not through today", seen.none { it in -16.0..10.0 })
    }

    @Test
    fun `turned back on the way it does not go past where it is sent`() {
        road.goTo(-4.0)
        watch(most = 40)
        road.goTo(0.0, through = true)
        val seen = watch()
        assertTrue("never the other side of the calendar: ${seen.maxOrNull()}", seen.all { it <= 0.0 })
        assertEquals(0.0, road.at(), 0.0)
    }

    @Test
    fun `there is no leap in it, whatever is asked of it`() {
        val dice = java.util.Random(7L)
        var last = road.at()
        var worst = 0.0
        repeat(6_000) { frame ->
            if (dice.nextInt(45) == 0) when (dice.nextInt(6)) {
                0 -> road.goOn(1)
                1 -> road.goOn(-1)
                2 -> road.run(if (dice.nextBoolean()) 1 else -1)
                3 -> road.letGo()
                4 -> road.goTo(dice.nextInt(31) - 18.0)
                5 -> road.goTo(0.0, through = true)
            }
            now += 16L
            val at = road.at()
            val by = abs(at - last).let { minOf(it, DeepTime.ROUND - it) }
            worst = maxOf(worst, by)
            assertTrue("frame $frame: from $last to $at", by < 0.32)
            assertTrue(at >= -18.0 && at < 13.0)
            last = at
        }
        assertTrue("and it did go about: $worst", worst > 0.05)
    }
}
