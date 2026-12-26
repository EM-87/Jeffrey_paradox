package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * The cloud over the world at any instant, out of the pictures of a few —
 * see [Sky]: that it is each picture when it was taken, and that between
 * them, before them and after them there is no jump.
 */
class SkyTest {

    private val w = 360
    private val h = 180
    private val hour = LiveClouds.HOUR_MS
    private val day = DailyImageStore.DAY_MS

    private fun field(cover: (x: Int, y: Int) -> Double) = SatelliteClouds.Field(w, h, ByteArray(w * h) { cover(it % w, it / w).roundToInt().toByte() })

    private fun cloud(x0: Double, y0: Double) = field { x, y -> 200 * exp(-((x - x0) * (x - x0) + (y - y0) * (y - y0)) / 60) }

    /** Where most of the cloud is along a row of the map, in pixels. */
    private fun middle(sky: Sky.Reading, y: Int): Double {
        var sum = 0.0
        var at = 0.0
        for (x in 0 until w) {
            val c = sky.over((x + 0.5) / w, (y + 0.5) / h)
            sum += c
            at += c * x
        }
        return at / sum
    }

    /** The most that is over any place in the one and not in the other. */
    private fun apart(one: Sky.Reading, other: Sky.Reading): Int {
        var most = 0
        for (y in 0 until h step 3) for (x in 0 until w step 3) {
            most = maxOf(most, abs(one.over((x + 0.5) / w, (y + 0.5) / h) - other.over((x + 0.5) / w, (y + 0.5) / h)))
        }
        return most
    }

    // ------------------------------------------------------------- the hours

    private val one: SatelliteClouds.Field = cloud(100.0, 90.0)
    private val next: SatelliteClouds.Field = cloud(108.0, 90.0)
    private val wind: CloudWind = CloudWind.between(one.cover, next.cover, w, h)!!
    private val between: HourSky = HourSky(one, next, wind, 10 * hour, 11 * hour)

    @Test
    fun `a picture is the same sky at any instant`() {
        assertFalse(one.moves)
        assertSame(one, one.at(0L))
        assertSame(one, one.at(77 * hour))
        assertEquals(200, one.over(100.5 / w, 90.5 / h))
    }

    @Test
    fun `each hour is itself when it was taken`() {
        assertTrue(between.moves)
        assertSame(one, between.at(10 * hour))
        assertSame(next, between.at(11 * hour))
    }

    @Test
    fun `and in between the cloud is on its way`() {
        for (n in 1..9) {
            val sky = between.at(10 * hour + n * hour / 10)
            assertEquals("$n tenths of the way", 100 + 0.8 * n, middle(sky, 90), 0.8)
            // One cloud, as thick as it was, and not two of them half gone.
            val thickest = (0 until w).maxOf { sky.over((it + 0.5) / w, 90.5 / h) }
            assertTrue("$thickest thick at $n tenths", thickest > 185)
        }
    }

    @Test
    fun `it goes on after the last and comes from before the first, for so long and no longer`() {
        assertEquals(112.0, middle(between.at(11 * hour + hour / 2), 90), 1.0)
        assertEquals(116.0, middle(between.at(12 * hour), 90), 1.5)
        assertEquals(96.0, middle(between.at(10 * hour - hour / 2), 90), 1.0)
        val held = between.at(11 * hour + HourSky.CARRY_MS)
        assertEquals(0, apart(held, between.at(11 * hour + HourSky.CARRY_MS + 5 * hour)))
        assertTrue(apart(held, between.at(11 * hour + HourSky.CARRY_MS - hour)) > 5)
        assertEquals(0, apart(between.at(10 * hour - HourSky.CARRY_MS), between.at(10 * hour - 3 * HourSky.CARRY_MS)))
    }

    @Test
    fun `there is no jump anywhere on the way`() {
        var was = between.at(2 * hour)
        for (ms in 2 * hour..20 * hour step hour / 20) {
            val now = between.at(ms)
            assertTrue("${apart(was, now)} of 255 in three minutes, at ${ms / hour.toDouble()} h", apart(was, now) <= 12)
            was = now
        }
    }

    @Test
    fun `with no wind to be known the one turns into the other where it stands`() {
        val still = HourSky(one, next, null, 10 * hour, 11 * hour)
        assertSame(one, still.at(3 * hour))
        assertSame(next, still.at(15 * hour))
        val half = still.at(10 * hour + hour / 2)
        assertEquals((one.over(101.0 / w, 0.5) + next.over(101.0 / w, 0.5)) / 2.0, half.over(101.0 / w, 0.5).toDouble(), 1.0)
    }

    // -------------------------------------------------------------- the days

    /**
     * Four days' photographs of a sky that is as clouded as the clock is
     * late: [thick] by the instant, and each place photographed when it is —
     * so half of a photograph is of an hour of one day and half of the next's.
     */
    private fun days(thick: (days: Double) -> Double) = (0L..3L).map { k -> field { x, _ -> thick(k + DaySky.TAKEN - (x + 0.5) / w) } }

    @Test
    fun `each place is as it was photographed, when it was photographed`() {
        val shot = days { 40 * it }
        val sky = DaySky(0, shot, listOf(null, null, null))
        for (k in 0..3) for (x in 5 until w step 50) {
            val u = (x + 0.5) / w
            val at = ((k + DaySky.TAKEN - u) * day).toLong()
            assertEquals("day $k at $u", shot[k].over(u, 0.5).toDouble(), sky.at(at).over(u, 0.5).toDouble(), 1.0)
        }
    }

    /** Four days' photographs of banks of cloud that go ten pixels a day to the east. */
    private val going: List<SatelliteClouds.Field> = (0L..3L).map { k ->
        field { x, y ->
            val gone = 10 * (k + DaySky.TAKEN - (x + 0.5) / w)
            110 + 100 * Math.sin((x - gone) * 2 * Math.PI / 90) * Math.cos(y / 12.0)
        }
    }

    private val taken: List<CloudWind?> = listOf(0, 1, 2).map { CloudWind.between(going[it].cover, going[it + 1].cover, w, h) }

    @Test
    fun `there is no line where one day's photograph ends and the next begins`() {
        // A day's own has the whole of a day between its two ends, which meet
        // down the Pacific.
        val row = { of: Sky.Reading -> (0 until w).map { of.over((it + 0.5) / w, 0.5 / h) } }
        val alone = row(going[1])
        assertTrue("the two ends of one are ${alone[w - 1]} and ${alone[0]}", abs(alone[w - 1] - alone[0]) > 20)
        for (winds in listOf(taken, listOf(null, null, null))) {
            val sky = DaySky(0, going, winds)
            for (n in 0..20) {
                val now = row(sky.at(((1.1 + n / 24.0) * day).toLong()))
                val steps = (0 until w).map { abs(now[it] - now[(it + 1) % w]) }
                assertTrue("${steps[w - 1]} across the line and ${steps.max()} at most, $n hours on", steps.max() <= 10)
            }
        }
    }

    @Test
    fun `what the wind takes across the Pacific is of the photograph beside it`() {
        val shot = days { 60 * it }
        // Ten pixels a day to the east, everywhere.
        val far = 10.0 / w
        val wind = java.io.ByteArrayOutputStream().let { bytes ->
            java.io.DataOutputStream(bytes).use { on ->
                on.writeShort(2)
                on.writeShort(1)
                repeat(2) {
                    on.writeShort((far * 65536).roundToInt())
                    on.writeShort(0)
                }
            }
            CloudWind.read(java.io.DataInputStream(bytes.toByteArray().inputStream()))
        }
        val sky = DaySky(0, shot, listOf(wind, wind, wind))
        for (n in 0..20) {
            val now = sky.at(((1.1 + n / 24.0) * day).toLong())
            val row = (0 until w).map { now.over((it + 0.5) / w, 0.5) }
            for (x in 0 until w) {
                assertTrue("a step of ${row[x]} to ${row[(x + 1) % w]} at $x, $n hours on", abs(row[x] - row[(x + 1) % w]) <= 3)
            }
        }
    }

    @Test
    fun `turned through the days it does not jump, and before and after them it stands`() {
        val sky = DaySky(0, going, taken)
        var was = sky.at(-day)
        for (n in -24 * 4..24 * 4 * 6) {
            val now = sky.at(n * hour / 4)
            assertTrue("${apart(was, now)} of 255 in a quarter of an hour, at ${n / 4.0} h", apart(was, now) <= 8)
            was = now
        }
        assertEquals(0, apart(going[0], sky.at(0L)))
        assertEquals(0, apart(going[3], sky.at(5 * day)))
    }

    @Test
    fun `and with the wind the banks are where they had got to at any hour`() {
        val sky = DaySky(0, going, taken)
        val faded = DaySky(0, going, listOf(null, null, null))
        for (n in 0..23) {
            val at = 1.1 + n / 24.0
            val truth = field { x, y -> 110 + 100 * Math.sin((x - 10 * at) * 2 * Math.PI / 90) * Math.cos(y / 12.0) }
            val ms = (at * day).toLong()
            val off = apart(sky.at(ms), truth)
            assertTrue("$off of 255 off at $n hours, and ${apart(faded.at(ms), truth)} faded", off <= 12)
        }
    }

    @Test
    fun `the days it takes are the two either side of every place, and one is enough to be a sky`() {
        val one = days { 30.0 }.first()
        val alone = DaySky(20, listOf(one), emptyList())
        assertFalse(alone.moves)
        assertEquals(30, alone.at(3 * day).over(0.3, 0.3))
        for (hours in 0 until 72) {
            val ms = 100 * day + hours * hour
            val first = DaySky.firstFor(ms)
            // Neither end of the map is past the last of the three or before the first.
            assertTrue(ms >= (first + DaySky.TAKEN) * day - 1)
            assertTrue(ms <= (first + 1 + DaySky.TAKEN) * day)
        }
    }

    @Test
    fun `a day nothing is known of is clear`() {
        val shot = days { 90.0 }
        val sky = DaySky(0, listOf(null, shot[1], shot[2]), listOf(null, null))
        assertEquals(0, sky.at(0L).over(0.5, 0.5))
        assertEquals(90, sky.at(2 * day).over(0.5, 0.5))
        assertEquals(45, sky.at(((0.5 + DaySky.TAKEN - 0.5) * day).toLong()).over(0.5, 0.5))
    }

    // -------------------------------------------------- the ones and the others

    @Test
    fun `the hours' sky goes as the days' comes, and neither is asked for with none of it left`() {
        val near = field { _, _ -> 200.0 }
        val far = field { _, _ -> 40.0 }
        fun asking(of: Sky.Reading, who: String) = object : Sky {
            override val moves = true
            override fun at(ms: Long): Sky.Reading {
                asked += who
                return of
            }
        }
        val sky = FarSky(asking(near, "hours"), 10 * hour, 15 * hour, asking(far, "days"))
        fun over(ms: Long): Int {
            asked.clear()
            return sky.at(ms).over(0.5, 0.5)
        }
        for (ms in listOf(10 * hour, 13 * hour, 15 * hour, 19 * hour, 6 * hour)) {
            assertEquals(200, over(ms))
            assertEquals(listOf("hours"), asked)
        }
        for (ms in listOf(27 * hour, -2 * hour, 99 * hour)) {
            assertEquals(40, over(ms))
            assertEquals(listOf("days"), asked)
        }
        assertEquals("half way between the two", 120, over(23 * hour))
        assertEquals(120, over(2 * hour))
        var was = 200
        for (ms in 15 * hour..30 * hour step hour / 10) {
            val now = over(ms)
            assertTrue("from $was to $now", now in was - 4..was)
            was = now
        }
        assertEquals("and to a clear sky with no days", 100, FarSky(near, 10 * hour, 15 * hour, null).at(23 * hour).over(0.5, 0.5))
    }

    private val asked = ArrayList<String>()
}
