package com.em87.weirdclock

import android.content.Intent
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * A clock on the home screen opens the clock.
 *
 * Reported from a phone: the digits' widget opened the app on the digits,
 * and on their calendar — because that is where the app had been left.
 * Left on the alarms, any widget opened the alarms. A widget that is a
 * picture of a clock is a door to the clock, whatever card the app was
 * last looking at.
 *
 * Followed from the press itself: the picture the launcher is handed is
 * pressed, and what it starts is what the app is given.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetToTheClockTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @Before
    fun clean() {
        settled(Face.ANALOG)
    }

    @After
    fun cleanAgain() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    private fun settled(face: Face) {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, face.key)
            .commit()
        AlarmStore.forget()
    }

    private fun idle() = Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))

    /**
     * What pressing the clock widget of [kind] starts: the picture the
     * launcher would show, pressed where the clock is.
     */
    private fun pressed(kind: WidgetKind): Intent {
        Shadows.shadowOf(context as android.app.Application).clearNextStartedActivities()
        val views = ClockWidgetProvider.viewsForTest(context, 7, kind.pinned)
        val root = views.apply(context, android.widget.FrameLayout(context))
        // Whichever of the two the face uses is the one that is showing.
        val clock = listOf(R.id.widget_analog_clock, R.id.widget_digital_clock)
            .map { root.findViewById<View>(it) }
            .first { it.visibility == View.VISIBLE }
        clock.performClick()
        val started = Shadows.shadowOf(context as android.app.Application).nextStartedActivity
        assertNotNull("pressing the $kind widget started nothing", started)
        return started
    }

    private val clocks = listOf(
        WidgetKind.FOLLOWING, WidgetKind.DIAL, WidgetKind.DIGITS, WidgetKind.SUNDIAL, WidgetKind.GLOBE
    )

    /** The face a widget of [kind] shows, on a phone that keeps [stored]. */
    private fun faceOf(kind: WidgetKind, stored: Face): Face = kind.pinned ?: stored

    @Test
    fun `a clock widget pressed with the app left on another card opens the clock`() {
        for (kind in clocks) for (left in listOf(Card.CALENDAR, Card.ALARM, Card.HOURGLASS)) {
            val stored = faceOf(kind, Face.ANALOG)
            // Each face's own cards: the sundial has no alarms, and only
            // the sundial has sand.
            if (left !in stored.cards) continue
            settled(stored)
            Robolectric.buildActivity(MainActivity::class.java).use { c ->
                c.setup()
                idle()
                val app = c.get()
                app.goToForTest(left)
                idle()
                assertEquals("$kind: the app was not on the $left", left, app.showingCardForTest())
                // Home, and the widget pressed: back in front, and then
                // the request, between a pause and a resume.
                c.pause().stop()
                c.restart().start().resume().pause()
                c.newIntent(pressed(kind))
                c.resume()
                idle()
                assertEquals("the $kind widget pressed with the app left on the $left", Card.CLOCK, c.get().showingCardForTest())
            }
        }
    }

    /**
     * A widget that lends its face to a phone that keeps another one is
     * a screen built again for that face — and what a screen built again
     * is given back is where its pages were, which was the calendar. The
     * request is the last one a phone hands the screen it rebuilds, which
     * is what is done here: the request the screen was opened with is
     * made into the widget's, and then handed over.
     */
    @Test
    fun `a widget that lends its face opens that face's clock, not the card it was left on`() {
        for (kind in listOf(WidgetKind.DIGITS, WidgetKind.SUNDIAL, WidgetKind.GLOBE)) {
            settled(Face.ANALOG)
            val request = Intent(context, MainActivity::class.java)
            Robolectric.buildActivity(MainActivity::class.java, request).use { c ->
                c.setup()
                idle()
                c.get().goToForTest(Card.CALENDAR)
                idle()
                assertEquals(Card.CALENDAR, c.get().showingCardForTest())
                c.pause().stop()
                c.restart().start().resume().pause()
                request.replaceExtras(pressed(kind))
                c.newIntent(request)
                c.resume()
                idle()
                val app = c.get()
                assertEquals("the $kind widget lent no face", kind.pinned, app.faceForTest())
                assertEquals("the $kind widget pressed with the dial left on its calendar", Card.CLOCK, app.showingCardForTest())
                // And the request is answered once: built again for any
                // other reason, the screen stays on the card it is on.
                app.goToForTest(Card.CALENDAR)
                idle()
                c.recreate()
                idle()
                assertEquals("built again, the $kind visit went back to the clock", Card.CALENDAR, c.get().showingCardForTest())
            }
        }
    }

    /** The weather's picture on the home screen, pressed; and the planets'. */
    private fun weatherPressed(): Intent = pressed(WeatherWidgetProvider.viewsForTest(context, 1), R.id.widget_weather_image)

    private fun planetsPressed(): Intent = pressed(OrreryWidgetProvider.viewsForTest(context, 1), R.id.widget_orrery_image)

    private fun pressed(views: android.widget.RemoteViews, id: Int): Intent {
        Shadows.shadowOf(context as android.app.Application).clearNextStartedActivities()
        views.apply(context, android.widget.FrameLayout(context)).findViewById<View>(id).performClick()
        return Shadows.shadowOf(context as android.app.Application).nextStartedActivity
    }

    /**
     * "Sigue habiendo fallo entrando por widget si el reloj está
     * seleccionado en otro modo": the weather has its card on the dial and
     * nowhere else, and a phone that keeps the digits, the sundial or the
     * world was opened by the weather's picture on whatever it had last been
     * looking at. It lends the dial for the visit, as the solar system's
     * lends the world; and the clock that was chosen is there again after it.
     */
    @Test
    fun `the weather's picture opens the weather whichever clock is kept`() {
        for (stored in Face.entries) {
            settled(stored)
            Robolectric.buildActivity(MainActivity::class.java, weatherPressed()).use { c ->
                c.setup()
                idle()
                assertEquals("with the app shut, on a phone that keeps the $stored", Card.WEATHER, c.get().showingCardForTest())
            }
            for (left in stored.cards) {
                settled(stored)
                val request = Intent(context, MainActivity::class.java)
                Robolectric.buildActivity(MainActivity::class.java, request).use { c ->
                    c.setup()
                    idle()
                    c.get().goToForTest(left)
                    idle()
                    // In by a request, as a phone hands it on from Android 9: before the screen is in front. The
                    // one it has is the one a screen built again is given, with whatever has been done to it.
                    fun enter(asked: Intent) {
                        c.pause().stop()
                        idle()
                        c.restart().start()
                        request.replaceExtras(asked.extras ?: android.os.Bundle())
                        c.newIntent(request)
                        c.resume()
                        idle()
                    }
                    enter(weatherPressed())
                    assertEquals("the $stored left on the $left", Card.WEATHER, c.get().showingCardForTest())
                    assertEquals("the clock that is kept was changed", stored, Face.of(prefs))
                    // And once: left on the clock, and built again, it is not sent to the weather.
                    c.get().goToForTest(Card.CLOCK)
                    idle()
                    c.recreate()
                    idle()
                    assertEquals("built again, the $stored was sent back to the weather", Card.CLOCK, c.get().showingCardForTest())
                    enter(MainActivity.door(context))
                    assertEquals("the visit goes on after it is over", stored, c.get().faceForTest())
                }
            }
        }
    }

    /**
     * On a phone that keeps the dial it goes straight there, and not to the
     * clock first and from it to the weather.
     */
    @Test
    fun `where the dial is kept the weather comes without the clock before it`() {
        val request = Intent(context, MainActivity::class.java)
        Robolectric.buildActivity(MainActivity::class.java, request).use { c ->
            c.setup()
            idle()
            c.get().goToForTest(Card.ALARM)
            idle()
            val by = mutableListOf<Int>()
            c.get().findViewById<androidx.viewpager2.widget.ViewPager2>(R.id.pager)
                .registerOnPageChangeCallback(object : androidx.viewpager2.widget.ViewPager2.OnPageChangeCallback() {
                    override fun onPageSelected(position: Int) {
                        by += Cards.pageAt(position, Face.ANALOG)
                    }
                })
            request.replaceExtras(weatherPressed().extras!!)
            by.clear()
            c.newIntent(request)
            idle()
            assertEquals(Card.WEATHER, c.get().showingCardForTest())
            assertEquals("the pages it went by", listOf(Card.WEATHER.page), by)
        }
    }

    /**
     * And pressed just as night falls, with the screen being built again:
     * by the new one, which is given back the page and not the card.
     */
    @Test
    fun `a screen on its way out leaves the weather to the next`() {
        val request = Intent(context, MainActivity::class.java)
        Robolectric.buildActivity(MainActivity::class.java, request).use { c ->
            c.setup()
            idle()
            val was = c.get()
            was.askToBeRebuiltForTest("night")
            request.replaceExtras(weatherPressed().extras!!)
            c.newIntent(request)
            idle()
            assertTrue("it was not built again", c.get() !== was)
            assertEquals(Card.WEATHER, c.get().showingCardForTest())
        }
    }

    /**
     * After the planets, seen by their widget, and home again, a phone that
     * keeps the digits was opened by its icon on the month: the card the
     * month has in common with them. A visit that is over is over whole, and
     * it is the clock. But for something that asks for a card of its own.
     */
    @Test
    fun `after a visit it is opened by its icon on the clock`() {
        for (stored in listOf(Face.DIGITAL, Face.SUNDIAL, Face.ANALOG)) for (forTheAlarms in listOf(false, true)) {
            if (forTheAlarms && Card.ALARM !in stored.cards) continue
            settled(stored)
            val request = Intent(context, MainActivity::class.java)
            Robolectric.buildActivity(MainActivity::class.java, request).use { c ->
                c.setup()
                idle()
                fun back(asked: Intent?) {
                    c.pause().stop()
                    idle()
                    c.restart().start()
                    asked?.let {
                        request.replaceExtras(it.extras ?: android.os.Bundle())
                        c.newIntent(request)
                    }
                    c.resume()
                    idle()
                }
                back(planetsPressed())
                assertEquals(Face.HEMISPHERE to Card.CALENDAR, c.get().faceForTest() to c.get().showingCardForTest())
                back(if (forTheAlarms) MainActivity.door(context).putExtra(MainActivity.EXTRA_OPEN_ALARMS, true) else null)
                assertEquals(stored, c.get().faceForTest())
                assertEquals("the $stored, after the planets", if (forTheAlarms) Card.ALARM else Card.CLOCK, c.get().showingCardForTest())
                // And left on a card of its own, that is where it is: this is no visit.
                c.get().goToForTest(Card.CALENDAR)
                idle()
                back(null)
                assertEquals(Card.CALENDAR, c.get().showingCardForTest())
            }
        }
    }

    /** A phone throws a clock in the background away most days, and brings it back with the request it was first opened with: which was answered then. */
    @Test
    fun `brought back days after it was opened by the weather, it is the clock that is kept`() {
        for (stored in listOf(Face.ANALOG, Face.DIGITAL)) {
            settled(stored)
            val was = android.os.Bundle()
            val asked = weatherPressed()
            Robolectric.buildActivity(MainActivity::class.java, Intent(asked)).use { c ->
                c.setup()
                idle()
                assertEquals(Card.WEATHER, c.get().showingCardForTest())
                c.pause().stop()
                idle()
                // In by its icon: the visit is over.
                c.restart().start().resume()
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))
                assertEquals(stored, c.get().faceForTest())
                c.get().goToForTest(Card.CLOCK)
                idle()
                c.pause().saveInstanceState(was).stop()
            }
            Robolectric.buildActivity(MainActivity::class.java, Intent(asked)).use { c ->
                c.setup(was)
                idle()
                assertEquals("brought back on another clock", stored, c.get().faceForTest())
                assertEquals("the $stored, brought back, was sent to the weather again", Card.CLOCK, c.get().showingCardForTest())
            }
        }
    }

    /**
     * The widgets that ask for a card of their own still have it: the
     * weather, the countdown, the solar system. Only a picture of a
     * clock means the clock.
     */
    @Test
    fun `the widgets that ask for a card are not sent to the clock`() {
        settled(Face.HEMISPHERE)
        val asks = mapOf(
            Card.WEATHER to Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_WEATHER, true),
            Card.CALENDAR to Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_SKY, true)
                .putExtra(MainActivity.EXTRA_SHOW_FACE, Face.HEMISPHERE.key)
        )
        for ((card, asked) in asks) {
            Robolectric.buildActivity(MainActivity::class.java).use { c ->
                c.setup()
                idle()
                c.get().goToForTest(Card.ALARM)
                idle()
                c.newIntent(asked)
                idle()
                if (card in c.get().faceForTest().cards) {
                    assertEquals("asked for the $card", card, c.get().showingCardForTest())
                }
            }
        }
        // And none of the clocks' requests asks for anything but the clock.
        for (kind in clocks) {
            val asked = pressed(kind)
            assertTrue("the $kind widget does not ask for the clock", asked.getBooleanExtra(MainActivity.EXTRA_OPEN_CLOCK, false))
            for (other in listOf(MainActivity.EXTRA_OPEN_ALARMS, MainActivity.EXTRA_OPEN_CALENDAR, MainActivity.EXTRA_OPEN_SKY, MainActivity.EXTRA_OPEN_TIMER, MainActivity.EXTRA_OPEN_WEATHER)) {
                assertFalse("the $kind widget asks for $other", asked.getBooleanExtra(other, false))
            }
        }
    }
}
