package com.em87.weirdclock

import android.view.WindowManager
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Which cards are allowed to keep the screen alight.
 *
 * The clock is a bedside clock, so it holds the screen: a face that goes
 * black after thirty seconds is not a clock you can look at in the night.
 * Nothing else has that claim, and the flag used to be set once when the
 * app opened and never cleared — so the calendar, the alarm list and an
 * idle stopwatch all burned the screen too.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenAwakeTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    /**
     * The hour it is right now, so a night window can be built around it.
     *
     * Nights wrap and cannot cover a whole day — dragging the two pins
     * together means "no night", which is the sensible reading of them —
     * so a test that wants it to be night has to say when now is.
     */
    private fun thisHour(): Int =
        java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)

    @Before
    fun wipe() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .commit()
    }

    private fun MainActivity.holdsTheScreen(): Boolean =
        (window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0

    @Test
    fun `the clock holds the screen`() {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            c.get().showCardForTest(Card.CLOCK)
            assertTrue("a bedside clock that goes dark is not one", c.get().holdsTheScreen())
        }
    }

    /** And every card that is not the clock lets it sleep. */
    @Test
    fun `the other cards let the screen sleep`() {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            for (card in listOf(Card.CALENDAR, Card.ALARM, Card.STOPWATCH, Card.REVERSE)) {
                c.get().showCardForTest(card)
                assertFalse(
                    "$card kept the screen burning with nothing running on it",
                    c.get().holdsTheScreen()
                )
            }
        }
    }

    /**
     * A running countdown earns it back, because you are watching it.
     *
     * The distinction the old code could not make: the card is the same
     * card either way, and what changes is whether there is anything on it
     * worth looking at.
     */
    @Test
    fun `a running countdown holds the screen and a finished one lets go`() {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            c.get().showCardForTest(Card.REVERSE)
            assertFalse(c.get().holdsTheScreen())
            c.get().startCountdownForTest(3 * 60_000L)
            c.get().showCardForTest(Card.REVERSE)
            assertTrue("a countdown you are watching went dark", c.get().holdsTheScreen())
        }
    }

    /** Leaving the clock for another card gives the screen back. */
    @Test
    fun `walking away from the clock gives the screen back`() {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            c.get().showCardForTest(Card.CLOCK)
            assertTrue(c.get().holdsTheScreen())
            c.get().showCardForTest(Card.CALENDAR)
            assertFalse("the flag was set once and never cleared", c.get().holdsTheScreen())
        }
    }

    /**
     * Night mode reaches the calendar, not only the dial.
     *
     * The dial dims and the calendar did not: the ring round today and the
     * month chevrons are drawn in the theme's accent colour, and on a card
     * turned down to thirty per cent they sat there at full strength.
     */
    @Test
    fun `the calendar is dimmed at night with everything else`() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putBoolean(Prefs.NIGHT_DIM, true)
            // Anchored on the hour this test is running in, and two hours
            // long. Zero to twenty-three looks like the whole day and is
            // twenty-three twenty-fourths of it: the hour from eleven at
            // night to midnight falls outside, so this passed for years and
            // failed for one hour every evening.
            .putInt(Prefs.NIGHT_FROM, thisHour())
            .putInt(Prefs.NIGHT_TO, (thisHour() + 2) % 24)
            .commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            c.get().showCardForTest(Card.CALENDAR)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            val theme = c.get().calendarThemeForTest()
            org.junit.Assert.assertNotNull("the calendar was never built", theme)
            assertTrue("the calendar kept the daylight theme at night", theme!!.dimmed)
        }
    }

    /**
     * And the page the dial sits on goes down with it.
     *
     * Night mode dropped the clock to thirty per cent and left the sheet of
     * paper it lies on at full brightness — which in light mode is most of
     * the screen, and is the whole thing night mode exists to prevent.
     */
    @Test
    fun `the page behind the dial is dimmed too`() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit().clear().putBoolean(Prefs.OVERLAY_ASKED, true)
                            .putBoolean(Prefs.FACE_ASKED, true).commit()
        val byDay = Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            c.get().surroundColourForTest()
        }
        prefs.edit()
            .putBoolean(Prefs.NIGHT_DIM, true)
            // Anchored on the hour this test is running in, and two hours
            // long. Zero to twenty-three looks like the whole day and is
            // twenty-three twenty-fourths of it: the hour from eleven at
            // night to midnight falls outside, so this passed for years and
            // failed for one hour every evening.
            .putInt(Prefs.NIGHT_FROM, thisHour())
            .putInt(Prefs.NIGHT_TO, (thisHour() + 2) % 24)
            .commit()
        var pageByDay = 0
        var pageByNight = 0
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            // The page the dial lies on, by day.
            prefs.edit().putBoolean(Prefs.NIGHT_DIM, false).commit()
            c.setup()
            pageByDay = c.get().pageGroundForTest()
        }
        prefs.edit().putBoolean(Prefs.NIGHT_DIM, true).commit()
        val byNight = Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            pageByNight = c.get().pageGroundForTest()
            c.get().surroundColourForTest()
        }
        fun brightness(c: Int) =
            0.299 * (c shr 16 and 0xFF) + 0.587 * (c shr 8 and 0xFF) + 0.114 * (c and 0xFF)
        assertTrue("no page colour at all", brightness(byDay) > 0)
        assertTrue(
            "the page stayed as bright at night (${brightness(byNight)}) as by day (${brightness(byDay)})",
            brightness(byNight) < brightness(byDay) * 0.5
        )
        // And the pages themselves, which lie over the window: the dimmed
        // dial stood on the page's own pale grey in light mode.
        println("MEASURE the page under the dial: %08x by day, %08x at night".format(pageByDay, pageByNight))
        assertTrue("no page ground at all", brightness(pageByDay) > 0)
        assertTrue(
            "the page under the dial stayed as bright at night (${brightness(pageByNight)}) as by day (${brightness(pageByDay)})",
            brightness(pageByNight) < brightness(pageByDay) * 0.5
        )
    }
}
