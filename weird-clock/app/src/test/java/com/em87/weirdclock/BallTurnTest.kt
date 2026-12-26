package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

/** The ball turned a little further than it was painted, against where [Hemisphere.project] puts the places of the earth. */
class BallTurnTest {

    private val size = 960f

    /** Where a point [x] across and [y] down the picture, from −1 to 1, ends up by the net, and where the place there really goes. */
    private fun off(net: FloatArray, x: Double, y: Double, byDeg: Double): Double? {
        val place = Hemisphere.unproject(Hemisphere.View.GLOBE, x, y, 0.0) ?: return null
        val goes = Hemisphere.project(Hemisphere.View.GLOBE, place[0], place[1] + byDeg, 0.0, 0.0)
        // Gone behind the edge.
        if (goes[2] < 0) return null
        val across = (x + 1) / 2 * BallTurn.CELLS
        val down = (y + 1) / 2 * BallTurn.CELLS
        val i = across.toInt().coerceAtMost(BallTurn.CELLS - 1)
        val j = down.toInt().coerceAtMost(BallTurn.CELLS - 1)
        fun knot(ci: Int, cj: Int, k: Int) = net[2 * (cj * (BallTurn.CELLS + 1) + ci) + k].toDouble()
        val fx = across - i
        val fy = down - j
        fun at(k: Int) = (knot(i, j, k) * (1 - fx) + knot(i + 1, j, k) * fx) * (1 - fy) + (knot(i, j + 1, k) * (1 - fx) + knot(i + 1, j + 1, k) * fx) * fy
        return hypot(at(0) - (1 + goes[0]) * size / 2, at(1) - (1 + goes[1]) * size / 2)
    }

    @Test
    fun `everything in the picture goes where it has got to`() {
        for (by in listOf(-3.0, -0.7, 0.25, 1.5, 3.0)) {
            val net = BallTurn.net(by, 0f, 0f, size, FloatArray(BallTurn.NUMBERS))
            var inside = 0.0
            var rim = 0.0
            for (n in -99..99) for (m in -99..99) {
                val far = hypot(n / 100.0, m / 100.0)
                val off = off(net, n / 100.0, m / 100.0, by) ?: continue
                if (far < 0.9) inside = maxOf(inside, off) else rim = maxOf(rim, off)
            }
            println("turned by $by: at most ${"%.2f".format(inside)} points out, and ${"%.2f".format(rim)} at the rim, of a ball $size across")
            assertTrue("$by: $inside points out", inside < 0.25 * abs(by))
            assertTrue("$by: $rim points out at the rim", rim < 1.1 * abs(by))
        }
    }

    @Test
    fun `not turned at all it is the picture`() {
        val net = BallTurn.net(0.0, 10f, 20f, size, FloatArray(BallTurn.NUMBERS))
        var at = 0
        for (row in 0..BallTurn.CELLS) for (column in 0..BallTurn.CELLS) {
            assertEquals(10f + size * column / BallTurn.CELLS, net[at++], 0.001f)
            assertEquals(20f + size * row / BallTurn.CELLS, net[at++], 0.001f)
        }
    }

    @Test
    fun `eastward is to the right, and by as much as it is`() {
        val net = BallTurn.net(1.0, 0f, 0f, size, FloatArray(BallTurn.NUMBERS))
        val middle = 2 * (BallTurn.CELLS / 2 * (BallTurn.CELLS + 1) + BallTurn.CELLS / 2)
        assertEquals(size / 2 * (1 + Math.sin(Math.toRadians(1.0)) * Math.cos(Math.toRadians(Hemisphere.TILT))), net[middle].toDouble(), 0.01)
    }
}
