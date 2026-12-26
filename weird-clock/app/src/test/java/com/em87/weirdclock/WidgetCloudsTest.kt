package com.em87.weirdclock

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.Switch
import android.widget.TextView
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The day's clouds on the globe of a home screen — see [WidgetClouds].
 *
 * That it wears them, the veil or the photograph as the app's globe does,
 * and does not when it is told not to. And the errand: one picture, of one
 * day, sent for when the phone has not got it, on the terms the app goes to
 * the network on and no others.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetCloudsTest {

    private val context: android.content.Context get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)
    private val manager get() = AppWidgetManager.getInstance(context)
    private val scheduler get() = context.getSystemService(JobScheduler::class.java)!!

    private val hour = 3_600_000L

    /** Midday on the 22nd of December, when the picture to be worn is the 21st's. */
    private val noon = DailyImageStore.msOf("2026-12-22")!! + 12 * hour

    private val asked = java.util.Collections.synchronizedList(ArrayList<String>())
    private var answering = true
    private val realVeil = CloudStore.fetch
    private val realPhoto = PhotoStore.fetch

    private fun bytes(name: String) = javaClass.classLoader!!.getResourceAsStream(name)!!.use { it.readBytes() }

    private fun answer(url: String): ByteArray? {
        asked += url
        return when {
            !answering -> null
            PolarNight.LAYER in url -> bytes("gibs-night-north-2026-12-21.png")
            SatellitePhoto.LAYER in url && "WIDTH=${SatellitePhoto.WIDTH}" in url -> bytes("gibs-photo-2026-12-21.jpg")
            else -> bytes("gibs-clouds-2026-12-21.jpg")
        }
    }

    @Before
    fun aPhone() {
        prefs.edit().clear().putBoolean(Prefs.WEATHER, true).commit()
        TimeKeeper.standingAtForTest = noon
        CloudStore.fetch = CloudStore.Fetch { answer(it) }
        PhotoStore.fetch = DailyImageStore.Fetch { answer(it) }
        CloudStore.forget(context)
        PhotoStore.forget(context)
        scheduler.cancelAll()
        asked.clear()
    }

    @After
    fun putBack() {
        painted()
        CloudStore.fetch = realVeil
        PhotoStore.fetch = realPhoto
        CloudStore.forget(context)
        PhotoStore.forget(context)
        scheduler.cancelAll()
        TimeKeeper.standingAtForTest = null
        prefs.edit().clear().commit()
    }

    /** Waits for the painter of worlds to have done everything it has been handed so far. */
    private fun painted() {
        val done = CountDownLatch(1)
        ClockWidgetProvider.worldPainterForTest().post { done.countDown() }
        assertTrue("the painter has not come back", done.await(60, TimeUnit.SECONDS))
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    private fun kind(kind: SatelliteClouds.Kind) = prefs.edit().putString(Prefs.HEMISPHERE_CLOUDS_KIND, kind.key).commit()

    private fun Bitmap.pixels() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }

    private fun widget() = WidgetRenderer.hemisphereBitmap(context, 240, 240).pixels()

    private fun apart(a: IntArray, b: IntArray) = a.indices.count { a[it] != b[it] }

    // ---------------------------------------------------------- what is worn

    @Test
    fun `it wears the day's clouds as the app's globe does`() {
        prefs.edit().putBoolean(Prefs.WEATHER, false).commit()
        val bare = widget()
        prefs.edit().putBoolean(Prefs.WEATHER, true).commit()
        assertEquals("clouds with no picture to make them of", 0, apart(bare, widget()))
        val worn = SatelliteClouds.Kind.entries.associateWith { kind ->
            kind(kind)
            WidgetClouds.fetch(context)
            prefs.edit().remove("pref_widget_clouds_at").commit()
            widget()
        }
        for ((kind, pixels) in worn) {
            println("MEASURE the globe's widget with $kind: ${apart(bare, pixels)} of ${bare.size} pixels are other than the map's")
            assertTrue("no clouds of the $kind kind", apart(bare, pixels) > 5_000)
        }
        // The hourly kind's are the day's veil here, and the photograph is the photograph.
        assertEquals(0, apart(worn[SatelliteClouds.Kind.VEIL]!!, worn[SatelliteClouds.Kind.LIVE]!!))
        assertTrue(apart(worn[SatelliteClouds.Kind.VEIL]!!, worn[SatelliteClouds.Kind.PHOTO]!!) > 5_000)
        // And each is what a globe in the app wearing the same is.
        for (kind in listOf(SatelliteClouds.Kind.VEIL, SatelliteClouds.Kind.PHOTO)) {
            kind(kind)
            val made = HemisphereView(context).apply {
                theme = WidgetRenderer.widgetTheme(context, null, WidgetKind.GLOBE)
                view = Hemisphere.defaultView(0.0)
                hourRing = false
                ground = false
                zoom = Hemisphere.ZOOM_MIN
                located = false
                if (kind == SatelliteClouds.Kind.PHOTO) photo = PhotoStore.cached(context) else clouds = CloudStore.cached(context)
                measure(View.MeasureSpec.makeMeasureSpec(240, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(240, View.MeasureSpec.EXACTLY))
                layout(0, 0, 240, 240)
            }
            val b = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888)
            made.draw(Canvas(b))
            assertEquals("not the globe of the app, $kind", 0, apart(b.pixels(), worn[kind]!!))
        }
    }

    @Test
    fun `its own switch takes them off, and so do the app's`() {
        WidgetClouds.fetch(context)
        val clouded = widget()
        prefs.edit().putBoolean(WidgetClouds.KEY, false).commit()
        val without = widget()
        assertTrue("its own switch does nothing", apart(clouded, without) > 5_000)
        prefs.edit().putBoolean(WidgetClouds.KEY, true).putBoolean(Prefs.HEMISPHERE_CLOUDS, false).commit()
        assertEquals("clouds with the app's off", 0, apart(without, widget()))
        prefs.edit().putBoolean(Prefs.HEMISPHERE_CLOUDS, true).putBoolean(Prefs.WEATHER, false).commit()
        assertEquals("clouds with the weather off", 0, apart(without, widget()))
    }

    // ---------------------------------------------------------- the errand

    private fun shown(id: Int): IntArray? =
        ((shadowOf(manager).getViewFor(id)?.findViewById<ImageView>(R.id.widget_digital_clock)?.drawable as? BitmapDrawable)?.bitmap)?.pixels()

    /** Runs the errand as the system would, and waits for it to say it is over. */
    private fun run() {
        val service = Robolectric.buildService(WidgetCloudsJob::class.java).create().get()
        assertTrue("it says there is nothing going on", service.onStartJob(null))
        val until = System.nanoTime() + 60_000_000_000L
        while (!shadowOf(service).isJobFinished && System.nanoTime() < until) Thread.sleep(5)
        assertTrue("it never said it was over", shadowOf(service).isJobFinished)
        assertFalse("it asks to be run again", shadowOf(service).isRescheduleNeeded)
        scheduler.cancelAll()
        painted()
    }

    @Test
    fun `a globe on the home screen sends for the day's picture, and that one alone`() {
        val id = shadowOf(manager).createWidget(WorldWidgetProvider::class.java, R.layout.widget_clock)
        painted()
        val before = shown(id)
        assertNotNull(before)
        assertTrue("it went to the network itself", asked.isEmpty())
        val job = scheduler.allPendingJobs.single()
        assertEquals(ComponentName(context, WidgetCloudsJob::class.java), job.service)
        assertEquals("sent off with no network", JobInfo.NETWORK_TYPE_ANY, job.networkType)
        // Painted again meanwhile, it does not send twice.
        ClockWidgetProvider.refreshAll(context)
        painted()
        assertSame("sent off again, which stops one that is on its way", job, scheduler.allPendingJobs.single())

        run()
        println("MEASURE what the errand asked for: $asked")
        assertEquals("the veil's picture, and the night's over the one pole it is dark over", 2, asked.size)
        for (url in asked) assertTrue("another day: $url", "TIME=2026-12-21" in url)
        assertEquals(listOf("2026-12-21"), File(context.cacheDir.path).list()!!.filter { it.startsWith("clouds-") && it.endsWith(".jpg") }.map { it.removePrefix("clouds-").removeSuffix(".jpg") })
        assertTrue("the widget was not painted again with it", apart(before!!, shown(id)!!) > 5_000)
        assertTrue("sent for again with it here", scheduler.allPendingJobs.isEmpty())
        // The next day, at six in the morning by UTC, there is another to be had, and by midday this one is a day old.
        TimeKeeper.standingAtForTest = noon + 24 * hour
        ClockWidgetProvider.refreshAll(context)
        painted()
        assertEquals("the next day's was not sent for", 1, scheduler.allPendingJobs.size)
    }

    @Test
    fun `it is not gone for when the app has it, nor again within the hour`() {
        assertTrue(WidgetClouds.due(context))
        // No answer: an hour's rest.
        answering = false
        assertFalse(WidgetClouds.fetch(context))
        assertTrue("nothing was asked", asked.isNotEmpty())
        asked.clear()
        assertFalse("it would go back at once", WidgetClouds.due(context))
        assertFalse(WidgetClouds.fetch(context))
        assertTrue(asked.isEmpty())
        TimeKeeper.standingAtForTest = noon + 59 * 60_000L
        assertFalse(WidgetClouds.due(context))
        TimeKeeper.standingAtForTest = noon + hour
        assertTrue("it never goes back", WidgetClouds.due(context))
        // A clock put back does not keep it waiting until it catches up.
        TimeKeeper.standingAtForTest = noon - 3 * hour
        assertTrue(WidgetClouds.due(context))
        // The app opened, and has it: there is nothing to go for.
        TimeKeeper.standingAtForTest = noon + hour
        answering = true
        CloudStore.refresh(context)
        asked.clear()
        assertFalse("gone for with the app's here", WidgetClouds.due(context))
        assertFalse(WidgetClouds.fetch(context))
        assertTrue("asked for with the app's here: $asked", asked.isEmpty())
    }

    /**
     * The photograph stops at the night round a pole, and goes on with the
     * night's own cloud — see [PolarNight]: the two are the day's picture,
     * for either kind, and one of them missing is the day's missing. And
     * what the other kind would want is not.
     */
    @Test
    fun `the night's over the pole goes with it, for either kind`() {
        for (kind in listOf(SatelliteClouds.Kind.VEIL, SatelliteClouds.Kind.PHOTO)) {
            CloudStore.forget(context)
            PhotoStore.forget(context)
            kind(kind)
            asked.clear()
            // The satellite of the night has nothing to give yet.
            val all: (String) -> ByteArray? = { answer(it) }
            val byDay: (String) -> ByteArray? = { if (PolarNight.LAYER in it) null else answer(it) }
            CloudStore.fetch = CloudStore.Fetch { byDay(it) }
            PhotoStore.fetch = DailyImageStore.Fetch { byDay(it) }
            TimeKeeper.standingAtForTest = noon
            prefs.edit().remove("pref_widget_clouds_at").commit()
            assertTrue(WidgetClouds.fetch(context))
            TimeKeeper.standingAtForTest = noon + hour
            assertTrue("the night's is not missed, $kind", WidgetClouds.due(context))
            CloudStore.fetch = CloudStore.Fetch { all(it) }
            PhotoStore.fetch = DailyImageStore.Fetch { all(it) }
            asked.clear()
            assertTrue(WidgetClouds.fetch(context))
            assertEquals("not the night's alone, $kind: $asked", 1, asked.count { PolarNight.LAYER in it })
            assertEquals("$asked", 1, asked.size)
            TimeKeeper.standingAtForTest = noon + 2 * hour
            assertFalse("something is still missed, $kind", WidgetClouds.due(context))
        }
    }

    @Test
    fun `nothing is sent for unless it is to be worn`() {
        for (off in listOf(Prefs.WEATHER, Prefs.HEMISPHERE_CLOUDS, WidgetClouds.KEY)) {
            prefs.edit().putBoolean(off, false).commit()
            val id = shadowOf(manager).createWidget(WorldWidgetProvider::class.java, R.layout.widget_clock)
            painted()
            assertNotNull(shown(id))
            assertTrue("sent for with $off off", scheduler.allPendingJobs.isEmpty())
            assertFalse(WidgetClouds.fetch(context))
            prefs.edit().putBoolean(off, true).commit()
        }
        // Nor by a widget that is not a globe.
        shadowOf(manager).createWidget(DigitalWidgetProvider::class.java, R.layout.widget_clock)
        painted()
        assertTrue("sent for by the digits", scheduler.allPendingJobs.isEmpty())
        assertTrue("$asked", asked.isEmpty())
    }

    /** What the app will want when it is opened is its own business: the week is as missing as it was, and is gone for at once. */
    @Test
    fun `the app's own week is not put off by it`() {
        for (kind in listOf(SatelliteClouds.Kind.VEIL, SatelliteClouds.Kind.PHOTO)) {
            kind(kind)
            prefs.edit().remove("pref_widget_clouds_at").commit()
            assertTrue(WidgetClouds.fetch(context))
            assertTrue("the week would wait, $kind", if (kind == SatelliteClouds.Kind.PHOTO) PhotoStore.stale(context) else CloudStore.stale(context))
        }
    }

    /** One at a time, or two are writing the same file at once: with the app's fetch under way the widget's leaves it to it. */
    @Test
    fun `it keeps out of the way of the app's`() {
        val there = CountDownLatch(1)
        val gate = CountDownLatch(1)
        CloudStore.fetch = CloudStore.Fetch { url ->
            // The clouds' own errand, and not the polar night's, which sets off with it and may get there first.
            if (PolarNight.LAYER !in url) there.countDown()
            gate.await(60, TimeUnit.SECONDS)
            answer(url)
        }
        // Again until it is away: an errand left by another test may still be on the road, and there is only ever one.
        val away = System.nanoTime() + 60_000_000_000L
        do CloudStore.refreshInBackground(context) while (!there.await(50, TimeUnit.MILLISECONDS) && System.nanoTime() < away)
        assertEquals("the app never went for them", 0L, there.count)
        val before = asked.size
        CloudStore.fetch = CloudStore.Fetch { answer(it) }
        assertFalse(CloudStore.refreshToday(context, noon))
        assertTrue("it asked for the same day beside the app", asked.drop(before).none { PolarNight.LAYER !in it })
        gate.countDown()
        val until = System.nanoTime() + 60_000_000_000L
        while (CloudStore.lacksToday(context, noon) && System.nanoTime() < until) Thread.sleep(5)
        // And when that is over it can go again.
        Thread.sleep(200)
        TimeKeeper.standingAtForTest = noon + 24 * hour
        assertTrue(CloudStore.lacksToday(context, noon + 24 * hour))
        val end = System.nanoTime() + 60_000_000_000L
        while (!CloudStore.refreshToday(context, noon + 24 * hour) && System.nanoTime() < end) Thread.sleep(20)
        assertFalse("it never went again", CloudStore.lacksToday(context, noon + 24 * hour))
    }

    /** A phone whose app is never opened does not fill up a picture a day. */
    @Test
    fun `what is too old is thrown away`() {
        val old = File(context.cacheDir, "clouds-2025-10-01.jpg").apply { writeBytes(bytes("gibs-clouds-2026-12-21.jpg")) }
        val month = File(context.cacheDir, "clouds-2026-11-20.jpg").apply { writeBytes(bytes("gibs-clouds-2026-12-21.jpg")) }
        assertTrue(WidgetClouds.fetch(context))
        assertFalse("a picture of fourteen months ago was kept", old.exists())
        assertTrue("a picture of last month was thrown away", month.exists())
    }

    // ----------------------------------------------------------- the panel

    private fun panel(id: Int, provider: Class<*>, look: (Switch?, String?) -> Unit) {
        shadowOf(manager).addBoundWidget(id, AppWidgetProviderInfo().apply { this.provider = ComponentName(context, provider) })
        Robolectric.buildActivity(
            WidgetSettingsActivity::class.java, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        ).setup().use { controller ->
            val title = context.getString(R.string.pref_widget_clouds_title)
            var row: ViewGroup? = null
            fun walk(v: View) {
                if (v is TextView && v.text == title) row = v.parent.parent as ViewGroup
                if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(controller.get().findViewById(android.R.id.content))
            look(row?.getChildAt(1) as? Switch, ((row?.getChildAt(0) as? ViewGroup)?.getChildAt(1) as? TextView)?.text?.toString())
        }
    }

    @Test
    fun `the panel asks a globe about them, and says where they are switched on`() {
        WidgetClouds.fetch(context)
        val id = shadowOf(manager).createWidget(WorldWidgetProvider::class.java, R.layout.widget_clock)
        panel(71, WorldWidgetProvider::class.java) { toggle, says ->
            assertNotNull("a globe is not asked", toggle)
            assertTrue("it does not stand on", toggle!!.isEnabled && toggle.isChecked)
            assertEquals(context.getString(R.string.pref_widget_clouds_summary), says)
            painted()
            val before = shown(id)!!
            toggle.performClick()
            ShadowLooper.idleMainLooper()
            assertFalse(prefs.getBoolean(WidgetClouds.KEY, true))
            painted()
            assertTrue("the widget was not painted again", apart(before, shown(id)!!) > 5_000)
        }
        // With them off in the app there are none to be had, and it says so.
        prefs.edit().putBoolean(WidgetClouds.KEY, true).putBoolean(Prefs.WEATHER, false).commit()
        panel(71, WorldWidgetProvider::class.java) { toggle, says ->
            assertFalse("it can be switched on for nothing", toggle!!.isEnabled || toggle.isChecked)
            assertEquals(context.getString(R.string.pref_widget_clouds_none), says)
        }
        assertTrue("opening it threw away what had been chosen", prefs.getBoolean(WidgetClouds.KEY, false))
        // And the one that follows the app is asked while the app is a globe.
        panel(72, ClockWidgetProvider::class.java) { toggle, _ -> assertEquals(null, toggle) }
        prefs.edit().putString(Prefs.FACE, Face.HEMISPHERE.key).commit()
        panel(72, ClockWidgetProvider::class.java) { toggle, _ -> assertNotNull(toggle) }
        panel(73, SundialWidgetProvider::class.java) { toggle, _ -> assertEquals(null, toggle) }
    }
}
