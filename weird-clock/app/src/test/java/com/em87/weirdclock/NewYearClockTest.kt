package com.em87.weirdclock

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Looper
import androidx.preference.Preference
import androidx.preference.PreferenceManager
import androidx.preference.SwitchPreferenceCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.After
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAudioTrack
import java.time.Duration
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * The last night of a year with the clock open: when its bells begin, what
 * keeps them quiet, and the rehearsal — see [NewYear].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "es-w411dp-h891dp-xxhdpi")
class NewYearClockTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)
    private var midnight = 0L

    /** A loudspeaker that takes the first piece it is given and no more, so that what is ringing goes on ringing. */
    private val pieces = AtomicInteger()
    private val held = CountDownLatch(1)
    private val listener = ShadowAudioTrack.OnAudioDataWrittenListener { _, _, _ ->
        pieces.incrementAndGet()
        held.await(30, TimeUnit.SECONDS)
    }

    @Before
    fun setUp() {
        PhoneZone.move("Europe/Madrid")
        midnight = GregorianCalendar().run { clear(); set(2027, Calendar.JANUARY, 1); timeInMillis }
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.ANALOG.key)
            .commit()
        AlarmStore.forget()
        ShadowAudioTrack.addAudioDataListener(listener)
    }

    @After
    fun tearDown() {
        ChimePlayer.silencePeal()
        held.countDown()
        ShadowAudioTrack.removeAudioDataListener(listener)
        TimeKeeper.standingAtForTest = null
        TimeKeeper.setSpeedPercent(100)
        AlarmService.ringingSince = 0L
        MainActivity.rehearsalAsked = false
        prefs.edit().clear().commit()
        PhoneZone.goHome()
    }

    private fun stand(since: Long) {
        TimeKeeper.standingAtForTest = midnight + since
    }

    /** The clock and the phone go on together, by [ms]. */
    private fun go(ms: Long, step: Long = 50L) {
        var left = ms
        while (left > 0) {
            val by = minOf(step, left)
            TimeKeeper.standingAtForTest = TimeKeeper.standingAtForTest!! + by
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(by))
            left -= by
        }
    }

    private fun up(intent: Intent = Intent(context, MainActivity::class.java), look: (ActivityController<MainActivity>) -> Unit) {
        Robolectric.buildActivity(MainActivity::class.java, intent).use { c ->
            c.setup()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1_100))
            look(c)
        }
    }

    // ------------------------------------------------ when, and when not

    @Test
    fun `half a minute before midnight the bells begin, whatever the clock's own are set to`() {
        // With the bells of the hours off, and at an hour that is night.
        prefs.edit().putBoolean(Prefs.BELLS, false).putBoolean(Prefs.NIGHT_DIM, true).commit()
        stand(-40_000L)
        up { c ->
            assertTrue(c.get().clockForTest().newYear)
            assertFalse("begun at twenty to", ChimePlayer.ringingTheYear())
            go(10_000L, 500L)
            assertFalse("begun at half", ChimePlayer.ringingTheYear())
            go(3_200L, 200L)
            assertTrue("not begun by the time the ball comes down", ChimePlayer.ringingTheYear())
        }
    }

    /** Or the hours would be hours, and grapes a second later. */
    @Test
    fun `it is there from the first of the clock`() {
        stand(-5 * 60_000L)
        for (face in Face.entries) {
            prefs.edit().putString(Prefs.FACE, face.key).commit()
            Robolectric.buildActivity(MainActivity::class.java).use { c ->
                c.setup()
                if (face == Face.ANALOG) assertTrue(c.get().clockForTest().newYear)
                else assertTrue("$face", c.get().findViewById<NewYearView>(R.id.new_year_view).kept)
            }
        }
    }

    @Test
    fun `opened in the middle of it, the rest of it`() {
        stand(12_000L)
        up { assertTrue(ChimePlayer.ringingTheYear()) }
        ChimePlayer.silencePeal()
        stand(PuertaDelSol.LAST_STROKE_MS + 100L)
        up { assertFalse("begun when the last one has gone", ChimePlayer.ringingTheYear()) }
    }

    @Test
    fun `on the four faces`() {
        for (face in Face.entries) {
            prefs.edit().putString(Prefs.FACE, face.key).commit()
            stand(-20_000L)
            up { assertTrue("silent on the $face", ChimePlayer.ringingTheYear()) }
            ChimePlayer.silencePeal()
        }
    }

    @Test
    fun `switched off, or with the time at another speed, it is a night like any other`() {
        prefs.edit().putBoolean(Prefs.NEW_YEAR, false).putBoolean(Prefs.BELLS, true).commit()
        stand(-20_000L)
        up { c ->
            assertFalse(ChimePlayer.ringingTheYear())
            assertFalse(c.get().clockForTest().newYear)
            // And at midnight the clock's own twelve.
            go(21_500L, 500L)
            assertEquals(1, c.get().pealsStruck)
            assertEquals(12, c.get().lastPeal?.count)
        }
        prefs.edit().putBoolean(Prefs.NEW_YEAR, true).putInt(Prefs.TIME_SPEED, 200).commit()
        stand(-20_000L)
        up { c ->
            assertFalse("rung at twice the speed", ChimePlayer.ringingTheYear())
            assertFalse(c.get().clockForTest().newYear)
        }
    }

    @Test
    fun `not into a call, nor over an alarm, and the rest of it after them`() {
        val audio = context.getSystemService(AudioManager::class.java)
        audio.mode = AudioManager.MODE_IN_CALL
        stand(-20_000L)
        up {
            assertFalse("into somebody's call", ChimePlayer.ringingTheYear())
            audio.mode = AudioManager.MODE_NORMAL
            go(1_200L, 100L)
            assertTrue("silent when the phone is hung up", ChimePlayer.ringingTheYear())
            // An alarm is what silences whatever is ringing, and it goes on.
            ChimePlayer.silencePeal()
            AlarmService.ringingSince = 1L
            go(2_000L, 100L)
            assertFalse("over an alarm", ChimePlayer.ringingTheYear())
            AlarmService.ringingSince = 0L
            go(1_200L, 100L)
            assertTrue("silent when the alarm is put out", ChimePlayer.ringingTheYear())
        }
    }

    @Test
    @Config(qualifiers = "es-w891dp-h411dp-land-xxhdpi")
    fun `the one on the bedside table keeps the quiet it has been asked for`() {
        prefs.edit().putBoolean(Prefs.NIGHT_DIM, true).commit()
        stand(-20_000L)
        up(Nightstand.intent(context)) { c ->
            assertTrue(c.get().nightstand)
            assertFalse("it wakes whoever is asleep beside it", ChimePlayer.ringingTheYear())
        }
        prefs.edit().putBoolean(Prefs.NIGHT_DIM, false).commit()
        up(Nightstand.intent(context)) { assertTrue("and one that was not asked", ChimePlayer.ringingTheYear()) }
    }

    @Test
    fun `the clock's own twelve are not struck over them`() {
        prefs.edit().putBoolean(Prefs.BELLS, true).commit()
        stand(-3_000L)
        up {
            assertTrue(ChimePlayer.ringingTheYear())
            val until = Bells.soundingUntil
            go(4_200L, 200L)
            assertEquals("a peal over the bells", until, Bells.soundingUntil)
        }
    }

    // ---------------------------------------------------- the rehearsal

    @Test
    fun `it is rehearsed when it is asked for, all of it, and the clock comes back`() {
        // Any afternoon.
        val now = GregorianCalendar().run { clear(); set(2026, Calendar.DECEMBER, 24, 17, 40, 12); timeInMillis }
        TimeKeeper.standingAtForTest = now
        MainActivity.rehearsalAsked = true
        up { c ->
            val app = c.get()
            val dial = app.clockForTest()
            assertFalse("asked for once and rehearsed for ever", MainActivity.rehearsalAsked)
            assertTrue("it has not gone", app.yearAheadForTest() > 0L)
            assertEquals(app.yearAheadForTest(), dial.aheadForTest())
            // The hands on their way there: never past where they are going,
            // nor back from where they were.
            var last = Long.MIN_VALUE
            repeat(100) {
                go(40L, 20L)
                val since = dial.sinceNewYearForTest()!!
                assertTrue("back from $last to $since", since >= last)
                assertTrue("past it: $since", since <= TimeKeeper.nowMs() + app.yearAheadForTest() - midnight)
                last = since
            }
            assertEquals("not there in five seconds", 0.0, dial.handWindForTest(), 0.0)
            assertTrue("$last", last in -32_000L..-27_000L)
            assertFalse(ChimePlayer.ringingTheYear())
            go(4_000L, 200L)
            assertTrue("rehearsed in silence", ChimePlayer.ringingTheYear())
            go(4_000L, 200L)
            assertEquals("the ball is not half way down", 0.5f, NewYear.ballDown(dial.sinceNewYearForTest()!!), 0.1f)
            // To the end of it, what is said after the last one and all; and back.
            go(62_000L, 500L)
            assertTrue("gone before it is over", app.yearAheadForTest() > 0L)
            assertEquals(NewYear.Words.HAPPY, NewYear.words(dial.sinceNewYearForTest()!!))
            go(4_000L, 500L)
            assertEquals("still there when it is over", 0L, app.yearAheadForTest())
            assertFalse("still ringing when it is over", ChimePlayer.ringingTheYear())
            go(5_000L)
            assertEquals(0.0, dial.handWindForTest(), 0.0)
            assertEquals("the clock has come back to another time", TimeKeeper.nowMs(), dial.shownWallMs())
        }
    }

    @Test
    fun `leaving it ends it, and it is quiet`() {
        val now = GregorianCalendar().run { clear(); set(2026, Calendar.DECEMBER, 24, 17, 40, 12); timeInMillis }
        TimeKeeper.standingAtForTest = now
        MainActivity.rehearsalAsked = true
        up { c ->
            go(10_000L, 200L)
            assertTrue(ChimePlayer.ringingTheYear())
            c.pause()
            assertFalse("it goes on ringing behind something else", ChimePlayer.ringingTheYear())
            assertEquals(0L, c.get().yearAheadForTest())
            assertEquals(0L, c.get().clockForTest().aheadForTest())
        }
        // To another of its cards, the same.
        TimeKeeper.standingAtForTest = now
        MainActivity.rehearsalAsked = true
        up { c ->
            go(10_000L, 200L)
            assertTrue(ChimePlayer.ringingTheYear())
            c.get().showCardForTest(Card.CALENDAR)
            go(1_200L, 100L)
            assertFalse(ChimePlayer.ringingTheYear())
            assertEquals(0L, c.get().yearAheadForTest())
        }
    }

    /** What is really coming is not cut short by its rehearsal having been asked for. */
    @Test
    fun `leaving the clock at the real one leaves it ringing`() {
        stand(-20_000L)
        up { c ->
            assertTrue(ChimePlayer.ringingTheYear())
            c.pause()
            assertTrue(ChimePlayer.ringingTheYear())
        }
    }

    // --------------------------------------------------------- its rows

    @Test
    fun `the row that asks for it is under its switch, and goes to the clock`() {
        for (face in Face.entries) {
            prefs.edit().putString(Prefs.FACE, face.key).commit()
            Robolectric.buildActivity(SettingsActivity::class.java).use { c ->
                c.setup()
                val screen = SettingsActivity.AdvancedSettingsFragment()
                c.get().supportFragmentManager.beginTransaction()
                    .replace(R.id.settings_container, screen).commitNow()
                val night = screen.findPreference<SwitchPreferenceCompat>(Prefs.NEW_YEAR)
                assertNotNull("no night on the $face", night)
                assertTrue(night!!.isChecked)
                assertFalse("faded with the bells, which it does not go by", screen.waitingForTest(Prefs.NEW_YEAR))
                val row = screen.findPreference<Preference>(Prefs.NEW_YEAR_REHEARSE)!!
                assertTrue("not on the $face", row.isVisible)
                // One whose time runs faster has none, says so, and stays where it is.
                MainActivity.rehearsalAsked = false
                prefs.edit().putInt(Prefs.TIME_SPEED, 200).commit()
                assertTrue(screen.waitingForTest(Prefs.NEW_YEAR) && screen.waitingForTest(Prefs.NEW_YEAR_REHEARSE))
                assertTrue(screen.onPreferenceTreeClick(row))
                assertFalse("asked of a clock that cannot", MainActivity.rehearsalAsked)
                assertNull(shadowOf(c.get()).nextStartedActivity)
                assertEquals(context.getString(R.string.new_year_at_its_pace), org.robolectric.shadows.ShadowToast.getTextOfLatestToast())
                prefs.edit().remove(Prefs.TIME_SPEED).commit()
                assertFalse(screen.waitingForTest(Prefs.NEW_YEAR_REHEARSE))
                assertTrue(screen.onPreferenceTreeClick(row))
                assertTrue(MainActivity.rehearsalAsked)
                val to = shadowOf(c.get()).nextStartedActivity
                assertEquals(MainActivity::class.java.name, to.component?.className)
                night.onPreferenceChangeListener!!.onPreferenceChange(night, false)
                assertFalse("rehearsed with the night switched off", row.isVisible)
            }
        }
    }
}
