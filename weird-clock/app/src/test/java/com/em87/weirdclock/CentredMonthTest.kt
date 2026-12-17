package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration
import java.util.Calendar

/**
 * The month on a phone on its side, in the middle of its card.
 *
 * "En el modo analógico es necesario centrar el calendario, está alzado …
 * y también centra el calendario que está alzado" (on the digits). The
 * month was drawn from the top of its card with six rows of days kept
 * whether it had them or not, and its card ended well short of the
 * bottom of the screen: a month of five rows had a row and more of empty
 * card under it. On a phone on its side — beside the dial, and beside
 * the alarms — the card is as far from the bottom as from the top, and
 * what is on it as far from the card's top as from its bottom, for a
 * month of four rows, of five and of six, with the moons under the days
 * and without them. Measured in pixels: the first row of the card with
 * anything on it, and the last.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w891dp-h411dp-land-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CentredMonthTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    @After
    fun clean() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
        AlarmStore.forget()
    }

    /**
     * The next month from now to come, with the week starting on a Monday
     * or not, that takes [rows] rows of days: none of its days gone and
     * none of them today, so nothing on it is marked but the days.
     */
    private fun ahead(rows: Int, monday: Boolean): Pair<Int, Int> {
        val c = Calendar.getInstance()
        c.set(Calendar.DAY_OF_MONTH, 1)
        repeat(600) {
            c.add(Calendar.MONTH, 1)
            val first = if (monday) Calendar.MONDAY else Calendar.SUNDAY
            val lead = ((c.get(Calendar.DAY_OF_WEEK) - first) + 7) % 7
            if ((lead + c.getActualMaximum(Calendar.DAY_OF_MONTH) + 6) / 7 == rows) {
                return c.get(Calendar.YEAR) to c.get(Calendar.MONTH) + 1
            }
        }
        error("no month of $rows rows in fifty years")
    }

    /** [month] drawn [w] by [h], once it has stopped moving. */
    private fun drawn(month: CalendarPageView, w: Int, h: Int): Bitmap {
        month.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        month.layout(0, 0, w, h)
        val map = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        month.draw(Canvas(map))
        ShadowSystemClock.advanceBy(Duration.ofMillis(400))
        map.eraseColor(Color.TRANSPARENT)
        month.draw(Canvas(map))
        return map
    }

    /**
     * Where the card is, up and down, and where what is on it begins and
     * ends: the card read down a column between its left edge and the
     * first column of days, and what is on it as anything across the
     * card that is not the card's own colour.
     */
    private fun margins(map: Bitmap, face: Int): Pair<Int, Int> {
        val x = (map.width * 0.035f).toInt()
        fun card(y: Int) = map.getPixel(x, y) == face
        val top = (0 until map.height).first { card(it) }
        val bottom = (map.height - 1 downTo 0).first { card(it) }
        fun ink(y: Int): Boolean {
            for (px in (map.width * 0.06f).toInt() until (map.width * 0.94f).toInt()) {
                val p = map.getPixel(px, y)
                val d = Math.abs(Color.red(p) - Color.red(face)) + Math.abs(Color.green(p) - Color.green(face)) +
                    Math.abs(Color.blue(p) - Color.blue(face))
                if (d > 60) return true
            }
            return false
        }
        val first = (top..bottom).first { ink(it) }
        val last = (bottom downTo top).first { ink(it) }
        return (first - top) to (bottom - last)
    }

    @Test
    fun `on its side the month stands in the middle of its card, whatever rows it has`() {
        val w = 1336
        val h = 1233
        for (sky in listOf(false, true)) {
            for (rows in 4..6) {
                // A month of four rows is a February that begins where the
                // week does: on a Monday, with the week begun on one.
                val monday = rows == 4
                val (year, month1) = ahead(rows, monday)
                val month = CalendarPageView(context).apply {
                    showsSky = sky
                    weekStartsMonday = monday
                    centred = true
                    showMonth(year, month1)
                }
                val map = drawn(month, w, h)
                val dir = File("build/screenshots").apply { mkdirs() }
                File(dir, "month-centred-$rows-${if (sky) "sky" else "plain"}.png").outputStream().use {
                    map.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                val (over, under) = margins(map, month.theme.face)
                println("MEASURE $rows rows, ${if (sky) "with" else "without"} the moons ($year-$month1): $over px over what is on the card, $under px under it")
                assertEquals("$rows rows, sky $sky: over $over and under $under", over.toFloat(), under.toFloat(), h * 0.004f)
                // The card as far from the bottom as from the top.
                val x = (w * 0.035f).toInt()
                val top = (0 until h).first { map.getPixel(x, it) == month.theme.face }
                val bottom = (h - 1 downTo 0).first { map.getPixel(x, it) == month.theme.face }
                assertEquals("the card's ends, $top from the top and ${h - 1 - bottom} from the bottom", top.toFloat(), (h - 1 - bottom).toFloat(), 2f)
            }
        }
    }

    /** And a day touched where it is drawn is that day, a row lower than it was. */
    @Test
    fun `a day is touched where it is drawn`() {
        val w = 1336
        val h = 1233
        val (year, month1) = ahead(5, monday = false)
        val month = CalendarPageView(context).apply {
            showsSky = false
            weekStartsMonday = false
            centred = true
            showMonth(year, month1)
        }
        drawn(month, w, h)
        var touched = 0
        month.onDayTap = { touched = it }
        // The day in the middle of the last row of the five.
        val c = Calendar.getInstance().apply { set(year, month1 - 1, 1) }
        val lead = ((c.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY) + 7) % 7
        val days = c.getActualMaximum(Calendar.DAY_OF_MONTH)
        val last = days - ((lead + days - 1) % 7)
        val col = (lead + last - 1) % 7
        val probe = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        month.draw(Canvas(probe))
        // Where its numeral is drawn: the lowest ink in its column, on the card.
        val x0 = (w * (0.06f + 0.88f * (col + 0.2f) / 7f)).toInt()
        val x1 = (w * (0.06f + 0.88f * (col + 0.8f) / 7f)).toInt()
        val cardBottom = (h - 1 downTo 0).first { probe.getPixel((w * 0.035f).toInt(), it) == month.theme.face }
        val y = (cardBottom downTo 0).first { y ->
            (x0 until x1).any { x ->
                val p = probe.getPixel(x, y)
                val f = month.theme.face
                Math.abs(Color.red(p) - Color.red(f)) + Math.abs(Color.green(p) - Color.green(f)) + Math.abs(Color.blue(p) - Color.blue(f)) > 60
            }
        }
        val at = (x0 + x1) / 2f
        val down = android.os.SystemClock.uptimeMillis()
        for (action in listOf(android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP)) {
            val e = android.view.MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, at, y - 4f, 0)
            month.dispatchTouchEvent(e)
            e.recycle()
        }
        println("MEASURE the last row's numeral ends at $y; touched there: $touched, the day drawn there $last")
        assertEquals("touched where the last row is drawn", last, touched)
    }

    /** The top of the ink in the columns of the arrow on the right of the title, on the card. */
    private fun arrowTop(month: CalendarPageView, map: Bitmap): Int {
        val f = month.theme.face
        return (0 until map.height).first { y ->
            ((map.width * 0.82f).toInt() until (map.width * 0.90f).toInt()).any { x ->
                val p = map.getPixel(x, y)
                Color.alpha(p) > 0 && Math.abs(Color.red(p) - Color.red(f)) + Math.abs(Color.green(p) - Color.green(f)) +
                    Math.abs(Color.blue(p) - Color.blue(f)) > 60
            }
        }
    }

    /**
     * The arrows over it are touched where they are drawn too: the one on
     * the right, a month on. And a month of another number of rows goes
     * to its own middle as it slides in, not in one jump: drawn as it
     * begins to come, half way, and once it has come.
     */
    @Test
    fun `the arrows are touched where they are drawn, and the next month slides to its own middle`() {
        val w = 1336
        val h = 1233
        val (year, month1) = ahead(5, monday = false)
        val month = CalendarPageView(context).apply {
            showsSky = false
            weekStartsMonday = false
            centred = true
            showMonth(year, month1)
        }
        var map = drawn(month, w, h)
        val five = arrowTop(month, map)
        val at = w * 0.86f
        val y = five + 8f
        val down = android.os.SystemClock.uptimeMillis()
        for (action in listOf(android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP)) {
            val e = android.view.MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, at, y, 0)
            month.dispatchTouchEvent(e)
            e.recycle()
        }
        val next = Calendar.getInstance().apply { set(year, month1 - 1, 1); add(Calendar.MONTH, 1) }
        assertEquals("the arrow drawn at $y did not turn the month", next.get(Calendar.MONTH) + 1, month.shownMonth1)
        // Back, and on to the next month with six rows, wherever it is.
        month.showMonth(year, month1)
        drawn(month, w, h)
        val (y6, m6) = ahead(6, monday = false)
        val six = drawn(CalendarPageView(context).apply {
            showsSky = false
            weekStartsMonday = false
            centred = true
            showMonth(y6, m6)
        }, w, h).let { arrowTop(month, it) }
        month.showMonth(y6, m6)
        map = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        month.draw(Canvas(map))
        val begun = arrowTop(month, map)
        ShadowSystemClock.advanceBy(Duration.ofMillis(100))
        map.eraseColor(Color.TRANSPARENT)
        month.draw(Canvas(map))
        val between = arrowTop(month, map)
        ShadowSystemClock.advanceBy(Duration.ofMillis(300))
        map.eraseColor(Color.TRANSPARENT)
        month.draw(Canvas(map))
        val come = arrowTop(month, map)
        println("MEASURE the title's arrow: $five for five rows, $six for six; going from one to the other $begun, $between, $come")
        assertTrue("five rows and six stand at the same height", five != six)
        assertEquals("it jumped as it began", five.toFloat(), begun.toFloat(), 2f)
        assertTrue("not half way at a third of the time: $between", between in minOf(five, six) + 3..maxOf(five, six) - 3)
        assertEquals("it did not get there", six.toFloat(), come.toFloat(), 1f)
    }

    /** Two fingers on [view], [from] pixels apart across its middle, brought to [to] apart. */
    private fun pinch(view: View, from: Float, to: Float) {
        val cx = view.width / 2f
        val cy = view.height / 2f
        val down = android.os.SystemClock.uptimeMillis()
        val props = Array(2) { i -> android.view.MotionEvent.PointerProperties().apply { id = i; toolType = android.view.MotionEvent.TOOL_TYPE_FINGER } }
        fun send(action: Int, span: Float, count: Int) {
            val coords = Array(count) { i ->
                android.view.MotionEvent.PointerCoords().apply { x = cx + (if (i == 0) -span else span) / 2f; y = cy; pressure = 1f; size = 1f }
            }
            val e = android.view.MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, count, props.copyOf(count).requireNoNulls(), coords, 0, 0, 1f, 1f, 0, 0, 0, 0)
            view.dispatchTouchEvent(e)
            e.recycle()
            ShadowSystemClock.advanceBy(Duration.ofMillis(16))
        }
        send(android.view.MotionEvent.ACTION_DOWN, from, 1)
        send(android.view.MotionEvent.ACTION_POINTER_DOWN or (1 shl android.view.MotionEvent.ACTION_POINTER_INDEX_SHIFT), from, 2)
        for (i in 1..8) send(android.view.MotionEvent.ACTION_MOVE, from + (to - from) * i / 8f, 2)
        send(android.view.MotionEvent.ACTION_POINTER_UP or (1 shl android.view.MotionEvent.ACTION_POINTER_INDEX_SHIFT), to, 2)
        send(android.view.MotionEvent.ACTION_UP, to, 1)
    }

    /**
     * Pinched out to the year, its card ends where the month's did: the
     * foot of the card does not move. (The month's card is drawn under the
     * year's, in the same colour, so it is the month's foot either way.)
     */
    @Test
    fun `the year's card ends where the centred month's does`() {
        val w = 1336
        val h = 1233
        val month = CalendarPageView(context).apply { centred = true }
        val x = (w * 0.035f).toInt()
        fun foot(map: Bitmap) = (h - 1 downTo 0).first { map.getPixel(x, it) == month.theme.face }
        val monthMap = drawn(month, w, h)
        val monthFoot = foot(monthMap)
        // Wide, as a pinch must be: under some 27 mm apart the system's
        // own reading of a pinch stops following it.
        pinch(month, 1300f, 600f)
        val yearMap = drawn(month, w, h)
        val yearFoot = foot(yearMap)
        assertTrue("the pinch did not open the year", !yearMap.sameAs(monthMap))
        println("MEASURE the card's foot: $monthFoot for the month, $yearFoot for the year")
        assertEquals("the year's card ends elsewhere", monthFoot.toFloat(), yearFoot.toFloat(), 1f)
    }

    /** Beside the dial and beside the digits' alarms, centred; on the calendar's own card, as it was. */
    @Test
    fun `the months on a phone on its side are centred, and only they`() {
        for (face in listOf(Face.ANALOG, Face.DIGITAL)) {
            PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
                .putBoolean(Prefs.OVERLAY_ASKED, true)
                .putBoolean(Prefs.FACE_ASKED, true)
                .putString(Prefs.FACE, face.key)
                .commit()
            Robolectric.buildActivity(MainActivity::class.java).use { c ->
                c.setup()
                shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
                val app = c.get()
                app.exhibitCalendarForTest()?.let { assertTrue("$face: the month beside the dial", it.centred) }
                if (face == Face.DIGITAL) assertTrue("$face: the month beside the alarms", app.alarmsMonthForTest()!!.centred)
                assertFalse("$face: the calendar's own card", app.findViewById<CalendarPageView>(R.id.calendar_view).centred)
            }
        }
    }
}
