package com.em87.weirdclock

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.viewpager2.widget.ViewPager2
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * The app opens on the clock, and makes nothing else before it is seen.
 *
 * The calendar's page and the alarms' were made with the clock's, all three
 * before the first frame, and nine tenths of that work was theirs. They come
 * after it now, by themselves or as soon as anything wants them — and what
 * wants them is what is tried here, for a page that is not there when it is
 * asked for is a swipe onto nothing.
 *
 * What there is at the first frame is looked at as it is drawn, from the
 * screen's own tree: everything after it has happened by the time a test
 * gets hold of a screen that is up.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-notnight-hdpi")
class ClockFirstTest {

    private val context: Application get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)
    private var watching: Application.ActivityLifecycleCallbacks? = null

    @After
    fun clean() {
        watching?.let { context.unregisterActivityLifecycleCallbacks(it) }
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    private fun idle(ms: Long = 1000) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun settle(face: Face) {
        prefs.edit().clear().putBoolean(Prefs.OVERLAY_ASKED, true).putBoolean(Prefs.FACE_ASKED, true).putString(Prefs.FACE, face.key).commit()
        AlarmStore.forget()
        AlarmStore.all(context).apply { clear(); add(Alarm(id = 1, hour = 7, minute = 15, enabled = true, sound = Prefs.ALARM_SOUND_BELLS)) }
        AlarmStore.save(context)
    }

    /** The app opened, and [seen] told of it as its first frame is drawn. */
    private fun opened(intent: Intent? = null, saved: Bundle? = null, seen: (MainActivity) -> Unit = {}, look: (MainActivity) -> Unit) {
        var first = true
        val watcher = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: Activity, saved: Bundle?) {
                a.window.decorView.viewTreeObserver.addOnPreDrawListener {
                    if (first) {
                        first = false
                        seen(a as MainActivity)
                    }
                    true
                }
            }
            override fun onActivityStarted(a: Activity) = Unit
            override fun onActivityResumed(a: Activity) = Unit
            override fun onActivityPaused(a: Activity) = Unit
            override fun onActivityStopped(a: Activity) = Unit
            override fun onActivitySaveInstanceState(a: Activity, out: Bundle) = Unit
            override fun onActivityDestroyed(a: Activity) = Unit
        }
        context.registerActivityLifecycleCallbacks(watcher)
        watching = watcher
        Robolectric.buildActivity(MainActivity::class.java, intent).use { c ->
            if (saved == null) c.setup() else c.setup(saved)
            assertFalse("no frame was drawn", first)
            look(c.get())
        }
        context.unregisterActivityLifecycleCallbacks(watcher)
        watching = null
    }

    private fun clock(app: MainActivity): View? = app.findViewById(R.id.clock_container)
    private fun calendar(app: MainActivity): View? = app.findViewById(R.id.calendar_container)
    private fun alarms(app: MainActivity): View? = app.findViewById(R.id.alarms_container)

    @Test
    fun `the clock is seen before the calendar and the alarms are made, and then they are`() {
        for (face in Face.entries) {
            settle(face)
            opened(seen = { app ->
                assertNotNull("$face: the first frame is not the clock", clock(app))
                assertTrue("$face: the clock has no size in it", clock(app)!!.width > 0)
                assertNull("$face: the calendar was made before the clock was seen", calendar(app))
                assertNull("$face: and the alarms", alarms(app))
            }) { app ->
                assertNotNull("$face: no calendar", calendar(app))
                assertNotNull("$face: no alarms", alarms(app))
                assertEquals("$face: the pager does not keep them", 2, app.findViewById<ViewPager2>(R.id.pager).offscreenPageLimit)
                assertTrue("$face: still on the clock", app.showingCardForTest() == Card.CLOCK)
                if (Card.ALARM in face.cards) {
                    val list = app.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.alarms_recycler)
                    assertEquals("$face: the alarm's card is not in the list", 1, list.childCount)
                }
            }
        }
    }

    /** A finger down before they are made has them made there and then: the swipe it may be the start of finds them. */
    @Test
    fun `a finger on the glass does not wait for them`() {
        settle(Face.ANALOG)
        opened(seen = { app ->
            assertNull(calendar(app))
            // Behind this frame, and before what is waiting for it.
            android.os.Handler(Looper.getMainLooper()).postAtFrontOfQueue {
                assertNull("made before the finger", app.findViewById<View>(R.id.calendar_container))
                val down = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 300f, 600f, 0)
                app.dispatchTouchEvent(down)
                down.recycle()
                assertEquals("the pager does not keep them", 2, app.findViewById<ViewPager2>(R.id.pager).offscreenPageLimit)
                // And laid out, cards and all, before the pager has had them:
                // which is most of the work, and would be all in one frame.
                assertEquals("the alarms' cards are left to the frame that shows them", 1, app.alarmsListForTest()!!.childCount)
                touched = true
            }
        }) { app ->
            assertTrue("the finger was never down", touched)
            assertNotNull(calendar(app))
            assertNotNull(alarms(app))
        }
    }

    private var touched = false

    /** Asked for as it is opened, a card is made when it is gone to, and is dressed. */
    @Test
    fun `a card asked for as the app opens is there`() {
        for ((extra, card, id) in listOf(
            Triple(MainActivity.EXTRA_OPEN_ALARMS, Card.ALARM, R.id.alarms_container),
            Triple(MainActivity.EXTRA_OPEN_CALENDAR, Card.CALENDAR, R.id.calendar_container),
            Triple(MainActivity.EXTRA_OPEN_TIMER, Card.REVERSE, R.id.countdown_container)
        )) {
            settle(Face.ANALOG)
            prefs.edit().putBoolean(Prefs.TIMER_ON_DIAL, true).commit()
            opened(Intent(context, MainActivity::class.java).putExtra(extra, true)) { app ->
                idle()
                assertEquals("asked for the $card", card, app.showingCardForTest())
                assertTrue("the $card is not on the screen", app.findViewById<View>(id).isShown)
                assertEquals(View.VISIBLE, app.findViewById<View>(id).visibility)
            }
        }
    }

    /** On its side, left beside the alarms, they are on the clock's own card: they are there from the first. */
    @Test
    @Config(sdk = [33], qualifiers = "w891dp-h411dp-land-notnight-hdpi")
    fun `on its side the alarms beside the dial are in the first frame`() {
        settle(Face.ANALOG)
        prefs.edit().putInt(Prefs.EXHIBIT_STAND, Stage.DIAL_AND_ALARMS).commit()
        opened(seen = { app ->
            assertTrue("not put up", app.exhibitForTest())
            val alarms = alarms(app)
            assertNotNull("no alarms beside the dial", alarms)
            assertTrue("not lent to the clock's card", alarms!!.parent === clock(app))
            assertNull("the calendar was made before the clock was seen", calendar(app))
        }) { app ->
            assertNotNull(calendar(app))
        }
    }

    /** Given back at another card — the night having come, say — the clock's page is made too: the others are dressed after it. */
    @Test
    fun `given back at the calendar, the calendar is dressed as the clock is`() {
        settle(Face.ANALOG)
        prefs.edit().putString(Prefs.THEME, "ivory").commit()
        val saved = Bundle()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            c.get().goToForTest(Card.CALENDAR)
            idle()
            c.saveInstanceState(saved)
        }
        opened(saved = saved, seen = { app ->
            assertEquals("not given back where it was", Card.CALENDAR, app.showingCardForTest())
            val month = app.findViewById<CalendarPageView>(R.id.calendar_view)
            assertNotNull("the first frame is not the calendar", month)
            assertEquals("the calendar is seen undressed", ClockThemes.resolve(context, "ivory"), month.theme)
        }) { app ->
            assertEquals("the calendar is not dressed", app.clockForTest().theme, app.findViewById<CalendarPageView>(R.id.calendar_view).theme)
            assertNotNull("no alarms", alarms(app))
        }
    }

    /** Laid out behind the settings, where nobody is waiting, all of it is made at once: there is no first frame to wait for. */
    @Test
    fun `laid out unseen, every page is made`() {
        settle(Face.ANALOG)
        val c = Robolectric.buildActivity(MainActivity::class.java).create()
        val app = c.get()
        assertNull(calendar(app))
        app.layOutUnseen()
        assertNotNull("no calendar", calendar(app))
        assertNotNull("no alarms", alarms(app))
        assertTrue("the alarms have no size", alarms(app)!!.width > 0)
        c.destroy()
    }
}
