package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The days' photographs, one after another, going over the world with the night: see [PhotoDays]. */
class PhotoDaysTest {

    private val day = DailyImageStore.DAY_MS
    private val hour = LiveClouds.HOUR_MS
    private val width = 360
    private val first = 20_000L

    /** Three days, each a picture of one colour: a hundred more of red than the one before. */
    private val pictures = List(3) { SatellitePhoto.Picture(width, 2, IntArray(2 * width) { -1 }) }
    private val days = PhotoDays(first, pictures)
    private val laid = pictures.mapIndexed { n, p -> p to IntArray(2 * width) { (0xFF000000 or (100L * n shl 16)).toInt() } }

    private fun lay(p: SatellitePhoto.Picture?): IntArray? = if (p == null) IntArray(2 * width) { 0xFF0000FF.toInt() } else laid.first { it.first === p }.second

    /** Which day a place is in, a hundred of them to the day. */
    private fun at(ms: Long, x: Int, of: PhotoDays = days): Int = of.laid(of.stepAt(ms), width, ::lay)!![x + width] shr 16 and 0xFF

    /** By the sun, in days from the first instant of the first: noon at Greenwich is half of one in the middle of the map. */
    private fun local(ms: Long, x: Int): Double = ms.toDouble() / day - first + (x + 0.5) / width - 0.5

    /**
     * Where it is day it is in the photograph of that day, all day long; and
     * so for most of the night, up to an hour and a half after midnight and
     * from there on in the next.
     */
    @Test
    fun `every place is in the photograph of its own day`() {
        for (step in 26 until 50) {
            val ms = first * day + step * hour + hour / 2
            for (x in 0 until width) {
                val by = local(ms, x)
                // Counted from half past one at night, which is where a day of these begins.
                val since = by - 1.5 / 24
                val whose = Math.floor(since).toInt()
                val off = Math.min(since - whose, whose + 1 - since) * 24
                if (whose !in 0..2 || off < 0.51) continue
                assertEquals("at $step h, column $x, ${"%.2f".format(by)} days in", 100 * whose, at(ms, x))
            }
        }
    }

    /** The one is faded into the other over an hour's turn, and what is on either side of the line down the Pacific is of one day more on the one side than on the other. */
    @Test
    fun `there is no edge between one day and the next`() {
        for (step in 26 until 50) {
            val row = days.laid(step + first * 24, width, ::lay)!!.map { it shr 16 and 0xFF }
            for (x in 1 until width) assertTrue("a step of ${row[x] - row[x - 1]} at $step h, column $x", Math.abs(row[x] - row[x - 1]) <= 7)
            // The west end of the map and its east end were photographed at
            // the same instant, and are of days with one date apart.
            assertEquals("at $step h over the line", 100.0, (row[width - 1] - row[0]).toDouble(), 7.0)
        }
    }

    /** And it goes from the one to the next an hour's turn at a time, and never the other way. */
    @Test
    fun `the new day comes in with the dark, by as much as the world turns`() {
        var was = days.laid(26 + first * 24, width, ::lay)!!
        for (step in 27 until 50) {
            val now = days.laid(step + first * 24, width, ::lay)!!
            val changed = (0 until width).filter { was[it] != now[it] }
            assertTrue("${changed.size} columns changed at $step h", changed.size in 1..46)
            for (x in changed) {
                assertTrue("back to the day before at column $x", now[x] shr 16 and 0xFF > was[x] shr 16 and 0xFF)
                val clock = (local((first * 24 + step) * hour, x) + 4) % 1.0 * 24
                assertTrue("changed at ${"%.1f".format(clock)} by its own sun", clock in 0.0..3.0)
            }
            was = now
        }
    }

    /** Between two hours it is as it was at the first of them, and so is not made again. */
    @Test
    fun `it is the same for an hour`() {
        val ms = first * day + 30 * hour
        assertEquals(days.stepAt(ms), days.stepAt(ms + hour - 1))
        assertEquals(days.stepAt(ms) + 1, days.stepAt(ms + hour))
        assertEquals("before 1970 too", days.stepAt(-1L), days.stepAt(-hour))
    }

    /** One photograph is itself, and is not copied; and a day there is none of is the map. */
    @Test
    fun `one photograph by itself is that one`() {
        val one = pictures[1]
        assertSame(lay(one), one.laid(one.stepAt(123L), width, ::lay))
        assertEquals("one photograph has steps", one.stepAt(0L), one.stepAt(400 * day))
        val alone = PhotoDays(first, listOf(one))
        for (h in listOf(0, 20, 40, 90)) assertSame(lay(one), alone.laid(alone.stepAt(first * day + h * hour), width, ::lay))
        val gap = PhotoDays(first, listOf(null, one))
        val row = gap.laid(first * 24 + 26, width, ::lay)!!
        assertEquals("not the map where there is no photograph", 0xFF0000FF.toInt(), row[0])
        assertEquals(lay(one)!![0], row[width - 1])
        assertNull("laid with one of them not to be laid", days.laid(first * 24 + 30, width) { null })
    }
}
