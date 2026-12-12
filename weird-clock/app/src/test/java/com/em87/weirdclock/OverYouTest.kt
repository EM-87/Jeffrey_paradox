package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The world from over you: you in the middle, north up, the ground still,
 * and the day going round it.
 *
 * "Que halla una vista, como superior o lateral, que permanezca con la
 * señal GPS en el centro, de modo que en vez de girar la tierra gire el
 * ciclo sol/sombra." Madrid, and the twelfth of December.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OverYouTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    private val lat = 40.42
    private val lon = -3.70

    /** Noon by the sun in Madrid on 12 December 2026, near enough: the sun crosses its meridian at about 12:08 UTC. */
    private val noon: Long = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(2026, java.util.Calendar.DECEMBER, 12, 12, 8, 0)
    }.timeInMillis

    private val hour = 3_600_000L

    @After
    fun clean() {
        TimeKeeper.standingAtForTest = null
        prefs.edit().clear().commit()
        DayNight.configure(context)
    }

    // ------------------------------------------------------- the arithmetic

    @Test
    fun `you are in the middle, north is up and east is to the right`() {
        val sub = Hemisphere.subsolar(noon)
        val pin = Hemisphere.hereSunAt(sub[1], lon)
        val you = Hemisphere.project(Hemisphere.View.HERE, lat, lon, sub[1], pin, lat)
        assertEquals(0.0, you[0], 1e-12)
        assertEquals(0.0, you[1], 1e-12)
        assertEquals("you are not on the near side", 1.0, you[2], 1e-12)
        val north = Hemisphere.project(Hemisphere.View.HERE, lat + 10, lon, sub[1], pin, lat)
        assertTrue("north is not up: ${north[1]}", north[1] < -0.1 && Math.abs(north[0]) < 1e-12)
        val east = Hemisphere.project(Hemisphere.View.HERE, lat, lon + 10, sub[1], pin, lat)
        assertTrue("east is not to the right: ${east[0]}", east[0] > 0.1)
        // And the way back, for every place on the near side: the same
        // place, with its longitude counted from the sun as the others are.
        val random = java.util.Random(7)
        var worst = 0.0
        repeat(2000) {
            val la = random.nextDouble() * 180 - 90
            val lo = random.nextDouble() * 360 - 180
            val at = Hemisphere.project(Hemisphere.View.HERE, la, lo, sub[1], pin, lat)
            if (at[2] <= 0.0) return@repeat
            val back = Hemisphere.unproject(Hemisphere.View.HERE, at[0], at[1], pin, lat)!!
            worst = maxOf(worst, Math.abs(back[0] - la), Math.abs(Hemisphere.wrap(back[1] - Hemisphere.wrap(lo - sub[1]))))
        }
        println("MEASURE from over Madrid, there and back: the worst place is off by %.2e degrees".format(worst))
        assertTrue("there and back is not the same place: $worst", worst < 1e-9)
        assertTrue(!Hemisphere.hasRimScale(Hemisphere.View.HERE))
    }

    // ------------------------------------------------------------ the glass

    private fun world(at: Long, which: Hemisphere.View = Hemisphere.View.HERE): HemisphereView =
        HemisphereView(context).apply {
            theme = ClockThemes.MIDNIGHT
            view = which
            atMs = at
            latitude = lat
            longitude = lon
            located = true
            measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, 1080, 1080)
        }

    private fun draw(v: View): Bitmap =
        Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }

    @Test
    fun `the ground stands still and the day goes round it`() {
        val here = world(noon)
        val ball = world(noon, Hemisphere.View.GLOBE)
        draw(here)
        draw(ball)
        val bakesHere = here.bakesForTest()
        val bakesBall = ball.bakesForTest()
        val lightHere = here.lightingsForTest()
        for (h in 1..6) {
            here.atMs = noon + h * hour
            ball.atMs = noon + h * hour
            draw(here)
            draw(ball)
        }
        println("MEASURE six hours: painted again ${here.bakesForTest() - bakesHere} times from over you, ${ball.bakesForTest() - bakesBall} on the ball; the light worked out again ${here.lightingsForTest() - lightHere} times")
        assertEquals("the ground was painted again: it moved", bakesHere, here.bakesForTest())
        assertTrue("the ball did not turn, so this says nothing", ball.bakesForTest() > bakesBall)
        assertTrue("the light did not move", here.lightingsForTest() > lightHere)
    }

    @Test
    fun `the sun's mark goes round the world once a day`() {
        val v = world(noon)
        // Noon: the sun is due south of Madrid, so its mark is below.
        val atNoon = v.sunBearingForTest()
        // Six in the evening by the sun: due west, to the left.
        v.atMs = noon + 6 * hour
        val atSix = v.sunBearingForTest()
        // Six in the morning: due east, to the right.
        v.atMs = noon - 6 * hour
        val atDawn = v.sunBearingForTest()
        println("MEASURE the sun's mark from over Madrid: %.1f at noon, %.1f at six in the evening, %.1f at six in the morning".format(atNoon, atSix, atDawn))
        assertEquals("not below at noon", -90.0, atNoon, 1.5)
        // To the west at six, and below the middle as well: in December the
        // sun is south of Madrid all day, and twenty-three degrees south of
        // the equator — the mark stands at the way to where it is overhead.
        assertTrue("not to the west, a little south, at six: $atSix", atSix < -135.0 && atSix > -180.0)
        assertTrue("not to the east, a little south, at six in the morning: $atDawn", atDawn < 0.0 && atDawn > -45.0)
        // And mirror images of each other either side of noon: half way
        // between the two is straight down.
        assertEquals(-90.0, (atSix + atDawn) / 2.0, 1.5)
    }

    @Test
    fun `it is day over you at noon and night at midnight`() {
        val out = File("build/screenshots").apply { mkdirs() }
        fun middle(at: Long, name: String): Double {
            val picture = draw(world(at))
            File(out, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT $name ${picture.width}x${picture.height}")
            // The Sahara, a little south of the dot: the dot itself is
            // red whatever the hour.
            var sum = 0.0
            for (y in 680..720) for (x in 520..560) {
                val p = picture.getPixel(x, y)
                sum += ((p shr 16 and 0xFF) + (p shr 8 and 0xFF) + (p and 0xFF)) / 3.0
            }
            return sum / (41 * 41)
        }
        val day = middle(noon, "over-you-noon")
        val evening = middle(noon + 6 * hour, "over-you-six")
        val night = middle(noon + 12 * hour, "over-you-midnight")
        println("MEASURE the Sahara from over Madrid: %.0f at noon, %.0f at six, %.0f at midnight".format(day, evening, night))
        assertTrue("not lighter at noon than at midnight: $day against $night", day > night + 25)
    }

    // ------------------------------------------------------------ the choice

    @Test
    fun `over you is over you only once the phone knows where you are`() {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.HEMISPHERE.key)
            .putString(Prefs.HEMISPHERE_VIEW, Hemisphere.View.HERE.key)
            .commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            assertEquals(
                "over nobody knows where",
                Hemisphere.defaultView(0.0), c.get().hemisphereForTest()!!.view
            )
        }
        // And a globe on the home screen told to look from over you, the
        // same: the view it would have had, and not one over nowhere.
        WidgetOwn.set(prefs, 31, WidgetOwn.VIEW, Hemisphere.View.HERE.key)
        WidgetOwn.set(prefs, 32, WidgetOwn.VIEW, Hemisphere.defaultView(0.0).key)
        DayNight.configure(context)
        // At one instant: the world turns between two pictures otherwise.
        TimeKeeper.standingAtForTest = noon
        val told = WidgetRenderer.hemisphereBitmap(context, 300, 300, 31)
        val fallen = WidgetRenderer.hemisphereBitmap(context, 300, 300, 32)
        TimeKeeper.standingAtForTest = null
        var differ = 0
        for (y in 0 until 300) for (x in 0 until 300) if (told.getPixel(x, y) != fallen.getPixel(x, y)) differ++
        assertEquals("a widget looked from over nowhere", 0, differ)
        prefs.edit()
            .putFloat(Prefs.LAST_LATITUDE, lat.toFloat())
            .putFloat(Prefs.LAST_LONGITUDE, lon.toFloat())
            .commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            assertEquals(Hemisphere.View.HERE, c.get().hemisphereForTest()!!.view)
        }
    }
}
