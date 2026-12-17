package com.em87.weirdclock

import android.view.MotionEvent
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration

/**
 * Each of the two shows its whole self for a moment and then comes in to
 * the part that is read.
 *
 * "Me gustaría que al entrar en el calendario automáticamente hiciera zoom
 * en sistema solar para entrar en modo calendario en el orrery; también me
 * gustaría un efecto similar en el reloj hemisférico aumentando la tierra
 * para ocultar los números del dial y del sol. De modo que ambos modos…
 * quedasen intuidos al usuario pero que principalmente se mostrase la
 * tierra con zoom para facilitar lectura, y orrery en modo calendario…
 * para que el usuario lo descubra, ya que tenemos un gran problema con las
 * instrucciones." A pinch that nobody is told about is a pinch nobody
 * makes; the entrance makes it once, in front of them, every time.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ZoomedEntranceTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    // Frames at a phone's pace: left alone, the test's frames come back to
    // back and an entrance is over before it can be looked at.
    @Before
    fun theGlobeAtAPhonesPace() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.HEMISPHERE.key)
            .commit()
    }

    @After
    fun clean() {
        prefs.edit().clear().commit()
    }

    // A frame at a time, as a phone draws them: one long idle runs the
    // frames that fell due in it, but not at the pace they would be drawn.
    private fun idle(ms: Long) {
        var left = ms
        while (left > 0) {
            val step = minOf(16L, left)
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(step))
            left -= step
        }
    }

    private fun shoot(app: MainActivity, name: String) {
        val root = app.window.decorView
        val bitmap = android.graphics.Bitmap.createBitmap(root.width, root.height, android.graphics.Bitmap.Config.ARGB_8888)
        root.draw(android.graphics.Canvas(bitmap))
        val out = java.io.File("build/screenshots").apply { mkdirs() }
        java.io.File(out, "$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT $name ${bitmap.width}x${bitmap.height}")
    }

    /**
     * The zoom a frame at a time for [ms], as (milliseconds in, zoom):
     * when it set off, when it got there, and what it did in between.
     */
    private fun trace(ms: Long, zoom: () -> Float): List<Pair<Long, Float>> {
        val out = ArrayList<Pair<Long, Float>>()
        var t = 0L
        while (t < ms) {
            idle(16)
            t += 16
            out += t to zoom()
        }
        return out
    }

    private fun MutableList<Pair<Long, Float>>.addAllFrom(more: List<Pair<Long, Float>>) = addAll(more)

    /**
     * A zoom recorded a frame at a time came in evenly as a ratio: no
     * frame's step in its logarithm more than twice the average of the
     * frames it moved in, and the first and last of them small — it set
     * off and arrived without a jerk. The emphasised curve it used to come
     * in on, counted as a number, took one frame two and a half times the
     * average and the first frames at a jump.
     */
    private fun assertEven(what: String, zooms: List<Float>) {
        val steps = zooms.zipWithNext { a, b -> Math.log((b / a).toDouble()) }.filter { it > 1e-6 }
        assertTrue("$what did not move", steps.size > 10)
        val average = steps.average()
        val most = steps.maxOrNull()!!
        println("MEASURE $what came in over ${steps.size} frames: at most %.2f of the average step, %.2f on the first, %.2f on the last".format(most / average, steps.first() / average, steps.last() / average))
        assertTrue("$what jumped: one frame %.2f of the average".format(most / average), most <= 2.0 * average)
        assertTrue("$what set off at a jump: %.2f of the average".format(steps.first() / average), steps.first() <= 0.25 * average)
        assertTrue("$what arrived with a bump: %.2f of the average".format(steps.last() / average), steps.last() <= 0.25 * average)
    }

    // The pages are built a frame or two after the app opens: the world,
    // as soon as it is on the screen, and how long that took.
    private fun worldOf(app: MainActivity): HemisphereView {
        var waited = 0L
        while (app.hemisphereForTest()?.isAttachedToWindow != true && waited < 2_000L) {
            idle(16)
            waited += 16
        }
        println("MEASURE the world was on the screen $waited ms after the app opened")
        return app.hemisphereForTest()!!
    }

    @Test
    fun `the world comes in over its dial`() {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val world = worldOf(c.get())
            // The dial and the sun first, and for long enough to be seen.
            assertEquals(Hemisphere.ZOOM_MIN, world.zoom, 0f)
            assertEquals(1f, Hemisphere.ringFade(world.zoom), 0f)
            shoot(c.get(), "entrance-world-held")
            val path = trace(HemisphereView.ENTRANCE_HOLD_MS + HemisphereView.ENTRANCE_MS + 600) { world.zoom }
            val off = path.first { it.second > Hemisphere.ZOOM_MIN }.first
            val there = path.first { it.second >= Hemisphere.ZOOM_MAX - 1e-4f }.first
            val middle = path.first { it.first >= (off + there) / 2 }.second
            // How far along as a ratio, which is what the eye reads.
            val share = Math.log((middle / Hemisphere.ZOOM_MIN).toDouble()) / Math.log((Hemisphere.ZOOM_MAX / Hemisphere.ZOOM_MIN).toDouble())
            println("MEASURE the world coming in: held $off ms, in by $there ms, %.0f%% of the way as a ratio at the middle of the journey".format(share * 100))
            assertTrue("the world did not wait to be seen with its dial: off at $off ms", off >= HemisphereView.ENTRANCE_HOLD_MS - 50)
            assertTrue("the journey took ${there - off} ms", Math.abs((there - off) - HemisphereView.ENTRANCE_MS) <= 120)
            // Evenly as a ratio: half way at the middle, and no frame more
            // than twice the average step — see [Entrance].
            assertEquals("not half way as a ratio at the middle", 0.5, share, 0.06)
            assertEven("the world", path.map { it.second })
            // And all the way, over the ring of hours and the sun.
            val opened = world.zoom
            assertEquals("the world is not opened out", Hemisphere.ZOOM_MAX, opened, 1e-4f)
            assertEquals("the ring of hours is still there", 0f, Hemisphere.ringFade(opened), 0f)
            assertEquals("the sun is still there", 0f, Hemisphere.sunFade(opened), 0f)
            assertEquals("it came in more than once", 1, world.entrancesForTest())
            shoot(c.get(), "entrance-world-in")
        }
    }

    @Test
    fun `a finger on the world stops it where it is`() {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val world = worldOf(c.get())
            idle(HemisphereView.ENTRANCE_HOLD_MS + HemisphereView.ENTRANCE_MS / 3)
            val touched = world.zoom
            assertTrue("not on its way yet: $touched", touched > Hemisphere.ZOOM_MIN && touched < Hemisphere.ZOOM_MAX)
            val down = android.os.SystemClock.uptimeMillis()
            val e = MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, world.width * 0.9f, world.height * 0.1f, 0)
            world.dispatchTouchEvent(e)
            e.recycle()
            idle(HemisphereView.ENTRANCE_MS)
            assertEquals("the entrance went on under the finger", touched, world.zoom, 1e-4f)
        }
    }

    @Test
    fun `away and back, it comes in again`() {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val world = worldOf(c.get())
            idle(HemisphereView.ENTRANCE_HOLD_MS + HemisphereView.ENTRANCE_MS + 100)
            assertEquals(Hemisphere.ZOOM_MAX, world.zoom, 1e-4f)
            // Away, as the phone does it to a window that stops being
            // shown, and back.
            world.rootView.dispatchWindowVisibilityChanged(android.view.View.GONE)
            world.rootView.dispatchWindowVisibilityChanged(android.view.View.VISIBLE)
            idle(16)
            assertEquals("not shown with its dial again", Hemisphere.ZOOM_MIN, world.zoom, 0f)
            idle(HemisphereView.ENTRANCE_HOLD_MS + HemisphereView.ENTRANCE_MS + 100)
            assertEquals("did not come in again", Hemisphere.ZOOM_MAX, world.zoom, 1e-4f)
            assertEquals(2, world.entrancesForTest())
            // And away part of the way in: put back, and left there while
            // nobody is looking — see [HemisphereView.onWindowVisibilityChanged].
            world.rootView.dispatchWindowVisibilityChanged(android.view.View.GONE)
            world.rootView.dispatchWindowVisibilityChanged(android.view.View.VISIBLE)
            idle(HemisphereView.ENTRANCE_HOLD_MS + HemisphereView.ENTRANCE_MS / 3)
            world.rootView.dispatchWindowVisibilityChanged(android.view.View.GONE)
            idle(HemisphereView.ENTRANCE_MS)
            assertEquals("still coming in with nobody looking", Hemisphere.ZOOM_MIN, world.zoom, 0f)
        }
    }

    @Test
    fun `the calendar comes in from the solar system to the year`() {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            worldOf(app)
            val sky = app.orreryCardForTest()!!
            assertEquals(1f, sky.orreryZoomForTest(), 0f)
            app.goToForTest(Card.CALENDAR)
            idle(16)
            // The whole solar system first.
            assertEquals("the sky did not wait to be seen whole", 1f, sky.orreryZoomForTest(), 0f)
            shoot(app, "entrance-calendar-held")
            val path = trace(ClockView.CALENDAR_HOLD_MS + ClockView.CALENDAR_ZOOM_MS / 2) { sky.orreryZoomForTest() }.toMutableList()
            val halfway = sky.orreryZoomForTest()
            path.addAllFrom(trace(ClockView.CALENDAR_ZOOM_MS / 2 + 400) { sky.orreryZoomForTest() })
            assertEven("the calendar", path.map { it.second })
            println("MEASURE the calendar coming in: 1 held, %.3f halfway through, %.3f at the end of %.3f".format(halfway, sky.orreryZoomForTest(), Orrery.MAX_ZOOM))
            assertEquals("the Earth's orbit is not on the rim", Orrery.MAX_ZOOM, sky.orreryZoomForTest(), 1e-4f)
            assertTrue("not on its way halfway through: $halfway", halfway > 1f && halfway < Orrery.MAX_ZOOM)
            assertEquals("the days of the year are not on the dial", 1f, Orrery.dayMarkFade(sky.orreryZoomForTest()), 1e-4f)
            shoot(app, "entrance-calendar-in")
            // Back to the clock, and in again: the whole system first, again.
            app.goToForTest(Card.CLOCK)
            idle(400)
            assertEquals("left zoomed in for the next time", 1f, sky.orreryZoomForTest(), 0f)
            app.goToForTest(Card.CALENDAR)
            idle(400)
            assertEquals(1f, sky.orreryZoomForTest(), 0f)
            idle(ClockView.CALENDAR_HOLD_MS + ClockView.CALENDAR_ZOOM_MS + 100)
            assertEquals("did not come in again", Orrery.MAX_ZOOM, sky.orreryZoomForTest(), 1e-4f)
            // Left part of the way in: put back whole, and left whole.
            app.goToForTest(Card.CLOCK)
            idle(400)
            app.goToForTest(Card.CALENDAR)
            idle(ClockView.CALENDAR_HOLD_MS + ClockView.CALENDAR_ZOOM_MS / 3)
            app.goToForTest(Card.CLOCK)
            idle(ClockView.CALENDAR_ZOOM_MS)
            assertEquals("still coming in with nobody looking", 1f, sky.orreryZoomForTest(), 0f)
            app.goToForTest(Card.CALENDAR)
            idle(ClockView.CALENDAR_HOLD_MS + ClockView.CALENDAR_ZOOM_MS + 100)
            // And away from the app and back to it, on the calendar.
            c.pause()
            idle(16)
            assertEquals("left zoomed in behind another app", 1f, sky.orreryZoomForTest(), 0f)
            c.resume()
            idle(ClockView.CALENDAR_HOLD_MS + ClockView.CALENDAR_ZOOM_MS + 100)
            assertEquals("did not come in on coming back", Orrery.MAX_ZOOM, sky.orreryZoomForTest(), 1e-4f)
        }
    }

    @Test
    fun `a finger on the sky stops it where it is`() {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            worldOf(app)
            val sky = app.orreryCardForTest()!!
            app.goToForTest(Card.CALENDAR)
            idle(ClockView.CALENDAR_HOLD_MS + ClockView.CALENDAR_ZOOM_MS / 3)
            val touched = sky.orreryZoomForTest()
            assertTrue("not on its way yet: $touched", touched > 1f && touched < Orrery.MAX_ZOOM)
            val down = android.os.SystemClock.uptimeMillis()
            val e = MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, sky.width * 0.5f, sky.height * 0.9f, 0)
            sky.dispatchTouchEvent(e)
            e.recycle()
            idle(ClockView.CALENDAR_ZOOM_MS)
            assertEquals("the entrance went on under the finger", touched, sky.orreryZoomForTest(), 1e-4f)
        }
    }
}
