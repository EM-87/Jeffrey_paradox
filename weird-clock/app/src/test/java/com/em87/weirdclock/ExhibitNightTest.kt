package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.pow

/**
 * "Hay que hacer un modo nocturno para las alarmas y el calendario en modo
 * exposición, dan mucha luz con tanto gris, al menos en analógico."
 *
 * On its side at night the dial is dark and its paint glows, and the month
 * and the alarms beside it stood on the page's own ground — in light mode
 * a sheet of pale grey — with the night doing no more to them than taking
 * the alarms to a little under half. Measured as the light each half of
 * the screen gives, Rec. 709's weights on each pixel's channels undone
 * from sRGB, as a share of the screen's white: by day as it was; at night
 * the month and the alarms as dark as the dial beside them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w891dp-h411dp-land-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExhibitNightTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    @After
    fun free() {
        TimeKeeper.standingAtForTest = null
    }

    private fun at(hour: Int): Long = java.util.Calendar.getInstance().apply {
        set(2026, java.util.Calendar.DECEMBER, 13, hour, 30, 0)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun linear(code: Int): Double {
        val v = code / 255.0
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    /** The light the pixels from [x0] to [x1] across the whole height give, on average, as a share of the screen's white. */
    private fun light(map: Bitmap, x0: Int, x1: Int): Double {
        var sum = 0.0
        var n = 0
        val row = IntArray(map.width)
        for (y in 0 until map.height step 2) {
            map.getPixels(row, 0, map.width, 0, y, map.width, 1)
            for (x in x0 until x1 step 2) {
                val p = row[x]
                sum += 0.2126 * linear(Color.red(p)) + 0.7152 * linear(Color.green(p)) + 0.0722 * linear(Color.blue(p))
                n++
            }
        }
        return sum / n
    }

    /** The screen on its side at half past [hour], at [stand], the paint on; its picture, saved as [name]. */
    private fun screen(hour: Int, stand: Int, name: String): Bitmap {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.ANALOG.key)
            .putBoolean(Prefs.LUME, true)
            .putBoolean(Prefs.NIGHT_DIM, true)
            .putInt(Prefs.NIGHT_FROM, 22)
            .putInt(Prefs.NIGHT_TO, 7)
            .putInt(Prefs.EXHIBIT_STAND, stand)
            .commit()
        TimeKeeper.standingAtForTest = at(hour)
        // Two alarms on the list beside the dial, one of them on.
        AlarmStore.forget()
        AlarmStore.all(context).apply {
            clear()
            add(Alarm(id = 1, hour = 7, minute = 15, enabled = true, sound = Prefs.ALARM_SOUND_BELLS))
            add(Alarm(id = 2, hour = 8, minute = 30, enabled = false, sound = Prefs.ALARM_SOUND_BELLS))
        }
        AlarmStore.save(context)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val root = c.get().window.decorView
            val map = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(map))
            val dir = File("build/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return map
        }
    }

    @Test
    fun `at night the month and the alarms beside the dial are as dark as it`() {
        val month = screen(23, Stage.MONTH_AND_DIAL, "exhibit-night-month")
        val alarms = screen(23, Stage.DIAL_AND_ALARMS, "exhibit-night-alarms")
        val dayMonth = screen(12, Stage.MONTH_AND_DIAL, "exhibit-day-month")
        screen(12, Stage.DIAL_AND_ALARMS, "exhibit-day-alarms")
        val w = month.width
        val monthNight = light(month, 0, w / 2)
        val dialNight = light(month, w / 2, w)
        val alarmsNight = light(alarms, w / 2, w)
        val monthDay = light(dayMonth, 0, w / 2)
        println("MEASURE on its side, the light as a share of the screen's white: the month %.4f by day, %.4f at night beside a dial giving %.4f; the alarms %.4f at night".format(monthDay, monthNight, dialNight, alarmsNight))
        assertTrue("the month by day is not the day's: $monthDay", monthDay > 0.05)
        assertTrue("the month at night gives more light than the dial beside it: $monthNight against $dialNight", monthNight <= dialNight * 1.1)
        assertTrue("the alarms at night give more light than the dial beside them: $alarmsNight against $dialNight", alarmsNight <= dialNight * 1.1)
        assertTrue("the month at night is a lamp: $monthNight", monthNight < 0.01)
        assertTrue("the alarms at night are a lamp: $alarmsNight", alarmsNight < 0.01)
        sayStill(alarms, w)
    }

    /**
     * And still say what they say: the brightest of the alarms' words at
     * least half as bright as the dial's numerals at night — taken down
     * once, as the dial is, and not twice.
     */
    private fun sayStill(alarms: Bitmap, w: Int) {
        val words = brightest(alarms, w / 2 + w / 20, w)
        val ink = ClockThemes.dim(ClockThemes.MIDNIGHT).numeral
        val numerals = 0.2126 * linear(Color.red(ink)) + 0.7152 * linear(Color.green(ink)) + 0.0722 * linear(Color.blue(ink))
        println("MEASURE the brightest of the alarms' words %.4f, the dial's numerals %.4f".format(words, numerals))
        assertTrue("the alarms at night say nothing: $words against the dial's $numerals", words >= numerals * 0.5)
    }

    /** The brightest pixel from [x0] to [x1]. */
    private fun brightest(map: Bitmap, x0: Int, x1: Int): Double {
        var most = 0.0
        val row = IntArray(map.width)
        for (y in 0 until map.height) {
            map.getPixels(row, 0, map.width, 0, y, map.width, 1)
            for (x in x0 until x1) {
                val p = row[x]
                most = maxOf(most, 0.2126 * linear(Color.red(p)) + 0.7152 * linear(Color.green(p)) + 0.0722 * linear(Color.blue(p)))
            }
        }
        return most
    }

    /** The same in dark mode: the alarms' light words are only taken down, not turned round. */
    @Test
    @Config(qualifiers = "w891dp-h411dp-land-night-xxhdpi")
    fun `in dark mode too`() {
        val month = screen(23, Stage.MONTH_AND_DIAL, "exhibit-night-month-dark")
        val alarms = screen(23, Stage.DIAL_AND_ALARMS, "exhibit-night-alarms-dark")
        val w = month.width
        val monthNight = light(month, 0, w / 2)
        val dialNight = light(month, w / 2, w)
        val alarmsNight = light(alarms, w / 2, w)
        println("MEASURE dark mode on its side at night: the month %.4f beside a dial giving %.4f; the alarms %.4f".format(monthNight, dialNight, alarmsNight))
        assertTrue("the month at night is a lamp: $monthNight", monthNight < 0.01)
        assertTrue("the alarms at night are a lamp: $alarmsNight", alarmsNight < 0.01)
        sayStill(alarms, w)
    }

    /**
     * The night's ink: a page goes black and dark words go light, taken
     * down to the night's share; a colour keeps its hue, the differences
     * between its channels only taken down; and in dark mode nothing is
     * turned round, only taken down.
     */
    @Test
    fun `the night's ink turns the light round and keeps the colour`() {
        val keep = ClockThemes.NIGHT_SHARE.toFloat()
        assertTrue("a white page is not black", NightInk.ink(0xFFFFFFFF.toInt(), turned = true, keep = keep) and 0xFFFFFF <= 0x010101)
        val words = NightInk.ink(0xFF212121.toInt(), turned = true, keep = keep)
        assertTrue("dark words are not light, as the night has them: %08x".format(words), Color.green(words) in 60..70)
        val teal = 0xFF00796B.toInt()
        val inked = NightInk.ink(teal, turned = true, keep = keep)
        // Red against green, green against blue: as they were, times the share.
        val rg = Color.red(inked) - Color.green(inked)
        val gb = Color.green(inked) - Color.blue(inked)
        println("MEASURE the night's ink: white %08x, dark words %08x, teal %08x".format(NightInk.ink(0xFFFFFFFF.toInt(), true, keep), words, inked))
        assertTrue("the teal lost its hue: %08x".format(inked), Math.abs(rg - (0 - 0x79) * keep) <= 1.5 && Math.abs(gb - (0x79 - 0x6B) * keep) <= 1.5)
        assertTrue("dark mode turned round", NightInk.ink(0xFFE0E0E0.toInt(), turned = false, keep = keep) and 0xFF == (0xE0 * keep).toInt())
    }
}
