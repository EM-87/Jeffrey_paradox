package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Looper
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

/**
 * What a dial asks of the phone while its hands are being handed over.
 *
 * Reported from a phone: going from the clock to the countdown "slows
 * down in the transition", to the stopwatch the same, and coming back
 * sometimes too. For the seven hundred milliseconds of a hand-over the
 * arriving dial fades its own furniture in and the departing dial's out,
 * and each of those was drawn into a layer of its own, off the screen,
 * the size of the whole card — six of them in every frame, for three
 * groups of things most of which were not there to be drawn.
 *
 * A layer is the expensive thing a view can ask for: the phone stops
 * drawing the screen, draws somewhere else, and lays that over the
 * screen afterwards. How long that takes is a fact about a phone. How
 * many are asked for and how big they are is a fact about this dial, and
 * can be counted on any machine.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HandOverLayersTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    /** A canvas that notes every layer asked of it: how much of itself each covers. */
    private class Counting(bitmap: Bitmap) : Canvas(bitmap) {
        val asked = ArrayList<Float>()
        private val whole = bitmap.width.toFloat() * bitmap.height

        @Suppress("OVERRIDE_DEPRECATION")
        override fun saveLayer(left: Float, top: Float, right: Float, bottom: Float, paint: Paint?, saveFlags: Int): Int {
            asked += (right - left) * (bottom - top) / whole
            return super.saveLayer(left, top, right, bottom, paint, saveFlags)
        }

        @Suppress("OVERRIDE_DEPRECATION")
        override fun saveLayerAlpha(left: Float, top: Float, right: Float, bottom: Float, alpha: Int, saveFlags: Int): Int {
            asked += (right - left) * (bottom - top) / whole
            return super.saveLayerAlpha(left, top, right, bottom, alpha, saveFlags)
        }
    }

    private fun settled(dressed: Boolean) {
        val edit = PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.ANALOG.key)
        if (dressed) {
            // Everything a dial can be wearing when it is left: the date,
            // the sky's token, the tenths hand and its scale.
            edit.putBoolean(Prefs.SHOW_DATE, true)
                .putBoolean(Prefs.MOON_PHASE, true)
                .putString(Prefs.FAST_HAND, Prefs.FAST_HAND_TENTHS)
        }
        edit.commit()
        // The alarms are one list for the whole process, and whatever the
        // test before this one left in it would be on the dial as dots:
        // run after the others, this test once counted a layer more than
        // it does alone. A dressed dial has one alarm, and it is this one.
        AlarmStore.forget()
        val alarms = AlarmStore.all(context)
        alarms.clear()
        if (dressed) {
            alarms += Alarm(id = 1, hour = 7, minute = 0, enabled = true, sound = Prefs.ALARM_SOUND_BELLS)
        }
        AlarmStore.save(context)
    }

    @After
    fun noAlarms() {
        AlarmStore.forget()
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
    }

    /** The layers one frame of [dial] asks for, as shares of the dial's whole view. */
    private fun frame(dial: ClockView): List<Float> {
        val canvas = Counting(Bitmap.createBitmap(dial.width, dial.height, Bitmap.Config.ARGB_8888))
        dial.draw(canvas)
        return canvas.asked
    }

    private fun dialOf(app: MainActivity, card: Card): ClockView = when (card) {
        Card.STOPWATCH -> app.findViewById(R.id.stopwatch_clock_view)
        Card.REVERSE -> app.findViewById(R.id.countdown_clock_view)
        else -> app.clockForTest()
    }

    /**
     * The worst frame of a hand-over to [to]: how many layers, and how
     * much of the view they cover between them.
     *
     * The clock is moved by hand and the looper left alone. Under these
     * tests a frame asked of the choreographer is run at once with the
     * clock put on a millisecond, so anything that asks for the next
     * frame from inside one — every fade in this app — runs to its end
     * the first time the looper is let go, and the seven hundred
     * milliseconds being looked at are over before the first look.
     */
    private fun handOver(app: MainActivity, to: Card): Pair<Int, Float> {
        app.goToForTest(to)
        val dial = dialOf(app, to)
        // The card arriving was not on the screen and has no size yet;
        // laying the window out is the one thing the looper was wanted for.
        val window = app.window.decorView
        window.measure(
            View.MeasureSpec.makeMeasureSpec(window.width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(window.height, View.MeasureSpec.EXACTLY)
        )
        window.layout(0, 0, window.width, window.height)
        assertTrue("the dial of $to was not laid out", dial.width > 0 && dial.height > 0)
        assertTrue("no hands were handed over to $to", dial.isTravelling())
        var most = 0
        var widest = 0f
        var seen = 0
        repeat(13) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(50))
            val asked = frame(dial)
            if (!dial.isTravelling()) return@repeat
            seen++
            most = maxOf(most, asked.size)
            widest = maxOf(widest, asked.sum())
        }
        assertEquals("frames of the hand-over to $to looked at", 13, seen)
        // And let it land, so the next one starts from a dial at rest.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        frame(dial)
        assertFalse("the hand-over to $to never ended", dial.isTravelling())
        return most to widest
    }

    @Test
    fun `a hand-over asks for few layers, and none the size of the card`() {
        val wrong = ArrayList<String>()
        for (dressed in listOf(false, true)) {
            settled(dressed)
            Robolectric.buildActivity(MainActivity::class.java).use { c ->
                c.setup()
                val app = c.get()
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
                val wearing = if (dressed) "a dial wearing everything" else "a bare dial"
                assertEquals("alarms marked on $wearing", if (dressed) 1 else 0, app.clockForTest().alarmMarkers.size)
                for (to in listOf(Card.STOPWATCH, Card.CLOCK, Card.REVERSE, Card.CLOCK)) {
                    val (most, widest) = handOver(app, to)
                    println(
                        "MEASURE $wearing, handed over to $to: at most $most layers in a frame, " +
                            "covering %.2f of the view between them".format(widest)
                    )
                    val few = if (dressed) MOST else MOST_BARE
                    val narrow = if (dressed) WIDEST else WIDEST_BARE
                    if (most > few) wrong += "$most layers in one frame of the hand-over to $to on $wearing"
                    if (widest > narrow) wrong += "the layers of the hand-over to $to on $wearing cover $widest of the view"
                }
            }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    private companion object {
        /**
         * The most layers a frame of a hand-over may ask for, between a
         * dial wearing everything and a chronograph: the clock's date,
         * moon and marks as one, the marks' own inside it, the moon on
         * the chronograph, its scale of tenths and its row of digits.
         * And between a bare dial and a chronograph: the last two.
         * There were six in every frame whatever the dials were wearing,
         * and a seventh inside one of them with an alarm set.
         */
        const val MOST = 5
        const val MOST_BARE = 2

        /**
         * And the most of the view they may cover, added together. They
         * covered six times it. A layer left running down to the bottom
         * of the card for a ladder of laps that is not there is a third
         * of the view by itself.
         */
        const val WIDEST = 0.45f
        const val WIDEST_BARE = 0.20f
    }
}
