package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The digits on black, with the pixels off.
 *
 * Asked for from a phone left on beside a bed: the night theme's black was
 * a blue-grey that lit 96.6 % of the screen, 8, 9 and 12 even dimmed, and
 * on a screen that lights each pixel itself that is all of them lit. Read
 * off a photograph of the whole window, at a quarter past eleven at night
 * on a phone in dark mode.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-night-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PitchBlackTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    @After
    fun clean() {
        TimeKeeper.standingAtForTest = null
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
        AlarmStore.forget()
    }

    private fun settled(face: Face, night: Boolean, theme: String? = null) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, face.key)
            .putBoolean(Prefs.NIGHT_DIM, night)
            .apply { if (theme != null) putString(Prefs.THEME, theme) }
            .commit()
        // The list of alarms is kept in memory once read, and a test that
        // ran before this one in the same process may have left it full:
        // the alarm card is then a card of rows, not a card on black.
        AlarmStore.forget()
        TimeKeeper.standingAtForTest = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.AUGUST, 27, 23, 15, 0)
        }.timeInMillis
    }

    private class Photo(val map: Bitmap, val row: Rect, val gear: Rect)

    private fun photograph(name: String, open: (MainActivity) -> Unit = {}): Photo {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            open(app)
            shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))
            val view = app.window.decorView
            val map = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(map))
            File("build/screenshots").apply { mkdirs() }.let { dir ->
                File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            println("SHOT $name ${map.width}x${map.height}")
            fun bounds(id: Int): Rect = Rect().also { app.findViewById<View>(id).getGlobalVisibleRect(it) }
            return Photo(map, bounds(R.id.home_button_row), bounds(R.id.settings_button))
        }
    }

    private fun pixels(map: Bitmap): IntArray =
        IntArray(map.width * map.height).also { map.getPixels(it, 0, map.width, 0, 0, map.width, map.height) }

    private fun shareBlack(map: Bitmap): Double = pixels(map).count { it and 0xFFFFFF == 0 }.toDouble() / (map.width * map.height)

    /** The brightest pixel inside [area], as the eye weighs red, green and blue. */
    private fun brightest(map: Bitmap, area: Rect): Int {
        var most = 0
        for (y in area.top until area.bottom) for (x in area.left until area.right) {
            val p = map.getPixel(x, y)
            most = maxOf(most, ((p shr 16 and 0xFF) * 299 + (p shr 8 and 0xFF) * 587 + (p and 0xFF) * 114) / 1000)
        }
        return most
    }

    @Test
    fun `the digits on the night theme stand on black, by day and at night`() {
        for (night in listOf(false, true)) {
            settled(Face.DIGITAL, night)
            val photo = photograph("pitch-digits-${if (night) "night" else "day"}")
            val black = shareBlack(photo.map)
            println("MEASURE the digits ${if (night) "at night" else "by day"}: ${"%.1f".format(black * 100)} % of the screen pure black")
            assertTrue("only ${"%.1f".format(black * 100)} % of the screen is black", black > 0.95)
            // The four corners, the top under the status bar and the foot under the gesture bar.
            val m = photo.map
            for ((x, y) in listOf(0 to 0, m.width - 1 to 0, 0 to m.height - 1, m.width - 1 to m.height - 1, m.width / 2 to 2, m.width / 2 to m.height - 3)) {
                assertEquals("($x, $y) is lit", 0, m.getPixel(x, y) and 0xFFFFFF)
            }
        }
    }

    @Test
    fun `a dial keeps its face, and a coloured theme its own by day`() {
        settled(Face.ANALOG, night = false)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            assertEquals("the dial's face", ClockThemes.MIDNIGHT.face, c.get().findViewById<ClockView>(R.id.clock_view).theme.face)
        }
        for (night in listOf(false, true)) {
            settled(Face.DIGITAL, night, theme = "sunset")
            Robolectric.buildActivity(MainActivity::class.java).use { c ->
                c.setup()
                val face = c.get().findViewById<DigitalClockView>(R.id.digital_view).theme.face
                if (night) {
                    assertEquals("sunset's digits at night", ClockThemes.PITCH, face)
                } else {
                    assertEquals("sunset's digits by day", ClockThemes.SUNSET.face, face)
                }
            }
        }
    }

    /**
     * And the pages the digits' other cards lie on. Each card wore the black
     * already and lay on the app's blue-grey, 16, 18 and 26: a frame of it
     * round the calendar, 68 % of the screen round the stopwatch and all of
     * the alarms' list but its words.
     */
    @Test
    fun `the cards beside the digits are on black too`() {
        for (card in listOf(Card.CALENDAR, Card.ALARM, Card.STOPWATCH, Card.REVERSE)) {
            settled(Face.DIGITAL, night = false)
            val photo = photograph("pitch-card-${card.name.lowercase()}") { it.goToForTest(card) }
            val black = shareBlack(photo.map)
            println("MEASURE the digits' $card card: ${"%.1f".format(black * 100)} % pure black")
            assertTrue("the $card card is ${"%.1f".format(black * 100)} % black", black > 0.94)
        }
        // A dial is not a display, and its page is its own.
        settled(Face.ANALOG, night = false)
        val dial = shareBlack(photograph("pitch-dial").map)
        println("MEASURE the dial on the night theme: ${"%.1f".format(dial * 100)} % pure black")
        assertTrue("the dial's page went black: ${"%.1f".format(dial * 100)} %", dial < 0.05)
    }

    @Test
    fun `the buttons go down with the night`() {
        settled(Face.DIGITAL, night = false)
        val day = photograph("pitch-buttons-day")
        settled(Face.DIGITAL, night = true)
        val night = photograph("pitch-buttons-night")
        for ((what, area) in listOf("the row of buttons" to day.row, "the settings button" to day.gear)) {
            val byDay = brightest(day.map, area)
            val atNight = brightest(night.map, area)
            println("MEASURE $what: brightest $byDay by day, $atNight at night")
            assertTrue("$what at night: $atNight against $byDay by day", atNight <= byDay * 0.35)
            assertTrue("$what is gone at night", atNight >= 20)
        }
    }
}
