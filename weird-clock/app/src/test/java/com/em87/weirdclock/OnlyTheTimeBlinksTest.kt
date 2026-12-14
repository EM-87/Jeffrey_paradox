package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Only the times going by blink.
 *
 * Asked for from a phone: the colon of the next alarm should not pulse;
 * the time's should. An alarm is a time that is not now — under the
 * time, or on the big digits while it is being set — and a colon keeping
 * time on it says it is ticking when it is not. Asked for again, later:
 * the other cities' hours may pulse, because they are time going by.
 *
 * Measured on the glass: the face drawn in the lit half of a second and
 * in the dark half, and the pixels that changed between the two looked
 * for in each row. And the same for breathing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OnlyTheTimeBlinksTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    /** Twenty past six, on the second. */
    private fun sixTwenty(): Long =
        java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.AUGUST, 27, 18, 20, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

    private val w = 1080
    private val h = 1200

    private fun face(style: DigitStyle, breathes: Boolean, into: Long, alarm: Boolean): DigitalClockView =
        DigitalClockView(context).apply {
            theme = ClockThemes.MIDNIGHT
            this.style = style
            hour24 = true
            showSeconds = false
            showDate = false
            showWeekday = false
            blinkColon = true
            breathingColon = breathes
            atMs = sixTwenty() + into
            // Seven in the morning: a time with a colon in it, under the
            // time with a colon in it.
            nextAlarmMs = if (alarm) sixTwenty() + 12 * 3_600_000L + 40 * 60_000L else null
            measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, w, h)
        }

    private fun shoot(view: View): IntArray {
        val map = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(map))
        val px = IntArray(w * h)
        map.getPixels(px, 0, w, 0, 0, w, h)
        return px
    }

    /** The rows, top and bottom, where two pictures differ. */
    private fun rowsApart(a: IntArray, b: IntArray): IntRange? {
        var first = -1
        var last = -1
        for (i in a.indices) if (a[i] != b[i]) {
            val y = i / w
            if (first < 0) first = y
            last = y
        }
        return if (first < 0) null else first..last
    }

    /** The rows of pixels the next alarm's row was drawn across. */
    private fun alarmRowOf(view: DigitalClockView): IntRange {
        val (top, bottom) = view.rowDrawnForTest("a") ?: throw AssertionError("no next alarm was drawn")
        return top.toInt()..kotlin.math.ceil(bottom.toDouble()).toInt()
    }

    /**
     * In every one of the six ways the digits are made, since all of them
     * draw their colons the one way: asked again after it was done, and
     * so checked on each, twenty seconds into the minute, when no card or
     * roller is still turning over from the last.
     */
    @Test
    fun `the next alarm's colon holds still while the time's blinks and breathes`() {
        for (style in DigitStyle.entries) for (breathes in listOf(false, true)) {
            val drawn = face(style, breathes, 20_100, alarm = true)
            shoot(drawn)
            val alarmRows = alarmRowOf(drawn)
            // What the second does to the picture: lit, and out. A
            // blink is on for a whole second and out for the next; a
            // breath is full at the top of the second and out at its half.
            val lit = shoot(face(style, breathes, 20_100, alarm = true))
            val out = shoot(face(style, breathes, if (breathes) 20_500 else 21_100, alarm = true))
            val changed = rowsApart(lit, out)
            assertTrue("$style${if (breathes) " breathing" else ""}: the time's colon did not move", changed != null)
            println("MEASURE $style${if (breathes) " breathing" else ""}: the alarm's row from ${alarmRows.first} to ${alarmRows.last} px, the second changes rows ${changed!!.first} to ${changed.last}")
            assertTrue(
                "$style${if (breathes) " breathing" else ""}: the second changed the alarm's row, rows $changed against $alarmRows",
                changed.last < alarmRows.first
            )
        }
    }

    /**
     * An alarm's time being set on the face is not now either — it is the
     * next alarm, on the big digits while the finger rolls them — and its
     * colon holds still, lit, blinking or breathing as the clock's may.
     */
    @Test
    fun `an alarm's time being set holds its colon still and lit`() {
        for (style in listOf(DigitStyle.SEGMENT, DigitStyle.PLAIN)) for (breathes in listOf(false, true)) {
            fun setting(into: Long, blinks: Boolean = true) = face(style, breathes, into, alarm = false).apply {
                blinkColon = blinks
                settingMs = 7 * 3_600_000L + 30 * 60_000L
            }
            val lit = shoot(setting(100))
            val out = shoot(setting(if (breathes) 500 else 1100))
            val steady = shoot(setting(if (breathes) 500 else 1100, blinks = false))
            val changed = rowsApart(lit, out)
            val unlike = rowsApart(out, steady)
            println("MEASURE $style${if (breathes) " breathing" else ""}: an alarm being set changes rows $changed with the second, $unlike from a colon that never blinks")
            assertEquals("$style${if (breathes) " breathing" else ""}: the second moved the colon of an alarm being set", null, changed)
            assertEquals("$style${if (breathes) " breathing" else ""}: the colon of an alarm being set is not lit", null, unlike)
        }
    }

    /** Nor does the little face that stands for an alarm in the list, whatever it is told. */
    @Test
    fun `a still reading of an alarm's time does not tick`() {
        fun frozen(into: Long, blinks: Boolean = true) = face(DigitStyle.SEGMENT, false, into, alarm = false).apply {
            blinkColon = blinks
            frozenMs = 7 * 3_600_000L + 30 * 60_000L
        }
        assertEquals("the second moved the colon of an alarm standing still", null, rowsApart(shoot(frozen(100)), shoot(frozen(1100))))
        assertEquals("its colon is not lit", null, rowsApart(shoot(frozen(1100)), shoot(frozen(1100, blinks = false))))
    }

    /**
     * Another city's hour is time going by, though, the same as ours one
     * zone along, and its colon keeps it: the ladder of cities changes
     * with the second as the time does.
     */
    @Test
    fun `another city's colon keeps time with ours`() {
        for (breathes in listOf(false, true)) {
            fun cities(into: Long) = face(DigitStyle.SEGMENT, breathes, into, alarm = false).apply {
                this.cities = listOf(WorldClocks.City("Asia/Tokyo"))
            }
            val drawn = cities(100)
            shoot(drawn)
            val time = drawn.rowDrawnForTest("t") ?: throw AssertionError("no time was drawn")
            val city = drawn.rowDrawnForTest("wAsia/Tokyo") ?: throw AssertionError("no city was drawn")
            val lit = shoot(cities(100))
            val out = shoot(cities(if (breathes) 500 else 1100))
            var inCity = 0
            for (y in city.first.toInt()..kotlin.math.ceil(city.second.toDouble()).toInt()) {
                for (x in 0 until w) if (lit[y * w + x] != out[y * w + x]) inCity++
            }
            println("MEASURE ${if (breathes) "breathing" else "blinking"}: the time from ${time.first} to ${time.second}, Tokyo from ${city.first} to ${city.second}; $inCity of Tokyo's pixels change with the second")
            assertTrue("${if (breathes) "breathing" else "blinking"}: Tokyo's colon does not keep time", inCity > 20)
        }
    }

    /**
     * And held lit, not held out: in the lit second and in the dark one
     * the alarm's row is what it is on a face whose colon does not blink.
     */
    @Test
    fun `the next alarm's colon is held lit`() {
        for (into in listOf(100L, 1100L)) {
            val drawn = face(DigitStyle.SEGMENT, false, into, alarm = true)
            val blinking = shoot(drawn)
            val alarmRows = alarmRowOf(drawn)
            val steady = shoot(face(DigitStyle.SEGMENT, false, into, alarm = true).apply { blinkColon = false })
            var apart = 0
            for (y in alarmRows) for (x in 0 until w) if (blinking[y * w + x] != steady[y * w + x]) apart++
            assertEquals("pixels of the alarm's row that differ from a colon that never blinks, $into ms into the second", 0, apart)
        }
    }
}
