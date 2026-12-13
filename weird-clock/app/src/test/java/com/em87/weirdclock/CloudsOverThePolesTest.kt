package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The hourly clouds do not stop where the weather satellites do.
 *
 * "Sigue habiendo problemas con las nubes, o se cortan en torno al polo o
 * no aparecen." The satellites that make the hourly mosaic sit over the
 * equator, and the mosaic ends at seventy-three degrees: past it, a globe
 * wearing the hour's clouds wore none at all, and the cap of clear sky
 * round each pole was a circle drawn with a compass. The day's
 * photograph is taken from a satellite that goes over the poles, and the
 * phone has it already — it is what the globe wears wound to a day the
 * hours do not reach.
 *
 * On the real pictures of 24 November 2026, with the photograph of the
 * 22nd: the summer pole is the south one, and the Southern Ocean's cloud
 * is in the photograph right down to the ice.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CloudsOverThePolesTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)
    private val realLive = LiveCloudStore.fetch
    private val realDaily = CloudStore.fetch

    private val hour = LiveClouds.HOUR_MS

    private fun at(h: Int): Long = DailyImageStore.msOf("2026-11-24")!! + h * hour

    private val now = at(5) + 10 * 60_000L

    private fun bytes(name: String): ByteArray =
        javaClass.classLoader!!.getResourceAsStream(name)!!.use { it.readBytes() }

    @Before
    fun aGlobeWithTheHoursAndTheDayOnThePhone() {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.HEMISPHERE.key)
            .putBoolean(Prefs.WEATHER, true)
            .putBoolean(Prefs.HEMISPHERE_CLOUDS, true)
            .putString(Prefs.HEMISPHERE_CLOUDS_KIND, SatelliteClouds.Kind.LIVE.key)
            .commit()
        CloudStore.forget(context)
        LiveCloudStore.forget(context)
        LiveCloudStore.fetch = LiveCloudStore.Fetch { null }
        CloudStore.fetch = CloudStore.Fetch { null }
        for (h in 1..5) {
            File(context.cacheDir, "live-${at(h) / 60_000L}-v.jpg").writeBytes(bytes("nowcoast-vis-2026-11-24T%02d.jpg".format(h)))
            File(context.cacheDir, "live-${at(h) / 60_000L}.jpg").writeBytes(bytes("nowcoast-ir-2026-11-24T%02d.jpg".format(h)))
        }
        File(context.cacheDir, "clouds-2026-11-22.jpg").writeBytes(bytes("gibs-clouds-2026-11-22.jpg"))
        TimeKeeper.solarOffsetMs = now - System.currentTimeMillis()
        TimeKeeper.standingAtForTest = now
    }

    @After
    fun tidy() {
        TimeKeeper.solarOffsetMs = 0L
        TimeKeeper.standingAtForTest = null
        LiveCloudStore.fetch = realLive
        CloudStore.fetch = realDaily
        CloudStore.forget(context)
        LiveCloudStore.forget(context)
        prefs.edit().clear().commit()
    }

    // The mean cover of the rows of a field between two latitudes.
    private fun mean(f: SatelliteClouds.Field, from: Double, to: Double): Double {
        var sum = 0L
        var n = 0
        for (y in 0 until f.height) {
            val lat = 90.0 - (y + 0.5) * 180.0 / f.height
            if (lat < from || lat > to) continue
            for (x in 0 until f.width) {
                sum += f.cover[y * f.width + x].toInt() and 0xFF
                n++
            }
        }
        return if (n == 0) 0.0 else sum.toDouble() / n
    }

    @Test
    fun `the clouds go on past where the weather satellites stop`() {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val world = c.get().hemisphereForTest()!!
            world.atMs = now
            val screen = c.get().findViewById<View>(android.R.id.content)
            screen.draw(Canvas(Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888)))
            val worn = world.clouds
            assertNotNull("the globe wears no clouds", worn)
            val live = LiveCloudStore.cached(context, now)!!
            val daily = CloudStore.cached(context, now)!!
            val south = mean(daily, -80.0, -74.0)
            val wornSouth = mean(worn!!, -80.0, -74.0)
            val liveSouth = mean(live, -80.0, -74.0)
            println("MEASURE beyond the mosaic, 74-80 S: the hour's %.1f, the day's %.1f, worn %.1f".format(liveSouth, south, wornSouth))
            assertTrue("the day's photograph has no cloud there to give", south > 5.0)
            assertTrue("the cap round the pole is clear: %.1f of %.1f".format(wornSouth, south), wornSouth >= 0.8 * south)
            // And where the weather satellites have all of a place to say,
            // what is worn is theirs and nothing else's.
            var differ = 0
            var theirs = 0
            val kept = live.kept!!
            for (i in live.cover.indices) {
                if ((kept[i].toInt() and 0xFF) < 255) continue
                theirs++
                if (live.cover[i] != worn.cover[i]) differ++
            }
            assertEquals("the hour's own clouds were changed where it has them", 0, differ)
            assertTrue("the hour has little of the world: $theirs", theirs > live.cover.size * 6 / 10)
        }
    }

    /**
     * And on the glass, from over the south pole at five o'clock, which is
     * summer there and daylight all round the ice: the hour's frame by
     * itself, what the globe wears now, and the day's photograph by
     * itself, to be looked at.
     *
     * Looked at, the hour's frame by itself stops in an arc across the
     * ice, and what is worn now does not. What it has instead is the
     * day's photograph's own way with the poles: ice and sea ice are as
     * white as cloud in a photograph, so the sea ice round the continent
     * comes in as a soft haze where the hour's satellites stop seeing —
     * see [SatelliteClouds.veil], which has said so since the first day.
     */
    @Test
    fun `from over the south pole`() {
        val live = LiveCloudStore.cached(context, now)!!
        val worn = CloudLayers.at(context, now)!!
        fun globe(clouds: SatelliteClouds.Field?): HemisphereView = HemisphereView(context).apply {
            theme = ClockThemes.MIDNIGHT
            view = Hemisphere.View.SOUTH
            atMs = at(5)
            hourRing = false
            showSun = false
            showMoon = false
            moonlight = false
            located = false
            this.clouds = clouds
            measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, 1080, 1080)
        }
        val out = File("build/screenshots").apply { mkdirs() }
        val daily = CloudStore.cached(context, now)!!
        for ((name, clouds) in listOf("bare" to null, "hour" to live, "worn" to worn, "day" to daily)) {
            val bitmap = Bitmap.createBitmap(1080, 1080, Bitmap.Config.ARGB_8888)
            globe(clouds).draw(Canvas(bitmap))
            File(out, "poles-south-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT poles-south-$name 1080x1080")
        }
    }
}
