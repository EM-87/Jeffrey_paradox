package com.em87.weirdclock

import android.app.Activity
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * A numeral is marked by a tap wherever the hands are.
 *
 * Found by the help for the gestures, whose finger taps them at whatever time
 * it is: a third of the numerals have a hand near enough, at any moment, to
 * take the finger that came for them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w360dp-h640dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NumeralTapTest {

    private fun dial(look: ClockView.(MutableList<Set<Int>>) -> Unit) =
        Robolectric.buildActivity(Activity::class.java).setup().use { c ->
            val view = ClockView(c.get())
            c.get().setContentView(view)
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
            val said = ArrayList<Set<Int>>()
            view.onSelectedHoursChanged = { said.add(it) }
            view.look(said)
        }

    private fun ClockView.finger(from: Spot, to: Spot = from) {
        val down = SystemClock.uptimeMillis()
        fun send(action: Int, at: Spot) {
            val e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, at.x, at.y, 0)
            e.source = InputDevice.SOURCE_TOUCHSCREEN
            dispatchTouchEvent(e)
            e.recycle()
        }
        send(MotionEvent.ACTION_DOWN, from)
        if (to != from) for (i in 1..12) {
            ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS)
            send(MotionEvent.ACTION_MOVE, Spot(from.x + (to.x - from.x) * i / 12f, from.y + (to.y - from.y) * i / 12f))
        }
        ShadowLooper.idleMainLooper(60, TimeUnit.MILLISECONDS)
        send(MotionEvent.ACTION_UP, to)
        ShadowLooper.idleMainLooper(400, TimeUnit.MILLISECONDS)
    }

    @Test
    fun `every numeral answers a tap, whatever hand is over it`() = dial { said ->
        for (hour in 1..12) {
            finger(spotOfNumeral(hour))
            assertEquals("$hour does not answer", (1..hour).toSet(), said.lastOrNull())
        }
        // And no hand has gone anywhere for it.
        assertEquals(0.0, handWindForTest(), 1.0)
    }

    @Test
    fun `and a hand that is wound from over one marks none`() = dial { said ->
        val at = spotOn(handAcross(), 0.76f)
        val numeral = (1..12).minByOrNull { abs(spotOfNumeral(it).x - at.x) + abs(spotOfNumeral(it).y - at.y) }!!
        val from = spotOfNumeral(numeral)
        val other = spotOfNumeral((numeral + 2) % 12 + 1)
        finger(from, other)
        assertEquals("a numeral is marked by a hand being wound", emptyList<Set<Int>>(), said)
        assertTrue(width > 0)
    }
}
