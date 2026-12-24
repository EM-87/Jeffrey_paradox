package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * The snow in the case, as things that can be measured: that it stays in
 * it, that it lies where down is and no steeper than snow lies, that as
 * much lies as is to, and that when nothing is left to happen nothing is
 * asked for.
 */
class SnowGlobeTest {

    private val bins = SnowGlobe.BINS

    /** As steep as it lies, where it lies the steepest, and a little for the width of a bin. */
    private val STANDS = 0.30 * 1.6 + 0.03

    private fun angle(i: Int) = (i + 0.5) * 2 * PI / bins

    /** A phone's screen, twice and a bit as tall as it is wide. */
    private fun screen(wide: Double = 1.0, tall: Double = 2.17) = DoubleArray(bins) {
        min(wide / abs(cos(angle(it))).coerceAtLeast(1e-9), tall / abs(sin(angle(it))).coerceAtLeast(1e-9))
    }

    private fun SnowGlobe.seconds(s: Double, look: () -> Unit = {}) {
        repeat((s * 60).toInt()) {
            go(1.0 / 60)
            look()
        }
    }

    /** Where the middle of what lies is, right and down. */
    private fun SnowGlobe.middle(): Pair<Double, Double> {
        var x = 0.0
        var y = 0.0
        var all = 0.0
        for (i in 0 until bins) {
            val much = wall[i] * wall[i] - top[i] * top[i]
            val at = (wall[i] + top[i]) / 2
            x += much * at * ux[i]
            y += much * at * uy[i]
            all += much
        }
        return x / all to y / all
    }

    /** The steepest there is of what lies, as a rise by a run. */
    private fun SnowGlobe.steepest(): Double {
        var most = 0.0
        for (i in 0 until bins) {
            val j = (i + 1) % bins
            // Between two that have some on them: what is bare, or as good as, is as steep as its wall.
            if (wall[i] - top[i] < 6e-3 || wall[j] - top[j] < 6e-3) continue
            val dx = ux[j] * top[j] - ux[i] * top[i]
            val dy = uy[j] * top[j] - uy[i] * top[i]
            val rise = abs(dx * downX + dy * downY)
            val run = abs(dx * -downY + dy * downX)
            most = maxOf(most, rise / run.coerceAtLeast(1e-9))
        }
        return most
    }

    private fun profile(globe: SnowGlobe, about: Double = PI / 2) = (-40..40 step 5).joinToString(" ") { d ->
        val a = about + Math.toRadians(d.toDouble())
        val i = Math.floorMod(Math.floor(a / (2 * PI / bins)).toInt(), bins)
        "%.3f".format(globe.wall[i] - globe.top[i])
    }

    @Test
    fun `what lies is at the bottom, no steeper than it stands, and as much as it is to be`() {
        for (walls in listOf(DoubleArray(bins) { 1.0 }, screen())) for (level in listOf(0.2, 0.6, 1.0)) {
            val globe = SnowGlobe()
            globe.shape(walls)
            globe.level = level
            globe.settle()
            println("MEASURE lies at $level: ${profile(globe)} steepest ${"%.2f".format(globe.steepest())}")
            assertEquals(level, globe.lying(), 0.01)
            assertTrue("steeper than it stands: ${globe.steepest()}", globe.steepest() < STANDS)
            val (x, y) = globe.middle()
            assertEquals("to one side", 0.0, x, 0.02)
            assertTrue(y > 0.8)
            assertFalse("it goes on moving", globe.moving)
            // A drift, and not a pond: what is over the middle of it is not all as high.
            val high = (bins / 4 - 14..bins / 4 + 14).map { globe.top[it] * globe.uy[it] }
            println("MEASURE from its highest to its lowest ${"%.4f".format(high.max() - high.min())}")
            assertTrue("as flat as water", high.max() - high.min() > 0.006)
        }
    }

    /** Another dial put on, or the screen turned: there is as much of it in the new case, and it lies there already. */
    @Test
    fun `in another case it lies as it would`() {
        val globe = SnowGlobe()
        globe.level = 0.5
        globe.shape(DoubleArray(bins) { 1.0 })
        globe.shape(screen())
        assertEquals(0.5, globe.lying(), 0.01)
        assertFalse("it is still coming in", globe.moving)
        assertTrue(globe.steepest() < STANDS)
        assertTrue(globe.middle().second > 1.9)
    }

    @Test
    fun `the case turned, it goes down to where down is, and stops`() {
        val globe = SnowGlobe()
        globe.level = 1.0
        globe.settle()
        for ((gx, gy) in listOf(1.0 to 0.0, 0.0 to -1.0, -0.7 to 0.7, 0.0 to 1.0)) {
            globe.lean(gx, gy)
            assertTrue(globe.moving)
            var took = 0.0
            var most = 20.0
            while (globe.moving && took < 20.0) {
                globe.go(1.0 / 60)
                took += 1.0 / 60
                // Most of the way there: nine tenths of the way down there is.
                if (most == 20.0 && globe.lying() > 0.95 && globe.middle().let { (x, y) -> x * gx + y * gy } > 0.75) most = took
            }
            val (x, y) = globe.middle()
            println("MEASURE to ($gx, $gy) in ${"%.1f".format(most)} s, and still in ${"%.1f".format(took)}: ${"%.2f %.2f".format(x, y)}, ${"%.3f".format(globe.lying())} of it")
            assertTrue("it takes $most", most in 0.2..11.0)
            assertTrue("still going after $took seconds", took < 16.0)
            val off = Math.toDegrees(atan2(gx * y - gy * x, gx * x + gy * y))
            assertEquals("beside where down is", 0.0, off, 19.0)
            assertTrue(hypot(x, y) > 0.8)
            assertEquals("some of it is lost on the way", 1.0, globe.lying(), 0.01)
            assertTrue("steeper than it stands: ${globe.steepest()} in ${profile(globe, atan2(gy, gx))}", globe.steepest() < STANDS)
        }
    }

    @Test
    fun `a phone on a table has the screen's down, and one that is held its own`() {
        val globe = SnowGlobe()
        globe.lean(0.05, 0.02)
        assertEquals(1.0, globe.downY, 1e-3)
        globe.lean(-0.5, 0.0)
        assertEquals(-1.0, globe.downX, 1e-3)
        globe.lean(0.04, -0.03)
        assertEquals("laid down again", 1.0, globe.downY, 1e-3)
    }

    @Test
    fun `it comes down slowly, the small ones slower, and nothing goes through the wall`() {
        for (walls in listOf(DoubleArray(bins) { 1.0 }, screen())) {
            val globe = SnowGlobe()
            globe.shape(walls)
            globe.level = 0.5
            globe.settle()
            globe.falling = 1.0
            var most = 0
            globe.seconds(25.0) {
                most = maxOf(most, globe.flying)
                for (bit in globe.bits) {
                    val i = Math.floorMod(Math.floor(atan2(bit.y, bit.x) / (2 * PI / bins)).toInt(), bins)
                    assertTrue("out of the case", hypot(bit.x, bit.y) <= globe.wall[i] + 1e-6)
                }
            }
            val speeds = globe.bits.groupBy { it.kind }.mapValues { (_, all) -> all.map { it.vy }.average() }
            println("MEASURE in the air: $most at most; and down by $speeds a second")
            assertTrue("hardly any: $most", most > 60)
            // And room left for what is shaken up from the bottom of it.
            assertTrue("a blizzard: $most", most < SnowGlobe.MOST - 60)
            assertTrue(speeds.getValue(SnowGlobe.Kind.DOT) < speeds.getValue(SnowGlobe.Kind.CRYSTAL))
            for (v in speeds.values) assertTrue("$v", v in 0.15..0.5)
            assertEquals("the more it snows the more there is", 0.5, globe.lying(), 0.02)
        }
    }

    @Test
    fun `when it has stopped, and all is down, it is still`() {
        val globe = SnowGlobe()
        globe.level = 0.7
        globe.settle()
        globe.falling = 1.0
        globe.seconds(8.0)
        assertTrue(globe.moving)
        globe.falling = 0.0
        var took = 0.0
        while (globe.moving && took < 60) {
            globe.go(1.0 / 60)
            took += 1.0 / 60
        }
        println("MEASURE still ${"%.1f".format(took)} s after the last flake")
        assertTrue("$took", took < 13.0)
        assertEquals(0, globe.flying)
        val before = globe.top.toList()
        globe.seconds(5.0)
        assertEquals(before, globe.top.toList())
    }

    @Test
    fun `shaken, a good part of it is up, and then all of it is down again`() {
        val globe = SnowGlobe()
        globe.level = 1.0
        globe.settle()
        globe.stir(1.0)
        val left = globe.lying()
        globe.seconds(0.5)
        println("MEASURE shaken: ${globe.flying} up, and ${"%.2f".format(globe.lying())} left lying")
        assertTrue("hardly any of it: ${globe.flying}", globe.flying > 200)
        assertTrue(globe.lying() < 0.55)
        assertEquals("more of it lying, and none has come down", left, globe.lying(), 0.02)
        // All over the case, and not over the heap.
        val high = globe.bits.count { it.y < 0 }
        val right = globe.bits.count { it.x > 0 }
        println("MEASURE of them $high over the middle, and $right to its right")
        assertTrue(high in globe.flying / 5..globe.flying * 4 / 5)
        assertTrue("blown to one side", right in globe.flying / 4..globe.flying * 3 / 4)
        // The wind of it goes round here and there, and not only as the case did: there are some going up on either side.
        globe.seconds(0.4)
        val up = globe.bits.filter { it.vyForTest() < 0.0 }
        println("MEASURE going up ${up.count { it.x < -0.2 }} on the left, and ${up.count { it.x > 0.2 }} on the right")
        assertTrue("no wind", min(up.count { it.x < -0.2 }, up.count { it.x > 0.2 }) >= 8)
        var took = 0.9
        while (globe.moving && took < 60) {
            globe.go(1.0 / 60)
            took += 1.0 / 60
        }
        println("MEASURE and down again in ${"%.1f".format(took)} s")
        assertTrue("$took", took in 4.0..16.0)
        assertEquals(1.0, globe.lying(), 0.01)
        assertTrue(globe.steepest() < STANDS)
        // And what comes from above after it comes straight down.
        globe.falling = 1.0
        globe.seconds(3.0)
        println("MEASURE after it, down by ${globe.bits.minOf { it.vyForTest() }} to ${globe.bits.maxOf { it.vyForTest() }}")
        assertTrue("it still goes round", globe.bits.all { it.vyForTest() in 0.18..0.48 })
        // A little one takes up a little.
        val few = globe.flying
        globe.stir(0.2)
        assertTrue("${globe.flying - few}", globe.flying - few in 10..100)
    }

    /** The case is what turns: what is in the air of it stays where it was in the room, or nearly. */
    @Test
    fun `what is in the air does not turn with the case`() {
        val globe = SnowGlobe()
        globe.falling = 1.0
        globe.seconds(6.0)
        val were = globe.bits.map { atan2(it.y, it.x) }
        // Down is now thirty degrees farther round the screen.
        val a = Math.toRadians(120.0)
        globe.lean(cos(a), sin(a))
        for ((bit, was) in globe.bits.zip(were)) {
            val gone = Math.toDegrees(Math.IEEEremainder(atan2(bit.y, bit.x) - was, 2 * PI))
            assertEquals(26.0, gone, 5.0)
        }
    }

    @Test
    fun `there is more of it or less as it is told, in a few seconds`() {
        val globe = SnowGlobe()
        globe.level = 0.0
        globe.settle()
        assertEquals(0.0, globe.lying(), 1e-6)
        globe.level = 0.8
        globe.go(1.0 / 60)
        assertTrue("at once", globe.lying() < 0.1)
        globe.seconds(5.0)
        assertEquals(0.8, globe.lying(), 0.01)
        globe.level = 0.1
        globe.seconds(5.0)
        assertEquals(0.1, globe.lying(), 0.01)
    }

    @Test
    fun `the frames have nothing to do with it`() {
        fun after(frame: Double): SnowGlobe = SnowGlobe(seed = 7).also { globe ->
            globe.level = 0.5
            globe.settle()
            globe.falling = 1.0
            repeat((6.0 / frame).toInt()) { globe.go(frame) }
        }
        val fast = after(1.0 / 60)
        val slow = after(1.0 / 30)
        assertEquals(fast.bits.size, slow.bits.size)
        assertEquals(fast.bits[10].y, slow.bits[10].y, 1e-6)
        // And after an hour of nobody looking, a few frames of it.
        val y = fast.bits[10].y
        fast.go(3_600.0)
        assertTrue(abs(fast.bits[10].y - y) < 0.1)
    }

    @Test
    fun `paper goes up from the middle, and lies where it comes down until it is shaken`() {
        val globe = SnowGlobe()
        globe.level = 1.0
        globe.settle()
        globe.burst(130)
        assertEquals(130, globe.papers())
        assertTrue("not from the middle", globe.bits.all { hypot(it.x, it.y) < 0.1 })
        globe.seconds(0.5)
        assertTrue("not thrown far", globe.bits.count { hypot(it.x, it.y) > 0.6 } > 25)
        var took = 0.5
        while (globe.flying > 0 && took < 60) {
            globe.go(1.0 / 60)
            took += 1.0 / 60
        }
        println("MEASURE paper down in ${"%.1f".format(took)} s, the highest at ${globe.bits.minOf { it.y }}")
        assertTrue("$took", took in 4.0..14.0)
        assertEquals("some of it is gone", 130, globe.papers())
        assertTrue(globe.bits.all { it.lying && it.y > 0.65 })
        globe.seconds(2.0)
        assertFalse("for ever", globe.moving)
        globe.stir(0.8)
        assertTrue(globe.bits.none { it.kind == SnowGlobe.Kind.PAPER && it.lying })
        // Upside down it does not stay up there.
        globe.seconds(20.0)
        globe.lean(0.0, -1.0)
        assertTrue(globe.bits.none { it.lying })
        globe.seconds(20.0)
        assertTrue(globe.bits.filter { it.kind == SnowGlobe.Kind.PAPER }.all { it.lying && it.y < -0.65 })
    }

    /** Looked into in the middle of a snowfall: as many as there would be, all the way down, and none of them out of it. */
    @Test
    fun `it has been snowing for a long time`() {
        for (walls in listOf(DoubleArray(bins) { 1.0 }, screen())) {
            fun made() = SnowGlobe().also {
                it.shape(walls)
                it.level = 0.5
                it.settle()
                it.falling = 1.0
            }
            val waited = made()
            waited.seconds(40.0)
            val at = made()
            at.snowing()
            println("MEASURE ${at.flying} at once, and ${waited.flying} after forty seconds")
            assertEquals(waited.flying.toDouble(), at.flying.toDouble(), waited.flying * 0.25)
            assertEquals(at.flying, at.bits.size)
            val low = walls[bins / 4]
            for (part in 0 until 4) {
                val from = low * (part / 2.0 - 1.0)
                assertTrue("none in the ${part}th of four", at.bits.count { it.y >= from && it.y < from + low / 2 } > at.flying / 12)
            }
            for (bit in at.bits) {
                val i = Math.floorMod(Math.floor(atan2(bit.y, bit.x) / (2 * PI / bins)).toInt(), bins)
                assertTrue(hypot(bit.x, bit.y) < at.top[i])
            }
        }
    }

    /** Never more than there is room for, whatever is asked for. */
    @Test
    fun `there is an end to how many there are`() {
        val globe = SnowGlobe()
        globe.level = 1.0
        globe.settle()
        globe.falling = 1.0
        repeat(10) {
            globe.burst(200)
            globe.stir(1.0)
            globe.seconds(1.0) { assertTrue(globe.bits.size <= SnowGlobe.MOST) }
        }
    }
}
