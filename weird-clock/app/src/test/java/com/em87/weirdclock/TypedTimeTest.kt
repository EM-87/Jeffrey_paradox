package com.em87.weirdclock

import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.timepicker.MaterialTimePicker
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
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * A time is typed on the world, not wound; and on the sundial no time is
 * set at all.
 *
 * "En el Hemisférico (globo) debería usarse el teclado." The world has
 * no hands to wind, and the dial it used to borrow for it is not brought
 * out any more: a time is typed on the keypad. "En el solar no debería
 * haber alarmas… si hay una alarma programada y estás en solar, pues que
 * suene, pero que no se puedan configurar las alarmas desde el solar" and
 * "en el solar no debería teclearse nada": the sundial sets no hour, no
 * length and no bell, and what was set to ring on another face rings.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TypedTimeTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @After
    fun clean() {
        TimeKeeper.standingAtForTest = null
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    private fun idle(ms: Long) = shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun on(face: Face, keep: Boolean = false, block: (MainActivity) -> Unit) {
        (if (keep) prefs.edit() else prefs.edit().clear())
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, face.key)
            .commit()
        AlarmStore.forget()
        TimeKeeper.standingAtForTest = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.AUGUST, 27, 14, 5, 0)
        }.timeInMillis
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle(1000)
            block(c.get())
        }
    }

    private fun picker(app: MainActivity): MaterialTimePicker? =
        app.supportFragmentManager.findFragmentByTag(MainActivity.TYPED_TIME) as? MaterialTimePicker

    @Test
    fun `the world types an alarm's time on the keypad`() = on(Face.HEMISPHERE) { app ->
        val draft = app.windAlarmForTest(7, 30)
        idle(500)
        val keys = picker(app)
        assertNotNull("no keypad to type the time on", keys)
        assertEquals("the time is not typed", MaterialTimePicker.INPUT_MODE_KEYBOARD, keys!!.inputMode)
        assertFalse("morning and afternoon on a clock of twenty-four hours", amPm(keys))
        assertEquals("it does not start at the alarm's hour", 7, keys.hour)
        assertEquals("it does not start at the alarm's minute", 30, keys.minute)
        assertFalse("a dial was brought out as well", app.findViewById<View>(R.id.clock_view)?.isShown == true)
        assertTrue("the world went away while the time was typed", app.findViewById<View>(R.id.hemisphere_view)?.isShown == true)
        app.typedTimeForTest(7, 45)
        idle(1000)
        assertEquals("the hour typed", 7, draft.hour)
        assertEquals("the minute typed", 45, draft.minute)
        assertNull("the keypad stayed", picker(app))
    }

    /** On a clock of twelve hours as well: typed, and in its twelve hours. */
    @Test
    fun `on twelve hours it is typed too`() {
        prefs.edit().putBoolean(Prefs.HOUR_24, false).commit()
        on(Face.HEMISPHERE, keep = true) { app ->
            app.windAlarmForTest(19, 30)
            idle(500)
            val keys = picker(app)!!
            assertEquals("the time is not typed", MaterialTimePicker.INPUT_MODE_KEYBOARD, keys.inputMode)
            assertTrue("no morning and afternoon on a clock of twelve hours", amPm(keys))
            assertEquals(19, keys.hour)
        }
    }

    /**
     * Whether the keypad offers morning and afternoon, which a clock of
     * twelve hours needs. The picker has the toggle twice, once on its dial
     * and once by its keys, and only the one in use is on the glass.
     */
    private fun amPm(keys: MaterialTimePicker): Boolean {
        fun shown(v: View): Boolean {
            if (v.id == com.google.android.material.R.id.material_clock_period_toggle && v.isShown) return true
            return v is android.view.ViewGroup && (0 until v.childCount).any { shown(v.getChildAt(it)) }
        }
        return keys.view?.let { shown(it) } == true
    }

    @Test
    fun `its OK is the time typed, and back to the alarm`() = on(Face.HEMISPHERE) { app ->
        val draft = app.windAlarmForTest(6, 10)
        idle(500)
        val keys = picker(app)!!
        // What the keys would have put there.
        keys.hour = 21
        keys.minute = 5
        keys.view!!.findViewById<Button>(com.google.android.material.R.id.material_timepicker_ok_button).performClick()
        idle(1000)
        assertEquals(21, draft.hour)
        assertEquals(5, draft.minute)
        assertNull("the keypad stayed", picker(app))
        assertFalse("still setting a time after OK", app.settingForTest())
        assertNotNull("the alarm it was set for did not come back", app.openSheetForTest())
    }

    @Test
    fun `given up, the alarm made for it goes with it`() = on(Face.HEMISPHERE) { app ->
        app.windNewAlarmForTest(8, 0)
        idle(500)
        assertNotNull(picker(app))
        picker(app)!!.view!!.findViewById<Button>(com.google.android.material.R.id.material_timepicker_cancel_button).performClick()
        idle(1000)
        assertNull("the keypad stayed", picker(app))
        assertEquals("an alarm nobody gave a time to was kept", 0, app.alarmCountForTest())
    }

    /** Built again with the keypad open, the new screen does not inherit a keypad typing for nothing. */
    @Test
    fun `a keypad does not outlive the screen it was typing for`() {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.HEMISPHERE.key)
            .commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle(1000)
            c.get().windAlarmForTest(7, 30)
            idle(500)
            assertNotNull(picker(c.get()))
            c.recreate()
            idle(1000)
            assertNull("a keypad typing for a screen that has gone", picker(c.get()))
        }
    }

    @Test
    fun `the sundial sets no hour, no length and no bell`() = on(Face.SUNDIAL) { app ->
        app.showReminderSheetForTest(2026, 8, 28)
        idle(800)
        val sheet = app.openSheetForTest()
        assertNotNull("no reminder to edit", sheet)
        for ((id, what) in listOf(
            R.id.rsheet_row_alarm to "a bell", R.id.rsheet_row_time to "an hour",
            R.id.rsheet_row_duration to "a length", R.id.rsheet_row_sound to "a sound",
            R.id.rsheet_row_snooze to "a warning"
        )) {
            assertEquals("$what can be set on the sundial", View.GONE, sheet!!.findViewById<View>(id).visibility)
        }
        // And asked for directly, nothing is set: no keypad, no dial.
        app.windAlarmForTest(7, 30)
        idle(500)
        assertNull("a keypad on the sundial", picker(app))
        assertFalse("a time being set on the sundial", app.settingForTest())
        assertFalse("a dial brought out on the sundial", app.findViewById<View>(R.id.clock_view)?.isShown == true)
    }

    /** What was set to ring on another face rings, and keeps ringing when it is looked at here. */
    @Test
    fun `a reminder set to ring elsewhere still rings after the sundial has saved it`() = on(Face.SUNDIAL) { app ->
        val ringing = Reminder(id = 77, year = 2026, month = 8, day = 28, hour = 10, minute = 20, label = "Misa", rings = true)
        app.showReminderSheetForTest(ringing)
        idle(800)
        val sheet = app.openSheetForTest()!!
        assertEquals("a sound for its bell on the sundial", View.GONE, sheet.findViewById<View>(R.id.rsheet_row_sound).visibility)
        sheet.findViewById<View>(R.id.rsheet_save).performClick()
        idle(800)
        val saved = app.remindersForTest().single { it.id == 77 }
        assertTrue("saved on the sundial, it no longer rings", saved.rings)
        assertEquals("its hour was lost", 10, saved.hour)
        assertEquals(20, saved.minute)
    }

    @Test
    fun `a reminder on another face may still ring`() = on(Face.ANALOG) { app ->
        app.showReminderSheetForTest(2026, 8, 28)
        idle(800)
        assertEquals(
            View.VISIBLE,
            app.openSheetForTest()!!.findViewById<View>(R.id.rsheet_row_alarm).visibility
        )
    }

    @Test
    fun `the dial still winds a time on the face with hands`() = on(Face.ANALOG) { app ->
        app.windAlarmForTest(7, 30)
        idle(500)
        assertNull("a keypad on the face with hands", picker(app))
        assertTrue("no dial to wind", app.findViewById<View>(R.id.clock_view)?.isShown == true)
    }
}
