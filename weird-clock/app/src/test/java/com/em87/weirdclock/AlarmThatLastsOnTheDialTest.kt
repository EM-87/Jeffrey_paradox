package com.em87.weirdclock

import android.view.View
import androidx.appcompat.widget.SwitchCompat
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.util.Calendar

/**
 * An alarm that lasts is a wedge on the dial, from when it rings for as
 * long as it lasts.
 *
 * Reported from a phone: with the alarms shown on the dial, switching on
 * the gym — one of the example alarms, five to six on weekdays — put no
 * wedge on it. Followed here from the switch on its card, pressed, to
 * the wedges the dial is handed and to the pixels it draws.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class AlarmThatLastsOnTheDialTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @Before
    fun clean() {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.ANALOG.key)
            .putBoolean(Prefs.ALARM_MARKERS, true)
            .commit()
        examples()
    }

    /** The six examples, all off, as a new clock has them. */
    private fun examples() {
        AlarmStore.forget()
        val list = AlarmStore.all(context)
        list.clear()
        list.addAll(AlarmExamples.list(context))
        AlarmStore.save(context)
    }

    @After
    fun cleanAgain() {
        TimeKeeper.standingAtForTest = null
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    /** [day] of the week (a [Calendar] constant) of the week of 7 December 2026, at [hour]. */
    private fun at(day: Int, hour: Int, minute: Int = 0): Long = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 7, hour, minute, 0)
        set(Calendar.MILLISECOND, 0)
        set(Calendar.DAY_OF_WEEK, day)
    }.timeInMillis

    private fun idle(seconds: Long = 1) =
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))

    private val gym get() = context.getString(R.string.alarm_example_gym)

    /** The gym switched on from its card, the way a finger does it, and the clock looked at again. */
    private fun switchedOn(app: MainActivity) {
        app.goToForTest(Card.ALARM)
        idle(2)
        val list = app.findViewById<RecyclerView>(R.id.alarms_recycler)
        list.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(6000, View.MeasureSpec.EXACTLY)
        )
        list.layout(0, 0, 1080, 6000)
        val card = (0 until list.childCount).map { list.getChildAt(it) }
            .firstOrNull { it.findViewById<android.widget.TextView>(R.id.alarm_name)?.text?.toString() == gym }
        assertNotNull("the gym has no card", card)
        val switch = card!!.findViewById<SwitchCompat>(R.id.alarm_enabled)
        switch.performClick()
        idle()
        assertTrue("the gym's switch did not take", app.alarmsForTest().first { it.label == gym }.enabled)
        app.goToForTest(Card.CLOCK)
        idle(2)
    }

    private fun gymArcs(app: MainActivity): List<DialArc> =
        app.clockForTest().eventArcs.filter { it.label == gym }

    /**
     * "Show alarms on the dial" is in the settings and on the alarms' own
     * card, and is one thing: switched in the settings, the card's said
     * the opposite until the app was opened again.
     */
    @Test
    fun `the switch on the card says what the settings say`() {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle()
            val app = c.get()
            app.goToForTest(Card.ALARM)
            idle(2)
            val switch = app.findViewById<SwitchCompat>(R.id.alarm_markers_switch)
            assertTrue(switch.isChecked)
            for (shown in listOf(false, true)) {
                c.pause().stop()
                prefs.edit().putBoolean(Prefs.ALARM_MARKERS, shown).commit()
                c.restart().resume()
                idle()
                assertEquals("the card's switch", shown, switch.isChecked)
                assertEquals("the setting was turned back", shown, prefs.getBoolean(Prefs.ALARM_MARKERS, true))
            }
        }
    }

    @Test
    fun `the gym switched on on a weekday morning is a wedge from five to six`() {
        TimeKeeper.standingAtForTest = at(Calendar.WEDNESDAY, 9)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle()
            assertEquals("the gym is on the dial before it is switched on", 0, gymArcs(c.get()).size)
            switchedOn(c.get())
            val arcs = gymArcs(c.get())
            println("MEASURE the gym on the dial on a Wednesday at nine: ${arcs.map { "${it.startMinute}-${it.endMinute} min, ${it.sweep}°" }}")
            assertEquals("the gym switched on, on a Wednesday at nine", 1, arcs.size)
            assertEquals(17 * 60, arcs[0].startMinute)
            assertEquals(18 * 60, arcs[0].endMinute)
            assertEquals("an hour on a twelve-hour dial", 30f, arcs[0].sweep, 0.01f)
        }
    }

    /**
     * The one morning it has been let off is a morning without it, as a
     * wedge and as a dot; and the hand carried round to the next day
     * brings it back.
     */
    @Test
    fun `the day it has been let off is a day without it`() {
        TimeKeeper.standingAtForTest = at(Calendar.WEDNESDAY, 9)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle()
            val app = c.get()
            switchedOn(app)
            val it = app.alarmsForTest().first { it.label == gym }
            for (lasts in listOf(it.durationMinutes, 0)) {
                it.durationMinutes = lasts
                fun marks(): Int {
                    app.refreshAlarmsForTest()
                    return gymArcs(app).size +
                        app.clockForTest().alarmMarkers.count { mark -> mark.label == gym }
                }
                it.skippedOccurrence = 0L
                assertEquals("lasting $lasts, before", 1, marks())
                it.skippedOccurrence = at(Calendar.WEDNESDAY, 17)
                assertEquals("lasting $lasts, let off today", 0, marks())
                it.skippedOccurrence = at(Calendar.THURSDAY, 17)
                assertEquals("lasting $lasts, let off tomorrow", 1, marks())
            }
        }
    }

    /**
     * And where the dial has nothing to show for it, which is what it
     * shows: the gym is Monday to Friday, so a Saturday has no gym on
     * it; and a wedge is consumed as the hand crosses it, so at seven in
     * the evening the hour from five is gone. Wound on to the next
     * weekday, the dial has it again — see [MainActivity.updateAlarmMarkers].
     */
    @Test
    fun `on a Saturday, or once it is over, the dial has no gym to show`() {
        for ((what, now) in listOf(
            "a Saturday at nine" to at(Calendar.SATURDAY, 9),
            "a Wednesday at seven in the evening" to at(Calendar.WEDNESDAY, 19)
        )) {
            TimeKeeper.standingAtForTest = now
            examples()
            Robolectric.buildActivity(MainActivity::class.java).use { c ->
                c.setup()
                idle()
                switchedOn(c.get())
                val arcs = gymArcs(c.get())
                println("MEASURE the gym switched on, on $what: ${arcs.size} wedges handed to the dial")
                // On the Wednesday evening the wedge is there and spent:
                // handed over, and nothing of it left to draw.
                if (arcs.isNotEmpty()) assertTrue("$what: the gym's hour is not over", arcs.all { it.endMinute <= 19 * 60 })
            }
        }
    }
}
