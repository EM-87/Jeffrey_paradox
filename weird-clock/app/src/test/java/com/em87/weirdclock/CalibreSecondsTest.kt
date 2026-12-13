package com.em87.weirdclock

import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The second hand of a mechanical calibre.
 *
 * "Segundero de calibre mecánico: como opción está bien, ya tenemos también
 * movimiento suave, ayudaría a complementar." A watch whose balance beats
 * 28 800 times an hour lets its second hand forward eight times a second:
 * not the quartz's one jump, not the sweep of a motor, but a quick
 * stammer round the dial. Offered with the other two as one setting, the
 * motion of the second hand.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class CalibreSecondsTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @Before
    fun wipe() {
        prefs.edit().clear().commit()
        TimeKeeper.standingAtForTest = null
    }

    @After
    fun free() {
        TimeKeeper.standingAtForTest = null
    }

    private fun at(second: Int, ms: Int): Long =
        java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 13, 10, 0, second)
            set(java.util.Calendar.MILLISECOND, ms)
        }.timeInMillis

    private fun clock(motion: ClockView.SecondMotion, atMs: Long): ClockView = ClockView(context).apply {
        secondMotion = motion
        measure(
            View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY)
        )
        layout(0, 0, 720, 720)
        freezeAtForTest(atMs)
    }

    /** Eight places in a second, each held an eighth of a second, on the beat. */
    @Test
    fun `a calibre's second hand goes forward in eight beats a second`() {
        for (ms in listOf(0, 124, 125, 249, 250, 300, 374, 375, 874, 875, 999)) {
            val angle = clock(ClockView.SecondMotion.CALIBRE, at(7, ms)).secondAngleForTest()
            val beats = ms / 125
            assertEquals("at seven seconds and $ms ms", (7f + beats / 8f) * 6f, angle, 1e-3f)
        }
        val places = HashSet<Float>()
        for (ms in 0 until 1000 step 5) places += clock(ClockView.SecondMotion.CALIBRE, at(7, ms)).secondAngleForTest()
        println("MEASURE through one second a calibre's hand stands in ${places.size} places")
        assertEquals("places in a second", 8, places.size)
    }

    /** The two it joins are as they were: a jump on the second, and a sweep. */
    @Test
    fun `the tick and the sweep are as they were`() {
        assertEquals("the tick", 42f, clock(ClockView.SecondMotion.TICK, at(7, 300)).secondAngleForTest(), 1e-3f)
        assertEquals("the sweep", 43.8f, clock(ClockView.SecondMotion.SMOOTH, at(7, 300)).secondAngleForTest(), 1e-3f)
    }

    /**
     * Eight frames a second, each on its beat — not sixty, which is what a
     * sweep needs and a calibre does not; and with no second hand on the
     * dial, no beat to draw.
     */
    @Test
    fun `a calibre asks for a frame on each beat and no more`() {
        TimeKeeper.standingAtForTest = at(7, 300)
        val calibre = clock(ClockView.SecondMotion.CALIBRE, at(7, 300))
        println("MEASURE at 7.300 the calibre's next frame in ${calibre.tickDelayMs()} ms")
        assertEquals("to the next beat", 75L, calibre.tickDelayMs())
        assertFalse("a calibre is not sixty frames a second", calibre.wantsFastFrames())
        assertEquals("the tick waits for the second", 700L, clock(ClockView.SecondMotion.TICK, at(7, 300)).tickDelayMs())
        assertEquals("the sweep wants every frame", 16L, clock(ClockView.SecondMotion.SMOOTH, at(7, 300)).tickDelayMs())
        val bare = clock(ClockView.SecondMotion.CALIBRE, at(7, 300)).apply { showSecondHand = false }
        assertEquals("no second hand, no beat", 700L, bare.tickDelayMs())
    }

    /**
     * One setting for the three, and the switch it replaces carried over:
     * somebody who had the sweep on has the sweep.
     */
    @Test
    fun `one setting, the old sweep switch carried over`() {
        assertEquals("nothing chosen", ClockView.SecondMotion.TICK, DialSettings.secondMotion(prefs))
        prefs.edit().putBoolean(Prefs.SMOOTH_SECONDS, true).commit()
        assertEquals("the old switch, read", ClockView.SecondMotion.SMOOTH, DialSettings.secondMotion(prefs))
        Prefs.secondMotionCarriedOver(prefs)
        assertEquals("carried over", Prefs.SECOND_MOTION_SMOOTH, prefs.getString(Prefs.SECOND_MOTION, null))
        assertFalse("the old switch left behind", prefs.contains(Prefs.SMOOTH_SECONDS))
        assertEquals("still the sweep", ClockView.SecondMotion.SMOOTH, DialSettings.secondMotion(prefs))
        prefs.edit().putString(Prefs.SECOND_MOTION, Prefs.SECOND_MOTION_CALIBRE).commit()
        assertEquals("the calibre", ClockView.SecondMotion.CALIBRE, DialSettings.secondMotion(prefs))
        // An old switch that was off carries nothing over, and stays the tick.
        prefs.edit().clear().putBoolean(Prefs.SMOOTH_SECONDS, false).commit()
        Prefs.secondMotionCarriedOver(prefs)
        assertEquals("off carried over", Prefs.SECOND_MOTION_TICK, prefs.getString(Prefs.SECOND_MOTION, null))
    }

    /** Opening the clock carries the old switch over, so the settings show what the hand does. */
    @Test
    fun `opening the clock carries the old switch over`() {
        prefs.edit()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putBoolean(Prefs.SMOOTH_SECONDS, true)
            .commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            assertEquals("carried over", Prefs.SECOND_MOTION_SMOOTH, prefs.getString(Prefs.SECOND_MOTION, null))
            assertEquals("the clock sweeps", ClockView.SecondMotion.SMOOTH, c.get().clockForTest().secondMotion)
        }
    }

    /** And the clock is handed the motion chosen. */
    @Test
    fun `the clock beats as chosen`() {
        prefs.edit()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.SECOND_MOTION, Prefs.SECOND_MOTION_CALIBRE)
            .commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            assertEquals("the clock's second hand", ClockView.SecondMotion.CALIBRE, c.get().clockForTest().secondMotion)
        }
    }

    /** Offered under the second hand, its three motions named in both languages. */
    @Test
    fun `offered with the second hand, in both languages`() {
        val values = context.resources.getStringArray(R.array.second_motion_values).toList()
        assertEquals(listOf(Prefs.SECOND_MOTION_TICK, Prefs.SECOND_MOTION_CALIBRE, Prefs.SECOND_MOTION_SMOOTH), values)
        val english = context.resources.getStringArray(R.array.second_motion_entries).toList()
        assertEquals(3, english.size)
        assertTrue("the calibre not named: $english", english[1].contains("8"))
        val spanish = context.createConfigurationContext(
            android.content.res.Configuration(context.resources.configuration).apply { setLocale(java.util.Locale("es")) }
        ).resources.getStringArray(R.array.second_motion_entries).toList()
        assertTrue("not in Spanish: $spanish", spanish[1].contains("calibre", ignoreCase = true))
        assertTrue("not offered on a dial", FaceOptions.shows(Face.ANALOG, Prefs.SECOND_MOTION))
        assertFalse("offered on the digits, which have no second hand to move", FaceOptions.shows(Face.DIGITAL, Prefs.SECOND_MOTION))
    }
}
