package com.em87.weirdclock

import android.graphics.BitmapFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * The wind between two pictures of the sky — see [CloudWind] — against
 * clouds that were moved here, and so are known to have been, and against
 * the pictures of three hours running: the one in the middle left out and
 * made of the two either side.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CloudWindTest {

    private val w = 360
    private val h = 180

    /** Clouds strewn over the whole world, all of them [east] and [south] of where they were, in pixels; as bytes. */
    private fun strewn(east: Double, south: Double, clear: (x: Int, y: Int) -> Boolean = { _, _ -> false }): ByteArray {
        val random = java.util.Random(5)
        val clouds = List(420) { doubleArrayOf(random.nextDouble() * w, random.nextDouble() * h, 3 + 6 * random.nextDouble(), 60 + 160 * random.nextDouble()) }
        val sky = DoubleArray(w * h)
        for ((x0, y0, wide, thick) in clouds) {
            val reach = (3 * wide).toInt()
            for (y in (y0 + south).toInt() - reach..(y0 + south).toInt() + reach) {
                if (y !in 0 until h) continue
                for (x in (x0 + east).toInt() - reach..(x0 + east).toInt() + reach) {
                    val dx = x - x0 - east
                    val dy = y - y0 - south
                    sky[y * w + Math.floorMod(x, w)] += thick * exp(-(dx * dx + dy * dy) / (2 * wide * wide) * 2)
                }
            }
        }
        return ByteArray(w * h) { if (clear(it % w, it / w)) 0 else sky[it].coerceAtMost(240.0).toInt().toByte() }
    }

    private fun blob(x0: Double, y0: Double): ByteArray = ByteArray(w * h) {
        var dx = abs(it % w - x0)
        if (dx > w / 2) dx = w - dx
        val dy = it / w - y0
        (200 * exp(-(dx * dx + dy * dy) / 60)).toInt().toByte()
    }

    /** How far the wind goes over a place, in pixels. */
    private fun CloudWind.pixels(x: Int, y: Int): Pair<Double, Double> = at((x + 0.5) / w, (y + 0.5) / h) { east, south -> east * w to south * h }

    @Test
    fun `clouds that have all gone the same way are found to have`() {
        for ((east, south) in listOf(2.0 to 0.0, -3.0 to 1.0, 1.5 to -2.0, 6.0 to 0.0)) {
            val wind = CloudWind.between(strewn(0.0, 0.0), strewn(east, south), w, h)!!
            var worst = 0.0
            for (y in 20 until h - 20 step 5) for (x in 0 until w step 5) {
                val (e, s) = wind.pixels(x, y)
                worst = maxOf(worst, abs(e - east), abs(s - south))
            }
            assertTrue("gone $east,$south and found within $worst pixels", worst < 0.6)
        }
    }

    @Test
    fun `with no change there is no wind, and by a clear sky no telling`() {
        val same = CloudWind.between(strewn(0.0, 0.0), strewn(0.0, 0.0), w, h)!!
        val clear = CloudWind.between(ByteArray(w * h), ByteArray(w * h), w, h)!!
        for (wind in listOf(same, clear)) for (y in 0 until h step 7) for (x in 0 until w step 7) {
            val (e, s) = wind.pixels(x, y)
            assertEquals(0.0, e, 1e-6)
            assertEquals(0.0, s, 1e-6)
        }
        // A cloud that was not there before has not come from anywhere, and
        // nobody has to divide by it.
        val come = CloudWind.between(ByteArray(w * h), strewn(0.0, 0.0), w, h)!!
        for (y in 0 until h step 7) for (x in 0 until w step 7) {
            val (e, s) = come.pixels(x, y)
            assertTrue("a wind of $e, $s out of a clear sky", abs(e) < 30 && abs(s) < 30)
        }
    }

    @Test
    fun `a cloud goes across the line down the Pacific like any other`() {
        // Three pixels short of the east end of the map, and three past the west end of it.
        val one = SatelliteClouds.Field(w, h, blob(w - 3.0, 80.0))
        val next = SatelliteClouds.Field(w, h, blob(2.0, 80.0))
        val wind = CloudWind.between(one.cover, next.cover, w, h)!!
        val (e, s) = wind.pixels(w - 1, 80)
        assertEquals("not gone east over the line", 5.0, e, 1.0)
        assertEquals(0.0, s, 0.5)
        val half = HourSky(one, next, wind, 0L, 1000L).at(500L)
        val line = half.over(0.0, 80.5 / h)
        assertTrue("nothing over the line half way: $line", line > 170)
        // As wide as it was, and not a cloud leaving and another coming.
        val wide = (-15..15).count { half.over(Math.floorMod(it, w).toDouble() / w, 80.5 / h) > 100 }
        val was = (-15..15).count { one.over(Math.floorMod(w - 3 + it, w).toDouble() / w, 80.5 / h) > 100 }
        assertTrue("$wide wide half way and $was before", abs(wide - was) <= 2)
    }

    @Test
    fun `what is not to be believed is not asked`() {
        // The left half of both is the same picture, stuck: a satellite that
        // sent nothing. The right half has gone four pixels.
        val was = strewn(0.0, 0.0)
        val gone = strewn(4.0, 0.0)
        val stuck = ByteArray(w * h) { if (it % w in 60 until 180) was[it] else gone[it] }
        val sure = ByteArray(w * h) { if (it % w in 60 until 180) 0 else -1 }
        val asked = CloudWind.between(was, stuck, w, h, sure)!!
        val all = CloudWind.between(was, stuck, w, h)!!
        fun off(wind: CloudWind): Double {
            var sum = 0.0
            var n = 0
            for (y in 40 until h - 40 step 4) for (x in 184 until 196) {
                sum += abs(wind.pixels(x, y).first - 4.0)
                n++
            }
            return sum / n
        }
        assertTrue("beside what is stuck ${off(asked)} pixels off, and ${off(all)} with it believed", off(asked) < 0.5 && off(all) > 2 * off(asked))
    }

    @Test
    fun `it is written down and read back`() {
        val wind = CloudWind.between(strewn(0.0, 0.0), strewn(3.0, -1.0), w, h)!!
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use(wind::write)
        assertTrue("${bytes.size()} bytes", bytes.size() < 20_000)
        val back = CloudWind.read(DataInputStream(ByteArrayInputStream(bytes.toByteArray())))
        for (y in 0 until h step 3) for (x in 0 until w step 3) {
            val (e, s) = wind.pixels(x, y)
            val (f, t) = back.pixels(x, y)
            assertEquals(e, f, 0.01)
            assertEquals(s, t, 0.01)
        }
    }

    @Test
    fun `pictures too small, or not of a size, have none`() {
        assertNull(CloudWind.between(ByteArray(16 * 8), ByteArray(16 * 8), 16, 8))
        assertNull(CloudWind.between(ByteArray(w * h), ByteArray(10), w, h))
        assertNull(CloudWind.between(ByteArray(10), ByteArray(10), w, h))
        // And one that cannot be halved is looked for in as it is.
        assertNotNull(CloudWind.between(ByteArray(45 * 23), ByteArray(45 * 23), 45, 23))
    }

    @Test
    fun `half as fine is the mean of every four`() {
        val p = byteArrayOf(0, 4, -1, -1, 8, 12, -1, -1)
        assertEquals(listOf(6, 255), CloudWind.smaller(p, 4, 2).map { it.toInt() and 0xFF })
    }

    // ------------------------------------------------------- three hours running

    private fun infrared(hour: Int): IntArray {
        val sent = BitmapFactory.decodeStream(javaClass.classLoader!!.getResourceAsStream("nowcoast-ir-2026-11-24T0$hour.jpg"))
        return IntArray(sent.width * sent.height).also { sent.getPixels(it, 0, sent.width, 0, 0, sent.width, sent.height) }
    }

    @Test
    fun `an hour left out is nearer to what it was with the wind than faded, and with either than the hour before`() {
        val wide = LiveClouds.WIDTH
        val high = LiveClouds.HEIGHT
        val skies = (1..5).map { hour ->
            val sent = infrared(hour)
            val kept = LiveClouds.kept(sent, wide, high)
            SatelliteClouds.Field(wide, high, LiveClouds.field(sent, null, wide, high, 0.0, 0.0, kept), kept)
        }
        for (middle in 1..3) {
            val before = skies[middle - 1]
            val after = skies[middle + 1]
            val wind = CloudWind.between(
                CloudWind.smaller(before.cover, wide, high), CloudWind.smaller(after.cover, wide, high),
                wide / 2, high / 2, CloudWind.smaller(before.kept!!, wide, high)
            )
            val carried = off(HourSky(before, after, wind, 0L, 1000L).at(500L), skies[middle])
            val faded = off(HourSky(before, after, null, 0L, 1000L).at(500L), skies[middle])
            val left = off(before, skies[middle])
            println("MEASURE %d o'clock: with the wind %.2f of 255, faded %.2f, the hour before %.2f".format(middle + 1, carried, faded, left))
            assertTrue("with the wind $carried, faded $faded, as it was $left", carried < 0.80 * faded && faded < 0.8 * left)
        }
    }

    @Test
    fun `and an hour not yet come is nearer to what it will be, carried on, than the last there is`() {
        val wide = LiveClouds.WIDTH
        val high = LiveClouds.HEIGHT
        val skies = (1..5).map { hour ->
            val sent = infrared(hour)
            val kept = LiveClouds.kept(sent, wide, high)
            SatelliteClouds.Field(wide, high, LiveClouds.field(sent, null, wide, high, 0.0, 0.0, kept), kept)
        }
        val wind = CloudWind.between(
            CloudWind.smaller(skies[0].cover, wide, high), CloudWind.smaller(skies[1].cover, wide, high),
            wide / 2, high / 2, CloudWind.smaller(skies[0].kept!!, wide, high)
        )
        val sky = HourSky(skies[0], skies[1], wind, 0L, 1000L)
        for (on in 1..3) {
            val carried = off(sky.at(1000L * (1 + on)), skies[1 + on])
            val left = off(skies[1], skies[1 + on])
            println("MEASURE %d h on: carried %.2f of 255, left as it was %.2f".format(on, carried, left))
            assertTrue("$on hours on, carried $carried and left $left", carried < 0.92 * left)
        }
    }

    /** How far one sky is from another within sixty degrees of the equator, by the ground there is. */
    private fun off(sky: Sky.Reading, from: Sky.Reading): Double {
        var sum = 0.0
        var all = 0.0
        for (y in 60 until 300 step 2) {
            val share = cos(Math.toRadians(90 - (y + 0.5) / 2))
            for (x in 0 until 720 step 2) {
                val u = (x + 0.5) / 720
                val v = (y + 0.5) / 360
                val d = (sky.over(u, v) - from.over(u, v)).toDouble()
                sum += share * d * d
                all += share
            }
        }
        return sqrt(sum / all)
    }
}
