package com.em87.weirdclock

import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The day's photograph laid over the month's map.
 *
 * Asked for as the monthly picture joined to the slices of the new daily
 * scans. What can go wrong with that is all at the joins: a photograph
 * laid where nobody photographed is a black patch on the world, one laid
 * right up to the edge of a hole is a dark rim round it, one that stops
 * at a line is a circle drawn on the sea, and one a pixel out of step
 * with the map has two coasts. Each is held here, the rule on pictures
 * made for the purpose and then the whole of it on a real one: the
 * mosaic of 22 November 2026 from VIIRS on NOAA-20, as the service
 * sent it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SatellitePhotoTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private fun sent(): Triple<Int, Int, IntArray> {
        val raw = javaClass.classLoader!!.getResourceAsStream("gibs-photo-2026-11-22.jpg")!!.use { it.readBytes() }
        val picture = BitmapFactory.decodeByteArray(raw, 0, raw.size)!!
        val out = IntArray(picture.width * picture.height)
        picture.getPixels(out, 0, picture.width, 0, 0, picture.width, picture.height)
        return Triple(picture.width, picture.height, out)
    }

    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    /** The request is the whole world of a day, from the afternoon satellite and then its successor. */
    @Test
    fun `the photograph is asked of two satellites in turn, for the whole world`() {
        val urls = SatellitePhoto.urls("2026-11-22")
        assertEquals(2, urls.size)
        assertTrue(urls[0], "LAYERS=VIIRS_NOAA20_CorrectedReflectance_TrueColor&" in urls[0])
        assertTrue(urls[1], "LAYERS=VIIRS_NOAA21_CorrectedReflectance_TrueColor&" in urls[1])
        for (url in urls) {
            assertTrue(url, url.startsWith("https://gibs.earthdata.nasa.gov/wms/epsg4326/best/wms.cgi?"))
            assertTrue(url, "BBOX=-90,-180,90,180" in url)
            assertTrue(url, "WIDTH=1024&HEIGHT=512" in url)
            assertTrue(url, url.endsWith("&TIME=2026-11-22"))
        }
        // The same requests the veil's photograph is, but for the size.
        assertEquals(
            SatelliteClouds.urls("2026-11-22").take(2),
            urls.map { it.replace("WIDTH=1024&HEIGHT=512", "WIDTH=720&HEIGHT=360") }
        )
    }

    /**
     * Asked for at the size of the maps it is laid over, every one of
     * them: it is laid pixel on pixel, and not at all at another size.
     */
    @Test
    fun `the photograph is the size of the maps`() {
        val world = HemisphereView(context)
        for (month in 1..12) {
            world.atMs = DailyImageStore.msOf("2026-%02d-15".format(month))
            val map = world.dayMapForTest()
            assertEquals("the map of month $month", month, world.dayMapMonthForTest())
            assertEquals("the map of month $month", SatellitePhoto.WIDTH, map.width)
            assertEquals("the map of month $month", SatellitePhoto.HEIGHT, map.height)
        }
        val (w, h, _) = sent()
        assertEquals("the service sent another size than it was asked for", SatellitePhoto.WIDTH, w)
        assertEquals(SatellitePhoto.HEIGHT, h)
    }

    /**
     * It ends where it ends, pass by pass, and not along a parallel: how
     * much of it is laid is by how far the end is on the ground, sideways
     * as well as up. Four degrees of step between one half of the world and
     * the other, at fifty-six and at sixty.
     */
    @Test
    fun `the photograph ends by the ground and not by the row`() {
        val w = 360
        val h = 180
        val sea = rgb(20, 40, 90)
        val stepped = SatellitePhoto.picture(IntArray(w * h) { if (it / w < (if (it % w < 180) 30 else 34)) rgb(0, 0, 0) else sea }, w, h)
        fun share(x: Int, y: Int) = (stepped.pixels[y * w + x] ushr 24) / 255.0
        fun smooth(degrees: Double) = (degrees / SatellitePhoto.FADE_DEG).coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }
        // Far from the step, by the rows: the pixel's own middle from the end.
        for (y in 31..40) assertEquals("row $y, where it goes to sixty", smooth(y + 0.5 - 30), share(90, y), 0.004)
        for (y in 35..44) assertEquals("row $y, where it goes to fifty-six", smooth(y + 0.5 - 34), share(270, y), 0.004)
        // Beside the step, by how near its side is: at fifty-seven a degree
        // of longitude is half a degree of ground.
        for (x in 170..178) {
            val aside = (180 - x) * Math.sin(Math.toRadians(33.5))
            assertEquals("column $x beside the step", smooth(minOf(aside, 3.5)), share(x, 33), 0.004)
        }
        assertEquals(5.0, SatellitePhoto.FADE_DEG, 0.0)
        // What it says of where it ends.
        val end = stepped.ends.single()
        assertEquals(PolarNight.Pole.NORTH, end.pole)
        assertEquals(30, end.from[10])
        assertEquals(34, end.from[200])
        assertEquals(34, end.furthest)
        // And the other pole, the other way up.
        val south = SatellitePhoto.picture(IntArray(w * h) { if (it / w >= 150) rgb(0, 0, 0) else sea }, w, h)
        assertEquals(PolarNight.Pole.SOUTH, south.ends.single().pole)
        for (y in 140..148) assertEquals("row $y from the south", smooth(150 - (y + 0.5)), (south.pixels[y * w + 5] ushr 24) / 255.0, 0.004)
        // Whole all the way: no end, and nothing taken off anywhere.
        assertTrue(SatellitePhoto.picture(IntArray(w * h) { sea }, w, h).ends.isEmpty())
    }

    /**
     * In a pole's summer the passes do not quite meet at it, and a nick is
     * left there of a degree or so: closed with what is beside it, at either
     * pole, and not opened further into the map. A day of the first dark is
     * an end, however small.
     */
    @Test
    fun `a nick at the pole is closed, and not taken for a night`() {
        val w = 1024
        val h = 512
        val ice = rgb(225, 230, 235)
        for (south in listOf(false, true)) {
            fun row(i: Int) = if (south) h - 1 - i else i
            fun nicked(rows: Int) = IntArray(w * h) { ice }.also { for (i in 0 until rows) for (x in 300 until 420) it[row(i) * w + x] = rgb(2, 2, 2) }
            val closed = SatellitePhoto.picture(nicked(4), w, h)
            assertTrue("south $south: a nick taken for a night", closed.ends.isEmpty())
            assertTrue("south $south: the nick is not closed", closed.pixels.all { it == ice })
            val dusk = SatellitePhoto.picture(nicked(9), w, h)
            assertEquals("south $south: three degrees of dark taken for a nick", 9, dusk.ends.single().furthest)
            assertEquals(0, dusk.pixels[row(2) * w + 350] ushr 24)
        }
    }

    /** All of it where it was photographed, none where it was not, nor beside where it was not. */
    @Test
    fun `none of the photograph is laid where nobody photographed, nor beside it`() {
        val w = 360
        val h = 180
        val sea = rgb(20, 40, 90)
        val whole = SatellitePhoto.picture(IntArray(w * h) { sea }, w, h)
        assertEquals(w, whole.width)
        assertEquals(h, whole.height)
        assertTrue("a photograph with nothing missing is not laid whole", whole.pixels.all { it == sea })

        // One pixel nobody photographed, in the tropics: it and the four
        // beside it, and no others. The row is not thinned for it.
        val holed = IntArray(w * h) { sea }
        holed[90 * w + 100] = rgb(3, 3, 3)
        val laid = SatellitePhoto.picture(holed, w, h)
        for ((x, y) in listOf(100 to 90, 99 to 90, 101 to 90, 100 to 89, 100 to 91)) {
            assertEquals("the photograph was laid at $x,$y", 0, laid.pixels[y * w + x] ushr 24)
        }
        for ((x, y) in listOf(98 to 90, 102 to 90, 99 to 89, 101 to 91, 100 to 88, 100 to 92, 300 to 90)) {
            assertEquals("the photograph was not laid at $x,$y", sea, laid.pixels[y * w + x])
        }
        // The world goes round: a hole at the date line has neighbours on both sides of it.
        val edge = IntArray(w * h) { sea }
        edge[90 * w] = rgb(0, 0, 0)
        val round = SatellitePhoto.picture(edge, w, h)
        assertEquals(0, round.pixels[90 * w + w - 1] ushr 24)
        assertEquals(0, round.pixels[90 * w + 1] ushr 24)
        assertEquals(sea, round.pixels[90 * w + w - 2])

        // The photograph running out towards the pole: none of the rows
        // it has not got, and a slope of five degrees up to them.
        val ended = IntArray(w * h) { if (it / w < 30) rgb(0, 0, 0) else sea }
        val faded = SatellitePhoto.picture(ended, w, h)
        for (y in 0..30) assertEquals("row $y", 0, faded.pixels[y * w + 50] ushr 24)
        var last = 0
        for (y in 31..34) {
            val share = faded.pixels[y * w + 50] ushr 24
            assertTrue("row $y is laid $share after $last", share > last && share < 255)
            assertEquals("the colour was changed with the share", sea and 0xFFFFFF, faded.pixels[y * w + 50] and 0xFFFFFF)
            last = share
        }
        assertEquals("half way", 128, faded.pixels[32 * w + 50] ushr 24)
        assertEquals(255, faded.pixels[35 * w + 50] ushr 24)
        assertEquals(255, faded.pixels[90 * w + 50] ushr 24)
        // A picture that is not the size it says is nothing.
        assertTrue(SatellitePhoto.picture(IntArray(10), 4, 4).pixels.all { it == 0 })
    }

    /** The map, the photograph, or between them by the share, and never the wrong size. */
    @Test
    fun `the photograph is laid over the map by its share`() {
        val map = intArrayOf(rgb(10, 20, 30), rgb(10, 20, 30), rgb(10, 20, 30), rgb(200, 100, 0))
        val photo = intArrayOf(
            (0 shl 24) or 0xFFFFFF,
            (255 shl 24) or 0x405060,
            (128 shl 24) or 0x6478C8,
            (51 shl 24) or 0x000000
        )
        val before = map.copyOf()
        val laid = SatellitePhoto.over(map, 2, 2, SatellitePhoto.Picture(2, 2, photo))!!
        assertEquals("none of it: the map", rgb(10, 20, 30), laid[0])
        assertEquals("all of it: the photograph", rgb(0x40, 0x50, 0x60), laid[1])
        // 128 parts in 255 of the way from 10/20/30 to 100/120/200.
        assertEquals(rgb(55, 70, 115), laid[2])
        // A fifth of the way to black.
        assertEquals(rgb(160, 80, 0), laid[3])
        assertTrue("the map was written on", map.contentEquals(before))
        assertTrue(laid.all { it ushr 24 == 255 })
        // Another size is not laid at all.
        assertEquals(null, SatellitePhoto.over(map, 2, 2, SatellitePhoto.Picture(4, 1, photo)))
        assertEquals(null, SatellitePhoto.over(map, 4, 1, SatellitePhoto.Picture(2, 2, photo)))
        assertEquals(null, SatellitePhoto.over(IntArray(6), 2, 3, SatellitePhoto.Picture(2, 2, photo)))
        // Nor is a map or a photograph that is not as long as it is wide and high.
        assertEquals(null, SatellitePhoto.over(IntArray(6), 2, 2, SatellitePhoto.Picture(2, 2, photo)))
        assertEquals(null, SatellitePhoto.over(IntArray(3), 2, 2, SatellitePhoto.Picture(2, 2, photo)))
        assertEquals(null, SatellitePhoto.over(map, 2, 2, SatellitePhoto.Picture(2, 2, IntArray(3))))
        assertEquals(null, SatellitePhoto.over(map, 2, 2, SatellitePhoto.Picture(2, 2, IntArray(6))))
    }

    /**
     * The real one: whole from the Antarctic to the edge of the northern
     * night, nothing missing through the tropics, and the map left to
     * itself beyond where the photograph stops.
     */
    @Test
    fun `a real day is laid whole up to the edge of the polar night`() {
        val (w, h, pixels) = sent()
        val picture = SatellitePhoto.picture(pixels, w, h)
        fun shareOfRow(latitude: Double): Double {
            val y = ((90.0 - latitude) / 180.0 * h).toInt()
            var sum = 0L
            for (x in 0 until w) sum += picture.pixels[y * w + x] ushr 24
            return sum / (255.0 * w)
        }
        var whole = 0
        var none = 0
        var missingInTheBelt = 0
        var belt = 0
        for (y in 0 until h) {
            val latitude = 90.0 - (y + 0.5) * 180.0 / h
            for (x in 0 until w) {
                val share = picture.pixels[y * w + x] ushr 24
                if (share == 255) whole++
                if (share == 0) none++
                if (Math.abs(latitude) < 15.0) {
                    belt++
                    if (!SatelliteClouds.photographed(pixels[y * w + x])) missingInTheBelt++
                }
            }
        }
        val n = (w * h).toDouble()
        println(
            "MEASURE the photograph of 22 Nov 2026: laid whole over %.1f%% of the world, not at all over %.1f%% | unphotographed within 15 deg of the equator %.2f%% | laid by row: 65 N %.2f, 58 N %.2f, 55 N %.2f, 50 N %.2f, 0 %.2f, 70 S %.2f"
                .format(100 * whole / n, 100 * none / n, 100.0 * missingInTheBelt / belt, shareOfRow(65.0), shareOfRow(58.0), shareOfRow(55.0), shareOfRow(50.0), shareOfRow(0.0), shareOfRow(-70.0))
        )
        // No wedges between the passes: that is why it is this satellite.
        assertTrue("${100.0 * missingInTheBelt / belt}% of the belt unphotographed", missingInTheBelt < belt / 200)
        assertTrue("laid whole over only ${100 * whole / n}% of the world", whole > 0.70 * n)
        // It is late November: nothing north of the edge of the night, all of it south of it.
        assertEquals(0.0, shareOfRow(65.0), 0.0)
        assertEquals(0.0, shareOfRow(80.0), 0.0)
        assertTrue(shareOfRow(50.0) > 0.98)
        assertTrue(shareOfRow(0.0) > 0.97)
        assertTrue(shareOfRow(-70.0) > 0.97)
        // And between, a slope and not a step: no row jumps by a third of the whole.
        var steepest = 0.0
        for (y in 1 until h) {
            val jump = Math.abs(shareOfRow(90.0 - (y + 0.5) * 180.0 / h) - shareOfRow(90.0 - (y - 0.5) * 180.0 / h))
            if (jump > steepest) steepest = jump
        }
        assertTrue("the photograph ends at a step of $steepest", steepest < 0.33)
    }

    /** Laid over the November map: the map where there is no photograph, the day where there is. */
    @Test
    fun `over the month's map the day is where it was photographed and the map where it was not`() {
        val (w, h, pixels) = sent()
        val picture = SatellitePhoto.picture(pixels, w, h)
        val world = HemisphereView(context)
        world.atMs = DailyImageStore.msOf("2026-11-22")
        val bitmap = world.dayMapForTest()
        val map = IntArray(w * h)
        bitmap.getPixels(map, 0, w, 0, 0, w, h)
        val laid = SatellitePhoto.over(map, w, h, picture)!!
        fun luma(c: Int) = (((c shr 16) and 0xFF) * 3 + ((c shr 8) and 0xFF) * 6 + (c and 0xFF)) / 10
        var northSame = 0
        var north = 0
        var photographExactly = 0
        var south = 0
        var mapLuma = 0L
        var laidLuma = 0L
        for (y in 0 until h) {
            val latitude = 90.0 - (y + 0.5) * 180.0 / h
            for (x in 0 until w) {
                val i = y * w + x
                if (latitude > 64.0) {
                    // The land and the ice of it, that is: the sea is
                    // brought to the photograph's light.
                    if ((map[i] and 0xFF) > ((map[i] shr 16) and 0xFF) + 8) continue
                    north++
                    if (laid[i] == (map[i] or (0xFF shl 24))) northSame++
                } else if (latitude < 45.0 && picture.pixels[i] ushr 24 == 255) {
                    south++
                    if (laid[i] == (pixels[i] or (0xFF shl 24))) photographExactly++
                    mapLuma += luma(map[i])
                    laidLuma += luma(laid[i])
                }
            }
        }
        println(
            "MEASURE laid over the November map: north of 64 N the map itself at $northSame of $north pixels that are not sea | south of 45 N the photograph itself at $photographExactly of $south, mean brightness %.0f where the map's is %.0f"
                .format(laidLuma.toDouble() / south, mapLuma.toDouble() / south)
        )
        assertEquals("the map was changed where there is no photograph", north, northSame)
        assertEquals("the photograph was changed where it is laid whole", south, photographExactly)
        // A day has cloud in it and a month's composite has none: it is a brighter world.
        assertTrue(laidLuma > mapLuma * 1.3)
        assertFalse(laid.contentEquals(map))
    }

    private fun resource(name: String): Triple<Int, Int, IntArray> {
        val raw = javaClass.classLoader!!.getResourceAsStream(name)!!.use { it.readBytes() }
        val picture = BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inScaled = false })!!
        val out = IntArray(picture.width * picture.height)
        picture.getPixels(out, 0, picture.width, 0, 0, picture.width, picture.height)
        return Triple(picture.width, picture.height, out)
    }

    private fun mapOf(day: String, w: Int, h: Int): IntArray {
        val world = HemisphereView(context)
        world.atMs = DailyImageStore.msOf(day)
        return IntArray(w * h).also { world.dayMapForTest().getPixels(it, 0, w, 0, 0, w, h) }
    }

    /**
     * The longest night, when the photograph stops at fifty-one north by one
     * pass and fifty-seven by another: seen from over the pole it was a
     * circle drawn round a clear sea of another blue. Beyond the end the map
     * goes on as the photograph does: as bright, over the sea, in the five
     * degrees beyond it as in the five before, and as grey; under the cloud
     * of that same night, and not the photograph's smeared.
     */
    @Test
    fun `where the photograph stops the map goes on in its light, under the night's cloud`() {
        val (w, h, pixels) = resource("gibs-photo-2026-12-21.jpg")
        val (nw, nh, dark) = resource("gibs-night-north-2026-12-21.png")
        val night = PolarNight.brightness(dark, nw, nh, PolarNight.Pole.NORTH)
        val map = mapOf("2026-12-21", w, h)
        fun world(picture: SatellitePhoto.Picture) = SatellitePhoto.over(map, w, h, picture)!!
        val picture = SatellitePhoto.picture(pixels, w, h, mapOf(PolarNight.Pole.NORTH to night))
        val now = world(picture)
        val from = picture.ends.single { it.pole == PolarNight.Pole.NORTH }.from
        fun sea(argb: Int) = (argb and 0xFF) > ((argb shr 16) and 0xFF) + 8 && maxOf((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF) < 110
        /** The mean red, green and blue of [of] over the map's sea, the rows from [nearer] to [further] from the end of the photograph. */
        fun mean(of: IntArray, nearer: Int, further: Int): DoubleArray {
            val sum = DoubleArray(3)
            var n = 0
            for (x in 0 until w) for (y in from[x] + nearer until from[x] + further) {
                val i = y * w + x
                if (y < 0 || !sea(map[i])) continue
                n++
                for (c in 0..2) sum[c] += ((of[i] shr (16 - 8 * c)) and 0xFF).toDouble()
            }
            return DoubleArray(3) { sum[it] / n }
        }
        // Rows of a third of a degree: a degree to six before the end, where
        // it is all but whole, and one to six beyond.
        val before = mean(now, 14, 28)
        val beyond = mean(now, -17, -3)
        val alone = mean(world(SatellitePhoto.Picture(w, h, picture.pixels)), -17, -3)
        val unlit = mean(world(SatellitePhoto.picture(pixels, w, h)), -17, -3)
        fun said(c: DoubleArray) = c.joinToString("/") { "%.0f".format(it) }
        println("MEASURE the sea either side of the photograph's end, 21 Dec 2026: ${said(before)} before it, ${said(beyond)} beyond; ${said(alone)} by the map alone, ${said(unlit)} with no night's cloud")
        for (c in 0..2) assertEquals("colour $c beyond the end against before it", 1.0, beyond[c] / before[c], 0.2)
        assertTrue("the map alone is as bright: there was nothing to mend", alone[0] < before[0] / 5)
        assertTrue("with no cloud sent the sea is still the map's: ${said(unlit)}", unlit[0] > alone[0] * 3 && unlit[2] - unlit[0] < 25)
        // Far beyond, clear sea is the map's own again; and what was laid whole is the photograph.
        val top = (0 until w).filter { sea(map[3 * w + it]) }.map { (world(SatellitePhoto.picture(pixels, w, h))[3 * w + it] and 0xFFFFFF) to (map[3 * w + it] and 0xFFFFFF) }
        assertTrue("no sea at the pole to look at", top.size > w / 2)
        for ((laid, own) in top) assertTrue("at the pole the sea is toned: %06X for %06X".format(laid, own), Math.abs((laid shr 16) - (own shr 16)) <= 8)
        for (i in now.indices step 11) if (picture.pixels[i] ushr 24 == 255 && i < (h - 8) * w) assertEquals("the photograph was changed at $i", pixels[i] or (0xFF shl 24), now[i])
        // No row of it steps by a third of the way from one to the next.
        var steepest = 0.0
        for (y in 90..130) {
            fun row(i: Int) = (0 until w).filter { sea(map[i * w + it]) && sea(map[(i + 1) * w + it]) }
            val both = row(y)
            if (both.size < 100) continue
            steepest = maxOf(steepest, Math.abs(both.sumOf { ((now[y * w + it] shr 8) and 0xFF) - ((now[(y + 1) * w + it] shr 8) and 0xFF) }.toDouble() / both.size))
        }
        println("MEASURE from row to row over the sea there, at most %.1f of 255".format(steepest))
        assertTrue("a step of $steepest between two rows", steepest < 12)
    }

    /** The night's cloud lies where it is, either way up: a bank over one meridian in the north, and over another in the south. */
    @Test
    fun `the night's cloud is laid where it is over either pole`() {
        val w = 1024
        val h = 512
        // The world all sea, photographed to sixty and no further; and one square of high cloud at 75, 90 east.
        val sea = rgb(8, 16, 50)
        val shot = rgb(60, 62, 72)
        val white = rgb(236, 234, 238)
        val pixels = IntArray(w * h) {
            val latitude = 90.0 - (it / w + 0.5) * 180.0 / h
            if (Math.abs(latitude) > 60) rgb(0, 0, 0) else if ((it / 7) % 4 == 0) white else shot
        }
        for (pole in PolarNight.Pole.entries) {
            val nw = PolarNight.WIDTH
            val nh = PolarNight.HEIGHT
            val night = ByteArray(nw * nh)
            for (y in 0 until nh) for (x in 0 until nw) {
                val latitude = if (pole == PolarNight.Pole.NORTH) 90.0 - (y + 0.5) / 2 else -40.0 - (y + 0.5) / 2
                val longitude = -180.0 + (x + 0.5) / 2
                if (Math.abs(Math.abs(latitude) - 75) < 4 && Math.abs(longitude - 90) < 8) night[y * nw + x] = 255.toByte()
            }
            val laid = SatellitePhoto.over(IntArray(w * h) { sea }, w, h, SatellitePhoto.picture(pixels, w, h, mapOf(pole to night)))!!
            fun at(latitude: Double, longitude: Double) = (laid[((90 - latitude) / 180 * h).toInt() * w + ((longitude + 180) / 360 * w).toInt()] shr 16) and 0xFF
            val sign = if (pole == PolarNight.Pole.NORTH) 1 else -1
            assertTrue("$pole: no cloud where the night has it: ${at(75.0 * sign, 90.0)}", at(75.0 * sign, 90.0) > 225)
            for ((latitude, longitude) in listOf(75.0 to -90.0, 75.0 to 60.0, 85.0 to 90.0, 66.0 to 90.0)) {
                assertTrue("$pole: cloud at $latitude, $longitude: ${at(latitude * sign, longitude)}", at(latitude * sign, longitude) < 70)
            }
            assertTrue("$pole: and at the other pole too: ${at(-75.0 * sign, 90.0)}", at(-75.0 * sign, 90.0) < 70)
        }
    }
}
