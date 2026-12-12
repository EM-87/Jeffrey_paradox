package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PointF
import android.view.MotionEvent
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration

/**
 * The faces without hands borrow a dial to set a time on.
 *
 * "Set Alarm time lleva al globo… y encima no permite configurar hora
 * girando porque retorna… haz que salte un reloj como el del cronómetro
 * cuenta atrás modificado al uso, como hicimos en analógico, por ejemplo
 * sin segundero." Setting a time winds the hands of the clock card, and
 * on the world and the sundial the clock card has no hands: the dial that
 * does the winding had been taken out of the card with the rest of the
 * analogue face, so the banner came up over a globe that turns back to now
 * when let go and a plate whose shadow nobody can move.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LentDialTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    // Frames at a phone's pace: left alone, the test's frames come back
    // to back a millisecond apart and an entrance is over before it can
    // be looked at.
    @Before
    fun framesAtAPhonesPace() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
    }

    @After
    fun clean() {
        TimeKeeper.standingAtForTest = null
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    private fun idle(ms: Long) = shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun touch(view: View, action: Int, p: PointF, down: Long) {
        val e = MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, p.x, p.y, 0)
        view.dispatchTouchEvent(e)
        e.recycle()
    }

    private fun at(dial: ClockView, degrees: Double, out: Float): PointF {
        val a = Math.toRadians(degrees)
        val r = dial.dialRadiusForTest()
        return PointF(dial.width / 2f + Math.sin(a).toFloat() * r * out, dial.height / 2f - Math.cos(a).toFloat() * r * out)
    }

    // The minute hand taken by its body and carried a quarter of the way
    // round, the way a finger does it.
    private fun windAQuarter(dial: ClockView) {
        val from = 180.0
        val down = android.os.SystemClock.uptimeMillis()
        touch(dial, MotionEvent.ACTION_DOWN, at(dial, from, 0.62f), down)
        for (i in 1..30) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(16))
            touch(dial, MotionEvent.ACTION_MOVE, at(dial, from + 90.0 * i / 30, 0.62f), down)
        }
        ShadowSystemClock.advanceBy(Duration.ofMillis(120))
        touch(dial, MotionEvent.ACTION_UP, at(dial, from + 90.0, 0.62f), down)
        idle(2000)
    }

    private fun own(face: Face) = when (face) {
        Face.HEMISPHERE -> R.id.hemisphere_view
        Face.SUNDIAL -> R.id.sundial_view
        else -> error("$face has hands")
    }

    @Test
    fun `the world and the sundial lend a dial to set a time on`() {
        for (face in listOf(Face.HEMISPHERE, Face.SUNDIAL)) {
            prefs.edit().clear()
                .putBoolean(Prefs.OVERLAY_ASKED, true)
                .putBoolean(Prefs.FACE_ASKED, true)
                .putString(Prefs.FACE, face.key)
                .commit()
            AlarmStore.forget()
            TimeKeeper.standingAtForTest = java.util.Calendar.getInstance().apply {
                set(2026, java.util.Calendar.AUGUST, 27, 14, 5, 0)
            }.timeInMillis
            Robolectric.buildActivity(MainActivity::class.java).use { c ->
                c.setup()
                val app = c.get()
                idle(1000)
                val before = app.findViewById<ClockView>(R.id.clock_view)
                assertFalse("$face: a dial on the card before anything is set", before?.isShown == true)
                val draft = app.windAlarmForTest(7, 30)
                // It is brought out, not simply there: a tenth of a second
                // in, it is still on its way.
                idle(100)
                val arriving = app.findViewById<ClockView>(R.id.clock_view)
                println("MEASURE $face: at 100 ms the dial is %.2f of its size, %.2f opaque".format(arriving?.scaleX ?: 0f, arriving?.alpha ?: 0f))
                assertTrue(
                    "$face: the dial did not pop up",
                    arriving != null && (arriving.scaleX < 0.99f || arriving.alpha < 0.99f)
                )
                var brightest = 0f
                for (step in 1..6) {
                    idle(50)
                    brightest = maxOf(brightest, arriving?.alpha ?: 0f)
                    println("MEASURE $face: at ${100 + step * 50} ms %.2f of its size, %.2f opaque".format(arriving?.scaleX ?: 0f, arriving?.alpha ?: 0f))
                }
                assertTrue("$face: more than fully there: $brightest", brightest <= 1f)
                idle(1400)
                val dial = app.findViewById<ClockView>(R.id.clock_view)
                assertNotNull("$face: nothing to wind", dial)
                assertTrue("$face: the dial is not on the glass", dial!!.isShown)
                assertTrue("$face: the dial cannot be wound", dial.chronoSettable)
                assertFalse("$face: a second hand on a dial for setting alarms", dial.showSecondHand)
                assertEquals("$face: the dial never arrived whole", 1f, dial.scaleX, 0.001f)
                assertEquals("$face: the dial never arrived lit", 1f, dial.alpha, 0.001f)
                assertFalse("$face: its own clock still showing under the dial", app.findViewById<View>(own(face))?.isShown == true)
                val map = Bitmap.createBitmap(dial.width, dial.height, Bitmap.Config.ARGB_8888)
                dial.draw(Canvas(map))
                File("build/screenshots").apply { mkdirs() }.let {
                    File(it, "lent-dial-${face.key}.png").outputStream().use { o -> map.compress(Bitmap.CompressFormat.PNG, 100, o) }
                }
                println("SHOT lent-dial-${face.key}")
                windAQuarter(dial)
                app.confirmAlarmSetForTest()
                idle(1500)
                println("MEASURE $face: set to %02d:%02d".format(draft.hour, draft.minute))
                assertEquals("$face: the hour it was set to", 7, draft.hour)
                assertEquals("$face: the minute it was set to", 45, draft.minute)
                assertFalse(
                    "$face: the dial stayed after the setting",
                    app.findViewById<ClockView>(R.id.clock_view)?.isShown == true
                )
                assertTrue("$face: its own clock did not come back", app.findViewById<View>(own(face))?.isShown == true)
            }
        }
    }
}
