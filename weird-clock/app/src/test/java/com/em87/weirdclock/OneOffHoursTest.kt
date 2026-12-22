package com.em87.weirdclock

import android.app.AlarmManager
import android.content.Intent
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
import java.util.Calendar

/**
 * An alarm that rings once, and has more than one hour to do it at.
 *
 * It was switched off at the first of them. Seven, ten past and twenty
 * past, for one morning, was an alarm at seven: the other two stayed on
 * its card, and the switch beside them had gone off by itself.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class OneOffHoursTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val now = System.currentTimeMillis()

    @Before
    @After
    fun wipe() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            // Not a list from before "once" was once, which the app
            // rewrites as every day when it first opens.
            .putBoolean(Prefs.ONCE_MIGRATED, true)
            .commit()
        AlarmStore.forget()
    }

    /** The minute of the day it is [minutes] from now. */
    private fun minuteOf(minutes: Int): Int = Calendar.getInstance().run {
        timeInMillis = now + minutes * 60_000L
        get(Calendar.HOUR_OF_DAY) * 60 + get(Calendar.MINUTE)
    }

    /** A one-off at each of those minutes from now, armed [armed] minutes from now. */
    private fun once(vararg minutes: Int, armed: Int): Alarm {
        val times = minutes.map { minuteOf(it) }
        val list = AlarmStore.all(context)
        list.clear()
        list.add(
            Alarm(
                1, times[0] / 60, times[0] % 60, true, Prefs.ALARM_SOUND_BELLS, daysMask = 0,
                armedAt = now + armed * 60_000L, extraTimes = times.drop(1).toMutableList()
            )
        )
        AlarmStore.save(context)
        return list[0]
    }

    private fun rings(alarm: Alarm) {
        AlarmReceiver().onReceive(
            context, Intent().putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarm.id)
        )
    }

    /** What is armed next, in whole minutes from now, or null. */
    private fun armedIn(): Long? =
        shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms
            .filter {
                shadowOf(it.operation).savedIntent.component?.className?.endsWith("AlarmReceiver") == true
            }
            .minOfOrNull { Math.floorDiv(it.triggerAtTime - now + 60_000L, 60_000L) }

    /** Rung at the first of its hours, it is still on for the second. */
    @Test
    fun `it stays on until the last of its hours`() {
        val alarm = once(-2, 180, armed = -10)
        rings(alarm)
        assertTrue("switched off with an hour to go", alarm.enabled)
        assertEquals("the second hour is not armed", 180L, armedIn())
    }

    /** And at the last it is done, however many it had. */
    @Test
    fun `it is off after the last of them`() {
        val alarm = once(-180, -2, armed = -190)
        rings(alarm)
        assertFalse("still on with nothing left to ring", alarm.enabled)
        assertEquals("something is armed", null, armedIn())
        assertEquals("and armed since", 0L, alarm.armedAt)
    }

    /** One hour is what it always was: once. */
    @Test
    fun `one hour is one ring`() {
        val alarm = once(-1, armed = -30)
        rings(alarm)
        assertFalse(alarm.enabled)
    }

    /** One armed before this was written down rings once, as it did. */
    @Test
    fun `one from before is switched off at its first`() {
        val alarm = once(-1, 60, armed = 0).apply { armedAt = 0L }
        rings(alarm)
        assertFalse(alarm.enabled)
    }

    /** Which hours are left is counted from when it was armed, midnight or no midnight. */
    @Test
    fun `an hour is left until it has come round`() {
        val alarm = once(-120, 60, 300, armed = -180)
        val left = AlarmScheduler.leftOf(alarm, now).map { Math.floorDiv(it - now + 60_000L, 60_000L) }
        assertEquals(listOf(60L, 300L), left.sorted())
        // Within the second it rings in, it is having its turn.
        val at = AlarmScheduler.leftOf(alarm, now).min()
        assertEquals(1, AlarmScheduler.leftOf(alarm, at - 500L).size)
    }

    /** Since when is written down wherever an alarm is armed, and rubbed out when it is not. */
    @Test
    fun `arming it says since when`() {
        val alarm = once(60, 120, armed = 0).apply { armedAt = 0L }
        AlarmScheduler.update(context)
        assertTrue("not written down: ${alarm.armedAt}", alarm.armedAt >= now)
        val since = alarm.armedAt
        AlarmStore.forget()
        assertEquals("not kept", since, AlarmStore.all(context)[0].armedAt)
        // It is not moved by the scheduler being asked again.
        AlarmStore.all(context)[0].armedAt = now - 5_000L
        AlarmScheduler.update(context)
        assertEquals(now - 5_000L, AlarmStore.all(context)[0].armedAt)
        // A clock put back since: its hours are ahead of it again.
        AlarmStore.all(context)[0].armedAt = System.currentTimeMillis() + 3_600_000L
        AlarmScheduler.update(context)
        assertTrue(AlarmStore.all(context)[0].armedAt <= System.currentTimeMillis())
        AlarmStore.all(context)[0].enabled = false
        AlarmScheduler.update(context)
        assertEquals("still armed since, and off", 0L, AlarmStore.all(context)[0].armedAt)
    }

    /**
     * Its hours gone by, and still on: nobody rang it. The phone was off,
     * or it has come out of a backup. Every one of them is still to come.
     */
    @Test
    fun `one that nobody rang starts again`() {
        val missed = once(-180, -60, armed = -300)
        AlarmScheduler.update(context)
        assertTrue("still armed since then", missed.armedAt >= now)
        assertEquals("hours to come", 2, AlarmScheduler.leftOf(missed).size)
        // And not while it is being rung: whatever asks for the alarms to
        // be armed in the minute the last of its hours comes round must
        // not have it ring tomorrow.
        val ringing = once(-180, -1, armed = -300)
        val since = ringing.armedAt
        AlarmScheduler.update(context)
        assertEquals("started again as it rang", since, ringing.armedAt)
    }

    /** A new hour is a new start; a new name is not. */
    @Test
    fun `changing its hours starts it again`() {
        val alarm = once(-20, 60, armed = -60)
        val since = alarm.armedAt
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            fun saved() = app.alarmsForTest().first { it.id == 1 }
            app.commitDraftForTest(saved(), saved().copy(label = "Oven"), false)
            assertEquals("Oven", saved().label)
            assertEquals("a name started it again", since, saved().armedAt)
            app.commitDraftForTest(
                saved(), saved().copy(extraTimes = mutableListOf(minuteOf(90))), false
            )
            assertTrue("a new hour did not", saved().armedAt >= now)
        }
    }

    /** And the reminder that warns ahead is armed for its next warning. */
    @Test
    fun `a weekly reminder that has warned is armed for the next week`() {
        // An hour ago it warned of something in an hour, every week.
        val event = Calendar.getInstance().apply { timeInMillis = now + 60 * 60_000L }
        ReminderStore.forget()
        ReminderStore.all(context).apply {
            clear()
            add(
                Reminder(
                    1, event.get(Calendar.YEAR), event.get(Calendar.MONTH) + 1,
                    event.get(Calendar.DAY_OF_MONTH), event.get(Calendar.HOUR_OF_DAY),
                    event.get(Calendar.MINUTE), "", rings = true, leadMinutes = 120,
                    repeat = Reminder.REPEAT_WEEKLY
                )
            )
        }
        AlarmScheduler.update(context)
        val week = 7 * 24 * 60L
        val armed = armedIn()
        assertTrue("armed in $armed minutes", armed != null && armed in week - 125..week - 55)
        ReminderStore.all(context).clear()
        ReminderStore.save(context)
        ReminderStore.forget()
    }
}
