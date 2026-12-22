package com.em87.weirdclock

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.drawable.BitmapDrawable
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.service.quicksettings.Tile
import android.view.KeyEvent
import android.widget.ImageView
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * A countdown outliving the screen it was started on, and the phone
 * being switched off and on again.
 *
 * One that was running did outlive it, since the shade has it. One stopped
 * half way did not: the dial came back with the five minutes a new one
 * starts with, after nothing more than going into the settings and choosing
 * another clock — while the stopwatch on the card beside it came back to
 * the hundredth. And one running when the phone lost its battery came back
 * running for days: where it ends is written on the clock that counts from
 * when the phone was started, and that clock had started again.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class CountdownStoreTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @Before
    fun wipe() {
        prefs.edit().clear().putBoolean(Prefs.FACE_ASKED, true).putBoolean(Prefs.OVERLAY_ASKED, true).commit()
        started(7)
    }

    /** The phone says it has been started this many times. */
    private fun started(times: Int) {
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, times)
    }

    private fun later(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    /** The app opened, on the countdown's card. */
    private fun open(): ActivityController<MainActivity> =
        Robolectric.buildActivity(MainActivity::class.java).setup().also {
            it.get().goToForTest(Card.REVERSE)
            later(1_000L)
        }

    private fun close(controller: ActivityController<MainActivity>) {
        controller.pause().stop().destroy()
    }

    private fun minutes(n: Long) = n * 60_000L

    @Test
    fun `a countdown stopped half way is there when the app comes back`() {
        val first = open()
        first.get().windCountdownForTest(minutes(10))
        first.get().onKeyDown(KeyEvent.KEYCODE_VOLUME_UP, null)
        later(minutes(3))
        first.get().onKeyDown(KeyEvent.KEYCODE_VOLUME_UP, null)
        val left = first.get().countdownRemainingForTest()
        assertTrue("it did not run: $left", left in minutes(6) until minutes(8))
        // However long the app is away: it is not running.
        close(first)
        later(minutes(40))

        val back = open()
        assertEquals("what was left of it", left, back.get().countdownRemainingForTest())
        assertEquals("what that is drawn against", minutes(10), back.get().countdownForTest()!!.chronoTotal!!.invoke())
        later(minutes(2))
        assertEquals("it came back running", left, back.get().countdownRemainingForTest())
        assertEquals("the length the crown gives back", minutes(10), back.get().lastCountdownForTest())
        // And it is a countdown like any other: it goes on from there.
        back.get().onKeyDown(KeyEvent.KEYCODE_VOLUME_UP, null)
        later(minutes(1))
        assertEquals((left - minutes(1)).toDouble(), back.get().countdownRemainingForTest().toDouble(), 1_000.0)
        close(back)
    }

    /** With the app in front all along, it falls over: nothing was said to it first. */
    @Test
    fun `stopping it is written down there and then`() {
        val first = open()
        first.get().windCountdownForTest(minutes(10))
        first.get().onKeyDown(KeyEvent.KEYCODE_VOLUME_UP, null)
        later(minutes(4))
        first.get().onKeyDown(KeyEvent.KEYCODE_VOLUME_UP, null)
        val left = first.get().countdownRemainingForTest()

        val back = open()
        assertEquals(left, back.get().countdownRemainingForTest())
        close(back)
        // And the same for clearing it: the five minutes a new one starts with.
        first.get().resetCountdownForTest()
        later(3_000L)
        val cleared = open()
        assertEquals(minutes(5), cleared.get().countdownRemainingForTest())
        close(cleared)
        close(first)
    }

    @Test
    fun `a length wound and never started is there too, and a cleared one is not`() {
        val first = open()
        first.get().windCountdownForTest(minutes(12))
        close(first)
        val second = open()
        assertEquals(minutes(12), second.get().countdownRemainingForTest())
        second.get().resetCountdownForTest()
        later(3_000L)
        close(second)
        // Nothing on it: the five minutes a new one starts with.
        val third = open()
        assertEquals(minutes(5), third.get().countdownRemainingForTest())
        close(third)
    }

    @Test
    fun `one still running is taken up where it has got to`() {
        val first = open()
        first.get().windCountdownForTest(minutes(10))
        first.get().onKeyDown(KeyEvent.KEYCODE_VOLUME_UP, null)
        later(minutes(1))
        close(first)
        later(minutes(2))
        val back = open()
        val left = back.get().countdownRemainingForTest()
        assertEquals(minutes(7).toDouble(), left.toDouble(), 5_000.0)
        later(minutes(1))
        assertEquals("it is not running", (left - minutes(1)).toDouble(), back.get().countdownRemainingForTest().toDouble(), 1_000.0)
        close(back)
    }

    /** A minute bought from the shade, with the app closed. */
    @Test
    fun `one the shade has lengthened is taken up as long as it is now`() {
        val first = open()
        first.get().windCountdownForTest(minutes(10))
        first.get().onKeyDown(KeyEvent.KEYCODE_VOLUME_UP, null)
        close(first)
        CountdownService.publish(context, SystemClock.elapsedRealtime() + minutes(11), minutes(11))
        prefs.edit().putString(Prefs.COUNTDOWN_RESULT, CountdownService.RESULT_EXTENDED).commit()
        val back = open()
        assertEquals(minutes(11).toDouble(), back.get().countdownRemainingForTest().toDouble(), 5_000.0)
        assertEquals(minutes(11), back.get().lastCountdownForTest())
        assertFalse("what the shade did is still waiting to be heard", prefs.contains(Prefs.COUNTDOWN_RESULT))
        close(back)
    }

    /** One of twenty minutes left running, on a phone that had been on for ten days, and the phone started again. */
    private fun switchedOffWhileRunning() {
        val first = open()
        first.get().windCountdownForTest(minutes(20))
        first.get().onKeyDown(KeyEvent.KEYCODE_VOLUME_UP, null)
        later(minutes(1))
        close(first)
        // The clock it counts on is the simulator's and cannot be put back
        // to nought; where it ends can be put as far off as it would be.
        CountdownService.publish(context, SystemClock.elapsedRealtime() + minutes(60 * 24 * 10), minutes(20))
        started(8)
    }

    /** What was left of it nobody knows; what it was set to is a fact. */
    @Test
    fun `one the phone was switched off in the middle of is back at its length, stopped`() {
        switchedOffWhileRunning()
        assertEquals("the shade and the widget think it is running", 0L, CountdownService.endsAt(context))

        val back = open()
        assertEquals(minutes(20), back.get().countdownRemainingForTest())
        later(minutes(1))
        assertEquals("it came back running", minutes(20), back.get().countdownRemainingForTest())
        assertEquals("the length the crown gives back", minutes(20), back.get().lastCountdownForTest())
        close(back)
    }

    /** The same, with a minute bought from the shade before the phone went. */
    @Test
    fun `nor is one the shade had lengthened`() {
        switchedOffWhileRunning()
        prefs.edit().putString(Prefs.COUNTDOWN_RESULT, CountdownService.RESULT_EXTENDED).commit()
        val back = open()
        assertEquals(minutes(20), back.get().countdownRemainingForTest())
        later(minutes(1))
        assertEquals("it came back running", minutes(20), back.get().countdownRemainingForTest())
        assertFalse("what the shade did is still waiting to be heard", prefs.contains(Prefs.COUNTDOWN_RESULT))
        close(back)
    }

    /** The glass on the home screen and the tile in the shade, which can be looked at without the app having been opened at all. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `the home screen and the shade do not count days either`() {
        val manager = AppWidgetManager.getInstance(context)
        val id = shadowOf(manager).createWidget(HourglassWidgetProvider::class.java, R.layout.widget_hourglass)
        fun glass(): List<Int> {
            HourglassWidgetProvider.refreshAll(context)
            val image = shadowOf(manager).getViewFor(id).findViewById<ImageView>(R.id.widget_hourglass_image)
            val picture = (image.drawable as BitmapDrawable).bitmap
            return IntArray(picture.width * picture.height).also {
                picture.getPixels(it, 0, picture.width, 0, 0, picture.width, picture.height)
            }.toList()
        }
        val tile = Robolectric.buildService(TimerTileService::class.java).create().get()
        fun shade(): Int {
            tile.onStartListening()
            return tile.qsTile.state
        }
        CountdownService.publish(context, 0L, minutes(20))
        val still = glass()
        assertEquals(Tile.STATE_INACTIVE, shade())
        CountdownService.publish(context, SystemClock.elapsedRealtime() + minutes(15), minutes(20))
        assertNotEquals("nothing to tell one running by", still, glass())
        assertEquals(Tile.STATE_ACTIVE, shade())
        started(8)
        assertEquals("the glass on the home screen is running", still, glass())
        assertEquals("the tile in the shade says it is running", Tile.STATE_INACTIVE, shade())
    }

    @Test
    fun `where it ends is told while it is running, and not after`() {
        assertEquals("nothing has been started", 0L, CountdownService.endsAt(context))
        val end = SystemClock.elapsedRealtime() + minutes(2)
        CountdownService.publish(context, end, minutes(2))
        assertEquals(end, CountdownService.endsAt(context))
        later(minutes(3))
        assertEquals("it has run out", 0L, CountdownService.endsAt(context))
        CountdownService.publish(context, SystemClock.elapsedRealtime() + minutes(2), minutes(2))
        CountdownService.clearPublished(context)
        assertEquals("it was stopped", 0L, CountdownService.endsAt(context))
    }
}
