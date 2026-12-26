package com.em87.weirdclock

import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
 * The largest thing this app ever downloads, and every reason not to.
 *
 * Eighty kilobytes against the weather's few hundred bytes, so the
 * questions are the same ones and the answers matter more: does the switch
 * mean anything, is it fetched again when it does not need to be, and what
 * happens when what comes back is not a photograph of the earth.
 *
 * That last one is the interesting failure. A picture is decoded lazily
 * every time the globe is baked, so a cache holding an error page is a
 * globe that quietly fails to draw clouds for six hours with nothing
 * anywhere saying why — which is why the decode happens before the file is
 * written and not after.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CloudStoreTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val asked = ArrayList<String>()

    /** And what is asked of the night over the poles, beside the photographs — see [PolarNight] — and counted apart. */
    private val nights = ArrayList<String>()
    private val real = CloudStore.fetch

    /** A real day's mosaic, kept beside the tests rather than fetched. */
    private fun sample(): ByteArray =
        javaClass.classLoader!!.getResourceAsStream("gibs-sample.jpg")!!.use { it.readBytes() }

    @Before
    fun watchTheWire() {
        asked.clear()
        nights.clear()
        CloudStore.fetch = CloudStore.Fetch { url ->
            (if (PolarNight.LAYER in url) nights else asked) += url
            sample()
        }
        switchedOn(weather = true, clouds = true)
        CloudStore.forget(context)
    }

    @After
    fun putTheSocketBack() {
        TimeKeeper.standingAtForTest = null
        CloudStore.fetch = real
        CloudStore.forget(context)
    }

    private fun switchedOn(weather: Boolean, clouds: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putBoolean(Prefs.WEATHER, weather)
            .putBoolean(Prefs.HEMISPHERE_CLOUDS, clouds)
            .commit()
    }

    /**
     * With the weather off, nothing leaves the phone — whatever the
     * clouds row says.
     *
     * Two switches and the outer one wins. Somebody who has never turned
     * the weather on has a clock that has never opened a socket, and a
     * cloud layer defaulting to on must not be the thing that breaks that
     * promise.
     */
    @Test
    fun `with the weather off there is no picture and no request`() {
        switchedOn(weather = false, clouds = true)
        assertFalse(CloudStore.wanted(context))
        assertFalse(CloudStore.refresh(context))
        CloudStore.refreshInBackground(context)
        assertTrue("it went to NASA with the weather switch off", asked.isEmpty())
        assertNull(CloudStore.cached(context))
    }

    /** And with the row itself off, the same. */
    @Test
    fun `with the row off there is no picture either`() {
        switchedOn(weather = true, clouds = false)
        assertFalse(CloudStore.wanted(context))
        assertFalse(CloudStore.refresh(context))
        assertTrue(asked.isEmpty())
    }

    /** On, one run puts pictures on disc that the globe can read. */
    @Test
    fun `on, it fetches and the picture decodes`() {
        assertTrue(CloudStore.refresh(context))
        assertEquals(
            "a run is meant to be a handful of days, not a week",
            CloudStore.AT_A_TIME, asked.size
        )
        assertTrue("it asked somewhere else", asked.all { it.startsWith(SatelliteClouds.HOST) })
        assertNotNull("what was kept is not a picture", CloudStore.cached(context))
    }

    /**
     * A week of them, so the globe can be wound back through it.
     *
     * The world turns under a finger and the terminator goes with it; the
     * weather has to go too, or winding the world back a day is yesterday's
     * earth wearing today's cyclone. A few days a run, so the first time
     * somebody opens the globe is not half a megabyte.
     */
    @Test
    fun `it fills in a week, a few days at a time`() {
        val now = TimeKeeper.nowMs()
        // The same instant each time, so the week being filled is the
        // only thing moving. Three runs is what a week at three a run
        // takes; a fourth would have nothing left to ask for.
        var runs = 0
        while (CloudStore.refresh(context, now) && runs < 10) runs++
        assertTrue("it never filled the week: $runs runs", runs in 2..4)
        assertEquals(
            "the week is not a week",
            CloudStore.KEEP_DAYS,
            asked.map { it.substringAfter("&TIME=") }.distinct().size
        )
        // And every day of it can be read back, which is the whole point.
        for (back in 0 until CloudStore.KEEP_DAYS) {
            assertNotNull(
                "no clouds for $back days ago",
                CloudStore.cached(context, now - back * 24L * 60L * 60L * 1000L)
            )
        }
    }

    /**
     * A day it has not got falls back to the nearest one it has.
     *
     * Which is what a photograph of the sky means: the nearest earlier day
     * is what the weather actually was, as long as it is this week's.
     */
    @Test
    fun `a day with no picture wears the nearest before it, and says how far off`() {
        val day = DailyImageStore.DAY_MS
        val now = DailyImageStore.msOf("2026-12-20")!! + day / 2
        TimeKeeper.standingAtForTest = now
        put(now)
        put(now - 5 * day)
        // At now the last there is, which is yesterday's; and so for all of
        // today and yesterday.
        for (at in listOf(now, now - day / 2, now - day)) {
            assertEquals("2026-12-19", CloudStore.worn(context, at)!!.day)
            assertEquals(0, CloudStore.worn(context, at)!!.offDays)
        }
        val worn = CloudStore.worn(context, now - 2 * day)!!
        assertEquals("not the nearest day before", "2026-12-14", worn.day)
        assertEquals("the 18th's", 4, worn.offDays)
        assertNotNull(CloudStore.cached(context, now - 2 * day))
        // And the 14th wears its own.
        assertEquals(0, CloudStore.worn(context, now - 6 * day)!!.offDays)
    }

    /**
     * A day is kept as it was made, with the week it is of, and is read back
     * the next time the app is opened — and made again when its photograph is
     * another, or the one that fills its gaps is.
     */
    @Test
    fun `a day made is read back the next time the app is opened`() {
        val day = DailyImageStore.DAY_MS
        val now = DailyImageStore.msOf("2026-11-23")!! + day / 2
        TimeKeeper.standingAtForTest = now
        for (one in listOf("2026-11-21", "2026-11-22")) File(context.cacheDir, "clouds-$one.jpg").writeBytes(picture("gibs-clouds-$one.jpg"))
        val kept = File(context.cacheDir, "clouds-2026-11-22.made")
        val built = CloudStore.builtForTest()
        val made = CloudStore.cached(context, now)!!
        assertEquals(1, CloudStore.builtForTest() - built)
        assertTrue("nothing kept of it", kept.isFile)
        CloudStore.closeForTest()
        val began = System.nanoTime()
        val read = CloudStore.cached(context, now)!!
        println("MEASURE a day's cloud read back in %.1f ms, %d kB".format((System.nanoTime() - began) / 1e6, kept.length() / 1000))
        assertTrue("not the same cloud", made !== read && read.cover.contentEquals(made.cover) && read.width == made.width)
        assertEquals("it was made again", 1, CloudStore.builtForTest() - built)
        for ((n, one) in listOf("2026-11-22", "2026-11-21").withIndex()) {
            File(context.cacheDir, "clouds-$one.jpg").let { it.setLastModified(it.lastModified() + 5_000L) }
            CloudStore.closeForTest()
            CloudStore.cached(context, now)
            assertEquals("not made again for another photograph of $one", 2 + n, CloudStore.builtForTest() - built)
        }
        // What is in it is what it was when this was written: see MadeFile.BY.
        val inside = java.io.DataInputStream(java.util.zip.InflaterInputStream(kept.inputStream())).use { it.readUTF(); it.readBytes() }
        val said = java.security.MessageDigest.getInstance("MD5").digest(inside).joinToString("") { "%02x".format(it) }
        assertEquals("what is made of a day's photograph is not what it was: see MadeFile.BY", "1: c4362f5ba57d2b468ece1cec2eb867e3", "${MadeFile.BY}: $said")
        // A day of last year is not worth the room it takes.
        val old = now - 200 * day
        File(context.cacheDir, "clouds-${CivilDays.nameOf(Math.floorDiv(old, day).toInt())}.jpg").writeBytes(picture("gibs-clouds-2026-11-22.jpg"))
        assertNotNull(CloudStore.cached(context, old))
        assertEquals(listOf("clouds-2026-11-22.made"), context.cacheDir.list()!!.filter { it.endsWith(".made") })
        // It goes when it is no longer of the week, and when all of it does.
        TimeKeeper.standingAtForTest = now + 9 * day
        CloudStore.refresh(context, now + 9 * day)
        assertFalse("kept past its week", kept.exists())
        TimeKeeper.standingAtForTest = now
        CloudStore.closeForTest()
        CloudStore.cached(context, now)
        assertTrue(kept.exists())
        CloudStore.forget(context)
        assertEquals("left behind", emptyList<String>(), context.cacheDir.list()!!.filter { it.startsWith("clouds-") })
    }

    private fun picture(name: String): ByteArray = javaClass.classLoader!!.getResourceAsStream(name)!!.use { it.readBytes() }

    /** One day's picture, put on the disc as a fetch would have left it. */
    private fun put(atMs: Long) =
        File(context.cacheDir, "clouds-${CloudStore.dayOf(atMs)}.jpg").writeBytes(sample())

    /**
     * And past the week, none.
     *
     * It was the newest, which is how a globe wound back ten days came to
     * wear this morning's weather without a word; then it was the oldest,
     * and then a year was kept, and the oldest could be of last winter.
     */
    @Test
    fun `wound back past everything it has it wears nothing`() {
        val now = TimeKeeper.nowMs()
        val day = DailyImageStore.DAY_MS
        for (back in 0..6) put(now - back * day)
        assertNotNull("nothing at the end of the week", CloudStore.cached(context, now - 6 * day))
        assertEquals("a month back it wore some other day", null, CloudStore.worn(context, now - 30 * day)?.day)
        assertEquals(null, CloudStore.cached(context, now - 30 * day))
    }

    /**
     * "Las nubes del círculo polar iban cercando un círculo hasta completar
     * el polo norte, casi a velocidad de vídeo."
     *
     * The satellite silent for three weeks, a year coming down behind them,
     * and the globe standing at now: what it wears does not change with
     * each picture that lands, and is not one of them.
     */
    @Test
    fun `a year coming down does not go over the world as it lands`() {
        val now = TimeKeeper.nowMs()
        val day = DailyImageStore.DAY_MS
        val worn = LinkedHashSet<String?>()
        for (back in 20..80) {
            put(now - back * day)
            worn += CloudStore.worn(context, now)?.day
        }
        println("MEASURE sixty days landing behind a week of nothing: the globe at now wore $worn")
        assertEquals(setOf<String?>(null), worn)
    }

    /**
     * "Yendo al futuro también saltaban nubes… no hay nubes en el futuro."
     *
     * Ahead of now it is asked for the present's, and six hours ahead for
     * none — see [WeatherAhead] — with a whole year on the disc, not one of
     * them jumps in.
     */
    @Test
    fun `ahead of now no other day's clouds jump in, and six hours ahead there are none`() {
        val now = TimeKeeper.nowMs()
        val day = DailyImageStore.DAY_MS
        for (back in 0..90) put(now - back * day)
        val today = CloudStore.cached(context, now)
        assertNotNull(today)
        for (hours in listOf(1L, 3L, 5L)) {
            assertSame("$hours hours ahead it wore another sky", today, CloudStore.cached(context, now + hours * 3_600_000L))
            assertEquals(0, CloudStore.worn(context, now + hours * 3_600_000L)!!.offDays)
        }
        for (hours in listOf(6L, 12L, 23L) + listOf(1L, 2L, 5L, 8L, 30L, 400L, 365_000L).map { it * 24 }) {
            // And a minute: now has moved on since it was asked.
            val at = now + hours * 3_600_000L + 60_000L
            assertEquals("$hours hours ahead there were clouds", null, CloudStore.cached(context, at))
            assertEquals(null, CloudStore.worn(context, at)?.day)
        }
    }

    /**
     * Clouds from whichever satellite has the day: the first black, the
     * second is asked, and nothing black is kept.
     */
    @Test
    fun `a satellite gone dark is passed over for the next`() {
        val black = java.io.ByteArrayOutputStream().also { out ->
            android.graphics.Bitmap.createBitmap(72, 36, android.graphics.Bitmap.Config.ARGB_8888)
                .apply { eraseColor(android.graphics.Color.BLACK) }
                .compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
        }.toByteArray()
        CloudStore.fetch = CloudStore.Fetch { url ->
            (if (PolarNight.LAYER in url) nights else asked) += url
            if ("VIIRS" in url) black else sample()
        }
        assertTrue(CloudStore.refresh(context, TimeKeeper.nowMs()))
        val first = asked.take(3).map { it.substringAfter("LAYERS=").substringBefore("_Corrected") }
        assertEquals(listOf("VIIRS_NOAA20", "VIIRS_NOAA21", "MODIS_Aqua"), first)
        assertEquals("a day served was asked of another satellite too", 3 * CloudStore.AT_A_TIME, asked.size)
        assertNotNull(CloudStore.cached(context))
    }

    /**
     * Two fetches at once do not leave half a picture on the disc.
     *
     * This was the bug behind "the clouds are sometimes not there". The
     * file was written in place and a thread was started every time the
     * settings were applied — coming back to the app, swiping a card,
     * night falling — so two of them could be writing the same bytes at
     * the same moment, and half a JPEG decodes to nothing at all.
     */
    @Test
    fun `only one fetch runs at a time`() {
        val started = java.util.concurrent.atomic.AtomicInteger()
        val letGo = java.util.concurrent.CountDownLatch(1)
        CloudStore.fetch = CloudStore.Fetch { url ->
            // The poles' are fetched beside the photographs, one at a time as well.
            if (PolarNight.LAYER in url) return@Fetch null
            started.incrementAndGet()
            letGo.await(2, java.util.concurrent.TimeUnit.SECONDS)
            sample()
        }
        repeat(5) { CloudStore.refreshInBackground(context) }
        Thread.sleep(120)
        assertEquals("five threads went to NASA at once", 1, started.get())
        letGo.countDown()
    }

    /**
     * A fresh picture is not fetched again, and a stale one is.
     *
     * Six hours, which is well inside a day and outside anything a phone
     * does in a morning. The layer only changes once a day; the interval
     * is short of that so a phone that was asleep when the new one landed
     * does not wait until tomorrow for it.
     */
    @Test
    fun `a fresh picture is left alone and an old one is replaced`() {
        val now = TimeKeeper.nowMs()
        assertTrue(CloudStore.refresh(context, now))
        assertFalse("it went back for the same picture", CloudStore.stale(context, now))
        assertTrue(CloudStore.stale(context, now + CloudStore.EVERY_MS + 1))
        // And a clock set backwards is a reason to refetch, not to sulk
        // for six hours.
        assertTrue(CloudStore.stale(context, now - 60_000L))
    }

    /**
     * A clock left standing asks by itself, and is patient about it.
     *
     * [DailyImageStore.stale] says "go now" whenever today's picture is
     * missing. That is right for somebody who has just picked the phone
     * up, and for a clock asking once a minute it is a request a minute
     * to a service that is down — or, for the clean night's lights,
     * which are never there for today, a request a minute for ever. So
     * the standing clock asks a second question, which is the first one
     * and an hour since anybody last went.
     */
    @Test
    fun `a standing clock goes back when the day turns and once an hour for what is not there`() {
        val asked = java.util.concurrent.CopyOnWriteArrayList<String>()
        val store = DailyImageStore(
            prefix = "standing-",
            suffix = ".jpg",
            whenKey = "pref_standing_at",
            sources = { day -> listOf("https://nowhere.invalid/?TIME=$day") },
            dayOf = { at -> SatelliteClouds.dayFor(at) }
        )
        store.fetch = DailyImageStore.Fetch { url ->
            asked += url
            sample()
        }
        // Noon UTC, so that neither a minute nor an hour either way is another day's picture.
        val now = DailyImageStore.msOf("2026-11-10")!! + 12 * 3_600_000L
        val tomorrow = now + DailyImageStore.DAY_MS
        fun settled(): Int {
            Thread.sleep(250)
            return asked.size
        }
        try {
            // Never asked: due at once.
            assertTrue(store.due(context, now))
            assertTrue(store.refresh(context, now))
            // Fresh: not due a minute on, nor an hour.
            assertFalse(store.due(context, now + 60_000L))
            assertFalse(store.due(context, now + DailyImageStore.PATIENCE_MS + 1_000L))
            // The day turns, and it is a day since anybody went.
            assertTrue(store.due(context, tomorrow))
            // The service has nothing. Asked once; and then, though
            // today's picture is still missing and stale says go, left
            // alone for an hour.
            store.fetch = DailyImageStore.Fetch { url ->
                asked += url
                null
            }
            assertFalse(store.refresh(context, tomorrow))
            assertTrue(store.stale(context, tomorrow + 60_000L))
            assertFalse("a minute after an empty answer it is due again", store.due(context, tomorrow + 60_000L))
            assertFalse(store.due(context, tomorrow + DailyImageStore.PATIENCE_MS - 1_000L))
            assertTrue(store.due(context, tomorrow + DailyImageStore.PATIENCE_MS))
            // A clock set back is a reason to ask, not to wait.
            assertTrue(store.due(context, tomorrow - 60_000L))
            assertEquals(3_600_000L, DailyImageStore.PATIENCE_MS)

            // And the thread is started by that question when the clock
            // asks for itself, and by the old one when a person does.
            val before = settled()
            store.refreshInBackground(context, tomorrow + 60_000L, patient = true)
            assertEquals("the patient clock went back a minute after an empty answer", before, settled())
            store.refreshInBackground(context, tomorrow + 60_000L)
            assertTrue("somebody picking the phone up was made to wait", settled() > before)
            val then = settled()
            store.refreshInBackground(context, tomorrow + 2 * DailyImageStore.PATIENCE_MS, patient = true)
            assertTrue("an hour on, the patient clock did not go back", settled() > then)
        } finally {
            store.forget(context)
        }
    }

    /**
     * What comes back is decoded before it is kept.
     *
     * An error page with a picture on it, a redirect to something else, a
     * service having a bad day: all of them are bytes, and none of them is
     * the earth. Keeping one means the globe silently draws no clouds for
     * six hours.
     */
    @Test
    fun `something that is not a picture is not kept`() {
        CloudStore.fetch = CloudStore.Fetch { "<html><body>Service Unavailable</body></html>".toByteArray() }
        assertFalse("an error page was written to the cache", CloudStore.refresh(context))
        assertNull(CloudStore.cached(context))
        // And a service that is simply down leaves nothing behind either.
        CloudStore.fetch = CloudStore.Fetch { null }
        assertFalse(CloudStore.refresh(context))
        assertNull(CloudStore.cached(context))
    }

    /**
     * A good picture already on disc survives a bad fetch.
     *
     * The day NASA is down is a day the globe wears yesterday's clouds,
     * not a day it loses them — which is the same rule the weather
     * follows and for the same reason.
     */
    @Test
    fun `a bad fetch does not throw away a good picture`() {
        assertTrue(CloudStore.refresh(context))
        CloudStore.fetch = CloudStore.Fetch { null }
        assertFalse(CloudStore.refresh(context))
        assertNotNull("the outage took the picture with it", CloudStore.cached(context))
    }

    /** And switching it off puts the picture beyond reach. */
    @Test
    fun `forgetting it leaves nothing to read`() {
        assertTrue(CloudStore.refresh(context))
        assertNotNull(CloudStore.cached(context))
        CloudStore.forget(context)
        assertNull(CloudStore.cached(context))
        assertTrue("it thinks it still has one", CloudStore.stale(context))
    }
}
