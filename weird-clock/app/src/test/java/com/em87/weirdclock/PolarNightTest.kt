package com.em87.weirdclock

import android.graphics.BitmapFactory
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The clouds over the pole the sun does not reach — see [PolarNight].
 *
 * On the real pictures of 21 December 2026: the photograph, which ends at
 * fifty-six north, and the height of the cloud Aqua saw that night over
 * the pole. By eye, from over the pole, it was a clear disc with weather
 * all round it. "Las nubes del círculo polar iban cercando un círculo."
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PolarNightTest {

    private fun pixels(name: String): Triple<Int, Int, IntArray> {
        val raw = javaClass.classLoader!!.getResourceAsStream(name)!!.use { it.readBytes() }
        val picture = BitmapFactory.decodeByteArray(raw, 0, raw.size)!!
        val out = IntArray(picture.width * picture.height)
        picture.getPixels(out, 0, picture.width, 0, 0, picture.width, picture.height)
        return Triple(picture.width, picture.height, out)
    }

    private val north = PolarNight.Pole.NORTH
    private val south = PolarNight.Pole.SOUTH

    /** The mean of the rows of a world of cloud between two latitudes. */
    private fun mean(cover: ByteArray, width: Int, height: Int, from: Double, to: Double): Double {
        var sum = 0L
        var n = 0
        for (y in 0 until height) {
            val latitude = 90.0 - (y + 0.5) * 180.0 / height
            if (latitude < from || latitude > to) continue
            for (x in 0 until width) sum += cover[y * width + x].toInt() and 0xFF
            n += width
        }
        return sum.toDouble() / n
    }

    // ---------------------------------------------------------- what is asked

    @Test
    fun `it asks for the pole and no more, a day at a time`() {
        val url = PolarNight.url("2026-12-21", north)
        assertTrue(url, url.startsWith(SatelliteClouds.HOST))
        for (said in listOf("LAYERS=MODIS_Aqua_Cloud_Top_Height_Night", "BBOX=40,-180,90,180", "WIDTH=720", "HEIGHT=100", "TIME=2026-12-21")) {
            assertTrue("no $said in $url", said in url)
        }
        assertTrue("BBOX=-90,-180,-40,180" in PolarNight.url("2026-06-21", south))
    }

    /**
     * Asked for on every day the photograph fell short, as measured on the
     * photographs of 2026 themselves, and not all the year round.
     */
    @Test
    fun `it is asked for when the photograph falls short of the pole`() {
        // The days it had nothing at the pole, either end of each run of them.
        for (day in listOf("2026-01-20", "2026-02-20", "2026-03-28", "2026-09-12", "2026-10-05", "2026-11-20", "2026-12-21")) {
            assertTrue("$day has no photograph of the north pole", PolarNight.dark(day, north))
        }
        for (day in listOf("2026-02-20", "2026-03-10", "2026-04-28", "2026-06-21", "2026-08-10", "2026-10-28")) {
            assertTrue("$day has no photograph of the south pole", PolarNight.dark(day, south))
        }
        for (day in listOf("2026-05-10", "2026-06-21", "2026-08-10")) assertFalse(day, PolarNight.dark(day, north))
        for (day in listOf("2026-11-20", "2026-12-21", "2026-01-20")) assertFalse(day, PolarNight.dark(day, south))
        assertFalse("not a day", PolarNight.dark("yesterday", north))
    }

    // --------------------------------------------------------- what it says

    /** The service's colours, a height every eight hundred metres, and the fifty-metre ones in between. */
    @Test
    fun `the higher the cloud's top the more of it there is, and clear sky is none`() {
        val heights = listOf(
            0xFF0000, 0xAA0000, 0x6E0000, 0x700102, 0x7C5B05, 0xF0BE40, 0xFFFF00, 0x00DC00,
            0x008800, 0x005000, 0x0088EE, 0x0000FF, 0x0000AA, 0x000064, 0xB70F8D, 0x660077
        ).map { PolarNight.cover(0xFF000000.toInt() or it) }
        println("MEASURE the cloud of each eight hundred metres: $heights")
        assertEquals("cloud under a kilometre is hardly any in the photograph either", 0, heights.first())
        assertEquals(SatelliteClouds.THICKEST, heights.last())
        for (i in 2 until heights.size) assertTrue("no more at step $i than under it: $heights", heights[i] > heights[i - 1])
        // A fifth of the way up the curve a ninth of it, and half way half.
        assertEquals(SatelliteClouds.THICKEST * 0.117, heights[4].toDouble(), 2.0)
        assertEquals(SatelliteClouds.THICKEST / 2.0, PolarNight.cover(0xFF008800.toInt()).toDouble(), 4.0)
        // One of the sixteen the service tells apart in a step.
        assertEquals(PolarNight.cover(0xFF0088EE.toInt()), PolarNight.cover(0xFF028AEF.toInt()))
        assertEquals("clear sky", 0, PolarNight.cover(0x00DCDCFF))
        assertEquals("nothing at all", 0, PolarNight.cover(0))
    }

    /** One place of high cloud in a clear sky: spread as far on the ground wherever it is, and all of it still there. */
    @Test
    fun `a place is the middle of the half degree round it, on the ground`() {
        val w = PolarNight.WIDTH
        val h = PolarNight.HEIGHT
        for ((latitude, wide) in listOf(41.25 to 3, 60.25 to 5, 80.25 to 13)) for (pole in PolarNight.Pole.entries) {
            val y = ((90.0 - latitude) * 2).toInt().let { if (pole == north) it else h - 1 - it }
            val pixels = IntArray(w * h)
            // Across the date line, which the picture goes round.
            pixels[y * w] = 0xFF660077.toInt()
            val soft = PolarNight.field(pixels, w, h, pole)
            val row = (0 until w).filter { soft[y * w + it].toInt() != 0 }
            assertEquals("$pole at $latitude: as many across", wide, row.size)
            assertTrue("$pole at $latitude: not round the date line", w - 1 in row && 1 in row)
            var all = 0
            for (v in soft) all += v.toInt() and 0xFF
            assertEquals("$pole at $latitude: cloud made or lost", 217.0, all.toDouble(), 217 * 0.12)
        }
        // At the pole itself the row is one place, and the same all along.
        val spokes = IntArray(w * h) { i -> if (i % 7 == 0) 0xFF660077.toInt() else 0 }
        val soft = PolarNight.field(spokes, w, h, north)
        val pole = (0 until w).map { soft[it].toInt() and 0xFF }
        assertTrue("spokes at the pole: ${pole.min()} to ${pole.max()}", pole.max() - pole.min() <= 4)
        // And nothing is made of a picture that is not the size it says.
        assertTrue(PolarNight.field(IntArray(10), w, h, north).all { it.toInt() == 0 })
    }

    // -------------------------------------------------- the going over to it

    private fun kept(from: Int, to: Int): FloatArray = FloatArray(360) { if (it in from until to) 1f else 0f }

    @Test
    fun `short of its end the photograph goes over to the night a little at a time`() {
        // Ends at fifty-six north: row sixty-eight is the first there is.
        val share = PolarNight.share(kept(68, 360), north)
        for (y in 0 until 68) assertEquals("row $y has no photograph", 0f, share[y], 0f)
        for (y in 69 until 84) assertTrue("row $y no more the photograph's than the one before", share[y] > share[y - 1])
        assertTrue("its last row is nearly all the night's: ${share[68]}", share[68] < 0.02f)
        assertEquals("half way over, half of it", 0.5f, (share[75] + share[76]) / 2f, 0.02f)
        for (y in 84 until 360) assertEquals("row $y is the photograph's", 1f, share[y], 0f)
        // The same the other way up.
        assertArrayEquals(share.reversedArray(), PolarNight.share(kept(0, 292), south), 0f)
        // One that goes all the way is left as it is, a hole in it and all.
        val whole = kept(0, 360).also { it[80] = 0.4f }
        assertArrayEquals(whole, PolarNight.share(whole, north), 0f)
        assertArrayEquals(whole, PolarNight.share(whole, south), 0f)
        // And one with nothing in it at all does not run off its end.
        assertArrayEquals(FloatArray(360), PolarNight.share(FloatArray(360), north), 0f)
    }

    @Test
    fun `each place is the one's by as much as it is not the other's`() {
        val w = 720
        val kept = kept(68, 360).also { it[90] = 0.5f }
        // As the photograph's comes: a hundred everywhere, thinned by what is kept of the row.
        val cover = ByteArray(w * 360) { i -> (100 * kept[i / w]).toInt().toByte() }
        val was = cover.copyOf()
        PolarNight.over(cover, kept, w, ByteArray(w * 100) { 60 }, north)
        fun at(y: Int) = cover[y * w + 11].toInt() and 0xFF
        assertEquals("over the pole", 60, at(0))
        assertEquals("beyond the photograph's end", 60, at(67))
        val share = PolarNight.share(kept, north)
        for (y in 68 until 84) assertEquals("row $y", 60 + 40 * share[y], at(y).toFloat(), 0.6f)
        assertEquals("a row half of which was not photographed", 80, at(90))
        for (y in 100 until 360) assertEquals("row $y, which the night's picture does not reach", 100, at(y))
        // Two that do not lie over each other are left alone.
        val other = was.copyOf()
        PolarNight.over(other, kept, w, ByteArray(w * 90) { 60 }, north)
        assertArrayEquals(was, other)
    }

    /** The real ones: from nothing at all over the pole to as much as there is round it, and no step where the one ends. */
    @Test
    fun `on the 21st of December there is weather over the north pole`() {
        val (w, h, photo) = pixels("gibs-clouds-2026-12-21.jpg")
        val kept = SatelliteClouds.rowsKept(photo, w, h)
        val cover = SatelliteClouds.field(photo, w, h)
        val bare = cover.copyOf()
        val (cw, ch, colours) = pixels("gibs-night-north-2026-12-21.png")
        assertEquals("720x100", "${cw}x$ch")
        PolarNight.over(cover, kept, w, PolarNight.field(colours, cw, ch, north), north)
        val was = mean(bare, w, h, 60.0, 90.0)
        val now = mean(cover, w, h, 60.0, 90.0)
        val round = mean(cover, w, h, 35.0, 48.0)
        println("MEASURE cloud north of sixty: %.1f without the night's, %.1f with it; %.1f from 35 to 48".format(was, now, round))
        assertEquals("the photograph has cloud up there: it is the wrong day", 0.0, was, 0.1)
        assertTrue("still clear over the pole: $now", now > 15)
        assertTrue("more cloud over the pole than anywhere: $now against $round", now < round)
        // Row by row, no step: the mean of a row is within a few of the one above it all the way.
        var most = 0.0
        var where = 0.0
        for (y in 4 until 100) {
            val latitude = 90.0 - (y + 0.5) / 2
            val step = Math.abs(mean(cover, w, h, latitude - 0.1, latitude + 0.1) - mean(cover, w, h, latitude + 0.4, latitude + 0.6))
            if (step > most) {
                most = step
                where = latitude
            }
        }
        var bareMost = 0.0
        for (y in 4 until 100) {
            val latitude = 90.0 - (y + 0.5) / 2
            bareMost = maxOf(bareMost, Math.abs(mean(bare, w, h, latitude - 0.1, latitude + 0.1) - mean(bare, w, h, latitude + 0.4, latitude + 0.6)))
        }
        println("MEASURE the most one row steps from the next: %.1f at %.1f north, %.1f without the night's".format(most, where, bareMost))
        assertTrue("a step at $where north: $most", most < 8)
        // And south of where it goes over, nothing is touched.
        val share = PolarNight.share(kept, north)
        var whole = 0
        for (y in 0 until h) if (share[y] >= 1f) {
            whole++
            for (x in 0 until w step 7) assertEquals("row $y was changed", bare[y * w + x], cover[y * w + x])
        }
        assertTrue("hardly any of the world is the photograph's: $whole rows", whole > h * 6 / 10)
    }

    // --------------------------------------------------------- on the phone

    private val context: android.content.Context
        get() = androidx.test.core.app.ApplicationProvider.getApplicationContext()

    private fun bytes(name: String): ByteArray = javaClass.classLoader!!.getResourceAsStream(name)!!.use { it.readBytes() }

    /** The globe's clouds switched on at [at], with [answer] at the other end of the wire. */
    private fun onThePhone(at: String, answer: (String) -> ByteArray?, look: (now: Long, asked: List<String>) -> Unit) {
        val real = CloudStore.fetch
        val realNetwork = CloudStore.unmetered
        val asked = ArrayList<String>()
        val now = LiveClouds.frameTime("time=$at", null)!!
        try {
            TimeKeeper.standingAtForTest = now
            androidx.preference.PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
                .putBoolean(Prefs.WEATHER, true)
                .putBoolean(Prefs.HEMISPHERE_CLOUDS, true)
                .commit()
            CloudStore.unmetered = { false }
            CloudStore.fetch = CloudStore.Fetch { url ->
                asked += url
                answer(url)
            }
            CloudStore.forget(context)
            look(now, asked)
        } finally {
            CloudStore.forget(context)
            CloudStore.fetch = real
            CloudStore.unmetered = realNetwork
            TimeKeeper.standingAtForTest = null
        }
    }

    /** Fetched beside the photographs, the pole there is no photograph of: the north one in December, the south one in June, both in March. */
    @Test
    fun `the pole in the dark is fetched beside the photographs`() {
        for ((at, poles) in listOf(
            // At noon: six hours on it is still the same day's that is wanted.
            "2026-12-23T12:00:00Z" to listOf("BBOX=40,-180,90,180"),
            "2026-06-23T12:00:00Z" to listOf("BBOX=-90,-180,-40,180"),
            "2026-03-22T12:00:00Z" to listOf("BBOX=40,-180,90,180", "BBOX=-90,-180,-40,180")
        )) onThePhone(at, { bytes("gibs-night-north-2026-12-21.png") }) { now, asked ->
            var runs = 0
            while (CloudStore.refresh(context, now) && runs < 10) runs++
            val nights = asked.filter { PolarNight.LAYER in it }
            for (box in listOf("BBOX=40,-180,90,180", "BBOX=-90,-180,-40,180")) {
                assertEquals("$at, $box", if (box in poles) CloudStore.KEEP_DAYS else 0, nights.count { box in it })
            }
            // The same days as the photographs, and then there is nothing more to go for.
            fun days(of: List<String>) = of.map { it.substringAfter("&TIME=") }.toSet()
            assertEquals(days(asked - nights.toSet()), days(nights))
            assertFalse("$at: it wants more", CloudStore.stale(context, now + CloudStore.EVERY_MS + 1))
            assertTrue("nothing kept to be thrown away", context.cacheDir.list()!!.any { it.startsWith("night-") })
            CloudStore.forget(context)
            assertEquals("left behind", 0, context.cacheDir.list()!!.count { it.startsWith("night-") })
        }
    }

    /**
     * What a lost pass of the satellite has left is filled from the night
     * before: a strip with nothing in it at all. Not a clear patch with
     * cloud round about, which is weather; and nothing that is there is
     * changed. Over the date line as anywhere.
     */
    @Test
    fun `a lost pass is filled from the night before, and clear sky is left`() {
        val w = PolarNight.WIDTH
        val h = PolarNight.HEIGHT
        val low = 0xFFFF0000.toInt()
        val high = 0xFF660077.toInt()
        val before = IntArray(w * h) { high }
        for (pole in PolarNight.Pole.entries) {
            fun row(latitude: Int) = if (pole == PolarNight.Pole.NORTH) (90 - latitude) * 2 else (latitude - 40) * 2
            // Cloud everywhere but for a strip of thirty degrees across the
            // date line, forty to sixty, and a clear patch of five elsewhere.
            val lost = IntArray(w * h) { low }
            for (latitude in 40 until 60) for (half in 0..1) for (d in -30 until 30) lost[(row(latitude) + half).coerceIn(0, h - 1) * w + Math.floorMod(d, w)] = 0
            for (latitude in 50 until 53) for (half in 0..1) for (d in 300 until 310) lost[(row(latitude) + half).coerceIn(0, h - 1) * w + d] = 0
            val sent = lost.copyOf()
            val filled = PolarNight.fill(lost, before, w, h, pole)
            println("MEASURE a strip of 60 by 40 pixels lost, $pole: $filled filled")
            assertEquals("$pole: the middle of the strip", high, lost[row(50) * w + 0])
            assertEquals("$pole: this side of the date line", high, lost[row(50) * w + 8])
            assertEquals("$pole: and that", high, lost[row(50) * w + w - 8])
            assertEquals("$pole: clear sky was filled", 0, lost[row(51) * w + 305])
            var changed = 0
            for (i in lost.indices) if (lost[i] != sent[i]) {
                changed++
                assertEquals("$pole: something that was there was changed", 0, sent[i])
            }
            assertEquals(filled, changed)
            assertTrue("$pole: only $filled of it", filled > 400)
            // The cloud a place is near may be across the date line from it.
            val beside = IntArray(w * h) { if (it % w < 60) 0 else low }
            PolarNight.fill(beside, before, w, h, pole)
            assertEquals("$pole: filled with cloud just over the date line", 0, beside[row(50) * w + 3])
            assertEquals("$pole: the middle of a strip from the date line", high, beside[row(50) * w + 30])
            // Nor from a night that has nothing there either.
            assertEquals(0, PolarNight.fill(sent.copyOf(), IntArray(w * h), w, h, pole))
        }
        assertEquals("of another size", 0, PolarNight.fill(IntArray(w * h), IntArray(4), w, h, PolarNight.Pole.NORTH))
    }

    /** Worn over the pole as soon as it is here, the day's or while it is not the day before's, in a field of its own. */
    @Test
    fun `the globe has weather over the pole as soon as the night is here`() {
        onThePhone("2026-12-23T00:40:00Z", { null }) { now, _ ->
            java.io.File(context.cacheDir, "clouds-2026-12-21.jpg").writeBytes(bytes("gibs-clouds-2026-12-21.jpg"))
            fun over(f: SatelliteClouds.Field) = mean(f.cover, f.width, f.height, 60.0, 90.0)
            val bare = CloudStore.cached(context, now)!!
            assertEquals(0.0, over(bare), 0.1)
            org.junit.Assert.assertSame("made again for nothing", bare, CloudStore.cached(context, now))
            val before = java.io.File(context.cacheDir, "night-north-2026-12-20.png")
            before.writeBytes(bytes("gibs-night-north-2026-12-21.png"))
            val old = CloudStore.cached(context, now)!!
            assertTrue("the night before's is not worn: ${over(old)}", over(old) > 15)
            // The day's own, when it is here: cloud too low for the veil, to be told from the other.
            val clear = java.io.ByteArrayOutputStream().also { out ->
                android.graphics.Bitmap.createBitmap(PolarNight.WIDTH, PolarNight.HEIGHT, android.graphics.Bitmap.Config.ARGB_8888)
                    .apply { eraseColor(0xFFFF0000.toInt()) }
                    .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            }.toByteArray()
            val own = java.io.File(context.cacheDir, "night-north-2026-12-21.png")
            own.writeBytes(clear)
            assertEquals("the day's own is not worn before the day before's", 0.0, over(CloudStore.cached(context, now)!!), 0.1)
            // And with nothing at all in it, no satellite having gone over: the night before's in its place.
            own.writeBytes(java.io.ByteArrayOutputStream().also { out ->
                android.graphics.Bitmap.createBitmap(PolarNight.WIDTH, PolarNight.HEIGHT, android.graphics.Bitmap.Config.ARGB_8888)
                    .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            }.toByteArray())
            own.setLastModified(own.lastModified() + 5_000)
            assertEquals("a night with no pass in it is worn empty", over(old), over(CloudStore.cached(context, now)!!), 0.5)
        }
    }
}
