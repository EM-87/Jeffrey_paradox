package com.em87.weirdclock

import android.app.AlarmManager
import android.content.Context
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

/**
 * The alarms a new clock arrives with.
 *
 * Six of them, all off, given once to somebody opening the app for the
 * first time and to nobody else — see [AlarmExamples]. What each of them
 * is set to is written out here a second time, by hand, from the list
 * they were taken from: a table held against a copy of itself would
 * agree with any mistake in it. With one correction, made by the list's
 * owner: its third dose of pills was at 22:33 and was meant for 22:30.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AlarmExamplesTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @Before
    fun never() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    @After
    fun gone() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    /** The app opened, and what is in its list of alarms afterwards. */
    private fun opened(): List<Alarm> =
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            c.get().alarmsForTest().toList()
        }

    /** One of them, as it was in the list they came from. */
    private class Was(
        val label: String,
        val times: List<Pair<Int, Int>>,
        val days: Int,
        val sound: String,
        val snooze: Int = 0,
        val snoozes: Int = 0,
        val vibrate: Boolean = false,
        val flash: Boolean = false,
        val mission: String = "none",
        val level: Int = 3,
        val gentle: Int = 0,
        val lasts: Int = 0,
        val notes: String = ""
    )

    // Sunday is 1 and Saturday 64.
    private val six = listOf(
        Was("Wake up", listOf(9 to 30), 2 + 4 + 8 + 16 + 32, "digital", snooze = 5, snoozes = 5, mission = "maths", level = 1, gentle = 180),
        Was("Wake up late", listOf(10 to 0), 1 + 8 + 64, "bells", snooze = 15, snoozes = 1, gentle = 600),
        Was("Pills", listOf(10 to 30, 16 to 30, 22 to 30), 127, "ringbell", flash = true, notes = "Ibuprofen\nAmoxicillin"),
        Was("Gym", listOf(17 to 0), 2 + 4 + 8 + 16 + 32, "digital", vibrate = true, lasts = 60),
        Was("One time event", listOf(18 to 0), 0, "bells", snooze = 5, vibrate = true),
        Was("Trash", listOf(21 to 0), 4 + 32, "digital")
    )

    private fun held(alarms: List<Alarm>, labels: List<String> = six.map { it.label }) {
        assertEquals("how many alarms a new clock has", 6, alarms.size)
        for ((i, was) in six.withIndex()) {
            val a = alarms[i]
            val who = "the alarm that was ${was.label}"
            assertEquals("$who is called", labels[i], a.label)
            assertEquals("$who rings at", was.times, a.allTimes())
            assertEquals("$who rings on", was.days, a.daysMask)
            assertEquals("$who sounds like", was.sound, a.sound)
            assertEquals("$who can be put off for", was.snooze, a.snoozeMinutes)
            assertEquals("$who can be put off this often", was.snoozes, a.snoozeLimit)
            assertEquals("$who shakes", was.vibrate, a.vibrate)
            assertEquals("$who flashes", was.flash, a.flash)
            assertEquals("$who wants done first", was.mission, a.mission)
            assertEquals("$who sets a sum this hard", was.level, a.missionLevel)
            assertEquals("$who takes this long to come up", was.gentle, a.gentleWakeSeconds)
            assertEquals("$who lasts", was.lasts, a.durationMinutes)
            assertEquals("$who has written on it", if (i == 2) null else "", a.notes.takeIf { i != 2 })
            assertFalse("$who is switched on", a.enabled)
            assertEquals("$who has been let off an occurrence", 0L, a.skippedOccurrence)
            assertEquals("$who has been put somewhere by hand", -1, a.order)
            assertEquals("$who plays a file", "", a.soundUri)
        }
        assertEquals("their ids", listOf(1, 2, 3, 4, 5, 6), alarms.map { it.id })
    }

    @Test
    fun `a new clock has the six in its list, as they were, and none of them on`() {
        val alarms = opened()
        held(alarms)
        assertEquals("what the pills are", six[2].notes, alarms[2].notes)
        // The one with no days is still for once: the rewrite that makes
        // old day-less alarms daily runs on a first opening too.
        assertTrue("the one-time event was made daily", alarms[4].once)
    }

    /** The alarms the phone itself has been asked to ring. */
    private fun armed(): Int {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return shadowOf(manager).scheduledAlarms
            .mapNotNull { shadowOf(it.operation).savedIntent }
            .count { it.component?.className?.endsWith("AlarmReceiver") == true }
    }

    @Test
    fun `none of them is going to ring`() {
        opened()
        AlarmScheduler.update(context)
        assertEquals("alarms the phone has been asked to ring", 0, armed())
        // And one that is switched on is: the count is not of nothing.
        AlarmStore.all(context)[0].enabled = true
        AlarmStore.save(context)
        AlarmScheduler.update(context)
        assertEquals("alarms armed with one of the six switched on", 1, armed())
    }

    @Test
    fun `they are written down, and read back the same`() {
        opened()
        assertTrue("nothing was written down", prefs.contains("pref_alarms_json"))
        AlarmStore.forget()
        val again = AlarmStore.all(context)
        held(again)
        assertEquals(six[2].notes, again[2].notes)
    }

    @Test
    fun `given once - a list emptied is left empty`() {
        opened()
        AlarmStore.all(context).clear()
        AlarmStore.save(context)
        // The newcomer's two answers are still not given: only the note
        // that the examples were handed over stands in the way.
        assertFalse(prefs.contains(Prefs.OVERLAY_ASKED))
        assertFalse(prefs.getBoolean(Prefs.FACE_ASKED, false))
        AlarmStore.forget()
        assertEquals("alarms after deleting all six and opening again", 0, opened().size)
        assertTrue(prefs.getBoolean(Prefs.ALARM_EXAMPLES, false))
    }

    @Test
    fun `somebody who has been using the app is given none`() {
        for (answered in listOf(Prefs.OVERLAY_ASKED, Prefs.FACE_ASKED)) {
            prefs.edit().clear().putBoolean(answered, true).commit()
            AlarmStore.forget()
            assertEquals("alarms given to somebody who had answered $answered", 0, opened().size)
            assertFalse("and it was noted as given", prefs.contains(Prefs.ALARM_EXAMPLES))
        }
    }

    @Test
    fun `an alarm set before the app was ever opened is the list`() {
        // The assistant's door: "set an alarm for seven", on a phone the
        // app has been installed on and never opened.
        AlarmStore.all(context).add(Alarm(id = 1, hour = 7, minute = 0, enabled = true, sound = Prefs.ALARM_SOUND_BELLS, daysMask = 0))
        AlarmStore.save(context)
        AlarmStore.forget()
        val alarms = opened()
        assertEquals("alarms in the list", 1, alarms.size)
        assertEquals(7, alarms[0].hour)
        // And they are not waiting for it to be deleted.
        AlarmStore.all(context).clear()
        AlarmStore.save(context)
        AlarmStore.forget()
        assertEquals("alarms once that one is deleted", 0, opened().size)
    }

    @Test
    @Config(qualifiers = "es")
    fun `in the phone's own language`() {
        val alarms = opened()
        held(alarms, listOf("Despertar", "Despertar tarde", "Pastillas", "Gimnasio", "Evento único", "Basura"))
        assertEquals("Ibuprofeno\nAmoxicilina", alarms[2].notes)
    }

    /** And the page they are first seen on, for the looking at. */
    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-xxhdpi")
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `the page of alarms a new clock opens on`() {
        prefs.edit().putString(Prefs.FACE, Face.ANALOG.key).commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            assertEquals(6, app.alarmsForTest().size)
            app.goToForTest(Card.ALARM)
            shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))
            val window = app.window.decorView
            val picture = android.graphics.Bitmap.createBitmap(
                window.width, window.height, android.graphics.Bitmap.Config.ARGB_8888
            )
            window.draw(android.graphics.Canvas(picture))
            val dir = java.io.File("build/screenshots").apply { mkdirs() }
            java.io.File(dir, "alarm-examples.png").outputStream().use {
                picture.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            println("SHOT alarm-examples ${window.width}x${window.height}")
            // Six cards, and every switch on them off.
            val list = app.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.alarms_recycler)
            assertEquals("cards on the page", 6, list.adapter?.itemCount)
            for (i in 0 until list.childCount) {
                val switch = list.getChildAt(i).findViewById<androidx.appcompat.widget.SwitchCompat>(R.id.alarm_enabled)
                assertFalse("the switch on card $i is on", switch.isChecked)
            }
            assertTrue("no card was laid out to be looked at", list.childCount >= 4)
        }
    }

    @Test
    fun `the days are a working week, a weekend's worth, every day, none, and two`() {
        val alarms = AlarmExamples.list(context)
        // Calendar's days: Sunday is 1.
        fun days(a: Alarm) = (1..7).filter { a.ringsOn(it) && !a.once }
        assertEquals(listOf(2, 3, 4, 5, 6), days(alarms[0]))
        assertEquals(listOf(1, 4, 7), days(alarms[1]))
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7), days(alarms[2]))
        assertEquals(listOf(2, 3, 4, 5, 6), days(alarms[3]))
        assertEquals(emptyList<Int>(), days(alarms[4]))
        assertEquals(listOf(3, 6), days(alarms[5]))
    }
}
