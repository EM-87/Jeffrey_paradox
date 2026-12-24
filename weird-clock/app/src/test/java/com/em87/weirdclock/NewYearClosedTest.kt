package com.em87.weirdclock

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Looper
import android.os.SystemClock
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAudioTrack
import java.time.Duration
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * The last night of a year with the app closed: the alarm that is armed
 * before its slot and not at it, and the service that rings it — see
 * [BellScheduler.next].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class NewYearClosedTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)
    private var midnight = 0L

    private val held = CountDownLatch(1)
    private val pieces = AtomicInteger()
    private val listener = ShadowAudioTrack.OnAudioDataWrittenListener { _, _, _ ->
        pieces.incrementAndGet()
        held.await(30, TimeUnit.SECONDS)
    }

    @Before
    fun setUp() {
        PhoneZone.move("Europe/Madrid")
        midnight = GregorianCalendar().run { clear(); set(2027, Calendar.JANUARY, 1); timeInMillis }
        prefs.edit().clear().putBoolean(Prefs.BELLS, true).putBoolean(Prefs.BELLS_BACKGROUND, true).commit()
        MainActivity.inFront = false
        Bells.soundingUntil = 0L
        ShadowAudioTrack.addAudioDataListener(listener)
    }

    @After
    fun tearDown() {
        ChimePlayer.silencePeal()
        held.countDown()
        ShadowAudioTrack.removeAudioDataListener(listener)
        TimeKeeper.standingAtForTest = null
        context.getSystemService(AudioManager::class.java).mode = AudioManager.MODE_NORMAL
        MainActivity.inFront = false
        prefs.edit().clear().commit()
        PhoneZone.goHome()
    }

    private val hours = setOf(0)

    private fun next(
        since: Long, slots: Set<Int> = hours, newYear: Boolean = true, begun: Boolean = false, ringing: Boolean = false
    ) = BellScheduler.next(midnight + since, slots, newYear, begun, ringing).let {
        Triple(it.slotMs - midnight, it.atMs - midnight, it.year)
    }

    private val hour = 3_600_000L
    private val begins = -30_900L

    @Test
    fun `the last twelve of a year are armed before their hour, and the others at it`() {
        assertEquals(Triple(-5 * hour, -5 * hour, false), next(-5 * hour - 20 * 60_000L))
        assertEquals("the midnight before", Triple(-24 * hour, -24 * hour, false), next(-24 * hour - 600_000L))
        assertEquals(Triple(0L, begins, true), next(-600_000L))
        assertEquals(Triple(0L, begins, true), next(begins - 1))
        assertEquals(Triple(0L, 0L, false), next(-600_000L, newYear = false))
        assertEquals(Triple(hour, hour, false), next(1_000L))
        // The bells are to be heard from their first, with some seconds for the phone to wake in.
        assertTrue(begins < PuertaDelSol.BALL_FROM_MS - 3_000L)
    }

    @Test
    fun `in the last half minute it is not armed again by whoever is ringing it`() {
        assertEquals(Triple(hour, hour, false), next(begins + 5, begun = true))
        assertEquals(Triple(15 * 60_000L, 15 * 60_000L, false), next(-10_000L, setOf(0, 15, 30, 45), begun = true))
        assertEquals(Triple(hour, hour, false), next(-10_000L, ringing = true))
        // The clock closed on it before it began: now.
        assertEquals(Triple(0L, -29_000L, true), next(-29_000L))
        // What rings half an hour before is a rehearsal.
        assertEquals(Triple(0L, begins, true), next(-1_800_000L, ringing = true))
    }

    /** What the phone has been asked for: when it goes off, for which hour, and which midnight that is if it begins a year. */
    private fun armed(): Triple<Long, Int, Long?> {
        val alarm = shadowOf(context.getSystemService(AlarmManager::class.java)).peekNextScheduledAlarm()!!
        val said = shadowOf(alarm.operation).savedIntent
        assertEquals(alarm.triggerAtTime, said.getLongExtra(BellScheduler.EXTRA_ARMED_FOR, 0L))
        return Triple(
            alarm.triggerAtTime - midnight, said.getIntExtra(BellScheduler.EXTRA_HOUR, -1),
            said.getLongExtra(BellScheduler.EXTRA_NEW_YEAR, 0L).takeIf { it > 0L }?.minus(midnight)
        )
    }

    @Test
    fun `the phone is told which midnight it is, and by whoever rings it, which hour is next`() {
        TimeKeeper.standingAtForTest = midnight - 600_000L
        BellScheduler.update(context)
        assertEquals(Triple(begins, 0, 0L), armed())
        // Delivered to the second, which is before the hour it is for.
        service(begins) { assertEquals("once more, by the service", Triple(hour, 1, null), armed()) }
        BellScheduler.update(context)
        assertEquals("let go of before it was rung", Triple(begins, 0, 0L), armed())
        BellReceiver().onReceive(context, Intent(context, BellReceiver::class.java).putExtra(BellScheduler.EXTRA_NEW_YEAR, midnight))
        assertEquals("once more, by the receiver", Triple(hour, 1, null), armed())
    }

    private fun service(since: Long, look: (BellService) -> Unit) {
        TimeKeeper.standingAtForTest = midnight + since
        val intent = Intent(context, BellService::class.java)
            .putExtra(BellScheduler.EXTRA_MINUTE, 0)
            .putExtra(BellScheduler.EXTRA_HOUR, 0)
            .putExtra(BellScheduler.EXTRA_NEW_YEAR, midnight)
        val c = Robolectric.buildService(BellService::class.java, intent).create().startCommand(0, 1)
        try {
            look(c.get())
        } finally {
            c.destroy()
        }
    }

    private fun idle(seconds: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))

    @Test
    fun `the service rings all of it, and stays until it is over`() {
        service(-30_000L) { service ->
            assertTrue(ChimePlayer.ringingTheYear())
            idle(65)
            assertFalse("gone before the last stroke has died", shadowOf(service).isStoppedBySelf)
            idle(10)
            assertTrue("it stays for ever", shadowOf(service).isStoppedBySelf)
        }
        assertFalse("rung by nobody", ChimePlayer.ringingTheYear())
    }

    @Test
    fun `woken too late for them, they are twelve like any other`() {
        service(PuertaDelSol.LAST_STROKE_MS + 5_000L) {
            assertFalse(ChimePlayer.ringingTheYear())
            val left = Bells.soundingUntil - SystemClock.elapsedRealtime()
            val twelve = Bells.peal(Prefs.bellStyle(prefs), 0, 0, Bells.MARKS_HOUR)!!
            assertEquals(Bells.pealSeconds(twelve) * 1000, left.toDouble(), 300.0)
        }
    }

    @Test
    fun `what keeps any midnight quiet keeps this one`() {
        prefs.edit().putBoolean(Prefs.NIGHT_DIM, true).commit()
        service(-30_000L) { assertFalse("in the hours the house is quiet", ChimePlayer.ringingTheYear()) }
        prefs.edit().putBoolean(Prefs.NIGHT_DIM, false).commit()
        AlarmService.ringingSince = 1L
        try {
            service(-30_000L) { assertFalse("over an alarm", ChimePlayer.ringingTheYear()) }
        } finally {
            AlarmService.ringingSince = 0L
        }
        // And the clock open, which rings it itself.
        MainActivity.inFront = true
        service(-30_000L) { assertFalse("twice over", ChimePlayer.ringingTheYear()) }
    }

    /** Somebody rings in the middle of it, to wish a happy new year. */
    @Test
    fun `it is not rung into a call that comes in the middle`() {
        service(-30_000L) {
            val by = System.currentTimeMillis() + 10_000
            while (pieces.get() == 0) assertTrue("nothing is rung", System.currentTimeMillis() < by)
            context.getSystemService(AudioManager::class.java).mode = AudioManager.MODE_RINGTONE
            held.countDown()
            while (ChimePlayer.ringingTheYear() && pieces.get() < 20) assertTrue(System.currentTimeMillis() < by)
            assertTrue("${pieces.get()} pieces", pieces.get() <= 2)
        }
    }

    @Test
    fun `an older phone's road to it carries which midnight it is`() {
        BellReceiver().onReceive(
            context, Intent(context, BellReceiver::class.java)
                .putExtra(BellScheduler.EXTRA_MINUTE, 0).putExtra(BellScheduler.EXTRA_HOUR, 0)
                .putExtra(BellScheduler.EXTRA_NEW_YEAR, midnight)
        )
        val started = shadowOf(context as android.app.Application).nextStartedService
        assertEquals(midnight, started.getLongExtra(BellScheduler.EXTRA_NEW_YEAR, 0L))
    }
}
