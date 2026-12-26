package com.em87.weirdclock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.hardware.Sensor
import android.hardware.SensorManager
import android.view.MotionEvent
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSensor
import org.robolectric.shadows.ShadowSensorManager
import java.time.Duration
import java.util.GregorianCalendar
import java.util.TimeZone
import kotlin.math.cos
import kotlin.math.sin

/**
 * The nocturnal in the whole of the app: from the phone's sensor to the
 * star in its hole, and two fingers on it.
 *
 * "No se puede hacer zoom en el noctulabio, en calendario|noctulabio, el
 * radio del mismo es mayor. Y si el seguimiento a lo skymaps se activaba
 * con hold it in your hands pues no me funciona."
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-port-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NocturnalInTheAppTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)
    private val sensors get() = shadowOf(context.getSystemService(SensorManager::class.java))

    @Before
    fun byNight() {
        at(2026, 11, 26, 0)
        sensors.addSensor(ShadowSensor.newInstance(Sensor.TYPE_ROTATION_VECTOR))
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true).putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.SUNDIAL.key)
            .commit()
    }

    @After
    fun tidy() {
        TimeKeeper.standingAtForTest = null
        prefs.edit().clear().commit()
    }

    private fun at(year: Int, month: Int, day: Int, hour: Int) {
        TimeKeeper.standingAtForTest =
            GregorianCalendar(TimeZone.getTimeZone("UTC")).apply { set(year, month, day, hour, 30, 0) }.timeInMillis
    }

    private fun opened(look: (MainActivity, SundialView, ActivityController<MainActivity>) -> Unit) {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            shadowOf(android.os.Looper.getMainLooper()).idle()
            look(c.get(), c.get().findViewById(R.id.sundial_view), c)
        }
    }

    /** What the sensor says of a phone whose back is turned to [azDeg] and held [altDeg] over the horizon: as it gives it, a turn's axis by the sine of half of it. */
    private fun turnOf(azDeg: Double, altDeg: Double): FloatArray {
        val az = Math.toRadians(azDeg)
        val alt = Math.toRadians(altDeg)
        val away = doubleArrayOf(sin(az) * cos(alt), cos(az) * cos(alt), sin(alt))
        val up = doubleArrayOf(-sin(az) * sin(alt), -cos(az) * sin(alt), cos(alt))
        val right = doubleArrayOf(cos(az), -sin(az), 0.0)
        val q = Steady.fromMatrix(FloatArray(9) { i -> (if (i % 3 == 0) right[i / 3] else if (i % 3 == 1) up[i / 3] else -away[i / 3]).toFloat() })
        return floatArrayOf(q[1].toFloat(), q[2].toFloat(), q[3].toFloat(), q[0].toFloat())
    }

    /** A second and more of a hand holding it so: the sensor heard sixteen times a second, and the screen drawn at each frame. */
    private fun MainActivity.held(azDeg: Double, altDeg: Double, ms: Int = 1_600): Bitmap {
        val screen = window.decorView
        val on = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888)
        repeat(ms / 32) { frame ->
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(32))
            if (frame % 2 == 0) {
                val event = ShadowSensorManager.createSensorEvent(4, Sensor.TYPE_ROTATION_VECTOR)
                turnOf(azDeg + 0.5 * sin(frame * 0.2), altDeg + 0.6 * sin(frame * 0.13)).copyInto(event.values)
                sensors.sendSensorEventToListeners(event)
            }
            screen.draw(Canvas(on))
        }
        return on
    }

    /** From the sensor to the glass: held to be looked at it goes with the phone, and lifted to the pole the star is found. */
    @Test
    fun `in a hand at night it goes after the sky and finds the star`() {
        prefs.edit().putBoolean(Prefs.SUNDIAL_COMPASS, true).commit()
        opened { app, dial, _ ->
            val laid = app.held(20.0, -88.0)
            val read = app.held(20.0, -40.0)
            assertFalse("held to be looked at, nothing moves", laid.sameAs(read))
            val turned = app.held(80.0, -40.0)
            assertFalse("turned about, nothing moves", read.sameAs(turned))
            assertFalse(dial.sightingForTest().found)
            app.held(0.0, 40.0)
            assertTrue("lifted to the pole, the star is not found", dial.sightingForTest().found)
        }
    }

    /** With the setting off it stands, whatever is done with the phone, and the sensor is let be. */
    @Test
    fun `with the setting off it stands`() = opened { app, dial, _ ->
        assertNull(app.bearingListenerForTest())
        app.held(0.0, 40.0, 320)
        assertFalse(dial.sightingForTest().found)
        assertFalse(dial.sightingForTest().moving)
    }

    // -------------------------------------------------------- two fingers

    private fun fingers(view: View, action: Int, apart: Float, down: Long) {
        val pointers = if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_UP) 1 else 2
        val properties = Array(pointers) { i -> MotionEvent.PointerProperties().apply { id = i; toolType = MotionEvent.TOOL_TYPE_FINGER } }
        val coords = Array(pointers) { i -> MotionEvent.PointerCoords().apply { x = view.width / 2f; y = view.height / 2f + (if (i == 0) -apart else apart) / 2f; pressure = 1f; size = 1f } }
        val event = MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, pointers, properties, coords, 0, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_TOUCHSCREEN, 0)
        view.dispatchTouchEvent(event)
        event.recycle()
    }

    /** Two fingers on [view], from so far apart to so far, on the glass as the app has it. */
    private fun MainActivity.pinched(from: Float, to: Float) {
        val screen = window.decorView
        val looper = shadowOf(android.os.Looper.getMainLooper())
        val down = android.os.SystemClock.uptimeMillis()
        fingers(screen, MotionEvent.ACTION_DOWN, from, down)
        fingers(screen, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), from, down)
        for (i in 1..20) {
            looper.idleFor(Duration.ofMillis(16))
            fingers(screen, MotionEvent.ACTION_MOVE, from + (to - from) * i / 20, down)
        }
        fingers(screen, MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), to, down)
        fingers(screen, MotionEvent.ACTION_UP, to, down)
        looper.idleFor(Duration.ofMillis(400))
    }

    private fun MainActivity.shot(name: String): Bitmap {
        val screen = window.decorView
        val on = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888)
        screen.draw(Canvas(on))
        java.io.File("build/screenshots").apply { mkdirs() }.resolve("$name.png").outputStream().use { on.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return on
    }

    /** By night it is as large upright as beside the calendar, in a hand or out of it. */
    @Test
    fun `by night it is as large as it is beside the calendar`() {
        for (inHand in listOf(false, true)) {
            at(2026, 11, 26, 0)
            prefs.edit().putBoolean(Prefs.SUNDIAL_COMPASS, inHand).commit()
            opened { _, dial, _ ->
                assertEquals("in the hand $inHand", dial.width * SundialView.PLATE, dial.radiusForTest(), 0.5f)
                // And by day, with the compass round it, small enough for that.
                at(2026, 11, 26, 12)
                assertEquals("in the hand $inHand, by day", dial.width * (if (inHand) SundialView.POINTED_PLATE else SundialView.PLATE), dial.radiusForTest(), 0.5f)
            }
        }
    }

    /** Opened out by two fingers till it is the whole of the screen, closed again, kept as it was left, and put back by two taps. */
    @Test
    fun `two fingers open it out, and it is kept as it was left`() {
        prefs.edit().putBoolean(Prefs.SUNDIAL_COMPASS, true).commit()
        opened { app, dial, c ->
            val before = dial.radiusForTest()
            // Twice as far apart, but for the first of it, which is what
            // tells two fingers that pinch from two that are only there.
            app.pinched(200f, 400f)
            assertTrue("opened to ${dial.radiusForTest() / before} of it", dial.radiusForTest() / before in 1.4f..2f)
            assertEquals("the page was turned", View.VISIBLE, dial.visibility)
            val left = dial.zoom
            assertEquals("it is not written down", left, prefs.getFloat(Prefs.SUNDIAL_ZOOM, 1f), 0f)
            app.pinched(100f, 900f)
            assertEquals("past what fills the screen", SundialView.ZOOM_MOST, dial.zoom, 0f)
            // The window is all there is on the screen, to its corners.
            val corner = Math.hypot(dial.width / 2.0, dial.height / 2.0)
            assertTrue("the ring is on the screen: ${dial.radiusForTest() * Nocturnal.WINDOW} of $corner", dial.radiusForTest() * Nocturnal.WINDOW >= corner)
            app.held(20.0, 25.0)
            app.shot("nocturnal-open")
            // Twice, for a phone lets go of two fingers an inch apart.
            app.pinched(900f, 90f)
            app.pinched(900f, 90f)
            assertEquals("as small as it goes", SundialView.ZOOM_LEAST, dial.zoom, 0f)
            app.pinched(200f, 300f)
            val kept = dial.zoom
            c.recreate()
            shadowOf(android.os.Looper.getMainLooper()).idle()
            assertEquals("opened again it is another size", kept, c.get().findViewById<SundialView>(R.id.sundial_view).zoom, 0f)
        }
    }

    /** Two taps, and it is the size it comes at; one is nothing, and a swipe is the page's. */
    @Test
    fun `two taps put it back`() = opened { app, dial, _ ->
        app.pinched(200f, 420f)
        assertTrue(dial.zoom > 1.5f)
        val screen = app.window.decorView
        val looper = shadowOf(android.os.Looper.getMainLooper())
        fun tap() {
            val down = android.os.SystemClock.uptimeMillis()
            fingers(screen, MotionEvent.ACTION_DOWN, 0f, down)
            looper.idleFor(Duration.ofMillis(40))
            fingers(screen, MotionEvent.ACTION_UP, 0f, down)
            looper.idleFor(Duration.ofMillis(80))
        }
        tap()
        looper.idleFor(Duration.ofMillis(600))
        assertTrue("one tap", dial.zoom > 1.5f)
        tap()
        tap()
        looper.idleFor(Duration.ofMillis(600))
        assertEquals(1f, dial.zoom, 0f)
        assertEquals(1f, prefs.getFloat(Prefs.SUNDIAL_ZOOM, 0f), 0f)
    }

    /** By day a dial is read at its rim: it is opened to the edge of the screen and no further, and with the compass round it not at all; and as it was left by night it is by night again. */
    @Test
    fun `by day it stops at the edge of the screen`() {
        for (inHand in listOf(false, true)) {
            prefs.edit().putBoolean(Prefs.SUNDIAL_COMPASS, inHand).putFloat(Prefs.SUNDIAL_ZOOM, 3f).commit()
            at(2026, 11, 26, 12)
            opened { app, dial, _ ->
                assertEquals("left open by night", 3f, dial.zoom, 0f)
                val rim = dial.radiusForTest()
                assertTrue("in the hand $inHand the rim is off the screen", rim <= dial.width / 2f)
                if (inHand) assertEquals(dial.width * SundialView.POINTED_PLATE, rim, 0.5f)
                // A pinch by day begins from what is seen.
                app.pinched(600f, 420f)
                assertTrue("in the hand $inHand it began from where it could not be: ${dial.radiusForTest()} of $rim", dial.radiusForTest() < rim * 0.97f)
                app.pinched(100f, 900f)
                assertEquals(rim, dial.radiusForTest(), 0.5f)
                // The stars come out, and it goes from the one to the other without a step.
                dial.zoom = 3f
                var last = dial.radiusForTest()
                for (minute in 0..180 step 2) {
                    TimeKeeper.standingAtForTest = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply { set(2026, 11, 26, 16, 0, 0) }.timeInMillis + minute * 60_000L
                    val now = dial.radiusForTest()
                    assertTrue("it jumped from $last to $now at $minute", Math.abs(now - last) < dial.width * 0.08f)
                    last = now
                }
                assertEquals(dial.width * SundialView.PLATE * 3f, last, 1f)
            }
        }
    }
}
