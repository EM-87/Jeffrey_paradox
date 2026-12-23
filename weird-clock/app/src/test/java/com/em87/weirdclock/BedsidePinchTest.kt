package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration

/**
 * Two fingers on the clock that has the screen to itself.
 *
 * Asked for from a phone: full screen, the digital clock should take a
 * pinch. On its side it comes with a margin, and the numbers do not reach
 * the edge of the glass; whoever wants them to should be able to make
 * them, or to make them smaller — though not much smaller, there being no
 * sense in that.
 *
 * Measured where it was reported, which is on the glass: how far the lit
 * part of the row is from the two edges of the picture.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w891dp-h411dp-land-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BedsidePinchTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    /** A phone on its side. */
    private val w = 2340
    private val h = 1080

    @Before
    fun clean() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
        ShadowSystemClock.advanceBy(Duration.ofSeconds(2))
    }

    @After
    fun cleanAgain() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    private fun bedside(
        style: DigitStyle = DigitStyle.SEGMENT,
        full: Boolean = true,
        dress: DigitalClockView.() -> Unit = {}
    ): DigitalClockView =
        DigitalClockView(context).apply {
            theme = ClockThemes.MIDNIGHT
            this.style = style
            hour24 = true
            showWeekday = false
            ghosts = false
            fullScreen = full
            atMs = java.util.Calendar.getInstance().apply {
                set(2026, java.util.Calendar.AUGUST, 27, 20, 28, 46)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            dress()
            measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, w, h)
        }

    /** The lit part of the picture: its left, top, right and bottom, or null if nothing is lit. */
    private fun ink(view: View, name: String? = null): IntArray? {
        val map = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(map))
        if (name != null) {
            val dir = File("build/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT $name ${view.width}x${view.height}")
        }
        val pixels = IntArray(map.width * map.height)
        map.getPixels(pixels, 0, map.width, 0, 0, map.width, map.height)
        val ground = pixels[map.width * 3 + 3]
        var left = map.width
        var right = -1
        var top = map.height
        var bottom = -1
        for (i in pixels.indices) {
            if (pixels[i] == ground) continue
            val x = i % map.width
            val y = i / map.width
            if (x < left) left = x
            if (x > right) right = x
            if (y < top) top = y
            if (y > bottom) bottom = y
        }
        return if (right < 0) null else intArrayOf(left, top, right, bottom)
    }

    /** What is lit at any of twelve moments five seconds apart, from the clock's own: a minute of it. */
    private fun inkOverAMinute(clock: DigitalClockView): IntArray {
        val from = clock.atMs!!
        val out = intArrayOf(Int.MAX_VALUE, Int.MAX_VALUE, -1, -1)
        for (k in 0 until 12) {
            clock.atMs = from + k * 5_000L
            val at = ink(clock)!!
            out[0] = minOf(out[0], at[0])
            out[1] = minOf(out[1], at[1])
            out[2] = maxOf(out[2], at[2])
            out[3] = maxOf(out[3], at[3])
        }
        clock.atMs = from
        return out
    }

    @Test
    fun `as it comes the numbers stop short of the glass, and pinched out they reach it`() {
        for (style in DigitStyle.entries) {
            for (seconds in listOf(false, true)) {
                val what = "$style${if (seconds) " with its seconds" else ""}"
                val clock = bedside(style) { bedsideSeconds = seconds }
                val before = ink(clock)!!
                val margin = minOf(before[0], w - 1 - before[2])
                // Out as far as it will go, and then some.
                clock.pinchBy(10f)
                val after = ink(clock, "bedside-${style.key}-out".takeIf { !seconds })!!
                // The Lumitime's seconds are a star of slots that turns:
                // what of it is lit at the glass's edge changes from one
                // second to the next, and the row is at the glass when
                // the star's slots reach it as they come round — over a
                // minute, in which the disc turns the eighth of a turn
                // between one long slot and the next.
                val reach = if (style == DigitStyle.LUMITIME && seconds) inkOverAMinute(clock) else after
                val left = reach[0]
                val right = w - 1 - reach[2]
                val above = reach[1]
                val below = h - 1 - reach[3]
                println(
                    "MEASURE $what on its side: %d px from the edge as it comes, %d and %d pinched out (and %d above, %d below); %.2f times its size"
                        .format(margin, left, right, above, below, clock.bedsideZoomDrawnForTest())
                )
                assertTrue("$what was already at the edge of the glass: $margin px", margin > w * 0.015f)
                // It got bigger, and it is at the glass: either the row
                // runs from side to side or the block from top to bottom.
                val grew = clock.bedsideZoomDrawnForTest()
                assertTrue("$what did not grow", grew > 1.02f)
                // The nearer side is at the edge. The other can be a
                // lamp's width short of it, on the panel that has lamps
                // at one end of its row and not the other.
                val sideways = minOf(left, right) <= w * 0.012f && maxOf(left, right) <= w * 0.03f
                val upright = above <= h * 0.02f && below <= h * 0.02f
                assertTrue("$what pinched out is $left and $right px from the sides, $above and $below from the top and bottom", sideways || upright)
                // And all of it is still on the glass. A row that ran off
                // it would be at the edge too — and narrower than it
                // ought to be, having lost what ran off: the lit part is
                // as much wider and taller as the clock is larger.
                val wider = (after[2] - after[0]).toFloat() / (before[2] - before[0])
                val taller = (after[3] - after[1]).toFloat() / (before[3] - before[1])
                assertEquals("$what is $grew times its size and its row this many times as wide", grew, wider, grew * 0.012f)
                assertEquals("$what is $grew times its size and this many times as tall", grew, taller, grew * 0.012f)
                assertEquals("$what is drawn at the most the glass allows", clock.bedsideZoomRoomForTest(), grew, 0.0001f)
            }
        }
    }

    @Test
    fun `pinched in it stops at six tenths of its size, and no smaller`() {
        val clock = bedside()
        val before = ink(clock)!!
        clock.pinchBy(0.01f)
        val after = ink(clock, "bedside-segment-in")!!
        assertEquals(0.6f, clock.bedsideZoomDrawnForTest(), 0.0001f)
        val wide = (after[2] - after[0]).toFloat() / (before[2] - before[0])
        val tall = (after[3] - after[1]).toFloat() / (before[3] - before[1])
        println("MEASURE pinched in as far as it goes: %.3f of its width and %.3f of its height".format(wide, tall))
        assertEquals("its width, against what it was", 0.6f, wide, 0.02f)
        assertEquals("its height, against what it was", 0.6f, tall, 0.02f)
        // And it is still in the middle of the glass.
        assertEquals("the middle of the row", w / 2f, (after[0] + after[2]) / 2f, w * 0.01f)
    }

    @Test
    fun `a pinch starts from the size the clock is, not the size it was asked to be`() {
        val clock = bedside()
        ink(clock)
        clock.pinchBy(50f)
        ink(clock)
        val most = clock.bedsideZoomRoomForTest()
        assertEquals(most, clock.bedsideZoom, 0.0001f)
        // A tenth back in is a tenth smaller at once, and not after the
        // forty-nine times it was not allowed to grow have been undone.
        clock.pinchBy(0.9f)
        ink(clock)
        assertEquals(most * 0.9f, clock.bedsideZoomDrawnForTest(), 0.001f)
    }

    @Test
    fun `it is the clock with the screen to itself that is pinched, and no other`() {
        val card = bedside(full = false)
        val before = ink(card)!!
        card.pinchBy(3f)
        card.bedsideZoom = 2f
        val after = ink(card)!!
        assertEquals("the clock on its card changed size", before.toList(), after.toList())
        assertEquals(1f, card.bedsideZoomDrawnForTest(), 0f)
        // And as it comes, with nothing pinched, it is the picture it was.
        val untouched = ink(bedside())!!
        val one = ink(bedside { bedsideZoom = 1f })!!
        assertEquals(untouched.toList(), one.toList())
    }

    // ------------------------------------------------------------ the fingers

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

    /** Two fingers put down [from] apart and moved to [to] apart, across the middle of [view]. */
    private fun pinch(view: View, from: Float, to: Float) {
        val down = android.os.SystemClock.uptimeMillis()
        val cx = view.width / 2f
        val cy = view.height / 2f
        one(view, MotionEvent.ACTION_DOWN, cx - from / 2, cy, down)
        ShadowSystemClock.advanceBy(Duration.ofMillis(16))
        two(view, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), cx - from / 2, cx + from / 2, cy, down)
        for (step in 1..10) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(16))
            val span = from + (to - from) * step / 10f
            two(view, MotionEvent.ACTION_MOVE, cx - span / 2, cx + span / 2, cy, down)
        }
        ShadowSystemClock.advanceBy(Duration.ofMillis(16))
        two(view, MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), cx - to / 2, cx + to / 2, cy, down)
        ShadowSystemClock.advanceBy(Duration.ofMillis(16))
        one(view, MotionEvent.ACTION_UP, cx - to / 2, cy, down)
    }

    @Test
    fun `two fingers moved apart make it larger, together smaller`() {
        var written = 0f
        // The plain one, which comes with the most margin to be pinched
        // out into: a tenth of its size.
        val clock = bedside(DigitStyle.PLAIN) {
            onBedsideZoomed = { written = it }
        }
        ink(clock)
        val room = clock.bedsideZoomRoomForTest()
        pinch(clock, 800f, 960f)
        ink(clock)
        val larger = clock.bedsideZoomDrawnForTest()
        println("MEASURE two fingers from 800 to 960 px apart: %.3f times its size, of the %.3f the glass allows".format(larger, room))
        assertTrue("fingers moved apart by a fifth made it $larger times its size", larger > 1.05f)
        assertEquals("what was written down when the fingers lifted", clock.bedsideZoom, written, 0f)
        pinch(clock, 1400f, 1050f)
        ink(clock)
        val smaller = clock.bedsideZoomDrawnForTest()
        println("MEASURE and from 1400 to 1050 px: %.3f times its size".format(smaller))
        assertTrue("fingers moved together by a quarter made it $smaller where it was $larger", smaller < larger * 0.85f)
        assertTrue("and smaller than it may be: $smaller", smaller >= 0.6f)
        assertEquals("what was written down that time", smaller, written, 0f)
        // And one made with a single finger moving while the other stays
        // where it came down, lifted inside the time a tap takes, is a
        // pinch all the same.
        val before = clock.bedsideZoomDrawnForTest()
        val began = android.os.SystemClock.uptimeMillis()
        val still = clock.width / 2f - 400f
        val y = clock.height / 2f
        one(clock, MotionEvent.ACTION_DOWN, still, y, began)
        ShadowSystemClock.advanceBy(Duration.ofMillis(16))
        two(clock, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), still, still + 800f, y, began)
        for (step in 1..10) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(16))
            two(clock, MotionEvent.ACTION_MOVE, still, still + 800f + 20f * step, y, began)
        }
        ShadowSystemClock.advanceBy(Duration.ofMillis(16))
        two(clock, MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), still, still + 1000f, y, began)
        ShadowSystemClock.advanceBy(Duration.ofMillis(16))
        one(clock, MotionEvent.ACTION_UP, still, y, began)
        val took = android.os.SystemClock.uptimeMillis() - began
        ink(clock)
        assertTrue("the pinch with one finger still took $took ms, which is inside a tap", took < 400L)
        assertTrue("and was a pinch: ${clock.bedsideZoomDrawnForTest()} from $before", clock.bedsideZoomDrawnForTest() > before * 1.05f)
        pinch(clock, 1400f, 1050f)
        ink(clock)
        assertEquals("what was written down the last time", clock.bedsideZoomDrawnForTest(), written, 0f)
        val smallest = clock.bedsideZoomDrawnForTest()
        // One finger down and up changes the size of nothing.
        val down = android.os.SystemClock.uptimeMillis()
        one(clock, MotionEvent.ACTION_DOWN, 500f, 500f, down)
        ShadowSystemClock.advanceBy(Duration.ofMillis(60))
        one(clock, MotionEvent.ACTION_UP, 500f, 500f, down)
        ink(clock)
        assertEquals("a tap after the pinches", smallest, clock.bedsideZoomDrawnForTest(), 0f)
    }

    // ---------------------------------------------------------------- the app

    @Test
    fun `the app keeps the size it was pinched to, and wears it the next time`() {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.DIGITAL.key)
            .commit()
        var kept = 0f
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
            app.applyBedsideForTest()
            assertTrue("a phone on its side on the digits is not a bedside clock", app.bedsideForTest())
            val digits = app.digitalForTest()!!
            assertTrue(digits.fullScreen)
            assertEquals("its size, never having been pinched", 1f, digits.bedsideZoom, 0f)
            ink(digits)
            // Well apart: two fingers have to move a centimetre or so
            // before the phone calls it a pinch at all.
            pinch(digits, 800f, 1100f)
            ink(digits)
            kept = digits.bedsideZoom
            assertTrue("the pinch did nothing in the app: $kept", kept > 1.02f)
            assertEquals("what the app wrote down", kept, prefs.getFloat(Prefs.BEDSIDE_ZOOM, 0f), 0f)
        }
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            assertEquals("its size the next time", kept, c.get().digitalForTest()!!.bedsideZoom, 0f)
        }
    }

    /**
     * The clock with the screen to itself keeps a finger that does nothing
     * by itself, for the second to be heard; and no other keeps one: the
     * little one on an alarm's card is touched to open the card.
     */
    @Test
    fun `the little one on an alarm's card leaves the tap to the card`() {
        /** Whether what it is on has the finger that came down on it. */
        fun has(full: Boolean): Boolean {
            val card = android.widget.FrameLayout(context)
            card.isClickable = true
            card.addView(bedside(full = full), android.widget.FrameLayout.LayoutParams(w, h))
            card.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            card.layout(0, 0, w, h)
            one(card, MotionEvent.ACTION_DOWN, w / 2f, h / 2f, android.os.SystemClock.uptimeMillis())
            return card.isPressed
        }
        assertTrue("a finger on the time of an alarm is not its card's", has(full = false))
        assertTrue("the clock with the screen to itself let its finger go", !has(full = true))
    }

    /**
     * And two fingers put down on the screen, and not on the clock: a
     * screen hands a touch to whoever keeps the first finger of it, and one
     * nobody keeps is not followed, so that the second is never heard of.
     * The clock kept it for the tap that brought the buttons back, and when
     * that tap went — "un toque no saca nada" — the pinch went with it, "se
     * ha perdido la capacidad de hacerle zoom al reloj digital en
     * exposición", with every test here passing: they put the fingers on
     * the clock itself.
     *
     * One finger across it is the stage's swipe all the same.
     */
    @Test
    fun `two fingers on the screen of the app reach the clock`() {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.DIGITAL.key)
            .commit()
        fun wait(ms: Long) = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            wait(1_000)
            app.applyBedsideForTest()
            wait(1_000)
            val screen = app.window.decorView
            val digits = app.digitalForTest()!!
            ink(screen)
            pinch(screen, 1400f, 900f)
            wait(1_000)
            ink(screen)
            val smaller = digits.bedsideZoomDrawnForTest()
            assertTrue("two fingers moved together on the screen left it $smaller times its size", smaller < 0.85f)
            assertEquals("the stage was swiped by a pinch", Stage.DIGITS.toFloat(), app.stageForTest(), 0f)
            pinch(screen, 800f, 1100f)
            wait(1_000)
            ink(screen)
            val larger = digits.bedsideZoomDrawnForTest()
            assertTrue("and moved apart, $larger where it was $smaller", larger > smaller * 1.1f)
            assertEquals("what the app wrote down", digits.bedsideZoom, prefs.getFloat(Prefs.BEDSIDE_ZOOM, 0f), 0f)
            // One finger, from the middle of the digits to the left.
            val down = android.os.SystemClock.uptimeMillis()
            val y = screen.height / 2f
            one(screen, MotionEvent.ACTION_DOWN, screen.width * 0.7f, y, down)
            for (step in 1..8) {
                ShadowSystemClock.advanceBy(Duration.ofMillis(25))
                one(screen, MotionEvent.ACTION_MOVE, screen.width * (0.7f - 0.06f * step), y, down)
            }
            one(screen, MotionEvent.ACTION_UP, screen.width * 0.22f, y, down)
            wait(3_000)
            assertEquals("one finger across it no longer moves the stage", Stage.MONTH_AND_ALARMS.toFloat(), app.stageForTest(), 0f)
            assertEquals("and changed its size", larger, digits.bedsideZoom, 0f)
        }
    }

    @Test
    fun `no size written down is the size it comes, and a broken one is too`() {
        val clock = bedside()
        clock.bedsideZoom = Float.NaN
        assertEquals(1f, clock.bedsideZoom, 0f)
        clock.bedsideZoom = 0.01f
        assertEquals(0.6f, clock.bedsideZoom, 0f)
        clock.bedsideZoom = 1000f
        ink(clock)
        assertEquals(clock.bedsideZoomRoomForTest(), clock.bedsideZoomDrawnForTest(), 0f)
        assertFalse(clock.bedsideZoomDrawnForTest() > 4f)
    }
}
