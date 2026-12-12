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
 * The seconds, half as tall as the hours and the minutes.
 *
 * Asked for from a phone, and asked to be the way it comes: the seconds
 * are the least of the three numbers and the one that never keeps still,
 * and at full size they take the eye off the two that say the time.
 *
 * Read off the glass: the lit ink of the first digit and of the last,
 * how tall each stands and where each stands on, in every mechanism.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SmallSecondsTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    @After
    fun clean() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
    }

    private val w = 1080
    private val h = 700

    /** Twenty eighteen and twenty-eight seconds: a 2 first and an 8 last, both the whole height of a digit. */
    private fun at(): Long = java.util.Calendar.getInstance().apply {
        set(2026, java.util.Calendar.AUGUST, 27, 20, 18, 28)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun face(style: DigitStyle, small: Boolean): DigitalClockView =
        DigitalClockView(context).apply {
            theme = ClockThemes.MIDNIGHT
            this.style = style
            hour24 = true
            showSeconds = true
            smallSeconds = small
            showDate = false
            showWeekday = false
            ghosts = false
            atMs = at()
            measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, w, h)
        }

    /** How far [p] is from the ground, red, green and blue together. */
    private fun light(p: Int, ground: Int): Int =
        kotlin.math.abs((p shr 16 and 0xFF) - (ground shr 16 and 0xFF)) +
            kotlin.math.abs((p shr 8 and 0xFF) - (ground shr 8 and 0xFF)) +
            kotlin.math.abs((p and 0xFF) - (ground and 0xFF))

    /** Top and bottom of the light at least [least] strong in the columns [from] to [until]. */
    private fun extent(map: Bitmap, from: Int, until: Int, least: Int): IntRange? {
        var top = -1
        var bottom = -1
        val ground = map.getPixel(2, 2)
        for (x in from until until) for (y in 0 until map.height) {
            if (light(map.getPixel(x, y), ground) < least) continue
            if (top < 0 || y < top) top = y
            if (y > bottom) bottom = y
        }
        return if (top < 0) null else top..bottom
    }

    /** The first and the last column with strong light in them. */
    private fun span(map: Bitmap): IntRange {
        val ground = map.getPixel(2, 2)
        val inked = (0 until map.width).filter { x -> (0 until map.height).any { y -> light(map.getPixel(x, y), ground) >= 150 } }
        return inked.first()..inked.last()
    }

    @Test
    fun `the seconds are half as tall and stand on the same line`() {
        for (style in listOf(DigitStyle.SEGMENT, DigitStyle.PLAIN, DigitStyle.CARD, DigitStyle.ROLLER)) {
            for (small in listOf(true, false)) {
                val view = face(style, small)
                val map = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                view.draw(Canvas(map))
                if (small) {
                    val dir = File("build/screenshots").apply { mkdirs() }
                    val name = "digits-small-seconds-${style.name.lowercase()}"
                    File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    println("SHOT $name ${w}x$h")
                }
                // The left three tenths of the row are the hours, a 2 and some of a 0;
                // the right twelfth is inside the seconds' last 8, small or whole.
                // What stands is the ink of bars and of print, and the card or
                // the drum the ink is on: a faint light, against the ground.
                val held = style == DigitStyle.CARD || style == DigitStyle.ROLLER
                val least = if (held) 3 else 150
                val row = span(map)
                val wide = row.last - row.first + 1
                val first = extent(map, row.first, row.first + wide * 3 / 10, least)!!
                val last = extent(map, row.last + 1 - wide / 12, row.last + 1, least)!!
                val ratio = (last.last - last.first + 1).toFloat() / (first.last - first.first + 1)
                println("MEASURE $style, seconds ${if (small) "small" else "whole"}: the hour's first digit ${first.first}..${first.last}, the seconds' last ${last.first}..${last.last}, ${"%.2f".format(ratio)} as tall")
                // And the row is measured as it is drawn: whole seconds
                // counted into a row of small ones put it off to one side.
                val left = row.first
                val right = w - 1 - row.last
                println("MEASURE $style, seconds ${if (small) "small" else "whole"}: $left px of margin on the left, $right on the right")
                assertEquals("$style: the row's margins", left.toFloat(), right.toFloat(), w * 0.02f)
                if (small) {
                    assertEquals("$style: how tall the seconds stand beside the hours", DigitalClockView.SECONDS_SCALE, ratio, 0.08f)
                    assertEquals("$style: where the seconds stand on", first.last.toFloat(), last.last.toFloat(), (first.last - first.first) * 0.06f)
                } else {
                    assertEquals("$style: whole seconds beside the hours", 1f, ratio, 0.08f)
                }
            }
        }
    }

    /** And the switch starts on, on the digits' first screen, under the seconds. */
    @Test
    fun `small seconds are how a clock comes`() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.DIGITAL.key)
            .putBoolean(Prefs.DIGITAL_SECONDS, true)
            .commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val digits = c.get().findViewById<DigitalClockView>(R.id.digital_view)
            assertTrue("a new clock's seconds are whole", digits.smallSeconds)
        }
        prefs.edit().putBoolean(Prefs.SECONDS_SMALL, false).commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val digits = c.get().findViewById<DigitalClockView>(R.id.digital_view)
            assertTrue("asked for whole, the seconds are small", !digits.smallSeconds)
        }
    }
}
