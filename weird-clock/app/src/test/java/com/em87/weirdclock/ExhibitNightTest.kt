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
     * And the digits' card, the month beside the alarms, a swipe away from
     * them: "no hace falta fadear tanto la card calendario|alarmas, al menos
     * no más que el reloj". The month is on the alarms' own card there, and
     * what the night does to the alarms was done to it as well, over what it
     * had done to it already: a ninth of its light where the digits have a
     * third, and in light mode turned round a second time, back into a page
     * of grey with dark words on it.
     */
    private fun digitsCard(name: String) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.DIGITAL.key)
            .putBoolean(Prefs.NIGHT_DIM, true)
            .putInt(Prefs.NIGHT_FROM, 22)
            .putInt(Prefs.NIGHT_TO, 7)
            .commit()
        TimeKeeper.standingAtForTest = at(23)
        AlarmStore.forget()
        AlarmStore.all(context).apply {
            clear()
            add(Alarm(id = 1, hour = 7, minute = 15, enabled = true, sound = Prefs.ALARM_SOUND_BELLS))
        }
        AlarmStore.save(context)
        fun wait(ms: Long) = Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            wait(1_000)
            app.applyExhibitForTest()
            wait(1_000)
            val root = app.window.decorView
            fun shot(what: String): Bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { map ->
                root.draw(Canvas(map))
                val dir = File("build/screenshots").apply { mkdirs() }
                File(dir, "$name-$what.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            val clock = shot("digits")
            swipeOn(app)
            assertTrue("not on the card: ${app.stageForTest()}", app.stageForTest() == Stage.MONTH_AND_ALARMS.toFloat())
            val card = shot("card")
            val w = card.width
            val digits = brightest(clock, 0, w)
            val month = brightest(card, w / 20, w * 9 / 20)
            val alarms = brightest(card, w * 11 / 20, w)
            println("MEASURE $name: the digits' ink %.4f of white; the month's %.4f, the alarms' %.4f; the month's half gives %.4f, the alarms' %.4f, the digits %.4f".format(
                digits, month, alarms, light(card, 0, w / 2), light(card, w / 2, w), light(clock, 0, w)))
            assertTrue("the month is written fainter than the digits: $month against $digits", month >= digits)
            assertTrue("the alarms are written fainter than the digits: $alarms against $digits", alarms >= digits)
            assertTrue("the month at night is a lamp: ${light(card, 0, w / 2)}", light(card, 0, w / 2) < light(clock, 0, w))
            assertTrue("the alarms at night are a lamp: ${light(card, w / 2, w)}", light(card, w / 2, w) < light(clock, 0, w))
        }
    }

    @Test
    fun `the digits' card at night is written no fainter than the digits`() = digitsCard("exhibit-night-of-digits")

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-night-xxhdpi")
    fun `nor is it in dark mode`() = digitsCard("exhibit-night-of-digits-dark")

    /**
     * The stage of [face] at half past [hour], at [stand] — the alarms'
     * unless another is asked for — and with [then] the hour come to that
     * with the app open; with an alarm, unless there are not to be [some].
     * Its picture, saved as [name].
     */
    private fun alarmsOnStage(
        face: Face, hour: Int, then: Int? = null, stand: Int = Stage.DIAL_AND_ALARMS, some: Boolean = true, name: String
    ): Bitmap {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, face.key)
            .putBoolean(Prefs.NIGHT_DIM, true)
            .putInt(Prefs.NIGHT_FROM, 22)
            .putInt(Prefs.NIGHT_TO, 7)
            .putInt(Prefs.EXHIBIT_STAND, stand)
            .commit()
        TimeKeeper.standingAtForTest = at(hour)
        AlarmStore.forget()
        AlarmStore.all(context).apply {
            clear()
            if (some) add(Alarm(id = 1, hour = 7, minute = 15, enabled = true, sound = Prefs.ALARM_SOUND_BELLS))
        }
        AlarmStore.save(context)
        fun later(ms: Long) = Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            later(1_000)
            app.applyExhibitForTest()
            later(1_000)
            if (face == Face.DIGITAL) swipeOn(app)
            if (then != null) {
                TimeKeeper.standingAtForTest = at(then)
                later(3_000)
            }
            val root = app.window.decorView
            return Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { map ->
                root.draw(Canvas(map))
                val dir = File("build/screenshots").apply { mkdirs() }
                File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    /** The stage swiped on a stand, to the left, and come to rest. */
    private fun swipeOn(app: MainActivity) {
        val stage = app.findViewById<android.view.View>(R.id.clock_container)
        val down = android.os.SystemClock.uptimeMillis()
        fun send(action: Int, x: Float) {
            val e = android.view.MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, stage.width * x, stage.height / 2f, 0)
            stage.dispatchTouchEvent(e)
            e.recycle()
        }
        send(android.view.MotionEvent.ACTION_DOWN, 0.8f)
        for (i in 1..8) {
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(25))
            send(android.view.MotionEvent.ACTION_MOVE, 0.8f - 0.075f * i)
        }
        send(android.view.MotionEvent.ACTION_UP, 0.2f)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(3_000))
    }

    /** With no alarm there is a word for it, dark on the page by day and light on the dark at night, as light as an alarm's. */
    @Test
    fun `the word for no alarms can be read at night`() {
        for (face in listOf(Face.ANALOG, Face.DIGITAL)) {
            val none = alarmsOnStage(face, 23, some = false, name = "exhibit-night-none-${face.key}")
            val w = none.width
            val word = brightest(none, w * 11 / 20, w)
            println("MEASURE ${face.key} at night with no alarms: the word for it %.4f of white, its half %.4f".format(word, light(none, w / 2, w)))
            assertTrue("${face.key}: the word cannot be read: $word", word > 0.02)
            assertTrue("${face.key}: the word is as light as by day: $word", word < 0.08)
        }
    }

    /**
     * The day come with the app open, the stage is what it would be opened
     * by day, and the night come, what it would be opened at night. It was
     * dressed for the one or the other as it was put up and no later: a
     * clock left on its side by a bed all night stood at seven beside a
     * black card of alarms on a page of daylight. The same to a few pixels
     * in a thousand: the month's little moons are as they were at the hour
     * of the day it was put up at.
     */
    @Test
    fun `the day or the night come, the stage is as it is opened in it`() {
        val left = ArrayList<String>()
        for ((what, face, stand) in listOf(
            Triple("the month beside the dial", Face.ANALOG, Stage.MONTH_AND_DIAL),
            Triple("the alarms beside the dial", Face.ANALOG, Stage.DIAL_AND_ALARMS),
            Triple("the digits' card", Face.DIGITAL, Stage.MONTH_AND_ALARMS)
        )) for ((from, to) in listOf(23 to 12, 12 to 23)) {
            val name = "exhibit-${face.key}-$stand"
            val opened = alarmsOnStage(face, to, stand = stand, name = "$name-at-$to")
            val come = alarmsOnStage(face, from, then = to, stand = stand, name = "$name-come-$to")
            var apart = 0
            var x0 = opened.width
            var x1 = -1
            val a = IntArray(opened.width)
            val b = IntArray(opened.width)
            for (y in 0 until opened.height) {
                opened.getPixels(a, 0, opened.width, 0, y, opened.width, 1)
                come.getPixels(b, 0, opened.width, 0, y, opened.width, 1)
                for (x in a.indices) if (a[x] != b[x]) {
                    apart++
                    x0 = minOf(x0, x)
                    x1 = maxOf(x1, x)
                }
            }
            val said = "$what, ${if (to == 12) "the day" else "the night"} come: $apart pixels apart" + if (apart > 0) ", from $x0 to $x1 of ${opened.width}" else ""
            println("MEASURE $said")
            if (apart > opened.width * opened.height / 500) left += said
        }
        assertTrue(left.joinToString("; "), left.isEmpty())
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
