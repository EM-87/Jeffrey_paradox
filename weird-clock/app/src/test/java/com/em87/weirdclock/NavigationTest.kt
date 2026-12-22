package com.em87.weirdclock

import android.view.View
import android.widget.ImageButton
import androidx.viewpager2.widget.ViewPager2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Moving between cards, driven the way a finger drives it.
 *
 * Every one of the three things wrong with the last build was a mechanism
 * that worked, tested on its own, wired up wrong — the crown knew how to be
 * inherited and was asked for it a line too late; the cards knew not to
 * slide when the hands carry the move and were told to anyway; the swipe
 * into the empty page was swallowed by a dial that the pager had stopped
 * listening to. None of them could fail a test of the mechanism, because
 * none of them was a fault in the mechanism.
 *
 * So these press the buttons.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class NavigationTest {

    private fun <T> onApp(body: (android.app.Activity) -> T): T =
        Robolectric.buildActivity(MainActivity::class.java).use { controller ->
            controller.setup()
            body(controller.get())
        }

    /** The same on the sundial, which is the one face with sand beside it. */
    private fun <T> onTheSundial(body: (android.app.Activity) -> T): T {
        androidx.preference.PreferenceManager
            .getDefaultSharedPreferences(androidx.test.core.app.ApplicationProvider.getApplicationContext())
            .edit()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.SUNDIAL.key)
            .commit()
        return onApp(body)
    }

    private fun android.app.Activity.card(id: Int): View = findViewById(id)

    private fun android.app.Activity.press(id: Int) {
        findViewById<ImageButton>(id).performClick()
    }

    private fun android.app.Activity.pager(): ViewPager2 = findViewById(R.id.pager)

    private fun android.app.Activity.clock(): ClockView = findViewById(R.id.clock_view)

    private fun android.app.Activity.stopwatch(): ClockView =
        findViewById(R.id.stopwatch_clock_view)

    /**
     * The stopwatch is below the clock now, so the button that goes there
     * stays on the same page — and both cards have hands, so the hands make
     * the journey and the cards hold still.
     */
    @Test
    fun `the clock hands over its hands, and dissolves the rest`() {
        onApp { app ->
            app.press(R.id.to_stopwatch_button)

            assertEquals("no page change", Cards.PAGE_HOME, app.pager().currentItem)
            assertEquals(View.VISIBLE, app.card(R.id.stopwatch_container).visibility)
            assertTrue(
                "the hands must be travelling, which is the whole transition",
                app.stopwatch().isTravelling()
            )
            assertEquals(
                "and the card must not be sliding underneath them",
                0f, app.card(R.id.stopwatch_container).translationY, 0.01f
            )

            // The card being left dissolves rather than being cut — it used
            // to go GONE in this same frame, taking the world-clock bubbles
            // and the row of buttons with it in one blink. It goes as a
            // picture of itself now, fading over the move, the same on the
            // way to the countdown, which the pager takes away a page at a
            // time — see [OneWayToTheWatchesTest]. Its dial is not in the
            // picture, because the hands are already telling that half of
            // the story on the card that replaced it.
            val picture = (app as MainActivity).picturesForTest().firstOrNull { it.tag == "card" }
            assertTrue("the card must still be on screen, fading", picture != null && picture.alpha > 0.9f)
            val drawn = picture!!.drawable
            val map = android.graphics.Bitmap.createBitmap(
                drawn.intrinsicWidth, drawn.intrinsicHeight, android.graphics.Bitmap.Config.ARGB_8888
            )
            drawn.setBounds(0, 0, map.width, map.height)
            drawn.draw(android.graphics.Canvas(map))
            assertEquals(
                "but not its dial, or the hands appear twice",
                0, map.getPixel(map.width / 2, map.height / 2) ushr 24
            )
            org.robolectric.shadows.ShadowLooper.idleMainLooper(
                2, java.util.concurrent.TimeUnit.SECONDS
            )
            assertTrue("and it is gone once the fade is over", (app as MainActivity).picturesForTest().isEmpty())
            assertEquals(View.GONE, app.card(R.id.clock_container).visibility)
        }
    }

    /**
     * And coming back, the crown comes with them.
     *
     * The dial being left is not on screen to fade anything, so the clock
     * inherits its crown and dissolves it in place. That is asked of the
     * outgoing dial — "did you have one?" — and it was being asked after
     * the outgoing dial had already been told to take it off, so the answer
     * was always no and the whole mechanism sat there doing nothing.
     */
    @Test
    fun `and coming back the clock wears the crown it inherited`() {
        onApp { app ->
            app.press(R.id.to_stopwatch_button)
            assertTrue("the stopwatch wears one", app.stopwatch().isCrownShowing())

            app.press(R.id.stopwatch_back_button)

            assertFalse("the clock has no crown of its own", app.clock().chronoButtons)
            assertTrue(
                "but it must be wearing the one it was handed, and fading it",
                app.clock().isCrownShowing()
            )
        }
    }

    /**
     * And it comes back whole.
     *
     * The dial is hidden out from under the card being left so that the
     * hands are not drawn twice; nothing else puts it back, so without a
     * line to do so the second visit to the clock is an empty card with a
     * date on it.
     */
    @Test
    fun `and the clock is whole again when you return to it`() {
        onApp { app ->
            app.press(R.id.to_stopwatch_button)
            assertEquals(View.GONE, app.card(R.id.clock_container).visibility)

            app.press(R.id.stopwatch_back_button)

            assertEquals("the dial has to come back", View.VISIBLE, app.clock().visibility)
            assertEquals(View.VISIBLE, app.card(R.id.clock_container).visibility)
        }
    }

    /**
     * Going diagonally to the countdown must not bring the alarms up on the
     * way.
     *
     * "Which card is being left" was asked after the pager had already
     * moved, so on a diagonal it answered with whichever card of the old
     * row lives on the *new* page — the alarms, which had never been on
     * screen. They flashed up for a frame and then politely faded away.
     */
    @Test
    fun `going to the countdown does not flash the alarms`() {
        onApp { app ->
            app.press(R.id.to_countdown_button)

            assertEquals(Cards.PAGE_RIGHT, app.pager().currentItem)
            assertEquals(View.VISIBLE, app.card(R.id.countdown_container).visibility)
            assertEquals(
                "the alarms were never on screen and must not appear now",
                View.GONE, app.card(R.id.alarms_container).visibility
            )
            // And the clock is put away rather than left dissolving: its
            // page has been scrolled off, so a fade there plays to nobody —
            // but you can swipe straight back onto it, and finding a card
            // half faded out is worse than finding it gone.
            assertEquals(
                "nothing should be left fading on the page we left",
                View.GONE, app.card(R.id.clock_container).visibility
            )
        }
    }

    /**
     * The bottom row is two cards wide and the pager is three, so there is
     * a page under it with nothing on it. Swallowing the gesture in the
     * dial did not stop the pager reaching it: by the time a swipe has been
     * recognised the pager has been dragging for a while.
     */
    @Test
    fun `there is no dragging onto the empty page below the calendar`() {
        onApp { app ->
            assertTrue("the middle row is three wide", app.pager().isUserInputEnabled)
            app.press(R.id.to_stopwatch_button)
            assertFalse(
                "the bottom row is not, so it must not be draggable",
                app.pager().isUserInputEnabled
            )
        }
    }

    /** Sideways along the bottom row still works, by the dial's own hand. */
    @Test
    fun `the stopwatch and the countdown are one move apart`() {
        onApp { app ->
            app.press(R.id.to_stopwatch_button)
            app.press(R.id.to_countdown_button)
            assertEquals(Cards.PAGE_RIGHT, app.pager().currentItem)
            assertEquals(View.VISIBLE, app.card(R.id.countdown_container).visibility)
        }
    }

    /**
     * And by swiping, which is the whole point of putting them side by
     * side — driven through the dial's own callback, because the button
     * and the swipe are two different paths to the same place and testing
     * one of them says nothing about the other.
     */
    @Test
    fun `and one swipe apart`() {
        onApp { app ->
            app.press(R.id.to_stopwatch_button)
            // Finger to the left: the card to the right comes over.
            val handled = app.stopwatch().onHorizontalSwipe?.invoke(false)
            assertEquals(true, handled)
            assertEquals(Cards.PAGE_RIGHT, app.pager().currentItem)
        }
    }

    /** The other way there is nothing, and the swipe dies where it is. */
    @Test
    fun `and a swipe off the far side of the stopwatch goes nowhere`() {
        onApp { app ->
            app.press(R.id.to_stopwatch_button)
            val handled = app.stopwatch().onHorizontalSwipe?.invoke(true)
            assertEquals("swallowed rather than passed on", true, handled)
            assertEquals("and nothing moved", Cards.PAGE_HOME, app.pager().currentItem)
        }
    }

    /**
     * The hourglass stands beside the sundial, a page to its right, and its
     * button gets there the way a swipe does: the page turns, and nothing
     * slides up or down.
     *
     * It used to be above the clock, and arrived from above, sliding — the
     * jump in and out that the owner of the app asked to be rid of. The
     * clock stays where it is, on its own page.
     */
    @Test
    fun `the hourglass arrives from the side, a page over`() {
        onTheSundial { app ->
            app.press(R.id.mode_button)
            assertEquals(Cards.positionOf(Cards.PAGE_RIGHT, Face.SUNDIAL), app.pager().currentItem)
            assertEquals(View.VISIBLE, app.card(R.id.hourglass_container).visibility)
            assertEquals(
                "it travels across with its page, not down",
                0f, app.card(R.id.hourglass_container).translationY, 0f
            )
            org.robolectric.shadows.ShadowLooper.idleMainLooper(
                1, java.util.concurrent.TimeUnit.SECONDS
            )
            assertEquals(View.VISIBLE, app.card(R.id.clock_container).visibility)
        }
    }

    /**
     * A move that changes the page and the row at once is a cut: the card
     * asked for is simply there, and nothing else on its page is seen on
     * its way out.
     *
     * Reported from a phone as the hourglass glitching and flickering
     * when coming back from the weather. The pager had already taken the
     * weather away, and the clock's page was rearranging itself in full
     * view: the card of the row being left — the sand, above the clock —
     * sliding off the top while the clock slid in under it. The same
     * going the other way, with the month page under the weather.
     */
    @Test
    fun `to the weather and back is a cut, with no other card on its way out`() {
        androidx.preference.PreferenceManager
            .getDefaultSharedPreferences(androidx.test.core.app.ApplicationProvider.getApplicationContext())
            .edit().putBoolean(Prefs.OVERLAY_ASKED, true).putBoolean(Prefs.FACE_ASKED, true)
            .putBoolean(Prefs.WEATHER, true).commit()
        onApp { app ->
            val main = app as MainActivity
            org.robolectric.shadows.ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS)
            main.goToForTest(Card.WEATHER)
            // In the same frame, before anything has had time to move.
            assertEquals(Cards.PAGE_LEFT, app.pager().currentItem)
            assertEquals(View.VISIBLE, app.card(R.id.weather_container).visibility)
            assertEquals("the weather slid in over the month", 0f, app.card(R.id.weather_container).translationY, 0f)
            assertEquals("the month page was still under the weather", View.GONE, app.card(R.id.calendar_container).visibility)
            org.robolectric.shadows.ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS)
            main.goToForTest(Card.CLOCK)
            assertEquals(Cards.PAGE_HOME, app.pager().currentItem)
            assertEquals(View.VISIBLE, app.card(R.id.clock_container).visibility)
            assertEquals("the clock slid in from below", 0f, app.card(R.id.clock_container).translationY, 0f)
            for (id in listOf(R.id.hourglass_container, R.id.stopwatch_container)) {
                assertEquals("another card of the clock's page was on its way out", View.GONE, app.card(id).visibility)
            }
        }
    }

    /**
     * And the same from a clock with no hands to a countdown on the next
     * page: the alarms, which live above the countdown, are not seen
     * leaving.
     */
    @Test
    fun `from the digits to the countdown is a cut too`() {
        androidx.preference.PreferenceManager
            .getDefaultSharedPreferences(androidx.test.core.app.ApplicationProvider.getApplicationContext())
            .edit().putBoolean(Prefs.OVERLAY_ASKED, true).putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.DIGITAL.key).commit()
        onApp { app ->
            val main = app as MainActivity
            org.robolectric.shadows.ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS)
            main.goToForTest(Card.REVERSE)
            assertTrue(main.cardShowingForTest(Card.REVERSE))
            assertEquals("the countdown slid in", 0f, app.card(R.id.countdown_container).translationY, 0f)
            assertEquals("the alarms were seen leaving", View.GONE, app.card(R.id.alarms_container).visibility)
        }
    }
}
