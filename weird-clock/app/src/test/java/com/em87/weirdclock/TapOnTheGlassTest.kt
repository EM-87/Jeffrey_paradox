package com.em87.weirdclock

import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/**
 * A tap on the dial that means nothing else means nothing.
 *
 * It used to be a tap on the glass, which a dial on its side answered with
 * its buttons for a moment; put up to be looked at, it now answers with
 * nothing at all — see [Bedside]. A tap on a numeral marks the numeral, as
 * it always has.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class TapOnTheGlassTest {

    private fun dial(): ClockView = ClockView(ApplicationProvider.getApplicationContext()).apply {
        theme = ClockThemes.MIDNIGHT
        touchHandsEnabled = true
        measure(
            View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1400, View.MeasureSpec.EXACTLY)
        )
        layout(0, 0, 1000, 1400)
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
    }

    private fun tap(view: View, x: Float, y: Float) {
        val down = android.os.SystemClock.uptimeMillis()
        val press = MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, x, y, 0)
        view.dispatchTouchEvent(press)
        press.recycle()
        val lift = MotionEvent.obtain(down, down + 60, MotionEvent.ACTION_UP, x, y, 0)
        view.dispatchTouchEvent(lift)
        lift.recycle()
        // Long enough for a tap to be sure it is not the first of two.
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
    }

    @After
    fun now() {
        TimeKeeper.standingAtForTest = null
    }

    @Test
    fun `a tap on nothing marks nothing, and a tap on a numeral is the numeral's`() {
        // Eight minutes past ten and thirty-seven seconds: no hand anywhere
        // near the three, which a finger on the three would take hold of.
        TimeKeeper.standingAtForTest = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.AUGUST, 27, 10, 8, 37)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val dial = dial()
        var marked: Set<Int> = emptySet()
        var changes = 0
        dial.onSelectedHoursChanged = { marked = it; changes++ }
        // Off the dial, in the corner of the card.
        tap(dial, 40f, 40f)
        assertEquals("a tap on nothing marked something", 0, changes)
        // On the three.
        val three = dial.numeralPositionForTest(3)
        tap(dial, three.x, three.y)
        assertEquals("the three was not marked", setOf(3), marked)
        assertEquals("once", 1, changes)
        // And on the three again: unmarked.
        tap(dial, three.x, three.y)
        assertEquals("the three was not unmarked", emptySet<Int>(), marked)
    }
}
