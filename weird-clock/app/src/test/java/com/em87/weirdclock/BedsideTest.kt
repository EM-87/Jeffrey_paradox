package com.em87.weirdclock

import android.view.MotionEvent
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/**
 * The clock on its side, with the screen to itself.
 *
 * Standing a digital clock sideways on a bedside table is most of what one
 * is for, and it is the part of this face that had nothing at all. The
 * rule is two questions and the answers are measured through the built
 * activity, not read off [Exhibit] — a table agreeing with itself is not
 * evidence that the buttons went away.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class BedsideTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private fun settled(face: Face) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, face.key)
            .commit()
    }

    /**
     * Both questions, and each one on its own.
     *
     * Spelled out here rather than looped, because what makes this rule
     * worth having is that each of the two is a separate way for it to be
     * wrong: an alarm list that turns into a clock, and a portrait clock
     * that goes full screen for no reason, are two different bugs. It
     * asked a third, which clock it was, and there were four rules that
     * asked it — see [ExhibitRoomTest].
     */
    @Test
    fun `it takes the clock's card, and a phone on its side`() {
        assertTrue(Exhibit.wanted(Card.CLOCK, onItsSide = true))
        for (card in Card.entries - Card.CLOCK) assertFalse("the $card did", Exhibit.wanted(card, onItsSide = true))
        assertFalse("upright did", Exhibit.wanted(Card.CLOCK, onItsSide = false))
        assertFalse("with no card at all", Exhibit.wanted(null, onItsSide = true))
        assertTrue("wider than tall is on its side", Exhibit.onItsSide(891, 411))
        assertFalse(Exhibit.onItsSide(411, 891))
        assertFalse("as wide as tall is neither", Exhibit.onItsSide(600, 600))
    }

    /**
     * The card's furniture goes, and the digits get the room it was using.
     *
     * Both halves matter and only one of them is obvious. Hiding the
     * buttons and leaving the numbers a third of the height of the screen
     * is a bedside clock with a bigger margin.
     */
    @Test
    fun `the buttons go and the digits grow`() {
        settled(Face.DIGITAL)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            val digits = app.digitalForTest()!!
            assertFalse("upright is not a bedside clock", app.exhibitForTest())
            assertFalse(digits.fullScreen)
            assertEquals(
                View.VISIBLE,
                app.findViewById<View>(R.id.home_button_row).visibility
            )

            turnSideways(app)
            assertTrue("the phone went over and nothing happened", app.exhibitForTest())
            assertTrue("the digits are still card-sized", digits.fullScreen)
            assertEquals(
                "the row of buttons is still on the bedside clock",
                View.GONE,
                app.findViewById<View>(R.id.home_button_row).visibility
            )
            assertEquals(
                "so is the gear",
                View.GONE,
                app.findViewById<View>(R.id.settings_button).visibility
            )
        }
    }

    /**
     * And the dial: its buttons go, and the bars, which the page keeps
     * clear of and which on its side come out of the shorter side — the
     * one the dial is as big as. And a tap on the glass brings none of
     * them back: "si hago tap una vez sale del modo expo, me figuran las
     * barras … el engranaje de opciones y los cronómetros, esto no debería
     * pasar". Put up to be looked at, the dial has nothing for a tap on
     * nothing to do; standing the phone up is the way back.
     */
    @Test
    fun `a dial on its side loses its buttons and the bars, and a tap brings nothing back`() {
        settled(Face.ANALOG)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            val dial = app.findViewById<ClockView>(R.id.clock_view)
            assertTrue("upright, the bars", barsShown(app))
            turnSideways(app)
            away(app, "on its side")
            // Between the middle and the twelve, where no numeral is.
            tap(dial, dial.width * 0.5f, dial.height * 0.5f - dial.width * 0.2f)
            away(app, "after a tap on the dial")
            tap(dial, dial.width * 0.5f, dial.height * 0.5f - dial.width * 0.2f)
            away(app, "after a second")
        }
    }

    /** Whether the system's own bars are showing, as the window has been told. */
    private fun barsShown(app: MainActivity): Boolean =
        app.window.decorView.rootWindowInsets.isVisible(android.view.WindowInsets.Type.statusBars())

    /** Still the bedside clock: no row of buttons, no gear, no bars. */
    private fun away(app: MainActivity, what: String) {
        assertTrue("$what: no longer the bedside clock", app.exhibitForTest())
        assertEquals("$what: the row of buttons", View.GONE, app.findViewById<View>(R.id.home_button_row).visibility)
        assertEquals("$what: the gear", View.GONE, app.findViewById<View>(R.id.settings_button).visibility)
        assertFalse("$what: the bars", barsShown(app))
    }

    /** One finger down and up on [view], and long enough after for it to be sure it was one tap. */
    private fun tap(view: View, x: Float, y: Float) {
        val down = android.os.SystemClock.uptimeMillis()
        for ((action, at) in listOf(MotionEvent.ACTION_DOWN to down, MotionEvent.ACTION_UP to down + 60)) {
            val e = MotionEvent.obtain(down, at, action, x, y, 0)
            view.dispatchTouchEvent(e)
            e.recycle()
        }
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
    }

    /**
     * Nor does a tap on the digits, once or twice, and they stay as big as
     * the screen.
     *
     * It used to be the only way off a screen with nothing on it for
     * somebody who did not know that a swipe was one; the phone stood up
     * again is the way off now, which anybody finds.
     */
    @Test
    fun `a tap on the digits brings nothing back`() {
        settled(Face.DIGITAL)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            val digits = app.digitalForTest()!!
            turnSideways(app)
            away(app, "on its side")
            tap(digits, digits.width * 0.5f, digits.height * 0.5f)
            away(app, "after a tap on the digits")
            assertTrue("the digits are card-sized again", digits.fullScreen)
            tap(digits, digits.width * 0.3f, digits.height * 0.7f)
            away(app, "after a second")
            // And stood up, everything is back.
            app.findViewById<View>(R.id.pager).layout(0, 0, 411, 891)
            app.applyExhibitForTest()
            assertFalse("stood up, still the bedside clock", app.exhibitForTest())
            assertEquals("stood up, the row of buttons", View.VISIBLE, app.findViewById<View>(R.id.home_button_row).visibility)
            assertTrue("stood up, the bars", barsShown(app))
        }
    }

    /**
     * The two switches the bedside clock has of its own.
     *
     * They were reported twice as doing nothing, and the second time it
     * was measured: nothing was wrong with them at all — [Exhibit.wanted]
     * asks whether the *pager* is wider than it is tall, and turning a
     * phone over changes the window before it changes the pager, so
     * anything reading the switch at that moment is reading the portrait
     * answer. What was missing was this test, which is why the report kept
     * coming back.
     */
    @Test
    fun `the bedside clock keeps its own seconds and its own date`() {
        settled(Face.DIGITAL)
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putBoolean(Prefs.BEDSIDE_SECONDS, true)
            .putBoolean(Prefs.BEDSIDE_DATE, true)
            // And the card's own two off, so what is seen can only have
            // come from the pair above.
            .putBoolean(Prefs.DIGITAL_SECONDS, false)
            .putBoolean(Prefs.SHOW_DATE, false)
            .commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            val digits = app.digitalForTest()!!
            assertFalse("the card is showing seconds it was not asked for", colons(digits) > 1)
            assertFalse("and a date", digits.datedForTest())

            turnSideways(app)
            assertTrue("full screen and no seconds", colons(digits) > 1)
            assertTrue("full screen and no date", digits.datedForTest())
        }
    }

    /** And with them off, the bedside clock is the time and nothing else. */
    @Test
    fun `switched off, the bedside clock is bare`() {
        settled(Face.DIGITAL)
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            // The card's own two on, so a face that read the wrong pair
            // would show both.
            .putBoolean(Prefs.DIGITAL_SECONDS, true)
            .putBoolean(Prefs.SHOW_DATE, true)
            .commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            val digits = app.digitalForTest()!!
            assertTrue("the card lost the seconds it was asked for", colons(digits) > 1)

            turnSideways(app)
            assertFalse("the bedside clock kept the card's seconds", colons(digits) > 1)
            assertFalse("and the card's date", digits.datedForTest())
        }
    }

    /** How many colons are on the row: one is hours and minutes, two is seconds. */
    private fun colons(digits: DigitalClockView): Int =
        digits.cellsForTest().count { it is Cell.Colon }

    /**
     * Turns the phone over the way the system does: the configuration
     * changes, the window is laid out at the new size, and the activity is
     * told. The pager's own size is what the rule measures, so it is set
     * here rather than trusted to Robolectric's idea of a screen.
     */
    private fun turnSideways(app: MainActivity) {
        val pager = app.findViewById<View>(R.id.pager)
        pager.layout(0, 0, 891, 411)
        app.applyExhibitForTest()
    }
}
