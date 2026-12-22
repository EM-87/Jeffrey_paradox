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
    private val real = CloudStore.fetch
    private val realNetwork = CloudStore.unmetered
    private var wifi = false

    private fun sample(): ByteArray =
        javaClass.classLoader!!.getResourceAsStream("gibs-sample.jpg")!!.use { it.readBytes() }

    private val day = 24L * 60L * 60L * 1000L

    @Before
    fun watchTheWire() {
        asked.clear()
        CloudStore.fetch = CloudStore.Fetch { url ->
            asked += url
            sample()
        }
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
    }

    @Test
    fun `on a data plan it is the week and no more`() {
        wifi = false
        val now = TimeKeeper.nowMs()
        var runs = 0
        while (CloudStore.refresh(context, now) && runs < 20) runs++
        println("MEASURE on a data plan: $runs runs, ${days().size} days")
        assertEquals("more than the week on a data plan", CloudStore.KEEP_DAYS, days().size)
        // And then wants nothing more — until it is on a wifi, when the
        // year behind the week is worth going back for.
        val later = now + 7 * 3_600_000L
        assertTrue("it still wants more on a data plan", !CloudStore.stale(context, later))
        wifi = true
        assertTrue("on a wifi it does not want the year", CloudStore.stale(context, later))
    }

    /**
     * A service with nothing to give is asked a bounded number of times a
     * run: the week's seven, and twice the sixty behind them — not every
     * day of the year, each time the clock asks.
     */
    @Test
    fun `a service with nothing to give is asked a bounded number of times`() {
        wifi = true
        CloudStore.fetch = CloudStore.Fetch { url ->
            asked += url
            null
        }
        val now = TimeKeeper.nowMs()
        CloudStore.refresh(context, now)
        println("MEASURE one run against a service with nothing: ${asked.size} requests")
        assertEquals(CloudStore.KEEP_DAYS + 2 * DailyImageStore.BACKFILL, asked.size)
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
