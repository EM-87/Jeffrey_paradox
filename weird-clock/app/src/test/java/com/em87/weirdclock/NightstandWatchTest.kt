package com.em87.weirdclock

import android.app.AlarmManager
import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.BatteryManager
import android.os.PowerManager
import android.os.SystemClock
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.em87.weirdclock.Nightstand.Verdict
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowSettings
import java.util.Calendar
import java.util.TimeZone

/**
 * The bedside clock's watch, on the phone: the charger read off the
 * battery's last word, the screen and the lock, the two alarms it books,
 * and the screen it asks for — see [Nightstand.look].
 *
 * "Osea que aquí el problema está en encender la pantalla si lo cargas
 * bloqueado, ¿no?"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class NightstandWatchTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    private val zone = TimeZone.getDefault()

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Madrid"))
        prefs.edit().clear()
            .putBoolean(Prefs.NIGHTSTAND, true)
            .putBoolean(Prefs.NIGHTSTAND_HOME, false)
            .putInt(Prefs.NIGHT_FROM, 22)
            .putInt(Prefs.NIGHT_TO, 7)
            .commit()
        ShadowSettings.setCanDrawOverlays(true)
        screen(on = false, locked = true)
        plug(false)
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(zone)
        prefs.edit().clear().commit()
        AlarmService.ringingSince = 0L
        Residence.forget(context)
        Residence.networkForTest = null
        Residence.linkForTest = null
    }

    /** [hour]:[minute] on the [day]th of December 2026, in Madrid. */
    private fun at(hour: Int, minute: Int = 0, day: Int = 17): Long = Calendar.getInstance().apply {
        clear()
        set(2026, Calendar.DECEMBER, day, hour, minute, 0)
    }.timeInMillis

    private fun plug(on: Boolean) {
        @Suppress("DEPRECATION")
        context.sendStickyBroadcast(
            Intent(Intent.ACTION_BATTERY_CHANGED)
                .putExtra(BatteryManager.EXTRA_PLUGGED, if (on) BatteryManager.BATTERY_PLUGGED_AC else 0)
        )
    }

    private fun screen(on: Boolean, locked: Boolean) {
        shadowOf(context.getSystemService(PowerManager::class.java)).setIsInteractive(on)
        shadowOf(context.getSystemService(KeyguardManager::class.java)).setKeyguardLocked(locked)
    }

    private class Booked(val glance: ShadowAlarmManager.ScheduledAlarm?, val round: ShadowAlarmManager.ScheduledAlarm?)

    /** The watch's two alarms as AlarmManager holds them, each at most once. */
    private fun booked(): Booked {
        val all = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms
        fun of(action: String): ShadowAlarmManager.ScheduledAlarm? {
            val mine = all.filter { it.operation != null && shadowOf(it.operation).savedIntent.action == action }
            assertTrue("$action booked ${mine.size} times", mine.size <= 1)
            return mine.firstOrNull()
        }
        return Booked(of(Nightstand.ACTION_GLANCE), of(Nightstand.ACTION_ROUND))
    }

    private fun launched(): Intent? = shadowOf(context as Application).nextStartedActivity

    /** Off the charger in the night, so that the next time on it is one the watch saw begin. */
    private fun armed(atMs: Long = at(23)) {
        plug(false)
        assertEquals(Verdict.LOOSE, Nightstand.look(context, atMs))
        plug(true)
    }

    @Test
    fun `a night on the bedside table`() {
        assertEquals(Verdict.DAY, Nightstand.look(context, at(15)))
        var b = booked()
        assertNull("a glance by day", b.glance)
        assertEquals("the call at the start of the night", at(22), b.round!!.triggerAtTime)
        assertEquals(AlarmManager.RTC_WAKEUP, b.round!!.type)
        assertTrue("the start of the night, out of the deep sleep", b.round!!.allowWhileIdle)

        plug(true)
        assertEquals(Verdict.SPENT, Nightstand.look(context, at(22)))
        assertNull("came up for a charger put on before the night", launched())
        b = booked()
        assertEquals(at(22) + Nightstand.GLANCE_MS, b.glance!!.triggerAtTime)
        assertEquals("the glance never wakes the phone", AlarmManager.RTC, b.glance!!.type)
        assertTrue("the glance is not rationed", b.glance!!.allowWhileIdle)
        assertEquals(at(22) + Nightstand.ROUND_MS, b.round!!.triggerAtTime)
        assertEquals("the round does", AlarmManager.RTC_WAKEUP, b.round!!.type)
        assertFalse("the round waits out the deep sleep", b.round!!.allowWhileIdle)

        plug(false)
        screen(on = true, locked = false)
        assertEquals(Verdict.LOOSE, Nightstand.look(context, at(23)))
        plug(true)
        assertEquals(Verdict.BUSY, Nightstand.look(context, at(23, 10)))
        assertNull("came up in somebody's hands", launched())
        b = booked()
        assertNull("a glance while it is held", b.glance)
        assertEquals(at(23, 10) + Nightstand.SOON_MS, b.round!!.triggerAtTime)
        assertTrue(b.round!!.allowWhileIdle)

        // Locked: the screen the charger lights, with the lock on it.
        screen(on = true, locked = true)
        assertEquals(Verdict.SHOW, Nightstand.look(context, at(23, 11)))
        val up = launched()
        assertNotNull("did not come up", up)
        assertEquals(MainActivity::class.java.name, up!!.component!!.className)
        assertTrue("as the bedside clock", up.getBooleanExtra(MainActivity.EXTRA_NIGHTSTAND, false))
        val task = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        assertEquals("a screen of its own, over whatever was left", task, up.flags and task)
        assertEquals("when it tried", at(23, 11), prefs.getLong(Prefs.NIGHTSTAND_TRIED, 0L))

        assertEquals(Verdict.SPENT, Nightstand.look(context, at(23, 13)))
        assertNull("came up twice", launched())

        assertEquals(Verdict.DAY, Nightstand.look(context, at(7, 0, day = 18)))
        assertEquals(at(22, 0, day = 18), booked().round!!.triggerAtTime)
        assertNull(booked().glance)
    }

    @Test
    fun `never over a call, nor over an alarm ringing`() {
        armed()
        val audio = context.getSystemService(AudioManager::class.java)
        audio.mode = AudioManager.MODE_IN_CALL
        assertEquals(Verdict.BUSY, Nightstand.look(context, at(23, 5)))
        audio.mode = AudioManager.MODE_NORMAL
        AlarmService.ringingSince = SystemClock.elapsedRealtime()
        assertEquals(Verdict.BUSY, Nightstand.look(context, at(23, 6)))
        assertNull(launched())
        AlarmService.ringingSince = 0L
        assertEquals(Verdict.SHOW, Nightstand.look(context, at(23, 7)))
        assertNotNull(launched())
    }

    @Test
    fun `without leave to draw over other apps, nothing watches`() {
        plug(false)
        Nightstand.look(context, at(23))
        assertNotNull(booked().glance)
        ShadowSettings.setCanDrawOverlays(false)
        plug(true)
        assertEquals(Verdict.BARRED, Nightstand.look(context, at(23, 5)))
        assertNull(launched())
        assertNull("glances", booked().glance)
        assertNull("makes rounds", booked().round)
        assertFalse("still armed", prefs.getBoolean(Prefs.NIGHTSTAND_ARMED, true))
    }

    @Test
    fun `switched off, it stops watching, and it is off until turned on`() {
        prefs.edit().remove(Prefs.NIGHTSTAND).commit()
        assertEquals("never turned on", Verdict.OFF, Nightstand.look(context, at(23)))
        prefs.edit().putBoolean(Prefs.NIGHTSTAND, true).commit()
        plug(false)
        Nightstand.look(context, at(23))
        assertNotNull(booked().round)
        prefs.edit().putBoolean(Prefs.NIGHTSTAND, false).commit()
        plug(true)
        assertEquals(Verdict.OFF, Nightstand.look(context, at(23, 5)))
        assertNull(booked().glance)
        assertNull(booked().round)
        assertNull(launched())
    }

    @Test
    fun `only at home, when asked, and not knowing is not home`() {
        // Home unless told otherwise.
        prefs.edit().remove(Prefs.NIGHTSTAND_HOME).commit()
        armed()
        assertEquals("no home learnt", Verdict.AWAY, Nightstand.look(context, at(23, 5)))
        assertNull(launched())
        val round = booked().round!!
        assertEquals(at(23, 5) + Nightstand.AWAY_MS, round.triggerAtTime)
        assertTrue(round.allowWhileIdle)
        // Five nights slept at the Puerta del Sol, on its network.
        Residence.keepForTest(
            context,
            (12..16).map { day -> Residence.Sighting(at(1, 0, day), 40.4168, -3.7038, 20.0, 60, true, null, 77L) }
        )
        Residence.networkForTest = 55L
        Residence.linkForTest = 56L
        assertEquals("on another network", Verdict.AWAY, Nightstand.look(context, at(23, 10)))
        assertNull(launched())
        Residence.networkForTest = 77L
        assertEquals("at home", Verdict.SHOW, Nightstand.look(context, at(23, 15)))
        assertNotNull(launched())
    }

    /** A phone with no lock at all, its screen gone to sleep: nobody's hands. */
    @Test
    fun `a phone with no lock, asleep, is free`() {
        armed()
        screen(on = false, locked = false)
        assertEquals(Verdict.SHOW, Nightstand.look(context, at(23, 5)))
    }

    /** The night is the night the bar on the settings page says. */
    @Test
    fun `the night begins and ends where the night's hours say`() {
        prefs.edit().putInt(Prefs.NIGHT_FROM, 20).putInt(Prefs.NIGHT_TO, 6).commit()
        assertEquals(Verdict.DAY, Nightstand.look(context, at(15)))
        assertEquals(at(20), booked().round!!.triggerAtTime)
        assertEquals(Verdict.LOOSE, Nightstand.look(context, at(20, 30)))
        assertEquals(Verdict.DAY, Nightstand.look(context, at(6, 30, day = 18)))
    }

    /**
     * On a phone that refuses this app exact alarms — Android 12 lets its
     * owner take them away — the watch still books both, a little looser,
     * rather than falling over in the dark.
     */
    @Test
    @Config(shadows = [RefusingAlarmManager::class])
    fun `refused exact alarms, it still looks`() {
        plug(false)
        assertEquals(Verdict.LOOSE, Nightstand.look(context, at(23)))
        val b = booked()
        assertEquals(AlarmManager.RTC, b.glance!!.type)
        assertTrue(b.glance!!.allowWhileIdle)
        assertEquals(AlarmManager.RTC_WAKEUP, b.round!!.type)
        assertFalse(b.round!!.allowWhileIdle)
    }

    @Test
    fun `its two alarms are looks, and nothing else is`() {
        armed()
        NightstandReceiver().onReceive(context, Intent("com.example.SOMETHING_ELSE"))
        assertNull(launched())
        assertTrue("armed", prefs.getBoolean(Prefs.NIGHTSTAND_ARMED, false))
        // The receiver looks at the phone's own clock, which may be any
        // hour: kept to no hours, the glance brings it up whenever it is.
        prefs.edit().putBoolean(Prefs.NIGHTSTAND_NIGHT, false).commit()
        NightstandReceiver().onReceive(context, Intent(Nightstand.ACTION_GLANCE).setClass(context, NightstandReceiver::class.java))
        assertNotNull("the glance looked", launched())
        plug(false)
        NightstandReceiver().onReceive(context, Intent(Nightstand.ACTION_ROUND).setClass(context, NightstandReceiver::class.java))
        assertTrue("the round looked", prefs.getBoolean(Prefs.NIGHTSTAND_ARMED, false))
    }

    @Test
    fun `the phone starting puts the watch back`() {
        val am = shadowOf(context.getSystemService(AlarmManager::class.java))
        assertTrue(am.scheduledAlarms.none { it.operation != null && shadowOf(it.operation).savedIntent.action == Nightstand.ACTION_ROUND })
        RearmReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertNotNull("after a restart, no round", booked().round)
    }
}

/** An AlarmManager that refuses exact alarms, as a phone whose owner took them away does. */
@org.robolectric.annotation.Implements(AlarmManager::class)
class RefusingAlarmManager : ShadowAlarmManager() {

    @org.robolectric.annotation.Implementation
    override fun setExact(type: Int, triggerAtTime: Long, operation: android.app.PendingIntent?) {
        throw SecurityException("no exact alarms on this phone")
    }

    @org.robolectric.annotation.Implementation
    override fun setExactAndAllowWhileIdle(type: Int, triggerAtTime: Long, operation: android.app.PendingIntent?) {
        throw SecurityException("no exact alarms on this phone")
    }
}
