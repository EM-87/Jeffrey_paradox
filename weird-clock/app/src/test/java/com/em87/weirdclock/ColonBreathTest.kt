package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The colon that swells instead of blinking, measured on the glass.
 *
 * It shipped without a test and it did not work. The arithmetic was right
 * — [DigitalReadout.breath] has always given back a cosine — and the
 * drawing was right, and between the two of them was a face that asked to
 * be redrawn once a second. So it was drawn at the top of every second,
 * which is exactly where the swell is at its fullest, and a setting whose
 * whole purpose is that something moves produced a colon sitting at full
 * brightness doing nothing at all. Both halves are checked here: that the
 * face asks for the frames, and that the dots really are dimmer halfway
 * through the second when it gets them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ColonBreathTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    /** Twenty past six, on the second. */
    private fun sixTwenty(): Long =
        java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.AUGUST, 27, 18, 20, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

    private val w = 1080
    private val h = 700

    private fun face(breathes: Boolean, into: Long): DigitalClockView =
        DigitalClockView(context).apply {
            theme = ClockThemes.MIDNIGHT
            style = DigitStyle.SEGMENT
            hour24 = true
            showSeconds = false
            showDate = false
            showWeekday = false
            blinkColon = true
            breathingColon = breathes
            atMs = sixTwenty() + into
            measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, w, h)
        }

    private fun shoot(view: View): Bitmap {
        val map = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(map))
        return map
    }

    /** How much light is on the glass altogether. */
    private fun light(map: Bitmap): Long {
        var sum = 0L
        for (y in 0 until map.height) {
            for (x in 0 until map.width) {
                val p = map.getPixel(x, y)
                sum += ((p shr 16 and 0xFF) + (p shr 8 and 0xFF) + (p and 0xFF)).toLong()
            }
        }
        return sum
    }

    /**
     * The frames to breathe with.
     *
     * This is the half that was missing. Measured as the rule rather than
     * by counting frames, because a view that is not in a window never
     * draws under Robolectric and the count would be a happy zero whatever
     * the rule said.
     */
    @Test
    fun `a breathing colon asks for more than one frame a second`() {
        val delay = face(breathes = true, into = 0L).frameDelayForTest()
        assertTrue("one frame every ${delay}ms is not a breath", delay in 1L..50L)
    }

    /**
     * And a blinking one still does not: it changes on the second, so
     * what it asks for is what is left of this one.
     *
     * Held to that, and not only to being long. What is left of a second
     * is anything from a thousand milliseconds down to one, by the real
     * clock, and "more than fifty" failed whenever the test happened to
     * be run in the last twentieth of a second: one run in twenty, on no
     * day in particular, and one of them a full run before a release.
     */
    @Test
    fun `a blinking colon still asks for one a second`() {
        val face = face(breathes = false, into = 0L)
        // Not in the last tenth of the second, where what is left of it
        // is as short as a frame of a breath and proves nothing.
        while (Ticker.delayToNext(System.currentTimeMillis()) < 100L) Thread.sleep(20)
        val before = System.currentTimeMillis()
        val delay = face.frameDelayForTest()
        val after = System.currentTimeMillis()
        val most = Ticker.delayToNext(before)
        val least = Ticker.delayToNext(after)
        // The second can still turn between the two looks at the clock,
        // on a machine that stops this thread for a while.
        val leftOfTheSecond = if (least <= most) delay in least..most else delay <= most || delay >= least
        assertTrue("a blink asked for a frame in $delay ms, with $most to $least of the second left", leftOfTheSecond)
        assertTrue("a blink does not need $delay ms frames", delay > 50L || least > most)
    }

    /** Halfway through the second the dots are down to a quarter. */
    @Test
    fun `the dots really do fade across the second`() {
        val top = light(shoot(face(breathes = true, into = 0L)))
        val half = light(shoot(face(breathes = true, into = 500L)))
        assertTrue(
            "the face was no dimmer at the half second: $top then $half",
            half < top
        )
    }

    /**
     * And the blink can be made slow, or quick.
     *
     * The rate is one setting for both, which is the only way the two can
     * be the same thing seen from two sides: a colon that blinks once a
     * second and breathes once every two is two clocks.
     */
    @Test
    fun `the blink and the breath keep the same time`() {
        for (period in listOf(500L, 1000L, 2000L)) {
            assertTrue(
                "a blink of ${period}ms is not on at the top of its own beat",
                DigitalReadout.blink(0L, period)
            )
            assertFalse(
                "and off at the half",
                DigitalReadout.blink(period, period)
            )
            assertEquals(
                "a breath of ${period}ms is not full at the top of its beat",
                1f, DigitalReadout.breath(0L, period), 0.001f
            )
            assertEquals(
                "and at its floor halfway through",
                DigitalReadout.BREATH_FLOOR,
                DigitalReadout.breath(period / 2, period), 0.001f
            )
        }
        // And a slow one really is slower: at three quarters of a second
        // the quick one has been round and back and the slow one has not
        // reached the bottom yet.
        assertTrue(
            "two seconds is not slower than one",
            DigitalReadout.breath(750L, 2000L) < DigitalReadout.breath(750L, 1000L)
        )
    }

    /** And a colon that only blinks is unchanged inside the same second. */
    @Test
    fun `a blinking colon holds still inside its second`() {
        val top = light(shoot(face(breathes = false, into = 0L)))
        val half = light(shoot(face(breathes = false, into = 500L)))
        assertEquals("a blink changed halfway through its own second", top, half)
    }
}
