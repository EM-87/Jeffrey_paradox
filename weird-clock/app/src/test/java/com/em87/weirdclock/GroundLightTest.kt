package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The sun on the mountains — see [GroundLight] — on a world with one range on
 * it: which side is lit and which is not, by how much, and that a plain and
 * the sea are left as they are.
 */
class GroundLightTest {

    private val size = 256
    private val half = size / 2
    private val disc = DiscProjection(Hemisphere.View.GLOBE, size)
    private val grey = IntArray(size * size) { 0xFF646464.toInt() }

    /** A range from the top to the bottom of the disc, up its middle, [high] metres at its crest and twenty points wide. */
    private fun range(high: Int) = ShortArray(size * size) {
        (500 + maxOf(0, high * (10 - abs(it % size - half)) / 10)).toShort()
    }

    private fun sun(across: Double, up: Double): DoubleArray = doubleArrayOf(cos(Math.toRadians(up)) * across, 0.0, sin(Math.toRadians(up)))

    private fun painted(metres: ShortArray, sun: DoubleArray, step: Int = 1) =
        IntArray((size / step) * (size / step)).also { GroundLight.paint(disc, metres, grey, sun, it, step) }

    /** What the ground is like with the picture over it, out of a hundred of what it was, in the middle row, [off] points across from the crest. */
    private fun over(picture: IntArray, off: Int, across: Int = size): Double {
        val p = picture[across * (across / 2) + across / 2 + off]
        val share = (p ushr 24) / 255.0
        return ((p and 0xFF) * share + 100 * (1 - share))
    }

    @Test
    fun `one side of a range has the sun and the other has not`() {
        // In the disc's own frame the way to the sun is across, down and towards the eye.
        val fromTheRight = painted(range(3000), sun(1.0, 20.0))
        val fromTheLeft = painted(range(3000), sun(-1.0, 20.0))
        for (off in listOf(3, 5, 7)) {
            assertTrue("towards the sun, $off", over(fromTheRight, off) > 115)
            assertTrue("away from it, $off", over(fromTheRight, -off) < 85)
            assertEquals("the other way about", over(fromTheRight, off), over(fromTheLeft, -off), 8.0)
        }
    }

    @Test
    fun `by the law of a surface that leans so`() {
        // 60 metres in a point, which is 25 km at this size: by [GroundLight.RELIEF] and what a coarse disc is given over.
        val sun = sun(1.0, 30.0)
        val picture = painted(range(600), sun)
        val slope = 60.0 / (6_371_000.0 / half) * GroundLight.RELIEF * Math.pow(4.0, 0.3)
        for (off in listOf(-5, 5)) {
            val x = (off + 0.5) / half
            val z = Math.sqrt(1 - x * x)
            val cosZ = x * sun[0] + z * sun[2]
            val rise = -slope * Math.signum(off.toDouble()) * (sun[0] - cosZ * x)
            assertEquals("$off", 100 * (1 - rise / cosZ), over(picture, off), 1.2)
        }
    }

    @Test
    fun `the lower the sun the more of it, and none from straight above`() {
        val by = listOf(12.0, 25.0, 50.0, 90.0).map { over(painted(range(800), sun(1.0, it)), 5) - 100 }
        assertTrue("$by", by[0] > by[1] && by[1] > by[2] && by[2] > by[3])
        assertEquals("straight above", 0.0, by[3], 1.0)
    }

    @Test
    fun `no more and no less than there is to have`() {
        val steep = painted(range(8000), sun(1.0, 8.0))
        assertEquals("the brightest", 100.0 * GroundLight.MOST, over(steep, 5), 1.0)
        assertEquals("the darkest", 100.0 * GroundLight.LEAST, over(steep, -5), 1.0)
    }

    @Test
    fun `a plain, the sea and the night are left alone`() {
        val high = ShortArray(size * size) { 4000 }
        assertTrue("a plain, however high", painted(high, sun(1.0, 10.0)).all { it ushr 24 == 0 })
        // An island in the sea: nothing on the points that are sea, though the slope of its shore is told by them.
        val island = ShortArray(size * size) { if (abs(it % size - half) < 6 && abs(it / size - half) < 6) 1500 else 0 }
        val lit = painted(island, sun(1.0, 20.0))
        assertTrue("the island", lit.any { it ushr 24 != 0 })
        for (at in lit.indices) if (island[at].toInt() == 0) assertEquals("sea at $at", 0, lit[at])
        // And with the sun behind the world only its very edge is in the last of the light.
        val behind = painted(range(3000), doubleArrayOf(0.0, 0.0, -1.0))
        assertEquals("by night", 0, behind.indices.count { behind[it] ushr 24 != 0 && disc.rho[it] < 0.99f })
    }

    @Test
    fun `a part of it at a time and half as fine are the same picture`() {
        val metres = ShortArray(size * size) { (800 + 600 * sin(it % size / 5.0) * cos(it / size / 7.0)).toInt().toShort() }
        val colours = IntArray(size * size) { (0xFF shl 24) or ((it * 7919) and 0xFFFFFF) }
        val sun = sun(0.6, 25.0)
        val whole = IntArray(size * size).also { GroundLight.paint(disc, metres, colours, sun, it) }
        val strip = IntArray(size * 32)
        for (top in 0 until size step 32) {
            GroundLight.paint(disc, metres, colours.copyOfRange(top * size, (top + 32) * size), sun, strip, 1, top, 32)
            for (n in strip.indices) assertEquals("$top/$n", whole[top * size + n], strip[n])
        }
        val coarse = IntArray(half * half).also { GroundLight.paint(disc, metres, colours, sun, it, 2) }
        for (y in 0 until half) for (x in 0 until half) assertEquals("$x,$y", whole[2 * (y * size + x)], coarse[y * half + x])
    }
}
