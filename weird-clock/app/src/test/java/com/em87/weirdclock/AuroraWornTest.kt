package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Which aurora the globe wears: last night's photograph of it where there
 * is one to be read, and the one worked out from the magnetic index where
 * there is not — see [Aurora].
 *
 * Until version 40.29 there was only the photograph, and it was worn on
 * every date the world was turned to; with the moon up there was nothing;
 * and in the best storm of the year there was less than on a quiet night.
 *
 * Held against real nights: the storm of the 20th of January 2026 and the
 * quiet 8th of December, each as the service sent it, with the index of
 * those days as Potsdam gives it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AuroraWornTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)
    private val hour = 3_600_000L

    private fun utc(day: String, hours: Double = 0.0): Long = DailyImageStore.msOf(day)!! + (hours * hour).toLong()

    private fun bytes(name: String): ByteArray = javaClass.classLoader!!.getResourceAsStream(name)!!.use { it.readBytes() }

    private fun lights(key: String) = prefs.edit().putBoolean(Prefs.WEATHER, true).putString(Prefs.HEMISPHERE_LIGHTS, key).commit()

    @Before
    fun nothingOnThePhone() {
        lights("both")
        NightLightStore.forget(context)
        context.cacheDir.listFiles()!!.forEach { it.delete() }
    }

    @After
    fun tidy() {
        NightLightStore.forget(context)
        TimeKeeper.standingAtForTest = null
    }

    /** An index for each three hours from a day on. */
    private fun series(from: String, vararg kp: Double): KpSeries = KpSeries.EMPTY.with(
        kp.withIndex().associate { (i, v) -> KpSeries.blockOf(utc(from)) + i to Math.round(v * 3).toInt() },
        utc(from) + kp.size * KpSeries.STEP_MS
    )

    private fun potsdam(name: String, now: Long): KpSeries =
        KpSeries.EMPTY.with(KpStore.measured(bytes(name).decodeToString()), now)

    // ------------------------------------------------------------------ the rule

    /** At now, with last night's photograph and nothing out of the way, the photograph; and the other where it cannot say. */
    @Test
    fun `the photograph is worn where it can be read and the other where it cannot`() {
        val now = utc("2026-01-12", 12.0)
        val quiet = series("2026-01-10", *DoubleArray(40) { 2.0 })
        val worn = Aurora.worn("2026-01-12", quiet, now, 0L)
        assertEquals(1f, worn.photographed, 0f)
        assertEquals(2.0, worn.kp, 1e-9)
        assertEquals(0f, worn.workedWhere(1f), 0f)
        assertEquals(1f, worn.workedWhere(0f), 0f)
        assertEquals("half way between the two there is half of each", 0.5f, worn.workedWhere(0.5f), 1e-6f)
        // No photograph of that night, and nothing known of the field.
        assertEquals(0f, Aurora.worn(null, quiet, now, 0L).photographed, 0f)
        assertEquals(1f, Aurora.worn(null, quiet, now, 0L).workedWhere(1f), 0f)
        val unknown = Aurora.worn("2026-01-12", null, now, 0L)
        assertEquals("with nobody to say, the photograph", 1f, unknown.photographed, 0f)
        assertEquals(0f, unknown.workedWhere(0f), 0f)
        assertEquals(0f, Aurora.worn("2026-01-12", quiet, utc("2026-02-12"), 0L).worked, 0f)
    }

    /**
     * "Si tiro al futuro con el globo aparecen auroras." Ahead of now there
     * is what there is at now, going as the clouds go, and nothing that was
     * not there: not the storm that is foretold for tomorrow, on a phone
     * with last night's photograph or without.
     */
    @Test
    fun `ahead of now no aurora comes, and what there is goes as the clouds do`() {
        val now = utc("2026-01-12", 12.0)
        // Quiet up to now, and a storm foretold from six hours on, to noon of the 15th.
        val kp = series("2026-01-10", *DoubleArray(44) { if (it < 22) 2.0 else 7.0 })
        for (photograph in listOf("2026-01-12", null)) {
            fun at(minute: Int) = Aurora.worn(photograph, kp, now + minute * 60_000L, minute * 60_000L)
            val here = at(0)
            assertEquals(1f, here.left, 0f)
            for (minute in 0..4320 step 5) {
                val then = at(minute)
                assertEquals("what is left $minute min ahead", WeatherAhead.left(minute * 60_000L), then.left, 0f)
                assertEquals("the photograph $minute min ahead", here.photographed, then.photographed, 0f)
                assertEquals("the index $minute min ahead", here.kp, then.kp, 0.0)
                for (believed in listOf(0f, 0.5f, 1f)) assertEquals(
                    "the one worked out $minute min ahead", here.workedWhere(believed), then.workedWhere(believed), 0f
                )
            }
            assertEquals("six hours on there is some of it yet", 0f, at(360).left, 0f)
        }
        // Behind now it is each night's own, and all of it.
        assertEquals(1f, Aurora.worn(null, kp, now - 30 * hour, -30 * hour).left, 0f)
    }

    /** A storm that there was not last night takes the photograph off; one that there was, and is over, leaves it. */
    @Test
    fun `a storm that has just begun is worn over last night's quiet`() {
        val now = utc("2026-01-12", 13.5)
        fun with(kpNow: Double, before: Double): Aurora.Worn {
            val kp = series("2026-01-10", *DoubleArray(28) { if (it >= 20) kpNow else before })
            return Aurora.worn("2026-01-12", kp, now, 0L)
        }
        assertEquals("as it was", 1f, with(2.0, 2.0).photographed, 0f)
        assertEquals("a little more", 1f, with(3.0, 2.0).photographed, 0f)
        assertEquals("a storm", 0f, with(7.0, 2.0).photographed, 0f)
        assertEquals(1f, with(7.0, 2.0).workedWhere(1f), 0f)
        assertEquals("a storm that is over", 1f, with(1.0, 7.0).photographed, 0f)
        // By how much more it is than on the whole of the photograph's day, not at once.
        val shares = (0..20).map { with(2.0 + it / 3.0, 2.0).photographed }
        println("MEASURE the photograph's share as it goes from Kp 2 to 8.7 by thirds: ${shares.joinToString(" ") { "%.2f".format(it) }}")
        assertTrue("it never goes by halves", shares.any { it > 0.1f && it < 0.9f })
        assertEquals("it comes back on the way", shares.sortedDescending(), shares)
    }

    /** What the photograph's night was is asked of its own day, whenever that is. */
    @Test
    fun `last night is the photograph's own`() {
        // Quiet on the 10th, a storm all through the 11th, quiet after.
        val kp = series("2026-01-10", *DoubleArray(32) { if (it in 8 until 16) 7.0 else 1.0 })
        // Wound back to the storm, with that day's photograph: it is in it.
        assertEquals(1f, Aurora.worn("2026-01-11", kp, utc("2026-01-11", 5.0), -30 * hour).photographed, 0f)
        // With the day before's, which is what there is until the day's own has come, it is not.
        assertEquals(0f, Aurora.worn("2026-01-10", kp, utc("2026-01-11", 5.0), -30 * hour).photographed, 0f)
        // And standing at now, on a day that is not over, it is what has been flown over since yesterday at this hour.
        assertEquals(1f, Aurora.worn("2026-01-11", kp, utc("2026-01-11", 22.0), 0L).photographed, 0f)
        assertEquals("two hours into the storm, with a photograph of the quiet", 0f, Aurora.worn("2026-01-11", kp, utc("2026-01-11", 2.0), 0L).photographed, 0f)
    }

    // ------------------------------------------------------------------ the store

    private fun put(raw: String?, clean: String?, day: String, cleanDay: String = day) {
        raw?.let { File(context.cacheDir, "lights-raw-$day.png").writeBytes(bytes(it)) }
        clean?.let { File(context.cacheDir, "lights-clean-$cleanDay.png").writeBytes(bytes(it)) }
    }

    private fun known(kp: KpSeries) = File(context.cacheDir, "kp.txt").writeText(kp.text())

    /** The aurora of the 8th of November was on the globe on every date there is. */
    @Test
    fun `the raw night is of its own nights and the cities are of all of them`() {
        put("gibs-lights-raw-aurora.png", "gibs-lights-clean-aurora.png", "2026-11-08", "2026-11-07")
        val now = utc("2026-11-08", 20.0)
        fun at(ahead: Long) = NightLightStore.skyFor(context, now + ahead, now)!!
        val day = DailyImageStore.DAY_MS
        assertNotNull(at(0L).raw)
        assertTrue(at(0L).believedAt((90 - 65.0) / 180) == 1f && at(0L).haze != null)
        // The day after, with nothing newer on the phone, it is last night's; the day after that it is nobody's.
        assertNotNull(NightLightStore.skyFor(context, now + day, now + day)!!.haze)
        val old = NightLightStore.skyFor(context, now + 2 * day, now + 2 * day)!!
        assertNotNull("the fires of two nights ago, with their date", old.raw)
        assertNull("the aurora of two nights ago", old.haze)
        assertEquals(0f, old.believedAt((90 - 65.0) / 180), 0f)
        for (away in listOf(-300L, -30L, -1L, 1L, 30L, 400L)) {
            assertNull("the raw night, $away days away", at(away * day).raw)
            assertEquals("the cities, $away days away", "2026-11-07", at(away * day).clean!!.day)
        }
        // Ahead of now it is last night's while any of the present is left, and says it is.
        assertNotNull(at(5 * hour).raw)
        assertEquals(0, at(5 * hour).raw!!.lagDays)
        assertNull(at(6 * hour).raw)
        // The same nights are the same picture, come back to from anywhere.
        assertSame(at(0L).haze, at(0L).haze)
    }

    /** Which rows of a night say anything: by the moon, by the sun, and by there being a reading in them. */
    @Test
    fun `a night is believed where it was dark, moonless and flown over`() {
        fun greys(name: String): Triple<Int, Int, ByteArray> {
            val on = BitmapFactory.decodeByteArray(bytes(name), 0, bytes(name).size, BitmapFactory.Options().apply { inScaled = false })
            val px = IntArray(on.width * on.height).also { on.getPixels(it, 0, on.width, 0, 0, on.width, on.height) }
            return Triple(on.width, on.height, ByteArray(px.size) { NightLights.luminance(px[it]).toByte() })
        }
        val (w, h, raw) = greys("gibs-lights-raw-aurora.png")
        val clean = greys("gibs-lights-clean-aurora.png").third
        /** By the rule, of a night as the store has it: with its twilight out. */
        fun rows(raw: ByteArray, clean: ByteArray?, day: String = "2026-11-08", moon: String = day): FloatArray {
            val night = raw.copyOf()
            NightLights.withoutTwilight(night, w, h, day)
            return NightLights.believed(night, clean, w, h, NightLights.moonlessRows(h, moon))
        }
        val believed = rows(raw, clean)
        fun at(lat: Double, of: FloatArray = believed) = of[((90 - lat) / 180 * h).toInt().coerceIn(0, h - 1)]
        for (lat in listOf(75.0, 65.0, 20.0, -20.0, -50.0)) assertEquals("at $lat", 1f, at(lat), 0f)
        for (lat in listOf(89.0, 82.0, -57.0, -70.0, -89.0)) assertEquals("at $lat, which is past the clean night or in the twilight", 0f, at(lat), 0f)
        // It comes on over three degrees and not in a row.
        val edge = (0 until h).filter { believed[it] > 0f && believed[it] < 1f }
        println("MEASURE the night of 8 November: believed from %.1f to %.1f, coming on in %d rows".format(90 - 180.0 * believed.indexOfFirst { it > 0f } / h, 90 - 180.0 * (believed.indexOfLast { it > 0f } + 1) / h, edge.size))
        assertTrue("it comes on in ${edge.size} rows", edge.size in 8..14)
        for (y in 1 until h) assertTrue("a step at row $y", Math.abs(believed[y] - believed[y - 1]) <= 180f / h / NightLights.BELIEVED_OVER_DEG + 1e-6f)
        // In the depth of winter the raw night has a reading over the pole
        // itself, and the clean one, which is not made there, has none.
        val (_, _, winter) = greys("gibs-lights-raw-quiet.png")
        val its = greys("gibs-lights-clean-quiet.png").third
        assertEquals("alone, at 85", 1f, at(85.0, rows(winter, null, "2026-12-08")), 0f)
        assertEquals("against the clean night, at 85", 0f, at(85.0, rows(winter, its, "2026-12-08")), 0f)
        // A band nobody flew over is not a night without an aurora.
        val half = raw.copyOf()
        for (y in (20.0 / 180 * h).toInt() until (30.0 / 180 * h).toInt()) for (x in 0 until w / 2) half[y * w + x] = 0
        assertEquals(0f, at(65.0, rows(half, clean)), 0f)
        assertEquals(1f, at(50.0, rows(half, clean)), 0f)
        // Under the moon of the 2nd, none of the north.
        val moonlit = rows(raw, clean, moon = "2026-11-02")
        assertTrue((0 until h / 2).all { moonlit[it] == 0f })
    }

    /** How much of a band of latitude is painted by a sky's haze, in parts of a hundred of what was flown over. */
    private fun painted(sky: NightLightStore.Sky, north: Double, south: Double): Double {
        val raw = sky.raw!!
        var n = 0
        var hit = 0
        for (y in ((90 - north) / 180 * raw.height).toInt() until ((90 - south) / 180 * raw.height).toInt()) for (x in 0 until raw.width) {
            val u = (x + 0.5) / raw.width
            val v = (y + 0.5) / raw.height
            if (raw.at(u, v) == 0 || (sky.clean?.at(u, v) ?: 0) > NightLights.CLEAN_FLOOR) continue
            n++
            if (NightLights.wash(sky.hazeAt(u, v), sky.hazeFloor, 0.0) ushr 24 > 0) hit++
        }
        return 100.0 * hit / n
    }

    /**
     * The best aurora of 2026, the 20th of January: the floor the sky's glow
     * has to be over was read off a band of the world it had come down into,
     * and there was less of it on the globe than on a quiet night.
     */
    @Test
    fun `the best storm of the year is not its own background`() {
        put("gibs-lights-raw-storm.png", "gibs-lights-clean-storm.png", "2026-01-20")
        val now = utc("2026-01-20", 23.0)
        val without = NightLightStore.skyFor(context, now, now)!!
        val farWas = painted(without, 55.0, 45.0)
        known(potsdam("gfz-kp-2026-01.json", now))
        val sky = NightLightStore.skyFor(context, now, now)!!
        val oval = painted(sky, 74.0, 58.0)
        val far = painted(sky, 55.0, 45.0)
        println("MEASURE the storm of 20 January 2026: floor ${sky.hazeFloor}, %.0f%% of the sky between 58 and 74 north painted; between 45 and 55 %.0f%%, and %.0f%% with nobody saying how active it was".format(oval, far, farWas))
        assertTrue("the floor is ${sky.hazeFloor}", sky.hazeFloor in 15..35)
        assertTrue("$oval% of the oval is painted", oval > 80.0)
        // And the outer edge of it, as far down as it came, is not taken for a mistake of the instrument.
        assertTrue("of $farWas% between 45 and 55 north there is $far%", far > farWas * 0.75)
    }

    /**
     * The ring the sun leaves in the instrument at seventy-eight north, a
     * block for every orbit: on a quiet night there is no such aurora. And
     * the night's index is what says so, so without it the ring is there.
     */
    @Test
    fun `on a quiet night there is no ring round the pole`() {
        put("gibs-lights-raw-quiet.png", "gibs-lights-clean-quiet.png", "2026-12-08")
        val now = utc("2026-12-08", 23.0)
        val without = NightLightStore.skyFor(context, now, now)!!
        assertNull(without.activity)
        val ringWas = painted(without, 80.0, 76.0)
        val ovalWas = painted(without, 70.0, 60.0)
        known(potsdam("gfz-kp-2026-12.json", utc("2026-12-16", 20.0)))
        val sky = NightLightStore.skyFor(context, now, now)!!
        assertNotNull("the index has come and nobody asked it", sky.activity)
        val ringNow = painted(sky, 80.0, 76.0)
        val ovalNow = painted(sky, 70.0, 60.0)
        println("MEASURE the quiet night of 8 December 2026: the ring at 76-80 north %.1f%% painted -> %.1f%%, the oval at 60-70 %.1f%% -> %.1f%%, the dark within forty degrees %.2f%% -> %.2f%%".format(ringWas, ringNow, ovalWas, ovalNow, painted(without, 40.0, -40.0), painted(sky, 40.0, -40.0)))
        assertTrue("this is not the night that was looked at: $ringWas%", ringWas > 20.0)
        assertTrue("the ring is still $ringNow% painted", ringNow < 2.0)
        assertTrue("and it took the aurora with it: $ovalWas% -> $ovalNow%", ovalNow > ovalWas * 0.7)
        assertEquals("something painted in the tropics", 0.0, painted(sky, 40.0, -40.0), 0.0)

        // And a point only the raw night has is held to it as well up there,
        // and in Antarctica, where there is nobody to have lit it; and nowhere else.
        var held = 0
        val raw = sky.raw!!
        for (y in 0 until raw.height step 3) for (x in 0 until raw.width step 3) {
            val u = (x + 0.5) / raw.width
            val v = (y + 0.5) / raw.height
            val lat = 90 - 180 * v
            val steady = sky.clean!!.at(u, v)
            val read = sky.rawAt(u, v, steady)
            if (lat < 75.5 && lat > -65.5) {
                assertEquals("at $lat", raw.at(u, v), read)
            } else if (lat > 76.5 || lat < -66.5) {
                assertTrue("at $lat, ${read - steady} over the clean night", read - steady <= 10 + 2.5 * sky.oval!!.at(u, v) + 1)
                if (read < raw.at(u, v)) held++
            }
        }
        assertTrue("nothing was held to it", held > 50)
    }

    /** The night's own index, at the hour each place was flown over: a storm that came and went is over the places that saw it. */
    @Test
    fun `what there can have been is by the hour each place was flown over`() {
        val day = DailyImageStore.msOf("2026-01-12")!!
        // A storm for the last four hours of the day, by Greenwich, and quiet before.
        val late = AuroraOval.flownOver(day) { if (it >= day + 20 * hour) 7.0 else 0.0 }
        val quiet = AuroraOval.flownOver(day) { 0.0 }
        val storm = AuroraOval.flownOver(day) { 7.0 }
        fun at(of: AuroraOval.Field, lat: Double, lon: Double) = of.at((lon + 180) / 360, (90 - lat) / 180)
        // The satellite is over sixty-five north at a quarter to three in the
        // morning, not at half past one: at 90 east at a quarter to nine at
        // night by Greenwich, and at nought at a quarter to three.
        assertEquals(at(storm, 65.0, 90.0), at(late, 65.0, 90.0), 0.01f)
        assertEquals(at(quiet, 65.0, 0.0), at(late, 65.0, 0.0), 0.01f)
        assertTrue(at(storm, 65.0, 90.0) > at(quiet, 65.0, 90.0) + 30)
        // Nobody knows: anything there can be.
        assertTrue(at(AuroraOval.flownOver(day) { null }, 65.0, 0.0) > 255f)
        assertEquals(255, NightLights.most(1000f))
        assertEquals("on a night with none", 10, NightLights.most(0f))
        assertEquals(110, NightLights.most(40f))
        // The more of two nights at each place.
        val both = late.orMore(quiet)
        assertEquals(at(late, 65.0, 90.0), at(both, 65.0, 90.0), 0f)
        assertEquals(at(late, 65.0, 90.0), at(quiet.orMore(late), 65.0, 90.0), 0f)
    }

    /**
     * The two are as much to be seen: over the oval, on the three nights
     * there are pictures of here, the one worked out stands out from the
     * dark as the photograph does. In arcs one and spread the other, so by
     * its root mean square.
     */
    @Test
    fun `the one worked out is as much to be seen as the photograph`() {
        for ((names, day, index) in listOf(
            Triple("aurora", "2026-11-08", "gfz-kp-2026-11.json"), Triple("storm", "2026-01-20", "gfz-kp-2026-01.json"),
            Triple("quiet", "2026-12-08", "gfz-kp-2026-12.json")
        )) {
            NightLightStore.forget(context)
            put("gibs-lights-raw-$names.png", "gibs-lights-clean-$names.png", day)
            val now = utc(day, 23.0)
            val kp = potsdam(index, utc(day) + 2 * DailyImageStore.DAY_MS)
            known(kp)
            val sky = NightLightStore.skyFor(context, now, now)!!
            var photo = 0.0
            var worked = 0.0
            for (lat in 58..73) for (lon in -180 until 180) {
                val solar = NightLights.overpassHour(lat + 0.5)
                val at = utc(day) + Math.floorMod(((solar - lon / 15.0) * hour).toLong(), DailyImageStore.DAY_MS)
                val place = AuroraOval.magnetic(lat + 0.5, lon.toDouble())
                val clock = AuroraOval.hour(place[1], AuroraOval.noon(SolarTime.declinationDeg(at), lon - (solar - 12) * 15))
                val taken = NightLights.wash(sky.hazeAt((lon + 180) / 360.0, (89.5 - lat) / 180), sky.hazeFloor, 0.0) ushr 24
                val light = Aurora.SHARE * NightLights.residue(AuroraOval.light(kp.at(at)!!, place[0], clock).toFloat(), Aurora.FLOOR)
                photo += taken * taken.toDouble()
                worked += light * light.toDouble()
            }
            photo = Math.sqrt(photo / (16 * 360))
            worked = Math.sqrt(worked / (16 * 360))
            println("MEASURE $names, $day: the photograph stands out by %.0f of 255 between 58 and 74 north, the one worked out by %.0f".format(photo, worked))
            assertEquals("$names", photo, worked, 5 + photo * 0.2)
        }
    }

    /**
     * And it is each night's own: not the last one's asked about, and with
     * the night before's in it where the picture is filled in from that.
     */
    @Test
    fun `each night is held to its own index`() {
        for (day in listOf("2026-01-18", "2026-01-19", "2026-01-20")) put("gibs-lights-raw-storm.png", "gibs-lights-clean-storm.png", day)
        // Quiet through the 18th, the storm from six in the evening of the 19th to noon of the 21st.
        known(series("2026-01-16", *DoubleArray(48) { if (it in 30..43) 8.0 else 0.0 }))
        val now = utc("2026-01-21", 23.0)
        fun of(day: String) = NightLightStore.skyFor(context, utc(day, 23.0), now)!!.also { assertEquals(day, it.raw!!.day) }.oval!!
        // Over the north of Norway, which is flown over a little after one in the morning by Greenwich.
        fun norway(of: AuroraOval.Field) = of.at((25.0 + 180) / 360, (90 - 66.0) / 180)
        val quiet = norway(of("2026-01-18"))
        val dayAfter = norway(of("2026-01-20"))
        println("MEASURE how bright the aurora can have been over Norway: %.0f on the 18th, %.0f on the 20th".format(quiet, dayAfter))
        assertTrue("the night of the 20th held to the 18th's index", dayAfter > quiet + 50)
        NightLightStore.forget(context)
        put("gibs-lights-raw-partial.png", "gibs-lights-clean.png", "2026-11-05")
        put("gibs-lights-raw.png", null, "2026-11-04")
        // Active on the 4th and quiet on the 5th: where the 5th has not been flown over yet the picture is the 4th's.
        known(series("2026-11-03", *DoubleArray(24) { if (it in 8 until 16) 7.0 else 0.0 }))
        val filled = NightLightStore.skyFor(context, utc("2026-11-05", 15.0), utc("2026-11-05", 15.0))!!
        assertEquals("2026-11-04", filled.raw!!.filledFrom)
        assertTrue("the night it is filled in from is not in it: ${norway(filled.oval!!)}", norway(filled.oval!!) > quiet + 50)
    }

    /**
     * With the moon up over all the world but the far south there is no
     * dark to say what the sky's background is, and nothing is read: not
     * the far south's either, which is the one worked out's.
     */
    @Test
    fun `a night with nowhere to read its dark says nothing`() {
        val h = 360
        fun lat(y: Int) = 90 - (y + 0.5) * 180 / h
        val day = (1..366).map { CivilDays.nameOf(CivilDays.epochDay(2026, 1, 1) + it) }.first { day ->
            val dark = NightLights.moonlessRows(h, day, CivilDays.nameOf(CivilDays.epochDay(day.take(4).toInt(), day.substring(5, 7).toInt(), day.takeLast(2).toInt()) - 1))
            (0 until h).none { dark[it] && lat(it) > -52 } && (0 until h).count { dark[it] && lat(it) in -75.0..-55.0 && NightLights.sunAtOverpass(lat(it), day)!! < -18 } > 30
        }
        val before = CivilDays.nameOf(CivilDays.dayOf(DailyImageStore.msOf(day)!! - 1, 0))
        put("gibs-lights-raw-fullmoon.png", "gibs-lights-clean.png", day)
        put("gibs-lights-raw-fullmoon.png", null, before)
        val sky = NightLightStore.skyFor(context, utc(day, 23.0), utc(day, 23.0))!!
        println("MEASURE the night of $day: its floor ${sky.hazeFloor}, believed at 65 south ${sky.believedAt((90 + 65.0) / 180)}")
        assertEquals(255, sky.hazeFloor)
        for (south in 50..89) assertEquals("believed at $south south", 0f, sky.believedAt((90.0 + south) / 180), 0f)
    }

    /** The settings say how active it is and is expected to be. */
    @Test
    fun `the settings say how active the field is`() {
        val now = utc("2026-12-23", 1.5)
        known(KpSeries.EMPTY.with(KpStore.forecast(bytes("swpc-kp-2026-12-23.json").decodeToString()), now))
        val said = NightLightStore.describe(context, now)
        println("MEASURE the settings: ${said.lines().last()}")
        // Half way through the first three hours of the day, which are 1.33; and 5.0 at three in the morning of the 25th.
        assertTrue(said, said.endsWith(context.getString(R.string.lights_activity, "1.3", "5.0")))
        lights("clean")
        assertFalse(NightLightStore.describe(context, now).contains("Kp, 0"))
    }

    // ------------------------------------------------------------------- the glass

    private fun globe(view: Hemisphere.View, at: Long, sky: NightLightStore.Sky?, cloud: SatelliteClouds.Field? = null, moon: Boolean = false): HemisphereView =
        HemisphereView(context).apply {
            theme = ClockThemes.MIDNIGHT
            this.view = view
            latitude = 60.0
            longitude = 20.0
            atMs = at
            hourRing = false
            showSun = false
            showMoon = false
            located = false
            moonlight = moon
            clouds = cloud
            lights = sky
            val size = View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY)
            measure(size, size)
            layout(0, 0, 1000, 1000)
        }

    private fun shoot(world: HemisphereView, name: String? = null): Bitmap {
        val on = Bitmap.createBitmap(1000, 1000, Bitmap.Config.ARGB_8888)
        world.draw(Canvas(on))
        if (name != null) {
            File("build/screenshots").mkdirs()
            File("build/screenshots/$name.png").outputStream().use { on.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT $name 1000x1000")
        }
        return on
    }

    private fun green(on: Bitmap, x: Int, y: Int): Int = (on.getPixel(x, y) shr 8) and 0xFF

    /** A night nobody photographed, with an index of [kp] all through it. */
    private fun unphotographed(kp: Double, at: Long): NightLightStore.Sky = NightLightStore.Sky(
        NightLights.Mode.BOTH, null, null, NightLights.RESIDUE_FLOOR_LEAST,
        activity = KpSeries.EMPTY.with((-20..20).associate { KpSeries.blockOf(at) + it to Math.round(kp * 3).toInt() }, at)
    )

    /** From every side the aurora worked out is over the places it was worked out for, on the dark side and nowhere else. */
    @Test
    fun `the one worked out is where its places are on every view`() {
        for ((view, at) in listOf(
            Hemisphere.View.NORTH to utc("2026-01-14", 1.0), Hemisphere.View.NORTH to utc("2026-01-14", 15.0),
            Hemisphere.View.SOUTH to utc("2026-07-14", 7.0), Hemisphere.View.SOUTH to utc("2026-07-14", 20.0),
            Hemisphere.View.GLOBE to utc("2026-01-14", 6.0), Hemisphere.View.HERE to utc("2026-01-14", 22.0),
            Hemisphere.View.HERE to utc("2026-01-14", 3.0)
        )) {
            val bare = globe(view, at, null)
            val dark = shoot(bare)
            val lit = shoot(globe(view, at, unphotographed(6.0, at)))
            val sub = Hemisphere.subsolar(at)
            val light = AuroraOval.field(6.0, sub[0], sub[1])
            val pin = if (view == Hemisphere.View.HERE) Hemisphere.hereSunAt(sub[1], 20.0) else 0.0
            val here = if (view == Hemisphere.View.HERE) 60.0 else 0.0
            val r = 1000 * bare.worldShareAtForTest(bare.zoom)
            var off = 0.0
            var n = 0
            var bright = 0
            var byDay = 0
            for (lat in (-88..88).filter { Math.abs(it) >= 45 }) for (lon in -180 until 180 step 4) {
                val on = Hemisphere.project(view, lat.toDouble(), lon.toDouble(), sub[1], pin, here)
                // Clear of the edge of the world, where it thins as the clouds do.
                if (on[2] < 0.35) continue
                val x = (500 + on[0] * r).toInt()
                val y = (500 + on[1] * r).toInt()
                val sun = Hemisphere.cosZenith(lat.toDouble(), lon - sub[1], sub[0])
                val added = green(lit, x, y) - green(dark, x, y)
                if (sun > HemisphereView.DAWN + 0.03) {
                    if (added != 0) byDay++
                } else if (sun < HemisphereView.DUSK - 0.03) {
                    val wanted = Aurora.painted(light.at((lon + 180) / 360.0, (90 - lat) / 180.0))
                    off += Math.abs(added - wanted)
                    n++
                    if (wanted > 80) bright++
                }
            }
            println("MEASURE ${view.name} at ${(at / hour) % 24} h: over $n dark places the glass is %.1f greys from what was worked out, $bright of them bright; $byDay lit by day".format(off / n))
            assertTrue("$view: only $bright places with an aurora over them", bright > 40)
            assertTrue("$view: ${off / n} greys off", off / n < 4.0)
            assertEquals("$view: an aurora by day", 0, byDay)
        }
    }

    /** It is a hundred kilometres up and the cloud ten; and it is light, and hides nothing. */
    @Test
    fun `the aurora is over the clouds and takes nothing from what is under it`() {
        val at = utc("2026-11-08", 1.5)
        put("gibs-lights-raw-aurora.png", "gibs-lights-clean-aurora.png", "2026-11-08", "2026-11-07")
        known(series("2026-11-07", *DoubleArray(16) { 3.0 }))
        val sky = NightLightStore.skyFor(context, at, at)!!
        fun without(of: NightLightStore.Sky) = NightLightStore.Sky(of.mode, of.clean, of.raw, of.residueFloor, of.rawFloor, oval = of.oval)
        val thick = SatelliteClouds.Field(360, 180, ByteArray(360 * 180) { SatelliteClouds.THICKEST.toByte() })
        for ((name, worn, bare) in listOf(
            Triple("photographed", sky, without(sky)), Triple("worked out", unphotographed(6.0, at), null)
        )) {
            val clear = shoot(globe(Hemisphere.View.NORTH, at, worn))
            val clearBare = shoot(globe(Hemisphere.View.NORTH, at, bare))
            val under = shoot(globe(Hemisphere.View.NORTH, at, worn, thick, moon = true))
            val underBare = shoot(globe(Hemisphere.View.NORTH, at, bare, thick, moon = true))
            var places = 0
            var apart = 0.0
            var darker = 0
            for (y in 100 until 900 step 2) for (x in 100 until 900 step 2) {
                val overClear = green(clear, x, y) - green(clearBare, x, y)
                val overCloud = green(under, x, y) - green(underBare, x, y)
                for (shift in listOf(0, 8, 16)) {
                    if (((under.getPixel(x, y) shr shift) and 0xFF) < ((underBare.getPixel(x, y) shr shift) and 0xFF)) darker++
                    if (((clear.getPixel(x, y) shr shift) and 0xFF) < ((clearBare.getPixel(x, y) shr shift) and 0xFF)) darker++
                }
                if (overClear < 40 || green(clear, x, y) == 255 || green(under, x, y) == 255) continue
                places++
                apart += Math.abs(overClear - overCloud)
            }
            println("MEASURE the aurora $name, $places places with it: over the thickest cloud %.1f greys from what it is over none; $darker darker for it".format(apart / places))
            assertTrue("$name: $places places", places > 1500)
            assertTrue("$name: the cloud takes ${apart / places} greys of it", apart / places < 1.5)
            assertEquals("$name: something is darker for having an aurora over it", 0, darker)
        }
    }

    /** One night, two auroras: the photograph where it was read and the other beyond, and no seam between them. */
    @Test
    fun `where the photograph ends the other goes on`() {
        val at = utc("2026-11-08", 14.0)
        put("gibs-lights-raw-aurora.png", "gibs-lights-clean-aurora.png", "2026-11-08", "2026-11-07")
        known(series("2026-11-07", *DoubleArray(16) { 4.0 }))
        val sky = NightLightStore.skyFor(context, at, at)!!
        val whole = shoot(globe(Hemisphere.View.SOUTH, at, sky), "world-aurora-both-south")
        val dark = shoot(globe(Hemisphere.View.SOUTH, at, null))
        val photo = NightLightStore.Sky(sky.mode, sky.clean, sky.raw, sky.residueFloor, sky.rawFloor, sky.haze, sky.hazeFloor, sky.believed, sky.oval, null)
        val only = shoot(globe(Hemisphere.View.SOUTH, at, photo))
        val r = 1000 * globe(Hemisphere.View.SOUTH, at, null).let { it.worldShareAtForTest(it.zoom) }
        fun light(on: Bitmap, lat: Double): Double {
            val d = r * Math.cos(Math.toRadians(lat))
            return (0 until 720).map { a -> Math.toRadians(a / 2.0) }
                .map { a -> (500 + d * Math.cos(a)).toInt() to (500 + d * Math.sin(a)).toInt() }
                .map { (x, y) -> maxOf(0, green(on, x, y) - green(dark, x, y)) }.average()
        }
        val rows = (48..66).map { -it.toDouble() }
        println("MEASURE the south of 8 November by the parallel, greys on the whole, the photograph / both: " + rows.joinToString(" ") { "%.0f:%.1f/%.1f".format(it, light(only, it), light(whole, it)) })
        assertTrue("the photograph goes on into the twilight", light(only, -58.0) < 0.2)
        assertTrue("nothing goes on where it ends", light(whole, -58.0) > 3.0)
        assertTrue("where it was read there is only it", Math.abs(light(whole, -50.0) - light(only, -50.0)) < 0.5)
        // And over the last three degrees it was read in, it goes as the other comes.
        val full = shoot(globe(Hemisphere.View.SOUTH, at, NightLightStore.Sky(sky.mode, sky.clean, sky.raw, sky.residueFloor, sky.rawFloor, sky.haze, sky.hazeFloor, null, sky.oval, null)))
        println("MEASURE a degree from where the photograph ends, greys on the whole: %.1f of the %.1f there are".format(light(only, -54.0), light(full, -54.0)))
        assertTrue("the photograph ends at a stroke", light(only, -54.0) < light(full, -54.0) * 0.75)
    }

    /** And on the glass: a world turned on towards a storm that is foretold loses what aurora it has, and gets no other. */
    @Test
    fun `a world turned ahead of now has no aurora on it but now's, going`() {
        val now = utc("2026-01-12", 12.0)
        val sky = NightLightStore.Sky(
            NightLights.Mode.BOTH, null, null, 32,
            activity = series("2026-01-10", *DoubleArray(44) { if (it < 22) 3.0 else 8.0 })
        )
        /** What the aurora adds to the world [hours] ahead of now, in greens. */
        fun light(hours: Double): Long {
            fun turned(of: NightLightStore.Sky?) =
                shoot(globe(Hemisphere.View.NORTH, now, of).apply { windForTest((hours * hour).toLong()) })
            val with = turned(sky)
            val bare = turned(null)
            var sum = 0L
            for (y in 0 until 1000 step 4) for (x in 0 until 1000 step 4) sum += Math.abs(green(with, x, y) - green(bare, x, y))
            return sum
        }
        val hours = listOf(0.0, 1.5, 3.0, 4.5, 6.0, 9.0, 24.0, 48.0)
        val lit = hours.map { light(it) }
        println("MEASURE the aurora on the north of the world, turned ahead of now, a storm foretold: " + hours.zip(lit).joinToString(" ") { "${it.first}h:${it.second}" })
        assertTrue("there is none to begin with", lit[0] > 1_000)
        assertEquals("it does not go little by little", lit.sortedDescending(), lit)
        assertTrue("half way there is not about half of it", lit[2] in lit[0] * 35 / 100..lit[0] * 65 / 100)
        for ((h, sum) in hours.zip(lit)) if (h >= 6.0) assertEquals("an aurora $h hours ahead of now", 0L, sum)
    }

    /** Nor does the one photographed stay on it: last night's arcs go with last night's clouds. */
    @Test
    fun `turned ahead of now the photographed aurora goes as well`() {
        put("gibs-lights-raw-aurora.png", "gibs-lights-clean-aurora.png", "2026-11-08", "2026-11-07")
        val now = utc("2026-11-08", 1.5)
        val sky = NightLightStore.skyFor(context, now, now)!!
        assertNotNull("the photograph has no aurora on it", sky.haze)
        fun of(haze: Boolean) = NightLightStore.Sky(
            sky.mode, sky.clean, sky.raw, sky.residueFloor, sky.rawFloor, if (haze) sky.haze else null, sky.hazeFloor, sky.believed, sky.oval, null
        )
        /** What it adds to the world [hours] ahead of now, in greens. */
        fun light(hours: Int): Long {
            fun turned(of: NightLightStore.Sky) = shoot(globe(Hemisphere.View.NORTH, now, of).apply { windForTest(hours * hour) })
            val with = turned(of(true))
            val bare = turned(of(false))
            var sum = 0L
            for (y in 0 until 1000 step 4) for (x in 0 until 1000 step 4) sum += Math.abs(green(with, x, y) - green(bare, x, y))
            return sum
        }
        val lit = listOf(0, 3, 6, 12).associateWith { light(it) }
        println("MEASURE the photographed aurora on the north of the world, turned ahead of now by the hour: $lit")
        assertTrue("there is none to begin with", lit[0]!! > 1_000)
        assertTrue("half way there is not about half of it", lit[3]!! in lit[0]!! * 3 / 10..lit[0]!! * 7 / 10)
        assertEquals("last night's aurora six hours ahead of now", 0L, lit[6])
        assertEquals("last night's aurora tomorrow", 0L, lit[12])
    }

    /** Worked out once and kept: not at every frame, and again when the world has turned a step under the sun. */
    @Test
    fun `standing still it is worked out once`() {
        val at = utc("2026-01-14", 1.0)
        val world = globe(Hemisphere.View.NORTH, at, unphotographed(4.0, at))
        val first = shoot(world)
        assertEquals(1, world.ovalsForTest())
        shoot(world)
        world.atMs = at + 60_000L
        shoot(world)
        assertEquals("a minute on", 1, world.ovalsForTest())
        world.atMs = at + hour
        shoot(world)
        assertEquals("an hour on", 2, world.ovalsForTest())
        // And let go of with everything else when the world is looked at another way, and back.
        world.view = Hemisphere.View.SOUTH
        shoot(world)
        world.view = Hemisphere.View.NORTH
        world.atMs = at
        val again = shoot(world)
        assertTrue("not the same coming back to it", first.sameAs(again))
        // Taken off the screen and put back, its pictures are thrown away and it has to be made again.
        val frame = android.widget.FrameLayout(context)
        val activity = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        activity.setContentView(frame)
        frame.addView(world, 1000, 1000)
        shoot(world)
        frame.removeView(world)
        assertTrue("not the same put back", first.sameAs(shoot(world)))
        // And when what the photograph says has changed, at the same hour of the same night.
        val whole = NightLightStore.Layer(4, 2, ByteArray(8), "2026-01-14", 0)
        fun said(believed: Float) = NightLightStore.Sky(
            NightLights.Mode.BOTH, null, whole, 32, believed = FloatArray(4) { believed }, activity = unphotographed(4.0, at).activity
        )
        val asked = globe(Hemisphere.View.NORTH, at, said(0f))
        assertTrue("a photograph that says nothing is no photograph", first.sameAs(shoot(asked)))
        asked.lights = said(1f)
        val bare = shoot(globe(Hemisphere.View.NORTH, at, null))
        assertTrue("the one worked out left under the photograph", bare.sameAs(shoot(asked)))
        // Nothing known, nothing worked out.
        val none = globe(Hemisphere.View.NORTH, at, NightLightStore.Sky(NightLights.Mode.BOTH, null, null, 32))
        assertTrue("an aurora out of nothing", bare.sameAs(shoot(none)))
        assertEquals(0, none.ovalsForTest())
    }

    /** The index changing changes the aurora, and a new answer from the store is a new sky. */
    @Test
    fun `a new index is worn`() {
        val at = utc("2026-01-14", 1.0)
        val world = globe(Hemisphere.View.NORTH, at, unphotographed(1.0, at))
        val quiet = shoot(world)
        world.lights = unphotographed(7.0, at)
        val storm = shoot(world)
        var more = 0
        for (y in 0 until 1000 step 4) for (x in 0 until 1000 step 4) if (green(storm, x, y) > green(quiet, x, y) + 30) more++
        assertTrue("$more places brighter for a storm", more > 2000)
        // Over a photograph of the night before, which was quiet, the storm is all there is.
        val night = utc("2026-11-08", 1.5)
        put("gibs-lights-raw-aurora.png", "gibs-lights-clean-aurora.png", "2026-11-08", "2026-11-07")
        val sky = NightLightStore.skyFor(context, night, night)!!
        fun with(kp: KpSeries, photographed: Boolean) = NightLightStore.Sky(
            sky.mode, sky.clean, sky.raw, sky.residueFloor, sky.rawFloor, if (photographed) sky.haze else null, sky.hazeFloor, sky.believed, activity = kp
        )
        val begun = series("2026-11-06", *DoubleArray(24) { if (it >= 15) 8.0 else 1.0 })
        assertEquals(0f, Aurora.worn("2026-11-08", begun, night, 0L).photographed, 0f)
        assertTrue(
            "last night's quiet aurora is in the storm",
            shoot(globe(Hemisphere.View.NORTH, night, with(begun, true))).sameAs(shoot(globe(Hemisphere.View.NORTH, night, with(begun, false))))
        )
        NightLightStore.forget(context)
        known(series("2026-01-13", 1.0, 1.0))
        val one = NightLightStore.skyFor(context, at, at)!!
        assertSame(one.activity, NightLightStore.skyFor(context, at, at)!!.activity)
        File(context.cacheDir, "kp.txt").let {
            it.writeText(series("2026-01-13", 2.0, 2.0).text())
            it.setLastModified(it.lastModified() + 5_000L)
        }
        assertNotSame(one.activity, NightLightStore.skyFor(context, at, at)!!.activity)
    }

    /** The raw night by itself is last night's whole, lamps and all, and goes ahead of now by degrees and not at once. */
    @Test
    fun `alone, the raw night goes ahead of now with the rest of last night`() {
        lights("raw")
        put("gibs-lights-raw-aurora.png", null, "2026-11-08")
        val now = utc("2026-11-08", 1.5)
        val sky = NightLightStore.skyFor(context, now, now)!!
        /** The red the raw night adds to the world [ahead] of now: turned there, and with that hour come. */
        fun red(ahead: Long, turned: Boolean, of: NightLightStore.Sky? = sky): Long {
            val world = globe(Hemisphere.View.NORTH, if (turned) now else now + ahead, of)
            if (turned) world.windForTest(ahead)
            val on = shoot(world)
            var sum = 0L
            for (y in 100 until 900 step 2) for (x in 100 until 900 step 2) sum += (on.getPixel(x, y) shr 16) and 0xFF
            return sum
        }
        fun share(ahead: Long): Double {
            val bare = red(ahead, turned = false, of = null)
            return (red(ahead, turned = true) - bare).toDouble() / (red(ahead, turned = false) - bare)
        }
        val shares = listOf(0L, 90 * 60_000L, 3 * hour, 270 * 60_000L, 6 * hour).map { share(it) }
        println("MEASURE the raw night alone, how much of its light there is nought, 1.5, 3, 4.5 and 6 hours ahead: ${shares.joinToString(" ") { "%.2f".format(it) }}")
        for ((i, wanted) in listOf(1.0, 0.844, 0.5, 0.156, 0.0).withIndex()) assertEquals(wanted, shares[i], 0.05)
        // The clean night's cities are where they were, whatever the hour, and do not.
        val cities = NightLightStore.Sky(NightLights.Mode.BOTH, sky.raw, null, 32)
        assertEquals("the cities six hours ahead", red(6 * hour, turned = false, of = cities), red(6 * hour, turned = true, of = cities))
        // The rows it says nothing about are the other's, alone as with the clean one.
        assertTrue(sky.believedAt((90 - 65.0) / 180) == 1f && sky.believedAt((90 + 65.0) / 180) == 0f)
    }
}
