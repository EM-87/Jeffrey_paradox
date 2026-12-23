package com.em87.weirdclock

import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * "Mapa base estacional: se ve bien, pero debería predescargar los mapas
 * del año pasado."
 *
 * The daily photographs a globe wears were kept for a week, so a world
 * wound back further wore the oldest of the week and said how far off it
 * was. Now a year is kept: the week as before, a few days a run on any
 * network, and behind it the rest of the year, sixty days a run, only on
 * a wifi — a year of them is tens of megabytes, and a data plan is
 * somebody's money. Measured through the veil's store and the
 * photograph's, with the network faked: what is asked for, on which
 * network, how many runs a year takes, what a globe wound back a hundred
 * days wears, what is thrown away, and how much is made ahead.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class YearOfPicturesTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val asked = ArrayList<String>()

    /** And what is asked of the night over the poles, beside the photographs — see [PolarNight] — and counted apart. */
    private val nights = ArrayList<String>()
    private val real = CloudStore.fetch
    private val realNetwork = CloudStore.unmetered
    private var wifi = false

    private fun sample(): ByteArray =
        javaClass.classLoader!!.getResourceAsStream("gibs-sample.jpg")!!.use { it.readBytes() }

    private val day = 24L * 60L * 60L * 1000L

    @Before
    fun watchTheWire() {
        asked.clear()
        nights.clear()
        answering { sample() }
        CloudStore.unmetered = { wifi }
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putBoolean(Prefs.WEATHER, true)
            .putBoolean(Prefs.HEMISPHERE_CLOUDS, true)
            .commit()
        CloudStore.forget(context)
    }

    @After
    fun putTheSocketBack() {
        CloudStore.fetch = real
        CloudStore.unmetered = realNetwork
        CloudStore.forget(context)
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
    }

    /** The photographs' service answering with this, and the poles' with a picture. */
    private fun answering(with: () -> ByteArray?) {
        CloudStore.fetch = CloudStore.Fetch { url ->
            if (PolarNight.LAYER in url) {
                nights += url
                sample()
            } else {
                asked += url
                with()
            }
        }
    }

    private fun days(): List<String> = asked.map { it.substringAfter("&TIME=") }.distinct()

    @Test
    fun `on a wifi the year fills in behind the week, sixty days a run`() {
        wifi = true
        val now = TimeKeeper.nowMs()
        assertTrue(CloudStore.refresh(context, now))
        println("MEASURE the first run on a wifi asked for ${asked.size} pictures")
        assertEquals("the first run: the week's few and sixty behind them", CloudStore.AT_A_TIME + DailyImageStore.BACKFILL, asked.size)
        var runs = 1
        while (CloudStore.refresh(context, now) && runs < 20) runs++
        println("MEASURE a year on a wifi took $runs runs and ${asked.size} pictures, ${days().size} days")
        assertEquals("the year is not a year", CloudStore.YEAR_DAYS, days().size)
        assertTrue("it took $runs runs", runs in 6..8)
        // Every picture asked for once: nothing fetched twice.
        assertEquals(asked.size, days().size)
        // And the poles' nights with them, for the months there are any:
        // of the year behind now, seven or nine of the twelve.
        for (box in listOf("BBOX=40", "BBOX=-90")) {
            val nightly = nights.filter { box in it }
            println("MEASURE the nights over a pole ($box): ${nightly.size} of the year")
            assertTrue("the year of one pole's nights is ${nightly.size}", nightly.size in 200..300)
            assertEquals("asked for twice", nightly.size, nightly.distinct().size)
        }
    }

    @Test
    fun `on a data plan it is the week and no more`() {
        wifi = false
        // At noon: seven hours on, below, it is still the same day's that
        // is wanted. Run late in the evening or before six it was the next.
        val now = TimeKeeper.nowMs().let { it - it % day + day / 2 }
        var runs = 0
        while (CloudStore.refresh(context, now) && runs < 20) runs++
        println("MEASURE on a data plan: $runs runs, ${days().size} days")
        assertEquals("more than the week on a data plan", CloudStore.KEEP_DAYS, days().size)
        assertTrue("more nights than the week's on a data plan: ${nights.size}", nights.size <= 2 * CloudStore.KEEP_DAYS)
        // And then wants nothing more — until it is on a wifi, when the
        // year behind the week is worth going back for.
        val later = now + 7 * 3_600_000L
        assertTrue("it still wants more on a data plan", !CloudStore.stale(context, later))
        wifi = true
        assertTrue("on a wifi it does not want the year", CloudStore.stale(context, later))
    }

    /**
     * A service that does not answer is given up on after a few requests —
     * not asked for every day of the year from every satellite, twenty
     * seconds at a time, each time the clock asks.
     */
    @Test
    fun `a service that does not answer is given up on`() {
        wifi = true
        answering { null }
        CloudStore.refresh(context, TimeKeeper.nowMs())
        println("MEASURE one run against a service that does not answer: ${asked.size} requests")
        // Once for the week, and once more for the year behind it.
        assertEquals(2 * DailyImageStore.GIVE_UP, asked.size)
    }

    /** And one with nothing but black pictures is asked for a bounded number of days: the week's, and twice the sixty behind them. */
    @Test
    fun `a service with nothing to show is asked for a bounded number of days`() {
        wifi = true
        val black = java.io.ByteArrayOutputStream().also { out ->
            android.graphics.Bitmap.createBitmap(72, 36, android.graphics.Bitmap.Config.ARGB_8888)
                .apply { eraseColor(android.graphics.Color.BLACK) }
                .compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
        }.toByteArray()
        answering { black }
        CloudStore.refresh(context, TimeKeeper.nowMs())
        assertEquals(CloudStore.KEEP_DAYS + 2 * DailyImageStore.BACKFILL, days().size)
    }

    /** Carried off the wifi in the middle of the year, it stops there. */
    @Test
    fun `off the wifi the year stops where it is`() {
        wifi = true
        answering {
            if (asked.size == 20) wifi = false
            sample()
        }
        CloudStore.refresh(context, TimeKeeper.nowMs())
        assertEquals("it went on over a data plan", 20, asked.size)
    }

    /** Thrown away while it is coming down, none of it goes on being written. */
    @Test
    fun `the pictures thrown away while they come down stay away`() {
        wifi = true
        answering {
            if (asked.size == 12) CloudStore.forget(context)
            sample()
        }
        CloudStore.refresh(context, TimeKeeper.nowMs())
        val left = context.cacheDir.list()!!.count { it.startsWith("clouds-") }
        println("MEASURE thrown away at the twelfth picture: ${asked.size} asked for, $left left on the disc")
        assertEquals(12, asked.size)
        assertTrue("$left pictures nobody will tidy", left <= 1)
    }

    @Test
    fun `wound back a hundred days, the globe wears that day`() {
        wifi = true
        val now = TimeKeeper.nowMs()
        var runs = 0
        while (CloudStore.refresh(context, now) && runs < 20) runs++
        for (back in listOf(30, 100, 250, 365)) {
            val worn = CloudStore.worn(context, now - back * day)!!
            println("MEASURE wound back $back days: wears ${worn.day}, ${worn.offDays} days off")
            assertEquals("wound back $back days, not that day", 0, worn.offDays)
        }
    }

    /**
     * And the photograph laid on the globe — the other kind of cloud,
     * twice the size — keeps its year the same way, and makes the week
     * ahead and no more.
     */
    @Test
    fun `the photograph on the globe keeps a year too`() {
        val realPhoto = PhotoStore.fetch
        val realPhotoNetwork = PhotoStore.unmetered
        val photos = ArrayList<String>()
        try {
            PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putString(Prefs.HEMISPHERE_CLOUDS_KIND, SatelliteClouds.Kind.PHOTO.key)
                .commit()
            PhotoStore.forget(context)
            PhotoStore.fetch = DailyImageStore.Fetch { url ->
                photos += url
                sample()
            }
            PhotoStore.unmetered = { true }
            val now = TimeKeeper.nowMs()
            var runs = 0
            while (PhotoStore.refresh(context, now) && runs < 20) runs++
            val kept = File(context.cacheDir.path).list()!!.count { it.startsWith("photo-") && it.endsWith(".jpg") }
            PhotoStore.preload(context, now)
            println("MEASURE the photograph's year: $runs runs, $kept days kept, ${PhotoStore.shelvedForTest()} made ahead")
            assertEquals("the photograph's year is not a year", CloudStore.YEAR_DAYS, kept)
            assertEquals(CloudStore.KEEP_DAYS, PhotoStore.shelvedForTest())
        } finally {
            PhotoStore.fetch = realPhoto
            PhotoStore.unmetered = realPhotoNetwork
            PhotoStore.forget(context)
        }
    }

    /** A year and no more: a day older than the year goes on the next run, one inside it stays. */
    @Test
    fun `older than the year is thrown away`() {
        wifi = true
        val now = TimeKeeper.nowMs()
        val old = SatelliteClouds.dayFor(now - 400 * day)
        val kept = SatelliteClouds.dayFor(now - 300 * day)
        for (d in listOf(old, kept)) File(context.cacheDir, "clouds-$d.jpg").writeBytes(sample())
        CloudStore.refresh(context, now)
        assertTrue("a day four hundred days old was kept", !File(context.cacheDir, "clouds-$old.jpg").exists())
        assertTrue("a day three hundred days old was thrown away", File(context.cacheDir, "clouds-$kept.jpg").exists())
    }

    /**
     * Made ahead, the week nearest now and no more: a year made in order of
     * nearness would end with the year-old days on the shelf and the week
     * pushed off it.
     */
    @Test
    fun `only the week is made ahead`() {
        wifi = true
        val now = TimeKeeper.nowMs()
        var runs = 0
        while (CloudStore.refresh(context, now) && runs < 20) runs++
        CloudStore.preload(context, now)
        println("MEASURE made ahead with a year on the phone: ${CloudStore.shelvedForTest()} days")
        assertEquals(CloudStore.KEEP_DAYS, CloudStore.shelvedForTest())
    }
}
