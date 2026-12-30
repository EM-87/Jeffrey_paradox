package com.em87.weirdclock

import android.view.MotionEvent
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

/**
 * The card that is nothing but sky, and the two ways out of it that were
 * missing.
 *
 * On the face made of planet the solar system gets a card of its own where
 * the month page would be. It is the dial, but not being a dial: no hands,
 * no readout, no sun token. Which means the two gestures the dial answers
 * on the *clock* card had nowhere to land here — one of them left a blank
 * rectangle with no way back into it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class SkyCardTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun onTheWorld() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.HEMISPHERE.key)
            .putBoolean(Prefs.ORRERY, true)
            .commit()
    }

    private fun tap(view: ClockView, x: Float, y: Float) {
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val at = android.os.SystemClock.uptimeMillis()
            val e = MotionEvent.obtain(at, at, action, x, y, 0)
            view.onTouchEvent(e)
            e.recycle()
        }
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(Duration.ofMillis(600))
    }

    /**
     * The Sun does not shut a card that has nothing else on it.
     *
     * On the clock card the Sun is the way out: press it and the planets
     * give the dial back to the hands. Here there are no hands to give it
     * back to — the readout is suppressed too — so pressing it emptied the
     * card and left no way to fill it again. The way out of this card is
     * the swipe that got you onto it.
     */
    @Test
    fun `the sun cannot empty the card that is only sky`() {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            val sky = c.get().orreryCardForTest()
            assertNotNull("the world's face has no sky card", sky)
            // The sky opens with a fade, and a fade that has not been
            // given any time has not started.
            ShadowSystemClock.advanceBy(Duration.ofMillis(900))
            assertTrue("the sky card did not open its sky", sky!!.orreryShowing())
            tap(sky, sky.width / 2f, sky.height / 2f)
            ShadowSystemClock.advanceBy(Duration.ofMillis(900))
            assertTrue(
                "the sun emptied the card and left nothing to tap",
                sky.orreryShowing()
            )
        }
    }

    /**
     * And there is a toolbox on this page too.
     *
     * There is one on the clock's own page and it could not reach this
     * card: the button is found by id inside the page it is on, and this
     * card is on a different page. So planets knocked out of their orbits
     * here stayed on the floor, with the one thing that picks them up a
     * swipe away and looking at a different mess.
     */
    @Test
    fun `the sky card has something to tidy it with`() {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            // Until the planets are there: it was a clock's hands that fell
            // here, on a card that has none to be seen.
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
            val sky = c.get().orreryCardForTest()!!
            assertTrue("no toolbox is offered before there is a mess to tidy",
                !c.get().orreryToolboxShowing())
            sky.knockHandsOff()
            assertEquals("nothing fell, or more than there is", 10, sky.debrisForTest().count { it.kind == DialDebris.Kind.PLANET })
            assertEquals("a clock's hands fell off a sky", 10, sky.debrisForTest().size)
            c.get().showReassembleForTest()
            assertTrue(
                "the planets are on the floor and there is nothing to pick them up with",
                c.get().orreryToolboxShowing()
            )
        }
    }

    /**
     * "En el orrery si se caen los planetas el botón de reparar no
     * funciona." It was there to be seen, and a finger put on it went to
     * the sky, which its card had been raised over it with: seen through,
     * and not pressed through. So it is a finger that asks, put on the
     * screen where the button is and left to find what is there.
     */
    @Test
    fun `a finger on the toolbox puts the planets back`() {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val looper = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            looper.idleFor(Duration.ofSeconds(1))
            val app = c.get()
            app.goToForTest(Card.CALENDAR)
            looper.idleFor(Duration.ofSeconds(2))
            val sky = app.orreryCardForTest()!!
            sky.knockHandsOff()
            assertTrue("nothing fell", sky.isDisarranged())
            app.showReassembleForTest()
            looper.idleFor(Duration.ofMillis(100))
            val button = app.orreryToolboxForTest()!!
            val screen = app.window.decorView
            screen.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(screen.width, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(screen.height, android.view.View.MeasureSpec.EXACTLY)
            )
            screen.layout(0, 0, screen.width, screen.height)
            val at = IntArray(2).also { button.getLocationInWindow(it) }
            assertTrue("the button is nowhere on the screen: ${at.toList()}", button.width > 0 && at[0] in 0 until screen.width && at[1] in 0 until screen.height)
            val x = at[0] + button.width / 2f
            val y = at[1] + button.height / 2f
            val down = android.os.SystemClock.uptimeMillis()
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val e = MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, x, y, 0)
                app.dispatchTouchEvent(e)
                e.recycle()
                looper.idleFor(Duration.ofMillis(60))
            }
            looper.idleFor(Duration.ofSeconds(1))
            assertTrue("the planets are still on the floor", !sky.isDisarranged())
        }
    }
}
