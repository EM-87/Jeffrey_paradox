package com.em87.weirdclock

import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.widget.TextView
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * An hour written out, on a clock set to twelve hours.
 *
 * The setting was obeyed by the digits, by the cities on the globe and by
 * the dial an alarm is set on, and the list of the alarms went on writing
 * them out of twenty-four, and the reminders.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class HourTextTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @Before
    fun twoAlarms() {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putBoolean(Prefs.ONCE_MIGRATED, true)
            .commit()
        AlarmStore.forget()
        AlarmStore.all(context).apply {
            clear()
            add(Alarm(id = 1, hour = 22, minute = 30, enabled = true, sound = Prefs.ALARM_SOUND_BELLS, extraTimes = mutableListOf(23 * 60 + 5)))
        }
        AlarmStore.save(context)
    }

    @After
    fun tidy() {
        PhoneZone.goHome()
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    private fun written(hour24: Boolean, vararg at: Pair<Int, Int>): List<String> {
        prefs.edit().putBoolean(Prefs.HOUR_24, hour24).commit()
        return at.map { (h, m) -> HourText.of(prefs, h, m) }
    }

    @Test
    fun `an hour is written out of twenty-four or of twelve`() {
        assertEquals(listOf("00:00", "07:05", "12:00", "22:30"), written(true, 0 to 0, 7 to 5, 12 to 0, 22 to 30))
        assertEquals(listOf("12:00 AM", "7:05 AM", "12:00 PM", "10:30 PM"), written(false, 0 to 0, 7 to 5, 12 to 0, 22 to 30))
    }

    /** Half past two is half past two on every day of the year, the one that has none included. */
    @Test
    fun `it is no hour of any day`() {
        for (zone in listOf("Europe/Madrid", "America/New_York", "Asia/Kolkata")) {
            PhoneZone.move(zone)
            assertEquals(listOf("2:30 AM", "11:59 PM"), written(false, 2 to 30, 23 to 59))
        }
    }

    /** On the cards of the two clocks that write them, and again when the setting is changed. */
    @Test
    fun `the alarms are written as the clock is`() {
        for (face in listOf(Face.DIGITAL, Face.HEMISPHERE)) {
            prefs.edit().putString(Prefs.FACE, face.key).putBoolean(Prefs.HOUR_24, true).commit()
            Robolectric.buildActivity(MainActivity::class.java).use { c ->
                c.setup()
                fun idle() = shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
                c.get().goToForTest(Card.ALARM)
                idle()
                fun said(id: Int): CharSequence =
                    c.get().findViewById<RecyclerView>(R.id.alarms_recycler).getChildAt(0).findViewById<TextView>(id).text
                assertEquals("22:30", said(R.id.alarm_time).toString())
                assertEquals("23:05", said(R.id.alarm_extra_times).toString())
                c.pause().stop()
                prefs.edit().putBoolean(Prefs.HOUR_24, false).commit()
                c.restart().resume()
                idle()
                val time = said(R.id.alarm_time)
                assertEquals("$face", "10:30 PM", time.toString())
                assertEquals("$face", "11:05 PM", said(R.id.alarm_extra_times).toString())
                // The hour is what is read across a room, and the half of
                // the day no more than a word after it.
                val small = (time as Spanned).getSpans(0, time.length, RelativeSizeSpan::class.java).single()
                assertTrue("as large as the hour", small.sizeChange < 0.6f)
                assertEquals("10:30".length, time.getSpanStart(small))
                assertEquals(time.length, time.getSpanEnd(small))
            }
        }
    }
}
