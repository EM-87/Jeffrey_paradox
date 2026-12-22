package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.MotionEvent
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
import kotlin.math.pow

/**
 * "Cancela el modo horizontal en la card de alarmas; aquí el modo exposición
 * será como en el hemisférico: desde esfera o desde calendario genera una
 * card horizontal de calendario|hora sin swipe ni zoom, pero durante este
 * modo cambiará de reloj en el suelo a reloj en pared" — of the sundial,
 * whose card where the others have their alarms is the hourglass.
 *
 * Through the built activity, on a phone on its side and stood up again:
 * the halves the two have, the dial that is drawn, what a finger does on
 * them, which way the hourglass stands, and the light they give at night.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w891dp-h411dp-land-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SundialOnTheWallTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @After
    fun clean() {
        prefs.edit().clear().commit()
        TimeKeeper.standingAtForTest = null
    }

    /** Half past [hour] on a December day in Madrid's latitude. */
    private fun at(hour: Int): Long = java.util.Calendar.getInstance().apply {
        set(2026, java.util.Calendar.DECEMBER, 13, hour, 30, 0)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun settle(kind: Sundial.Kind? = null, night: Boolean = false) {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.SUNDIAL.key)
            .putBoolean(Prefs.SUNDIAL_LATITUDE_FIXED, true)
            .putInt(Prefs.SUNDIAL_LATITUDE, 40)
            .apply { if (kind != null) putString(Prefs.SUNDIAL_KIND, kind.key) }
            .apply { if (night) putBoolean(Prefs.NIGHT_DIM, true).putInt(Prefs.NIGHT_FROM, 22).putInt(Prefs.NIGHT_TO, 7) }
            .commit()
    }

    private fun idle(ms: Long = 1000) =
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun app(hour: Int = 12, look: (MainActivity) -> Unit) {
        TimeKeeper.standingAtForTest = at(hour)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle()
            c.get().applyBedsideForTest()
            idle()
            look(c.get())
        }
    }

    /** The screen become [w] by [h]: the phone laid down or stood up. */
    private fun turned(app: MainActivity, w: Int, h: Int) {
        val screen = app.findViewById<View>(android.R.id.content)
        fun lay() {
            screen.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            screen.layout(0, 0, w, h)
        }
        lay()
        app.applyBedsideForTest()
        idle()
        lay()
    }

    private fun onItsSide(app: MainActivity) = turned(app, 2673, 1233)

    private fun upright(app: MainActivity) = turned(app, 1233, 2673)

    private fun on(app: MainActivity, card: Card) {
        app.goToForTest(card)
        idle(2000)
        assertEquals("not on the $card to begin with", card, app.showingCardForTest())
    }

    private fun shoot(app: MainActivity, name: String): Bitmap {
        val screen = app.findViewById<View>(android.R.id.content)
        val map = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888)
        screen.draw(Canvas(map))
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT $name ${screen.width}x${screen.height}")
        return map
    }

    /** Whether the system's own bars are showing, as the window has been told. */
    private fun barsShown(app: MainActivity): Boolean =
        app.window.decorView.rootWindowInsets.isVisible(android.view.WindowInsets.Type.statusBars())

    private fun pager(app: MainActivity) = app.findViewById<androidx.viewpager2.widget.ViewPager2>(R.id.pager)

    // ------------------------------------------------------------ fingers

    private fun one(view: View, action: Int, x: Float, y: Float, down: Long) {
        val e = MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, x, y, 0)
        view.dispatchTouchEvent(e)
        e.recycle()
    }

    private fun two(view: View, action: Int, x0: Float, x1: Float, y: Float, down: Long) {
        val props = arrayOf(
            MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER },
            MotionEvent.PointerProperties().apply { id = 1; toolType = MotionEvent.TOOL_TYPE_FINGER }
        )
        val coords = arrayOf(
            MotionEvent.PointerCoords().apply { x = x0; this.y = y; pressure = 1f; size = 1f },
            MotionEvent.PointerCoords().apply { x = x1; this.y = y; pressure = 1f; size = 1f }
        )
        val e = MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, 2, props, coords, 0, 0, 1f, 1f, 0, 0, 0, 0)
        view.dispatchTouchEvent(e)
        e.recycle()
    }

    /** Two fingers put down [from] apart across the middle of [view] and moved to [to] apart. */
    private fun pinch(view: View, from: Float, to: Float) {
        val down = android.os.SystemClock.uptimeMillis()
        val cx = view.width / 2f
        val cy = view.height / 2f
        one(view, MotionEvent.ACTION_DOWN, cx - from / 2, cy, down)
        ShadowSystemClock.advanceBy(Duration.ofMillis(16))
        two(view, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), cx - from / 2, cx + from / 2, cy, down)
        for (step in 1..12) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(16))
            val span = from + (to - from) * step / 12f
            two(view, MotionEvent.ACTION_MOVE, cx - span / 2, cx + span / 2, cy, down)
        }
        ShadowSystemClock.advanceBy(Duration.ofMillis(16))
        two(view, MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), cx - to / 2, cx + to / 2, cy, down)
        ShadowSystemClock.advanceBy(Duration.ofMillis(16))
        one(view, MotionEvent.ACTION_UP, cx - to / 2, cy, down)
        idle()
    }

    /** One finger across [view] at [y], from [from] to [to] of its width. */
    private fun swipe(view: View, y: Float, from: Float, to: Float) {
        val down = android.os.SystemClock.uptimeMillis()
        one(view, MotionEvent.ACTION_DOWN, view.width * from, y, down)
        for (step in 1..8) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(20))
            one(view, MotionEvent.ACTION_MOVE, view.width * (from + (to - from) * step / 8f), y, down)
        }
        one(view, MotionEvent.ACTION_UP, view.width * to, y, down)
        idle()
    }

    private fun tap(view: View, x: Float, y: Float) {
        val down = android.os.SystemClock.uptimeMillis()
        one(view, MotionEvent.ACTION_DOWN, x, y, down)
        ShadowSystemClock.advanceBy(Duration.ofMillis(60))
        one(view, MotionEvent.ACTION_UP, x, y, down)
        idle()
    }

    // -------------------------------------------------------------- tests

    @Test
    fun `it is the sundial's clock on its side and nothing else, the month turns to it, and the hourglass stands`() {
        for (face in Face.entries) for (card in Card.entries + null) {
            for (landscape in listOf(true, false)) {
                assertEquals(
                    "$face, $card, on its side $landscape",
                    face == Face.SUNDIAL && card == Card.CLOCK && landscape,
                    Wall.wanted(face, card, landscape)
                )
            }
            assertEquals(
                "$face, $card upright",
                (face == Face.HEMISPHERE && card == Card.ALARM) || (face == Face.SUNDIAL && card == Card.HOURGLASS),
                OnItsSide.upright(face, card)
            )
        }
        for (face in Face.entries) assertEquals("$face's month on its side", Card.CLOCK, OnItsSide.card(face, Card.CALENDAR))
        assertEquals(Card.CLOCK, OnItsSide.card(Face.SUNDIAL, Card.CLOCK))
        assertEquals(Card.HOURGLASS, OnItsSide.card(Face.SUNDIAL, Card.HOURGLASS))
        for (kind in Sundial.Kind.entries) {
            assertEquals("$kind on the wall", Sundial.Kind.VERTICAL, Wall.kind(kind, standing = true))
            assertEquals("$kind off it", kind, Wall.kind(kind, standing = false))
        }
    }

    /**
     * On its side: the month on the left half as the cards lie, the dial on
     * the right, and the dial the wall's; nothing on either to swipe across
     * to, the card's buttons and the system's bars gone.
     */
    @Test
    fun `on its side the month has the left half and the dial on the wall the right`() {
        settle()
        app { app ->
            assertTrue("the sundial is on its side and nothing happened", app.wallForTest())
            val dial = app.sundialForTest()!!
            val month = app.exhibitCalendarForTest()!!
            val screen = app.findViewById<View>(android.R.id.content)
            assertEquals(Sundial.Kind.VERTICAL, dial.kind)
            assertEquals(View.VISIBLE, month.visibility)
            // The left half the width halved and rounded down, the right
            // half the rest — see [HalvesLayout].
            assertEquals("where the month's half begins", 0, month.left)
            assertEquals("the month's half", screen.width / 2, month.width)
            assertEquals("the dial's half", screen.width - screen.width / 2, dial.width)
            assertEquals("where the dial's half ends", screen.width, dial.right)
            // The month as the sundial's own card has it: Rome's numerals,
            // and so its Latin.
            assertEquals(ClockView.NumeralStyle.ROMAN, month.numeralStyle)
            assertFalse("the pager still swipes", pager(app).isUserInputEnabled)
            assertEquals(View.GONE, app.findViewById<View>(R.id.settings_button).visibility)
            assertEquals(View.GONE, app.findViewById<View>(R.id.home_button_row).visibility)
            assertFalse("the system's bars are across the top of the two", barsShown(app))
            // Something of each drawn in its half.
            val map = shoot(app, "sundial-wall")
            fun inked(from: Int, until: Int): Int {
                var n = 0
                val ground = map.getPixel(from + 4, 4)
                for (y in 0 until map.height step 3) for (x in from until until step 3) if (map.getPixel(x, y) != ground) n++
                return n
            }
            val left = inked(0, map.width / 2)
            val right = inked(map.width / 2, map.width)
            println("MEASURE on the wall: $left pixels of the month's half drawn on, $right of the dial's")
            assertTrue("nothing in the month's half", left > 2000)
            assertTrue("nothing in the dial's half", right > 2000)
        }
    }

    /**
     * Stood up, the dial chosen — the equatorial one here — on its own across
     * the card again, the month gone, the buttons and the bars back and the
     * swipe the pager's; and on the wall it stays the wall's when the
     * preferences are put on it again, as they are on coming back from the
     * settings.
     */
    @Test
    fun `stood up, the dial chosen is back on its own`() {
        settle(Sundial.Kind.EQUATORIAL)
        app { app ->
            assertTrue(app.wallForTest())
            app.applyPreferencesForTest()
            idle()
            assertEquals("the dial on the wall after the preferences", Sundial.Kind.VERTICAL, app.sundialForTest()!!.kind)
            upright(app)
            val dial = app.sundialForTest()!!
            assertFalse("stood up and still on the wall", app.wallForTest())
            assertEquals("the dial chosen", Sundial.Kind.EQUATORIAL, dial.kind)
            assertEquals(View.GONE, app.exhibitCalendarForTest()!!.visibility)
            assertEquals("the dial across the card", 1233, dial.width)
            assertEquals(View.VISIBLE, app.findViewById<View>(R.id.settings_button).visibility)
            assertEquals(View.VISIBLE, app.findViewById<View>(R.id.home_button_row).visibility)
            assertTrue("the system's bars are not back", barsShown(app))
            assertTrue("the pager does not swipe", pager(app).isUserInputEnabled)
        }
    }

    /** The month turned on its side is the month beside the wall; stood up, the month again. */
    @Test
    fun `the month turned on its side is the month beside the wall, and stood up the month again`() {
        settle()
        app { app ->
            upright(app)
            on(app, Card.CALENDAR)
            onItsSide(app)
            assertEquals("not the clock's card", Card.CLOCK, app.showingCardForTest())
            assertTrue("not on the wall", app.wallForTest())
            upright(app)
            assertEquals("stood up, not the month", Card.CALENDAR, app.showingCardForTest())
            assertFalse(app.wallForTest())
        }
    }

    /**
     * The hourglass stands upright whichever way the phone is held, asked
     * for as the card comes, by its button or by a swipe, and given back as
     * it goes; the clock and the month are the phone's to turn.
     */
    @Test
    fun `the hourglass stands upright`() {
        val upright = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        val free = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        settle()
        app { app ->
            upright(app)
            assertEquals("the clock held upright", free, app.requestedOrientation)
            on(app, Card.HOURGLASS)
            assertEquals("the hourglass not held upright", upright, app.requestedOrientation)
            pager(app).setCurrentItem(Cards.positionOf(Card.CLOCK.page, Face.SUNDIAL), false)
            idle()
            assertEquals("swiped to the clock, still held upright", free, app.requestedOrientation)
            pager(app).setCurrentItem(Cards.positionOf(Card.CALENDAR.page, Face.SUNDIAL), false)
            idle()
            assertEquals("the month held upright", free, app.requestedOrientation)
            pager(app).setCurrentItem(Cards.positionOf(Card.HOURGLASS.page, Face.SUNDIAL), false)
            idle()
            assertEquals("swiped to the hourglass, not held upright", upright, app.requestedOrientation)
        }
    }

    /**
     * "Sin swipe ni zoom": a pinch on the month leaves it the month, and a
     * swipe across its name or its days of the week leaves it this month
     * and its week as it was; a finger across the dial goes nowhere; and a
     * tap anywhere brings no buttons back.
     */
    @Test
    fun `nothing to swipe and nothing to pinch on the wall`() {
        settle()
        app { app ->
            val month = app.exhibitCalendarForTest()!!
            val thisMonth = month.shownMonthForTest()
            val monday = month.weekStartsMonday
            // Wider than the least span a pinch is read at, 27 mm.
            pinch(month, 1000f, 300f)
            assertFalse("a pinch took the month out to the year", month.yearViewForTest())
            swipe(month, month.height * 0.05f, 0.8f, 0.2f)
            assertEquals("a swipe across its name turned the month", thisMonth, month.shownMonthForTest())
            swipe(month, month.height * 0.14f, 0.8f, 0.2f)
            assertEquals("a swipe across its days turned its week", monday, month.weekStartsMonday)
            val dial = app.sundialForTest()!!
            swipe(dial, dial.height / 2f, 0.8f, 0.1f)
            assertEquals("a swipe across the dial left it", Card.CLOCK, app.showingCardForTest())
            assertTrue(app.wallForTest())
            tap(dial, dial.width / 2f, dial.height / 2f)
            tap(month, month.width / 2f, month.height / 2f)
            assertEquals("a tap brought the gear back", View.GONE, app.findViewById<View>(R.id.settings_button).visibility)
            assertEquals("a tap brought the buttons back", View.GONE, app.findViewById<View>(R.id.home_button_row).visibility)
            // Its arrow still turns it, as on the dial's stage; and put up
            // again it is this month, whatever was left on it.
            tap(month, month.width * 0.9f, month.height * 0.05f)
            assertEquals("its arrow did not turn it", thisMonth + 1, month.shownMonthForTest())
            upright(app)
            onItsSide(app)
            assertTrue(app.wallForTest())
            assertEquals("put up again, not this month", thisMonth, month.shownMonthForTest())
        }
    }

    private fun linear(code: Int): Double {
        val v = code / 255.0
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    /** The light the pixels from [x0] to [x1] across the whole height give, on average, as a share of the screen's white. */
    private fun light(map: Bitmap, x0: Int, x1: Int): Double {
        var sum = 0.0
        var n = 0
        for (y in 0 until map.height step 2) for (x in x0 until x1 step 2) {
            val p = map.getPixel(x, y)
            sum += 0.2126 * linear(Color.red(p)) + 0.7152 * linear(Color.green(p)) + 0.0722 * linear(Color.blue(p))
            n++
        }
        return sum / n
    }

    /**
     * At night the wall is dressed for the dark as the dial's stage is: the
     * month beside the sundial gives no more light than the dial, and very
     * little; by day it is the day's.
     */
    @Test
    fun `at night the month beside the wall is as dark as the dial`() {
        settle(night = true)
        var night = 0.0
        var dial = 0.0
        var day = 0.0
        app(hour = 23) { app ->
            assertTrue(app.wallForTest())
            val map = shoot(app, "sundial-wall-night")
            night = light(map, 0, map.width / 2)
            dial = light(map, map.width / 2, map.width)
        }
        app(hour = 12) { app ->
            val map = shoot(app, "sundial-wall-day")
            day = light(map, 0, map.width / 2)
        }
        println("MEASURE beside the wall, the light as a share of the screen's white: the month %.4f by day, %.4f at night beside a dial giving %.4f".format(day, night, dial))
        assertTrue("the month by day is not the day's: $day", day > 0.05)
        assertTrue("the month at night gives more light than the dial beside it: $night against $dial", night <= dial * 1.1 + 0.001)
        assertTrue("the month at night is a lamp: $night", night < 0.01)
    }
}
