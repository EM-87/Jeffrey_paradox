package com.em87.weirdclock

import android.graphics.BitmapFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Cloud read off the weather satellites, hour by hour.
 *
 * Asked for as "the clouds moving in real time", and what there is to
 * move them with is two pictures an hour: one of temperature, and one
 * by daylight that is black over half the world. So the rules that turn
 * them into cloud are held here against the only thing there is to hold
 * them against: the day's photograph, on the one morning all three were
 * had of the same places within the hour — the frames of one to five
 * o'clock UTC on 24 November 2026, and the photograph of that day as
 * far as it had got by six, from sixty-five degrees east to the date
 * line. All eleven are beside the tests as the services sent them.
 *
 * And the service's own word for which hour a frame is of, in the four
 * forms it was heard to give that morning.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiveCloudsTest {

    private fun pixels(name: String): Triple<Int, Int, IntArray> {
        val raw = javaClass.classLoader!!.getResourceAsStream(name)!!.use { it.readBytes() }
        val picture = BitmapFactory.decodeByteArray(raw, 0, raw.size)!!
        val out = IntArray(picture.width * picture.height)
        picture.getPixels(out, 0, picture.width, 0, 0, picture.width, picture.height)
        return Triple(picture.width, picture.height, out)
    }

    private fun frame(hour: Int) = pixels("nowcoast-ir-2026-11-24T%02d.jpg".format(hour))

    private fun seen(hour: Int) = pixels("nowcoast-vis-2026-11-24T%02d.jpg".format(hour))

    /** A frame as cloud by its infrared alone. */
    private fun cold(sent: IntArray, w: Int, h: Int): ByteArray = LiveClouds.field(sent, null, w, h, 0.0, 0.0)

    /** An hour as cloud by both its pictures, with the sun where it stood. */
    private fun both(hour: Int): ByteArray {
        val (w, h, infrared) = frame(hour)
        val sun = Hemisphere.subsolar(at(hour))
        return LiveClouds.field(infrared, seen(hour).third, w, h, sun[0], sun[1])
    }

    private fun at(hour: Int): Long = DailyImageStore.msOf("2026-11-24")!! + hour * LiveClouds.HOUR_MS

    private fun grey(g: Int) = (0xFF shl 24) or (g shl 16) or (g shl 8) or g

    // ------------------------------------------------------------ the asking

    /** The request is the whole world and carries no place and no person. */
    @Test
    fun `the request is for the whole world, the newest frame or an hour's`() {
        val newest = LiveClouds.url()
        assertTrue(newest, newest.startsWith("https://nowcoast.noaa.gov/geoserver/satellite/wms?"))
        assertTrue(newest, "layers=global_longwave_imagery_mosaic" in newest)
        assertTrue(newest, "bbox=-90,-180,90,180" in newest)
        assertTrue(newest, "width=720&height=360" in newest)
        assertTrue(newest, "format=image/jpeg" in newest)
        assertFalse("the newest frame is asked for by an hour: $newest", "time=" in newest)
        val five = LiveClouds.url(at(5))
        assertTrue(five, five.endsWith("&time=2026-11-24T05:00:00.000Z"))
        assertEquals(newest, five.substringBefore("&time="))
        // And the question that comes first is the same one, the size of a stamp.
        val ask = LiveClouds.ask()
        assertTrue(ask, "width=16&height=8" in ask)
        assertFalse(ask, "time=" in ask)
        assertEquals(newest.replace("width=720&height=360", "width=16&height=8"), ask)
        // The visible picture of an hour is the same request of the other layer.
        assertEquals(
            five.replace("global_longwave_imagery_mosaic", "global_visible_imagery_mosaic"),
            LiveClouds.visible(at(5))
        )
        assertTrue(LiveClouds.visible(at(5)) != five)
    }

    /**
     * The four things the service was heard to say, word for word, and
     * what each makes of the frame beside it.
     */
    @Test
    fun `the hour of a frame is the one the service names`() {
        val layer = "(satellite:global_longwave_imagery_mosaic)"
        // Nothing asked: the newest, and it says which.
        assertEquals(
            at(5),
            LiveClouds.frameTime("99 Default value used: time=2026-11-24T05:00:00.000Z ISO8601 $layer", null)
        )
        // An hour it has: nothing said, and it is that hour's.
        assertEquals(at(4), LiveClouds.frameTime(null, at(4)))
        assertEquals(at(4), LiveClouds.frameTime("", at(4)))
        // An hour it has not, near one it has: the one it names, not the one asked for.
        assertEquals(
            at(1),
            LiveClouds.frameTime("99 Nearest value used: time=2026-11-24T01:00:00.000Z ISO8601 $layer", at(0))
        )
        // An hour nowhere near anything: no frame.
        assertEquals(
            null,
            LiveClouds.frameTime("99 No nearest value found on satellite:global_longwave_imagery_mosaic: time", at(-1))
        )
        // Nothing asked and nothing said: a picture of no hour anybody can name.
        assertEquals(null, LiveClouds.frameTime(null, null))
        // And something said that is not this: not guessed at.
        assertEquals(null, LiveClouds.frameTime("110 Response is stale", at(3)))
        // The hour as the service's list of hours writes it, without the thousandths.
        assertEquals(at(5), LiveClouds.frameTime("99 Default value used: time=2026-11-24T05:00:00Z ISO8601", null))
        // Not only whole hours, and not only this month.
        assertEquals(
            DailyImageStore.msOf("2027-03-01")!! - 30 * 60_000L,
            LiveClouds.frameTime("99 Nearest value used: time=2027-02-28T23:30:00.000Z ISO8601", null)
        )
        assertEquals("2026-11-24T05:00:00.000Z", LiveClouds.stamp(at(5)))
        assertEquals("2027-02-28T23:30:00.000Z", LiveClouds.stamp(DailyImageStore.msOf("2027-03-01")!! - 30 * 60_000L))
    }

    // -------------------------------------------------------------- the rule

    /** No cloud up to the low mark above the clear sky, the thickest from the high one, and no step between. */
    @Test
    fun `cloud is how much colder than the clear sky of its own row`() {
        val clear = 60f
        // Forty degrees from the equator, where the thickest is 120 over it.
        val here = 40.0
        val high = 120
        assertEquals(high.toDouble(), LiveClouds.high(here), 1e-9)
        assertEquals(0, LiveClouds.cover(60, clear, here))
        assertEquals(0, LiveClouds.cover(60 + LiveClouds.LOW, clear, here))
        assertTrue(LiveClouds.cover(60 + LiveClouds.LOW + 8, clear, here) > 0)
        assertEquals(SatelliteClouds.THICKEST, LiveClouds.cover(60 + high, clear, here))
        assertEquals(SatelliteClouds.THICKEST, LiveClouds.cover(239, clear, here))
        // Half way between the marks is half the thickest.
        val half = LiveClouds.cover(60 + (LiveClouds.LOW + high) / 2, clear, here)
        assertTrue("half way is $half", Math.abs(half - SatelliteClouds.THICKEST / 2) <= 3)
        // And no corner at either mark: thin cloud stays thin and thick
        // cloud is thick before the mark, which a straight line between
        // them would not have — a quarter of the way is under a fifth of
        // the thickest, three quarters is over four fifths.
        val span = high - LiveClouds.LOW
        val quarter = LiveClouds.cover(60 + LiveClouds.LOW + span / 4, clear, here)
        val threeQuarters = LiveClouds.cover(60 + LiveClouds.LOW + 3 * span / 4, clear, here)
        assertTrue("a quarter of the way is $quarter", quarter < SatelliteClouds.THICKEST / 5)
        assertTrue("three quarters of the way is $threeQuarters", threeQuarters > SatelliteClouds.THICKEST * 4 / 5)
        var last = 0
        for (g in 0 until LiveClouds.NO_DATA) {
            val c = LiveClouds.cover(g, clear, here)
            assertTrue("cloud thinned as it got colder at $g", c >= last)
            assertTrue("a step of ${c - last} at $g", c - last <= 6)
            last = c
        }
        // The same grey is cloud over the tropics and clear sky by the pole.
        assertTrue(LiveClouds.cover(134, 60f, here) > 120)
        assertEquals(0, LiveClouds.cover(134, 126f, here))
        // A place the mosaic has nothing for is not the coldest cloud there is.
        assertEquals(0, LiveClouds.cover(LiveClouds.NO_DATA, clear, here))
        assertEquals(0, LiveClouds.cover(255, clear, here))
        assertEquals(0, LiveClouds.cover(200, Float.NaN, here))
    }

    /**
     * The same cold is more of a cloud the further from the equator, for the
     * air goes up less there and the thickest cloud is less cold; as far
     * north as south. And so it is in a picture, row by row.
     */
    @Test
    fun `the same cold is more cloud the further from the equator it is`() {
        fun at(latitude: Double) = LiveClouds.cover(60 + 80, 60f, latitude)
        val belts = listOf(0.0, 15.0, 30.0, 45.0, 60.0).map(::at)
        for ((nearer, further) in belts.zipWithNext()) assertTrue("$belts", further >= nearer + 12)
        for (latitude in listOf(15.0, 37.5, 60.0)) assertEquals(at(latitude), at(-latitude))
        assertEquals("at sixty degrees that is the thickest there is", SatelliteClouds.THICKEST, at(60.0))
        // As far as the mosaic goes there is thin cloud and thick all the same.
        assertTrue("${LiveClouds.high(73.0)}", LiveClouds.high(73.0) - LiveClouds.LOW > 40)

        // A band of one cold down the whole of a world of one clear sky.
        val w = 72
        val h = 36
        val grey = 0xFF000000.toInt()
        val world = IntArray(w * h) { i -> (if (i % w in 30..33) 140 else 60).let { grey or (it shl 16) or (it shl 8) or it } }
        val cloud = LiveClouds.infraredCloud(world, w, h)
        for (y in 0 until h) assertEquals("row $y", at(90 - (y + 0.5) * 5).toFloat(), cloud[y * w + 31], 0f)
    }

    /**
     * And it is about as much as there is seen to be when the sun comes up:
     * the infrared of one o'clock and of two wherever it was night then,
     * against the visible picture of three hours later wherever there was
     * sun by then. By one rule for every latitude there was four times the
     * cloud in the tropics and a fifth of it in the southern ocean; these
     * two mornings had no part in the numbers of the one there is.
     */
    @Test
    fun `the cloud of the night is the cloud of the morning after, in the tropics and out of them`() {
        class Belt(val from: Double, val until: Double) {
            var seen = 0.0
            var one = 0.0
            var now = 0.0
            var n = 0
        }
        val tropics = Belt(-20.0, 20.0)
        val ocean = Belt(-62.0, -45.0)
        val seen = ArrayList<Int>()
        val one = ArrayList<Int>()
        val now = ArrayList<Int>()
        for (hour in 1..2) {
            val (w, h, infrared) = frame(hour)
            val visible = seen(hour + 3).third
            val clear = LiveClouds.clearSky(infrared, w, h)
            val then = Hemisphere.subsolar(at(hour))
            val later = Hemisphere.subsolar(at(hour + 3))
            for (y in 0 until h) {
                val latitude = 90.0 - (y + 0.5) * 180.0 / h
                if (Math.abs(latitude) > 62.0 || clear[y].isNaN()) continue
                for (x in 0 until w) {
                    val i = y * w + x
                    val longitude = -180.0 + (x + 0.5) * 360.0 / w
                    fun sun(over: DoubleArray): Double {
                        val a = Math.toRadians(latitude)
                        val b = Math.toRadians(over[0])
                        return Math.sin(a) * Math.sin(b) + Math.cos(a) * Math.cos(b) * Math.cos(Math.toRadians(longitude - over[1]))
                    }
                    val high = sun(later)
                    if (sun(then) > -0.05 || high < 0.27) continue
                    val g = LiveClouds.grey(infrared[i])
                    val v = LiveClouds.grey(visible[i])
                    if (g >= LiveClouds.NO_DATA || v >= LiveClouds.NO_DATA) continue
                    seen += LiveClouds.seen(v, high)
                    // What there was of it by one rule for all of them is the one at forty degrees.
                    one += LiveClouds.cover(g, clear[y], 40.0)
                    now += LiveClouds.cover(g, clear[y], latitude)
                    for (belt in listOf(tropics, ocean)) if (latitude >= belt.from && latitude < belt.until) {
                        belt.seen += seen.last()
                        belt.one += one.last()
                        belt.now += now.last()
                        belt.n++
                    }
                }
            }
        }
        val before = correlation(one, seen)
        val after = correlation(now, seen)
        println("MEASURE the night against the morning, 24 Nov 2026, ${seen.size} places: r %.3f by one rule and %.3f by latitude; ".format(before, after) +
            listOf("tropics" to tropics, "southern ocean" to ocean).joinToString { (name, b) -> "%s %.1f and %.1f of %.1f in %d".format(name, b.one / b.n, b.now / b.n, b.seen / b.n, b.n) })
        assertTrue("only ${tropics.n} and ${ocean.n} places", tropics.n > 6_000 && ocean.n > 900)
        assertTrue("it agrees no better: $before and then $after", after > before + 0.03)
        for (belt in listOf(tropics, ocean)) {
            val off = Math.abs(belt.now - belt.seen)
            assertTrue("${belt.from}: ${belt.one / belt.n} and ${belt.now / belt.n} of ${belt.seen / belt.n}", off < 0.9 * Math.abs(belt.one - belt.seen))
        }
        assertTrue("there is twice the cloud in the tropics yet", tropics.now < 0.6 * tropics.one)
    }

    /**
     * A row's clear sky is its darkest tenth, counted over what the row
     * has, and taken with its neighbours'.
     */
    @Test
    fun `the clear sky of a row is the darkest tenth of what it has`() {
        val w = 360
        val h = 180
        // Every row the same: ninety greys from 50 up, four of each. A
        // tenth of the way up three hundred and sixty is the thirty-
        // seventh, which is the first of the tenth grey: 59.
        val even = IntArray(w * h) { grey(50 + (it % w) % 90) }
        val all = LiveClouds.clearSky(even, w, h)
        for (y in 0 until h) assertEquals("row $y", 59f, all[y], 0.001f)

        // Half of every row missing: the tenth is a tenth of what is left,
        // and nothing that is missing is counted as the coldest thing there.
        val halved = IntArray(w * h) { if ((it % w) < 180) grey(50 + (it % w) % 90) else grey(255) }
        assertEquals(59f, LiveClouds.clearSky(halved, w, h)[90], 0.001f)

        // A row with a quarter of itself or less is not asked.
        val thin = even.copyOf()
        for (x in 0 until w) {
            if (x >= 90) thin[40 * w + x] = grey(250)
            if (x >= 91) thin[41 * w + x] = grey(250)
        }
        val asked = LiveClouds.clearSky(thin, w, h)
        assertTrue("a row with a quarter of itself was asked", asked[40].isNaN())
        assertFalse("a row with a pixel more than a quarter was not", asked[41].isNaN())

        // Two skies, a warm one below a cold one: each row keeps its own,
        // and between them the answer is taken over eight degrees either way.
        val two = IntArray(w * h) { grey((if (it / w < 90) 120 else 50) + (it % w) % 90) }
        val both = LiveClouds.clearSky(two, w, h)
        assertEquals(129f, both[40], 0.001f)
        assertEquals(59f, both[140], 0.001f)
        assertEquals("eight degrees is eight rows here", 129f, both[81], 0.001f)
        assertTrue("the row at the join is ${both[90]}", both[90] > 59f && both[90] < 129f)
        assertEquals(59f, both[98], 0.001f)
        for (y in 82..98) assertTrue("the join is not a slope at $y", both[y] <= both[y - 1])

        // A picture that is not the size it says is nobody's sky.
        assertTrue(LiveClouds.clearSky(IntArray(10), 4, 4).all { it.isNaN() })
    }

    /**
     * The cloud is handed over towards where the mosaic stops, and only
     * there: none of it within a degree of the end, all of it five
     * degrees in, Hermite's curve between — at a degree a row, 0, 40,
     * 128, 215 and 255 out of 255 one to five rows in.
     */
    @Test
    fun `the cloud thins towards the end of the mosaic`() {
        val w = 360
        val h = 180
        // Nothing for the top twenty rows, everything below.
        val top = IntArray(w * h) { if (it / w < 20) grey(255) else grey(80) }
        val kept = LiveClouds.kept(top, w, h)
        fun share(y: Int, x: Int = 100) = kept[y * w + x].toInt() and 0xFF
        for (y in 0 until 20) assertEquals("a row with nothing kept its cloud", 0, share(y))
        assertEquals(listOf(0, 40, 128, 215, 255), (20..24).map { share(it) })
        assertEquals(255, share(100))
        // The bottom of the picture is the pole and not an end: nothing is taken off it.
        assertEquals(255, share(h - 1))
        // White in the middle of the picture, reaching neither end, is the
        // coldest cloud there is and not an end: nothing taken off round it.
        val storm = IntArray(w * h) { if (it / w in 60..62 && it % w in 100..110) grey(255) else grey(80) }
        val round = LiveClouds.kept(storm, w, h)
        assertTrue("an end round a storm", round.all { (it.toInt() and 0xFF) == 255 })
        // Nothing that reaches the end only round the back of the world —
        // a tongue from a notch at the left edge, running off it and in
        // again at the right — is nothing all the same.
        val hooked = IntArray(w * h) { i ->
            val y = i / w
            val x = i % w
            val notchHere = y < 40 && x in 0..2
            val tongue = y in 38..39 && (x <= 2 || x >= w - 12)
            if (y < 20 || notchHere || tongue) grey(255) else grey(80)
        }
        val tongue = LiveClouds.kept(hooked, w, h)
        assertEquals("the tongue round the back is not nothing", 0, tongue[38 * w + (w - 6)].toInt() and 0xFF)

        // But a notch of nothing down from the end is an end on every side of it.
        val notch = IntArray(w * h) { if (it / w < 20 || (it / w < 40 && it % w in 100..110)) grey(255) else grey(80) }
        val bitten = LiveClouds.kept(notch, w, h)
        fun beside(y: Int, x: Int) = bitten[y * w + x].toInt() and 0xFF
        assertEquals(0, beside(40, 105))
        assertEquals(255, beside(44, 105))
        assertEquals(0, beside(30, 99))
        assertTrue(beside(30, 96) in 1..254)
    }

    // ------------------------------------------------- against a real frame

    /**
     * The frame of five o'clock as cloud: where it has any, how much,
     * and that it runs out where the mosaic does.
     */
    @Test
    fun `a real frame is cloud between the ends of the mosaic and nothing beyond`() {
        val (w, h, sent) = frame(5)
        assertEquals(LiveClouds.WIDTH, w)
        assertEquals(LiveClouds.HEIGHT, h)
        val clear = LiveClouds.clearSky(sent, w, h)
        val field = cold(sent, w, h)
        fun row(latitude: Double) = ((90.0 - latitude) / 180.0 * h).toInt()
        // The clear sky is dark at the equator and pale towards the poles.
        println(
            "MEASURE the clear sky of 05:00 UTC, 24 Nov 2026, as a grey: " +
                listOf(70, 60, 40, 20, 0, -20, -40, -60, -70).joinToString(" | ") { "$it: %.0f".format(clear[row(it.toDouble())]) }
        )
        assertTrue(clear[row(0.0)] < 80f)
        assertTrue(clear[row(65.0)] > clear[row(0.0)] + 30f)
        assertTrue(clear[row(-65.0)] > clear[row(0.0)] + 30f)
        // The mosaic has nothing past seventy-three degrees, and says so by being white.
        assertTrue(clear[row(76.0)].isNaN() && clear[row(-76.0)].isNaN())
        assertFalse(clear[row(70.0)].isNaN() || clear[row(-70.0)].isNaN())
        var beyond = 0
        var seen = 0
        var cloudy = 0
        var weight = 0.0
        var cloudWeight = 0.0
        for (y in 0 until h) {
            val latitude = 90.0 - (y + 0.5) * 180.0 / h
            val area = Math.cos(Math.toRadians(latitude))
            for (x in 0 until w) {
                val c = field[y * w + x].toInt() and 0xFF
                if (Math.abs(latitude) > 73.0) {
                    if (c > 0) beyond++
                    continue
                }
                if (LiveClouds.grey(sent[y * w + x]) >= LiveClouds.NO_DATA) continue
                seen++
                weight += area
                if (c > 40) {
                    cloudy++
                    cloudWeight += area
                }
            }
        }
        val share = 100.0 * cloudWeight / weight
        println("MEASURE the infrared of 05:00 UTC as cloud: %.1f%% of what the mosaic sees, by area ($cloudy of $seen pixels), $beyond pixels beyond 73 degrees".format(share))
        assertEquals("cloud where the mosaic has nothing", 0, beyond)
        assertTrue("$share% of the world under cloud", share in 15.0..35.0)
        // And handed over towards the end: none of it in the first degree
        // — two rows here — some two and a half degrees in, all of it
        // past five.
        val kept = LiveClouds.kept(sent, w, h)
        val last = (0 until h).first { !clear[it].isNaN() }
        assertTrue("the mosaic starts at row $last", last in 30..38)
        fun share(y: Int) = kept[y * w + w / 2].toInt() and 0xFF
        assertEquals(0, share(last))
        assertTrue(share(last + 4) in 1..254)
        assertEquals(255, share(last + 10))
        assertEquals(255, share(h / 2))
    }

    /** Pearson's, for two lists of the same length. */
    private fun correlation(a: List<Int>, b: List<Int>): Double {
        val ma = a.average()
        val mb = b.average()
        var sab = 0.0
        var saa = 0.0
        var sbb = 0.0
        for (i in a.indices) {
            sab += (a[i] - ma) * (b[i] - mb)
            saa += (a[i] - ma) * (a[i] - ma)
            sbb += (b[i] - mb) * (b[i] - mb)
        }
        return sab / Math.sqrt(saa * sbb)
    }

    /**
     * The marks held to the photograph, which had no part in setting them:
     * they are the visible picture's of four days of the year's four
     * seasons — see [LiveClouds.LOW] — and this is the 24th of November.
     * They are for the night, when it is the infrared that is seen, and at
     * half past ten in the morning they find a little less than there is.
     *
     * The satellite that takes the photograph crosses the equator at
     * half past ten of the morning below it, so at any hour UTC there is
     * one strip of the world it is over: the one where it is half past
     * ten. Fifteen degrees of longitude for each of the five frames,
     * between forty-five north and south, and in each the cloud this
     * rule reads off the frame against the cloud [SatelliteClouds.veil]
     * reads off the photograph, pixel for pixel.
     */
    @Test
    fun `the infrared finds as much cloud as the photograph does, in the same hour and place`() {
        val (pw, ph, photograph) = pixels("gibs-clouds-2026-11-24-part.jpg")
        val allLive = ArrayList<Int>()
        val allPhoto = ArrayList<Int>()
        val lines = ArrayList<String>()
        for (hour in 1..5) {
            val (w, h, sent) = frame(hour)
            assertEquals(pw, w)
            assertEquals(ph, h)
            val field = cold(sent, w, h)
            val centre = (10.5 - hour) * 15.0
            val live = ArrayList<Int>()
            val photo = ArrayList<Int>()
            var both = 0
            var liveOnly = 0
            var photoOnly = 0
            for (y in h / 4 until 3 * h / 4) for (x in 0 until w) {
                val longitude = -180.0 + (x + 0.5) * 360.0 / w
                if (Math.abs(longitude - centre) > 7.5) continue
                val i = y * w + x
                val p = photograph[i]
                val there = maxOf((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF) > SatelliteClouds.NO_DATA
                if (!there || LiveClouds.grey(sent[i]) >= LiveClouds.NO_DATA) continue
                val a = field[i].toInt() and 0xFF
                val b = SatelliteClouds.veil(p)
                live += a
                photo += b
                if (a > 40 && b > 40) both++ else if (a > 40) liveOnly++ else if (b > 40) photoOnly++
            }
            assertTrue("only ${live.size} pixels in the strip of $hour o'clock", live.size > 4_000)
            val r = correlation(live, photo)
            val n = live.size.toDouble()
            lines += "%02d:00 at %.1f E: r %.2f, mean %.0f against %.0f, both %.0f%% infrared only %.0f%% photograph only %.0f%%"
                .format(hour, centre, r, live.average(), photo.average(), 100 * both / n, 100 * liveOnly / n, 100 * photoOnly / n)
            // Two instruments, not two copies: but never strangers.
            assertTrue("the strip of $hour o'clock agrees at $r", r > 0.25)
            allLive += live
            allPhoto += photo
        }
        val r = correlation(allLive, allPhoto)
        val mine = allLive.average()
        val theirs = allPhoto.average()
        println("MEASURE infrared against photograph, 24 Nov 2026: " + lines.joinToString(" | "))
        println("MEASURE all five strips, ${allLive.size} pixels: r %.2f, mean cloud %.1f by infrared against %.1f by photograph".format(r, mine, theirs))
        assertTrue("over the five strips the two agree at $r", r > 0.45)
        // As much cloud as the photograph's rule finds, to within a third of it.
        assertTrue("$mine by infrared against $theirs by photograph", Math.abs(mine - theirs) < theirs / 3)
    }

    // ------------------------------------------------------ the visible one

    /** Cloud by daylight is how bright a place would be with the sun overhead, between two marks, with no step. */
    @Test
    fun `by daylight cloud is how bright a place is`() {
        fun seen(g: Int) = LiveClouds.seen(g, 1.0)
        assertEquals(0, seen(0))
        assertEquals(0, seen(60))
        assertEquals(0, seen(LiveClouds.SEEN_LOW))
        assertTrue(seen(LiveClouds.SEEN_LOW + 9) > 0)
        assertEquals(SatelliteClouds.THICKEST, seen(LiveClouds.WHITE))
        assertEquals(SatelliteClouds.THICKEST, seen(239))
        val half = seen((LiveClouds.SEEN_LOW + LiveClouds.WHITE) / 2)
        assertTrue("half way is $half", Math.abs(half - SatelliteClouds.THICKEST / 2) <= 3)
        // The same curve as the infrared's, with no corner at either mark.
        val span = LiveClouds.WHITE - LiveClouds.SEEN_LOW
        val quarter = seen(LiveClouds.SEEN_LOW + span / 4)
        val threeQuarters = seen(LiveClouds.SEEN_LOW + 3 * span / 4)
        assertTrue("a quarter of the way is $quarter", quarter < SatelliteClouds.THICKEST / 5)
        assertTrue("three quarters of the way is $threeQuarters", threeQuarters > SatelliteClouds.THICKEST * 4 / 5)
        for (cosine in listOf(1.0, 0.6, 0.3, 0.15)) {
            var last = 0
            for (g in 0 until LiveClouds.NO_DATA) {
                val c = LiveClouds.seen(g, cosine)
                assertTrue("cloud thinned as it got brighter at $g", c >= last)
                last = c
            }
            assertEquals(SatelliteClouds.THICKEST, last)
            // The white the service paints a place it has nothing for is not the brightest cloud.
            assertEquals(0, LiveClouds.seen(LiveClouds.NO_DATA, cosine))
            assertEquals(0, LiveClouds.seen(255, cosine))
        }
    }

    /**
     * A cloud is the same cloud whatever the height of the sun. Made up, by
     * the two-stream answer: cloud of thickness x throws back x/(μ + x) of
     * the light, of which there is μ, and the picture's grey is the root of
     * it. Put overhead, every one of them is x/(1 + x), to a thousandth.
     * Thin cloud is as bright with the sun low as overhead, and thick
     * cloud by the root of how much of the sun there is.
     */
    @Test
    fun `a cloud is the same cloud with the sun low as with it overhead`() {
        val white = LiveClouds.WHITE.toDouble()
        // The grey as a number with its fractions: what a picture would
        // have if its greys were not whole ones.
        fun overhead(grey: Double, cosine: Double): Double {
            // The rule is asked at the two whole greys either side.
            val low = Math.floor(grey).toInt()
            val part = grey - low
            return LiveClouds.overhead(low, cosine) * (1 - part) + LiveClouds.overhead(low + 1, cosine) * part
        }
        for (x in listOf(0.05, 0.2, 0.5, 1.0, 3.0, 10.0)) {
            val want = white * Math.sqrt(x / (1 + x))
            for (cosine in listOf(1.0, 0.8, 0.5, 0.35, 0.25, 0.15)) {
                val grey = white * Math.sqrt(cosine * x / (cosine + x))
                assertEquals("cloud $x thick with the sun at $cosine", want, overhead(grey, cosine), want * 0.02)
            }
        }
        // Overhead already, nothing is done.
        for (g in 0..LiveClouds.WHITE) assertEquals(g.toDouble(), LiveClouds.overhead(g, 1.0), 1e-9)
        // Brighter than all of the light there is, and it is all of it.
        assertEquals(white, LiveClouds.overhead(200, 0.2), 0.0)
        // And the other way about: the grey at which it starts to be cloud.
        for (cosine in listOf(1.0, 0.7, 0.4, 0.2, 0.12)) {
            assertEquals(LiveClouds.SEEN_LOW.toDouble(), overhead(LiveClouds.least(cosine), cosine), 0.5)
            assertEquals(0, LiveClouds.seen(Math.floor(LiveClouds.least(cosine)).toInt(), cosine))
            assertTrue(LiveClouds.seen(Math.ceil(LiveClouds.least(cosine)).toInt() + 12, cosine) > 0)
        }
    }

    /**
     * And the same cloud from in front of the sun as from behind it: the
     * light a thick cloud throws towards a satellite, out of what it would
     * if it threw it every way alike, worked out again beside the rule at
     * three places of the southern Indian Ocean as Himawari sees them at
     * 11:00 on 13 December, and then what it is as the satellite goes
     * round to the sun's own side.
     */
    @Test
    fun `a cloud is the same cloud seen against the sun`() {
        fun worked(sun: Double, view: Double, turned: Double): Double {
            val once = 11.1 * Math.exp(-0.087 * turned) + 1.1 * Math.exp(-0.014 * turned)
            return (3.944 - 2.5 * (sun + view) + 10.664 * sun * view + once) / (4 * (sun + view))
        }
        assertEquals(1.62, LiveClouds.thrown(0.37, 0.26, 50.0), 0.01)
        assertEquals(1.90, LiveClouds.thrown(0.30, 0.23, 51.0), 0.01)
        for (sun in listOf(0.15, 0.4, 0.9)) for (view in listOf(0.1, 0.5, 1.0)) {
            // As the rule has it, neither of the two lower than eleven and a half degrees up.
            for (turned in listOf(20.0, 40.0, 55.0)) assertEquals(worked(maxOf(sun, 0.2), maxOf(view, 0.2), turned), LiveClouds.thrown(sun, view, turned), 1e-9)
            // From the side and from behind, every way alike; and half way there, the root of it.
            assertEquals(1.0, LiveClouds.thrown(sun, view, 85.0), 0.0)
            assertEquals(1.0, LiveClouds.thrown(sun, view, 180.0), 0.0)
            assertEquals(Math.sqrt(worked(maxOf(sun, 0.2), maxOf(view, 0.2), 70.0)), LiveClouds.thrown(sun, view, 70.0), 1e-9)
            var last = LiveClouds.thrown(sun, view, 50.0)
            for (turned in 51..90) {
                val now = LiveClouds.thrown(sun, view, turned.toDouble())
                assertTrue("a step at $turned", Math.abs(now - last) < 0.08 * maxOf(1.0, last))
                last = now
            }
        }
        // A grey half as bright again in the light, thrown half as much again, is the same cloud.
        for (cosine in listOf(0.2, 0.5, 1.0)) for (grey in listOf(40.0, 80.0, 100.0)) {
            val bright = Math.round(grey * Math.sqrt(1.5)).toInt()
            assertEquals(LiveClouds.overhead(grey.toInt(), cosine), LiveClouds.overhead(bright, cosine, 1.5), 4.0)
        }
        // And what a cloud has to be to be one goes with it.
        assertEquals(LiveClouds.least(0.4) * Math.sqrt(1.5), LiveClouds.least(0.4, 1.5), 1e-9)
        assertEquals(0, LiveClouds.seen(LiveClouds.least(0.4, 1.5).toInt(), 0.4, 1.5))
        assertTrue(LiveClouds.seen(LiveClouds.least(0.4, 1.5).toInt() + 9, 0.4, 1.5) > 0)
        // Where the satellite looks from: straight down under itself, and
        // with the sun over it too the light comes straight back.
        val sight = LiveClouds.Sight(0.0, 0.0)
        sight.look(0.0, 0.0)
        assertEquals(1.0, sight.view, 1e-12)
        assertEquals(180.0, sight.turned, 1e-6)
        // And off to one side and far south it is sixteen degrees above the horizon there, being 6.61 radii out and not at infinity.
        LiveClouds.Sight(-23.2, 13.5).look(-55.0, 98.0).let {
            assertEquals(0.286, it.view, 0.001)
            assertEquals(50.0, it.turned, 1.0)
        }
    }

    /**
     * And it is so of the pictures as the service sends them. Over cloud
     * the infrared is sure of — eighty greys colder than its row's clear
     * sky — the middle grey of the visible picture goes with the root of
     * the cosine of the sun, over the six hours beside these tests: which
     * is what nobody had looked at when it was written that the service
     * evens the sun's height out.
     */
    @Test
    fun `the visible picture is as bright as the sun is high`() {
        val marks = doubleArrayOf(0.15, 0.2, 0.25, 0.3, 0.35, 0.4, 0.5, 0.6, 0.8, 1.01)
        val greys = Array(marks.size - 1) { ArrayList<Int>() }
        val hours = (1..5).map { Triple(frame(it), seen(it), at(it)) } + listOf(
            Triple(pixels("nowcoast-ir-2026-12-13T11.jpg"), pixels("nowcoast-vis-2026-12-13T11.jpg"), DailyImageStore.msOf("2026-12-13")!! + 11 * LiveClouds.HOUR_MS)
        )
        for ((cold, bright, at) in hours) {
            val (w, h, infrared) = cold
            val clear = LiveClouds.clearSky(infrared, w, h)
            val sun = Hemisphere.subsolar(at)
            for (y in 0 until h) {
                val latitude = Math.toRadians(90.0 - (y + 0.5) * 180.0 / h)
                if (clear[y].isNaN() || Math.abs(Math.toDegrees(latitude)) > 62.0) continue
                for (x in 0 until w) {
                    val i = y * w + x
                    val g = LiveClouds.grey(infrared[i])
                    val v = LiveClouds.grey(bright.third[i])
                    if (g >= LiveClouds.NO_DATA || v >= LiveClouds.NO_DATA || g - clear[y] < 80f) continue
                    val cosine = Math.sin(latitude) * Math.sin(Math.toRadians(sun[0])) + Math.cos(latitude) * Math.cos(Math.toRadians(sun[0])) *
                        Math.cos(Math.toRadians(-180.0 + (x + 0.5) * 360.0 / w - sun[1]))
                    val band = marks.indexOfLast { it <= cosine }
                    if (band in greys.indices) greys[band] += v
                }
            }
        }
        val said = ArrayList<String>()
        for ((band, l) in greys.withIndex()) {
            l.sort()
            val cosine = (marks[band] + marks[band + 1]) / 2
            val middle = l[l.size / 2]
            said += "%.2f: %d, %.0f".format(cosine, middle, 204 * Math.sqrt(cosine))
            assertTrue("only ${l.size} at $cosine", l.size > 1_000)
            assertEquals("the grey of thick cloud with the sun at $cosine", 204 * Math.sqrt(cosine), middle.toDouble(), 11.0)
        }
        println("MEASURE thick cloud's grey by the cosine of the sun, and 204 times its root: " + said.joinToString(" | "))
    }

    /**
     * The same of what a cloud throws, in the pictures. Where two
     * satellites' parts of them meet, each has the same cloud at the same
     * moment from its own side, and whatever cloud it is, how much more
     * light the one has of it than the other is how much more it is thrown
     * that way. Over the rows of the five seams, in the six hours beside
     * these tests, with cloud on both sides and no glitter on either: the
     * light goes by the rule to the first power, and allowed for it, what
     * is left between the two is well under what it was.
     */
    @Test
    fun `two satellites have the same light of the same cloud, allowed for where it is thrown`() {
        val hours = (1..5).map { seen(it) to at(it) } + listOf(
            pixels("nowcoast-vis-2026-12-13T11.jpg") to DailyImageStore.msOf("2026-12-13")!! + 11 * LiveClouds.HOUR_MS
        )
        var rows = 0
        var asItIs = 0.0
        var allowedFor = 0.0
        var both = 0.0
        var squares = 0.0
        for ((picture, at) in hours) {
            val (w, h, visible) = picture
            val sun = Hemisphere.subsolar(at)
            val sight = LiveClouds.Sight(sun[0], sun[1])
            for (seam in LiveClouds.SEAMS) {
                val b = Math.round((seam + 180.0) * w / 360.0).toInt()
                for (y in 40 until h - 40) {
                    val latitude = 90.0 - (y + 0.5) * 180.0 / h
                    fun grey(from: Int) = (from until from + 3).map { LiveClouds.grey(visible[y * w + Math.floorMod(it, w)]) }
                    val west = grey(b - 5)
                    val east = grey(b + 2)
                    if ((west + east).any { it >= LiveClouds.NO_DATA }) continue
                    val cosine = Math.sin(Math.toRadians(latitude)) * Math.sin(Math.toRadians(sun[0])) +
                        Math.cos(Math.toRadians(latitude)) * Math.cos(Math.toRadians(sun[0])) * Math.cos(Math.toRadians(seam - sun[1]))
                    if (cosine < 0.12 || minOf(west.average(), east.average()) < 0.75 * LiveClouds.WHITE * Math.sqrt(cosine)) continue
                    // As each of the two sees it: a step to its own side of the seam.
                    sight.look(latitude, seam - 0.1)
                    val one = LiveClouds.thrown(cosine, sight.view, sight.turned)
                    val glitter = sight.glint
                    sight.look(latitude, seam + 0.1)
                    val other = LiveClouds.thrown(cosine, sight.view, sight.turned)
                    if (maxOf(glitter, sight.glint) > 0.03) continue
                    val light = 2 * Math.log(east.average() / west.average())
                    val rule = Math.log(other / one)
                    rows++
                    asItIs += light * light
                    allowedFor += (light - rule) * (light - rule)
                    both += light * rule
                    squares += rule * rule
                }
            }
        }
        val was = Math.sqrt(asItIs / rows)
        val left = Math.sqrt(allowedFor / rows)
        println("MEASURE the same cloud from two satellites at once, $rows rows: its light apart by %.3f as it is and %.3f allowed for where it is thrown; to the power %.2f of the rule".format(was, left, both / squares))
        assertTrue("only $rows rows", rows > 600)
        assertEquals("the power it goes by", 1.0, both / squares, 0.2)
        assertTrue("no nearer allowed for: $left from $was", left < was * 0.65)
    }

    /**
     * And so the southern Indian Ocean on 13 December is weather and not a
     * sheet of white. Fifty degrees round from the sun and low along the
     * sea, all of it but a few holes was as thick as cloud can be; the
     * photograph of the day has cloud nearly everywhere there too, with a
     * front in it and clear water behind the front.
     */
    @Test
    fun `cloud seen against a low sun is not a white sheet`() {
        val (w, h, infrared) = pixels("nowcoast-ir-2026-12-13T11.jpg")
        val visible = pixels("nowcoast-vis-2026-12-13T11.jpg").third
        val sun = Hemisphere.subsolar(DailyImageStore.msOf("2026-12-13")!! + 11 * LiveClouds.HOUR_MS)
        val field = LiveClouds.field(infrared, visible, w, h, sun[0], sun[1])
        var places = 0
        var thickest = 0
        var alike = 0
        for (y in (135 * h / 180) until (152 * h / 180)) for (x in (277 * w / 360) until (300 * w / 360)) {
            val latitude = Math.toRadians(90.0 - (y + 0.5) * 180.0 / h)
            val longitude = Math.toRadians(-180.0 + (x + 0.5) * 360.0 / w - sun[1])
            val cosine = Math.sin(latitude) * Math.sin(Math.toRadians(sun[0])) + Math.cos(latitude) * Math.cos(Math.toRadians(sun[0])) * Math.cos(longitude)
            if (cosine < LiveClouds.SUN_ENOUGH) continue
            places++
            if ((field[y * w + x].toInt() and 0xFF) >= SatelliteClouds.THICKEST - 1) thickest++
            if (LiveClouds.seen(LiveClouds.grey(visible[y * w + x]), cosine) >= SatelliteClouds.THICKEST - 1) alike++
        }
        println("MEASURE 97 to 120 E, 45 to 62 S, 11:00 13 Dec: $places places the sun was up over, $thickest as thick as cloud can be; $alike if a cloud threw its light every way alike")
        assertTrue("only $places places", places > 800)
        assertTrue("it was not a sheet before", alike > places * 0.8)
        assertTrue("a white sheet: $thickest of $places", thickest < places * 0.5)
    }

    /** The visible picture is believed by how high the sun stood: six degrees up not at all, fourteen and a half wholly. */
    @Test
    fun `daylight is believed by how high the sun stood`() {
        assertEquals(0f, LiveClouds.daylight(-1.0), 0f)
        assertEquals(0f, LiveClouds.daylight(0.0), 0f)
        assertEquals(0f, LiveClouds.daylight(LiveClouds.SUN_LEAST), 0f)
        assertEquals(1f, LiveClouds.daylight(LiveClouds.SUN_ENOUGH), 0f)
        assertEquals(1f, LiveClouds.daylight(1.0), 0f)
        assertEquals(0.5f, LiveClouds.daylight((LiveClouds.SUN_LEAST + LiveClouds.SUN_ENOUGH) / 2), 0.001f)
        var last = 0f
        for (i in 0..100) {
            val now = LiveClouds.daylight(i / 100.0)
            assertTrue(now >= last)
            last = now
        }
        // As heights of the sun.
        assertEquals(5.7, Math.toDegrees(Math.asin(LiveClouds.SUN_LEAST)), 0.1)
        assertEquals(14.5, Math.toDegrees(Math.asin(LiveClouds.SUN_ENOUGH)), 0.1)
    }

    /**
     * Europe in December has its clouds at eleven in the morning. The
     * photograph of 13 December is NOAA-20's, taken within half an hour of
     * the frame wherever that satellite was over in that hour: it crosses
     * the equator at half past one by the sun, in an orbit tilted by 98.7
     * degrees, and so is over fifty north at eight minutes to one — from
     * twenty to thirty-six east at eleven. Forty to sixty-two north there,
     * with the sun between ten and twenty-five degrees up. One pair of
     * greys whatever the sun found a sixth of the photograph's cloud, and
     * the globe had none over Europe all winter by day.
     */
    @Test
    fun `Europe has its clouds in the middle of a winter's day`() {
        val (w, h, infrared) = pixels("nowcoast-ir-2026-12-13T11.jpg")
        val visible = pixels("nowcoast-vis-2026-12-13T11.jpg").third
        val (pw, ph, photograph) = pixels("gibs-clouds-2026-12-13-part.jpg")
        assertEquals(w to h, pw to ph)
        val sun = Hemisphere.subsolar(DailyImageStore.msOf("2026-12-13")!! + 11 * LiveClouds.HOUR_MS)
        val field = LiveClouds.field(infrared, visible, w, h, sun[0], sun[1])
        val byCold = cold(infrared, w, h)
        val live = ArrayList<Int>()
        val infra = ArrayList<Int>()
        val photo = ArrayList<Int>()
        for (y in (28 * h / 180) until (50 * h / 180)) {
            val latitude = Math.toRadians(90.0 - (y + 0.5) * 180.0 / h)
            val over = 13.5 + Math.toDegrees(Math.asin(Math.tan(latitude) / Math.tan(Math.toRadians(98.7)))) / 15.0
            for (x in 0 until w) {
                val longitude = -180.0 + (x + 0.5) * 360.0 / w
                if (Math.abs(over - longitude / 15.0 - 11.0) > 0.5) continue
                val i = y * w + x
                val p = photograph[i]
                if (maxOf((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF) <= SatelliteClouds.NO_DATA) continue
                live += field[i].toInt() and 0xFF
                infra += byCold[i].toInt() and 0xFF
                photo += SatelliteClouds.veil(p)
            }
        }
        val r = correlation(live, photo)
        println("MEASURE Europe, 40 to 62 N, 11:00 13 Dec, ${live.size} pixels: cloud %.0f by the hour, %.0f by its infrared, %.0f by the photograph; r %.2f and %.2f".format(
            live.average(), infra.average(), photo.average(), r, correlation(infra, photo)
        ))
        assertTrue("only ${live.size} pixels", live.size > 700)
        assertTrue("Europe is clear by day: ${live.average()} against ${photo.average()}", live.average() > photo.average())
        assertTrue("Europe is a blanket by day: ${live.average()} against ${photo.average()}", live.average() < photo.average() * 2.2)
        assertTrue("the hour agrees with the photograph at $r", r > 0.65)
        assertTrue(r > correlation(infra, photo) + 0.1)
    }

    /**
     * One sky of the two pictures: the visible one under a high sun,
     * the infrared under none, and a share of each between. The sun over
     * the equator at 90 east, where no satellite looks straight back at
     * the sea it lights; and then over Himawari, where one does.
     */
    @Test
    fun `an hour is its visible picture by day and its infrared by night`() {
        val w = 360
        val h = 180
        // The infrared says thick cloud everywhere: a clear sky of 59 in
        // every row, and all but that darkest ninth of each a hundred
        // and fifty greys colder. The visible picture says none anywhere.
        val infrared = IntArray(w * h) { if ((it % w) % 9 == 0) grey(59) else grey(210) }
        val dark = IntArray(w * h) { grey(60) }
        fun index(latitude: Double, longitude: Double): Int {
            val y = ((90.0 - latitude) / 180.0 * h).toInt()
            var x = Math.floorMod(((longitude + 180.0) / 360.0 * w).toInt(), w)
            if (x % 9 == 0) x++
            return y * w + x
        }
        val field = LiveClouds.field(infrared, dark, w, h, 0.0, 90.0)
        val alone = LiveClouds.field(infrared, null, w, h, 0.0, 90.0)
        fun at(latitude: Double, longitude: Double) = field[index(latitude, longitude)].toInt() and 0xFF
        val thick = LiveClouds.cover(210, 59f, 0.5)
        assertTrue("$thick", thick > 150)
        assertEquals("the infrared alone is thick cloud", thick, alone[index(0.5, 1.5)].toInt() and 0xFF)
        // Under the sun, and anywhere it is fifteen degrees up: the visible picture's none.
        assertEquals(0, at(0.5, 90.5))
        assertEquals(0, at(40.5, 120.5))
        assertEquals(0, at(0.5, 155.5))
        // On the far side, and anywhere it is under six degrees up: the infrared's all.
        assertEquals(thick, at(0.5, -89.5))
        assertEquals(thick, at(0.5, -30.5))
        assertEquals(thick, at(0.5, 175.5))
        // Between, a share: ten and a half degrees up, a little more than half of it the visible picture's.
        val between = at(0.5, 169.5)
        val share = LiveClouds.daylight(Math.cos(Math.toRadians(0.5)) * Math.cos(Math.toRadians(79.5)))
        assertEquals(0.57f, share, 0.01f)
        assertEquals("a share is $between", thick * (1 - share), between.toFloat(), 1.5f)
        // The other way about: the infrared's none, the visible picture's all.
        val clear = IntArray(w * h) { grey(59 + (it % w) % 3) }
        val bright = IntArray(w * h) { grey(LiveClouds.WHITE + 5) }
        val day = LiveClouds.field(clear, bright, w, h, 0.0, 90.0)
        assertEquals(SatelliteClouds.THICKEST, day[index(0.5, 90.5)].toInt() and 0xFF)
        assertEquals("cloud at night off a picture taken by daylight", 0, day[index(0.5, -89.5)].toInt() and 0xFF)
        // Where the visible picture has nothing, the infrared answers alone, sun or no sun.
        val hole = index(0.5, 90.5)
        val holed = dark.copyOf().also { for (k in -10 until 10) it[hole + k] = grey(255) }
        val patched = LiveClouds.field(infrared, holed, w, h, 0.0, 90.0)
        assertEquals(thick, patched[hole].toInt() and 0xFF)
        assertEquals(0, patched[hole + w].toInt() and 0xFF)
        // A visible picture of another size is not this hour's.
        assertTrue(LiveClouds.field(infrared, IntArray(w * h / 4), w, h, 0.0, 90.0).contentEquals(alone))
        // And the sun's place is the sun's: moved to the far side, the
        // answers change places — forty degrees north of it, where the sea
        // there, beside GOES-East's own place, throws no glitter at it.
        val turned = LiveClouds.field(infrared, dark, w, h, 0.0, -90.0)
        assertEquals(thick, turned[index(0.5, 90.5)].toInt() and 0xFF)
        assertEquals(0, turned[index(40.5, -89.5)].toInt() and 0xFF)
        assertEquals("the sea under the turned sun glitters for GOES-East", thick, turned[index(0.5, -89.5)].toInt() and 0xFF)
        // At midsummer the pole is in daylight and at midwinter it is not.
        val summer = LiveClouds.field(infrared, dark, w, h, 23.4, 90.0)
        val winter = LiveClouds.field(infrared, dark, w, h, -23.4, 90.0)
        assertEquals(0, summer[index(84.5, 90.5)].toInt() and 0xFF)
        assertEquals(SatelliteClouds.THICKEST, winter[index(84.5, 90.5)].toInt() and 0xFF)
        // With the sun over Himawari, the sea under it throws the sun
        // straight back at the satellite: there the visible picture is
        // not believed, and the infrared answers; forty degrees off, the
        // visible picture again.
        val glare = LiveClouds.field(infrared, dark, w, h, 0.0, 140.7)
        assertEquals("glitter believed as the sea", thick, glare[index(0.5, 140.5)].toInt() and 0xFF)
        assertEquals(0, glare[index(40.5, 100.5)].toInt() and 0xFF)
    }

    /** The cloud an hour is made into is thinned towards the end of the mosaic, whichever picture it came from. */
    @Test
    fun `an hour's cloud is thinned towards where the mosaic stops`() {
        val w = 360
        val h = 180
        // Nothing for the top twenty rows. Below them the infrared says
        // thick cloud everywhere but each row's darkest ninth.
        val cold = IntArray(w * h) { if (it / w < 20) grey(255) else if ((it % w) % 9 == 0) grey(59) else grey(210) }
        val byCold = LiveClouds.field(cold, null, w, h, 0.0, 0.0)
        // Or the infrared says none, and the visible picture, under a
        // midsummer sun that is well up over all of it, says thick.
        val clear = IntArray(w * h) { if (it / w < 20) grey(255) else grey(59 + (it % w) % 3) }
        val bright = IntArray(w * h) { if (it / w < 20) grey(255) else grey(LiveClouds.WHITE) }
        val byDay = LiveClouds.field(clear, bright, w, h, 23.4, 0.0)
        for ((name, field) in listOf("infrared" to byCold, "visible" to byDay)) {
            fun at(y: Int) = field[y * w + 181].toInt() and 0xFF
            // Nothing, and a degree beside it nothing believed.
            for (y in 0..20) assertEquals("$name, row $y", 0, at(y))
            // Then four degrees, which are four rows here: a sliver, more, more, all.
            assertTrue("$name: the row past the first degree is ${at(21)}", at(21) in 1 until SatelliteClouds.THICKEST / 5)
            assertTrue("$name: ${at(21)}, ${at(22)}, ${at(23)}", at(22) > at(21) && at(23) > at(22))
            assertTrue(at(23) < SatelliteClouds.THICKEST)
            assertEquals(name, SatelliteClouds.THICKEST, at(24))
            assertEquals(name, SatelliteClouds.THICKEST, at(45))
        }
    }

    /**
     * The two pictures against the photograph, in the same five strips
     * and then further south, where the low cloud is.
     */
    @Test
    fun `by daylight the hour agrees with the photograph better than its infrared does`() {
        val (pw, ph, photograph) = pixels("gibs-clouds-2026-11-24-part.jpg")
        class Band(val name: String, val north: Double, val south: Double) {
            val cold = ArrayList<Int>()
            val seen = ArrayList<Int>()
            val photo = ArrayList<Int>()
        }
        val middle = Band("45 N to 45 S", 45.0, -45.0)
        val storm = Band("45 to 55 S", -45.0, -55.0)
        val far = Band("55 to 65 S", -55.0, -65.0)
        for (hour in 1..5) {
            val (w, h, infrared) = frame(hour)
            assertEquals(pw, w)
            assertEquals(ph, h)
            val byCold = cold(infrared, w, h)
            val byBoth = both(hour)
            val visible = seen(hour).third
            val centre = (10.5 - hour) * 15.0
            for (band in listOf(middle, storm, far)) {
                for (y in ((90.0 - band.north) / 180.0 * h).toInt() until ((90.0 - band.south) / 180.0 * h).toInt()) {
                    for (x in 0 until w) {
                        val longitude = -180.0 + (x + 0.5) * 360.0 / w
                        if (Math.abs(longitude - centre) > 7.5) continue
                        val i = y * w + x
                        val p = photograph[i]
                        val there = maxOf((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF) > SatelliteClouds.NO_DATA
                        if (!there || LiveClouds.grey(infrared[i]) >= LiveClouds.NO_DATA) continue
                        if (LiveClouds.grey(visible[i]) >= LiveClouds.NO_DATA) continue
                        band.cold += byCold[i].toInt() and 0xFF
                        band.seen += byBoth[i].toInt() and 0xFF
                        band.photo += SatelliteClouds.veil(p)
                    }
                }
            }
        }
        for (band in listOf(middle, storm, far)) {
            println(
                "MEASURE ${band.name}, ${band.photo.size} pixels: by both pictures r %.2f mean %.0f | by infrared alone r %.2f mean %.0f | photograph mean %.0f"
                    .format(
                        correlation(band.seen, band.photo), band.seen.average(),
                        correlation(band.cold, band.photo), band.cold.average(), band.photo.average()
                    )
            )
            assertTrue("only ${band.photo.size} pixels ${band.name}", band.photo.size > 2_500)
        }
        // Where the marks were set: as much cloud as the photograph, and nearer it than the infrared is.
        val r = correlation(middle.seen, middle.photo)
        assertTrue("the two pictures agree with the photograph at $r", r > 0.6)
        assertTrue(r > correlation(middle.cold, middle.photo) + 0.05)
        val mine = middle.seen.average()
        val theirs = middle.photo.average()
        assertTrue("$mine by daylight against $theirs by photograph", Math.abs(mine - theirs) < theirs * 0.2)
        // And where the infrared has little to say.
        assertTrue(correlation(storm.seen, storm.photo) > 0.55)
        assertTrue(correlation(storm.seen, storm.photo) > correlation(storm.cold, storm.photo) + 0.1)
        assertTrue(correlation(far.seen, far.photo) > 0.4)
        assertTrue(correlation(far.cold, far.photo) < 0.2)
        assertTrue("the southern ocean is still nearly clear: ${far.seen.average()}", far.seen.average() > far.cold.average() * 2)
    }

    /** On the real frame: the night side is the infrared's to the pixel, and the day side is not. */
    @Test
    fun `a real hour is its infrared wherever it was night`() {
        val (w, h, infrared) = frame(3)
        val byCold = cold(infrared, w, h)
        val byBoth = both(3)
        val sun = Hemisphere.subsolar(at(3))
        var night = 0
        var nightDiffers = 0
        var day = 0
        var dayDiffers = 0
        for (y in 0 until h) for (x in 0 until w) {
            val latitude = Math.toRadians(90.0 - (y + 0.5) * 180.0 / h)
            val longitude = -180.0 + (x + 0.5) * 360.0 / w
            val up = Math.sin(latitude) * Math.sin(Math.toRadians(sun[0])) +
                Math.cos(latitude) * Math.cos(Math.toRadians(sun[0])) * Math.cos(Math.toRadians(longitude - sun[1]))
            val i = y * w + x
            if (up < LiveClouds.SUN_LEAST - 0.01) {
                night++
                if (byCold[i] != byBoth[i]) nightDiffers++
            } else if (up > LiveClouds.SUN_ENOUGH + 0.01) {
                day++
                if (byCold[i] != byBoth[i]) dayDiffers++
            }
        }
        println("MEASURE 03:00 UTC: of $day pixels the sun was well up over, $dayDiffers are other cloud by daylight than by infrared; of $night it was down over, $nightDiffers")
        assertEquals("the visible picture changed the night", 0, nightDiffers)
        assertTrue("the visible picture changed nothing by day: $dayDiffers of $day", dayDiffers > day / 5)
    }

    /** The cloud moves from one hour's frame to the next, and not all at once. */
    @Test
    fun `an hour on the cloud has moved a little`() {
        val (w, h, one) = frame(1)
        val two = frame(2).third
        val five = frame(5).third
        val a = cold(one, w, h)
        val b = cold(two, w, h)
        val e = cold(five, w, h)
        fun apart(p: ByteArray, q: ByteArray): Double {
            var moved = 0
            for (i in p.indices) if (Math.abs((p[i].toInt() and 0xFF) - (q[i].toInt() and 0xFF)) > 40) moved++
            return 100.0 * moved / p.size
        }
        val hour = apart(a, b)
        val four = apart(a, e)
        println("MEASURE cloud that changed by more than 40 in 255: %.1f%% of the world in one hour, %.1f%% in four".format(hour, four))
        assertTrue("nothing moved in an hour: $hour%", hour > 0.3)
        assertTrue("an hour moved $hour% of the world", hour < 8.0)
        assertTrue("four hours moved no more than one: $four against $hour", four > hour * 1.5)
    }
}
