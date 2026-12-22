package com.em87.weirdclock

import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A stopwatch run outliving the app.
 *
 * Nothing about it was kept — not the laps, not the accumulated time, not
 * even the fact that it was running. Time something for an hour, let
 * Android reclaim the app while you are in another one, and the run was
 * gone, which is the one thing a stopwatch must never do.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class StopwatchStoreTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @Before
    fun wipe() {
        prefs.edit().clear().commit()
    }

    /** An instant on the clock a stopwatch runs on: it has been going for a while by then. */
    private val began by lazy {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMinutes(5))
        android.os.SystemClock.elapsedRealtime() - 60_000L
    }

    private fun laps(vararg ms: Long) = ms.mapIndexed { i, at ->
        ClockView.LapRecord(at, fake = i == 1, hour = 1f * i, minute = 2f * i, second = 3f * i)
    }

    @Test
    fun `nothing stored is nothing to restore`() {
        assertNull(StopwatchStore.load(context))
    }

    @Test
    fun `a run comes back with its laps`() {
        StopwatchStore.save(context, 90_000L, began, running = true, laps = laps(30_000L, 60_000L))
        val back = StopwatchStore.load(context)
        assertNotNull(back)
        assertEquals(90_000L, back!!.accumMs)
        assertEquals(began, back.startedAt)
        assertTrue(back.running)
        assertEquals(2, back.laps.size)
        assertEquals(60_000L, back.laps[1].ms)
    }

    /**
     * The angles travel with each lap rather than being worked out again
     * from its time. A faked lap is precisely one whose hands disagreed
     * with its number, so deriving the hands from the number would quietly
     * make every restored lap honest.
     */
    @Test
    fun `a faked lap comes back faked, hands and all`() {
        StopwatchStore.save(context, 0L, 0L, running = false, laps = laps(30_000L, 60_000L))
        val back = StopwatchStore.load(context)!!
        assertFalse(back.laps[0].fake)
        assertTrue(back.laps[1].fake)
        assertEquals(1f, back.laps[1].hour, 0.001f)
        assertEquals(2f, back.laps[1].minute, 0.001f)
        assertEquals(3f, back.laps[1].second, 0.001f)
    }

    /**
     * The stopwatch counts on the clock that runs from boot, so after one
     * a stored start time reads as an enormous elapsed stretch. What was
     * already banked is kept and the watch comes back stopped: the missing
     * stretch could only be guessed from the wall clock, which is the one
     * clock on the device a user can move by hand.
     */
    @Test
    fun `a reboot stops the watch but keeps what it had banked`() {
        android.provider.Settings.Global.putInt(context.contentResolver, android.provider.Settings.Global.BOOT_COUNT, 7)
        StopwatchStore.save(context, 90_000L, began, running = true, laps = laps(30_000L))
        android.provider.Settings.Global.putInt(context.contentResolver, android.provider.Settings.Global.BOOT_COUNT, 8)

        val back = StopwatchStore.load(context)!!
        assertFalse("it cannot know how long it ran", back.running)
        assertEquals("but it knows what it had", 90_000L, back.accumMs)
        assertEquals("and the laps are facts", 1, back.laps.size)
    }

    /**
     * And the phone's clock put right, or wrong, is not a reboot. When
     * the phone was started used to be worked out from what its clock
     * said, and a clock moved by more than five seconds was a phone that
     * had been started at another time: the watch came back stopped, with
     * everything since the last push gone from it.
     */
    @Test
    fun `the phone's own clock moved is not a reboot`() {
        StopwatchStore.save(context, 90_000L, began, running = true, laps = laps(30_000L))
        // What the same phone, an hour out, would have written there.
        val key = "stopwatch_boot_at"
        prefs.edit().putLong(key, prefs.getLong(key, 0L) - 3_600_000L).commit()

        val back = StopwatchStore.load(context)!!
        assertTrue("stopped, for the phone's clock having been moved", back.running)
        assertEquals(began, back.startedAt)
    }

    /** One written by the version before this, which did not count the starts: gone on with, unless the clock it was started on says otherwise. */
    @Test
    fun `a run from before the starts were counted goes on`() {
        val now = android.os.SystemClock.elapsedRealtime()
        StopwatchStore.save(context, 90_000L, now, running = true, laps = laps(30_000L))
        prefs.edit().remove("stopwatch_boots").commit()
        assertTrue(StopwatchStore.load(context)!!.running)
        // Started later than now is on that clock: it has begun again since.
        StopwatchStore.save(context, 90_000L, now + 60_000L, running = true, laps = laps(30_000L))
        prefs.edit().remove("stopwatch_boots").commit()
        assertFalse(StopwatchStore.load(context)!!.running)
    }

    /** A run that cannot be read must not be an app that will not open. */
    @Test
    fun `nonsense in the store is survived`() {
        StopwatchStore.save(context, 5_000L, 0L, running = false, laps = laps(1_000L))
        prefs.edit().putString("stopwatch_laps", "{{{not json").commit()

        val back = StopwatchStore.load(context)!!
        assertEquals(5_000L, back.accumMs)
        assertTrue(back.laps.isEmpty())
    }

    /**
     * And the app actually writes, on its way to the background — the last
     * moment it is certain to be alive, since the system may reclaim it
     * afterwards without another word.
     */
    @Test
    fun `the app writes the run down when it goes away`() {
        Robolectric.buildActivity(MainActivity::class.java).use { controller ->
            controller.setup()
            val app = controller.get()
            app.findViewById<android.widget.ImageButton>(R.id.to_stopwatch_button).performClick()
            app.findViewById<ClockView>(R.id.stopwatch_clock_view).recordLap()

            controller.pause()

            val stored = StopwatchStore.load(context)
            assertNotNull("nothing was written down", stored)
            assertEquals("the lap must have survived", 1, stored!!.laps.size)
        }
    }

    /**
     * And at every push, with the app in front all along: one that falls
     * over there never gets to say goodbye, and the run it was timing went
     * with it.
     */
    @Test
    fun `every push is written down as it is made`() {
        Robolectric.buildActivity(MainActivity::class.java).use { controller ->
            controller.setup()
            val app = controller.get()
            app.goToForTest(Card.STOPWATCH)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
            fun push(key: Int) {
                app.onKeyDown(key, null)
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(3))
            }
            fun kept() = StopwatchStore.load(context)
            push(android.view.KeyEvent.KEYCODE_VOLUME_UP)
            assertTrue("started, and not written down", kept()?.running == true)
            push(android.view.KeyEvent.KEYCODE_VOLUME_DOWN)
            assertEquals("a lap, and not written down", 1, kept()!!.laps.size)
            push(android.view.KeyEvent.KEYCODE_VOLUME_UP)
            assertFalse("stopped, and not written down", kept()!!.running)
            assertEquals(6_000L, kept()!!.accumMs)
            push(android.view.KeyEvent.KEYCODE_VOLUME_DOWN)
            assertNull("back to nought, and what it was reset of still written down", kept())
        }
    }

    /**
     * And the app actually asks. The store working says nothing about
     * anything calling it — which is how the last three regressions got
     * out.
     */
    @Test
    fun `the app picks the run up when it opens`() {
        StopwatchStore.save(context, 42_000L, 0L, running = false, laps = laps(10_000L, 20_000L))

        Robolectric.buildActivity(MainActivity::class.java).use { controller ->
            controller.setup()
            val dial = controller.get().findViewById<ClockView>(R.id.stopwatch_clock_view)
            assertEquals("the laps must be back on the dial", 2, dial.exportLaps().size)
            assertEquals(20_000L, dial.exportLaps()[1].ms)
        }
    }
}
