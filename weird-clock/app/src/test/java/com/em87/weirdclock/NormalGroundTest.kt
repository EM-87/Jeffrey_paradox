package com.em87.weirdclock

import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Ground that is cold is not cloud — see [NormalGround].
 *
 * Until version 40.29 the hour's cloud by night was what was colder than
 * the warmest tenth of its parallel, and in winter all of Siberia is. Held
 * against another satellite's own word for which of it was: Aqua's, on the
 * night of 22 December 2026, over the fifty degrees of longitude it passed
 * within half an hour of the mosaic of 20:00.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NormalGroundTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private fun utc(day: String): Long = DailyImageStore.msOf(day)!!

    /** Twelve worlds of four by two, each month's ground its number and its places apart by tens. */
    private fun made() = NormalGround(ByteArray(12 * 8) { (it / 8 + 1 + 10 * (it % 8)).toByte() }, 4, 2)

    /** A month's own in the middle of it, half of each at the end of it, and round the new year too. */
    @Test
    fun `the ground goes from one month to the next`() {
        fun first(day: String) = made().under(utc(day), 4, 2)[0]
        // The 16th is the middle day of thirty-one.
        assertEquals(1f, first("2026-01-16"), 1e-4f)
        assertEquals(7f, first("2026-07-16"), 1e-4f)
        assertEquals("the last day of April", 4.5f, first("2026-04-30"), 0.02f)
        assertEquals("the first of May", 4.5f, first("2026-05-01"), 0.02f)
        assertEquals("the end of the year is half way back to January", 6.5f, first("2026-12-31"), 0.2f)
        assertEquals(6.5f, first("2027-01-01"), 0.2f)
        // And day by day it takes no step but the one from December to January, which are eleven apart here.
        var last = first("2026-01-16")
        for (day in 1 until 320) {
            val here = made().under(utc("2026-01-16") + day * DailyImageStore.DAY_MS, 4, 2)[0]
            assertTrue("day $day: $last then $here", here >= last && here - last < 0.05f)
            last = here
        }
    }

    /** Between its places it is what is between them, round the back of the world and up to its poles. */
    @Test
    fun `the ground goes from one place to the next`() {
        val own = made().under(utc("2026-01-16"), 4, 2)
        for (i in own.indices) assertEquals(1f + 10 * i, own[i], 1e-3f)
        val fine = made().under(utc("2026-01-16"), 8, 4)
        // Half way between two middles, a quarter each way: of the first
        // row's 1, 11, 21, 31, round the back from 31 to 1.
        assertEquals("over the date line", 1f * 0.75f + 31f * 0.25f, fine[0], 1e-3f)
        assertEquals(1f * 0.75f + 11f * 0.25f, fine[1], 1e-3f)
        assertEquals("and from the other side", 31f * 0.75f + 1f * 0.25f, fine[7], 1e-3f)
        // Down: the first row is past the first middle, so it is the first's; the second a quarter of the way to the next.
        assertEquals(fine[1] + 10f, fine[8 + 1], 1e-3f)
        assertEquals("the last row is the last's", fine[2 * 8 + 1] + 10f, fine[3 * 8 + 1], 1e-3f)
    }

    /** The app's own: Siberia and Tibet in January, and the same places in July. */
    @Test
    fun `it knows which places are cold and when`() {
        val ground = NormalGround.of(context)
        assertNotNull(ground)
        assertSame("read again", ground, NormalGround.of(context))
        val winter = ground!!.under(utc("2026-01-16"), 360, 180)
        val summer = ground.under(utc("2026-07-16"), 360, 180)
        fun FloatArray.at(lat: Double, lon: Double) = this[(90 - lat).toInt() * 360 + (lon + 180).toInt()]
        /** Kelvin, by the grey. */
        fun kelvin(grey: Float) = 309.6 - 0.402 * grey
        println("MEASURE the ground by night, kelvin, January and July: " + listOf(
            Triple("Yakutsk", 62.0, 129.7), Triple("Lhasa", 30.0, 91.0), Triple("Madrid", 40.4, -3.7), Triple("the middle of the Sahara", 23.0, 10.0),
            Triple("Alice Springs", -23.7, 133.9), Triple("the middle of the Pacific", 0.0, -150.0), Triple("the top of Greenland", 72.0, -38.0)
        ).joinToString(" | ") { (name, lat, lon) -> "%s %.0f and %.0f".format(name, kelvin(winter.at(lat, lon)), kelvin(summer.at(lat, lon))) })
        assertEquals("Yakutsk in January", 231.0, kelvin(winter.at(62.0, 129.7)), 5.0)
        assertEquals("and in July", 284.0, kelvin(summer.at(62.0, 129.7)), 5.0)
        assertTrue("Tibet is no colder than the plain under it", winter.at(32.0, 88.0) > winter.at(26.0, 88.0) + 40)
        assertTrue("it is not summer in the south", winter.at(-23.7, 133.9) < summer.at(-23.7, 133.9) - 10)
        assertEquals("the sea at the equator", 295.0, kelvin(winter.at(0.0, -150.0)), 4.0)
        assertTrue(winter.at(72.0, -38.0) > 170)
    }

    private fun pixels(name: String): Triple<Int, Int, IntArray> {
        val raw = javaClass.classLoader!!.getResourceAsStream(name)!!.use { it.readBytes() }
        val picture = BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inScaled = false })!!
        return Triple(picture.width, picture.height, IntArray(picture.width * picture.height).also {
            picture.getPixels(it, 0, picture.width, 0, 0, picture.width, picture.height)
        })
    }

    /** By the other satellite, on a night in December: no cloud over the clear land of Asia, and the high cloud there was still there. */
    @Test
    fun `frozen ground is not cloud and cloud over it is`() {
        val (w, h, infrared) = pixels("nowcoast-ir-2026-12-22T20.jpg")
        // What Aqua found: clear, or a cloud with its top above six and a half kilometres.
        val aqua = pixels("aqua-night-2026-12-22T20.png").third.map { LiveClouds.grey(it) }
        val at = utc("2026-12-22") + 20 * LiveClouds.HOUR_MS
        val blind = LiveClouds.infraredCloud(infrared, w, h)
        val now = LiveClouds.infraredCloud(infrared, w, h, NormalGround.of(context)!!.under(at, w, h))
        fun mean(of: FloatArray, found: Int, north: Double, south: Double): Pair<Double, Int> {
            val there = of.indices.filter { aqua[it] == found && 90 - (it / w + 0.5) * 180.0 / h in south..north && of[it] >= 0f }
            return there.map { of[it].toDouble() }.average() to there.size
        }
        val (clearWas, places) = mean(blind, CLEAR, 70.0, 25.0)
        val clearNow = mean(now, CLEAR, 70.0, 25.0).first
        val (highWas, tops) = mean(blind, HIGH, 70.0, -60.0)
        val highNow = mean(now, HIGH, 70.0, -60.0).first
        println("MEASURE Asia on the night of 22 December, by Aqua: cloud over $places clear places north of 25, %.0f of 255 by the parallel and %.1f by the ground; over $tops with a cloud above six and a half kilometres, %.0f and %.0f".format(clearWas, clearNow, highWas, highNow))
        assertTrue("only $places clear and $tops high", places > 700 && tops > 1000)
        assertTrue("it was no cloud before: $clearWas", clearWas > 60)
        assertTrue("the ground is still cloud: $clearNow", clearNow < 3)
        assertTrue("the cloud went with it: $highWas then $highNow", highNow > 80)
        // And in Australia, where it is summer and the row knows better: the
        // ground by night in December is warmer than that evening's sky let
        // it be seen, and by itself would have put cloud over all of it.
        val (southWas, south) = mean(blind, CLEAR, -10.0, -40.0)
        val southNow = mean(now, CLEAR, -10.0, -40.0).first
        println("MEASURE and over $south clear places from 10 to 40 south, %.1f and %.1f".format(southWas, southNow))
        assertTrue("only $south clear", south > 400)
        assertEquals("cloud over a clear summer's night", southWas, southNow, 1.0)
        assertTrue("$southNow", southNow < 5)
    }

    private companion object {
        const val CLEAR = 80
        const val HIGH = 160
    }
}
