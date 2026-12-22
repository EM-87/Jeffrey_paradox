package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.preference.PreferenceManager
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
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import java.util.Calendar

/**
 * What the ring of hours round the world is marked with: everything that
 * rings in the day that starts at the instant the world is showing.
 *
 * Seen on a phone: an alarm with two hours had one mark, at the first of
 * them; an alarm that rings on Mondays was marked on a Saturday; and one
 * switched on from its card was not marked at all until the app had been
 * left and come back to.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AlarmsOnTheRimTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @Before
    fun clean() {
        PhoneZone.move("Europe/Madrid")
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.HEMISPHERE.key)
            .commit()
        AlarmStore.forget()
        ReminderStore.forget()
    }

    @After
    fun cleanAgain() {
        TimeKeeper.standingAtForTest = null
        prefs.edit().clear().commit()
        AlarmStore.forget()
        ReminderStore.forget()
        PhoneZone.goHome()
    }

    /** Local time in Madrid. 22 December 2026 is a Tuesday. */
    private fun at(day: Int, hour: Int, minute: Int = 0, month: Int = 12): Long =
        Calendar.getInstance().apply {
            set(2026, month - 1, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun alarm(
        hour: Int, minute: Int = 0, mask: Int = Alarm.ALL_DAYS, more: List<Int> = emptyList()
    ) = Alarm(
        1, hour, minute, true, Prefs.ALARM_SOUND_BELLS, daysMask = mask,
        extraTimes = more.toMutableList()
    )

    /** What the ring is marked with for [alarms], from [from]. */
    private fun marks(from: Long, vararg alarms: Alarm, now: Long = from): List<Long> =
        AlarmScheduler.ringsInTheDayFrom(from, alarms.toList(), emptyList(), now).sorted()

    // -------------------------------------------------- what rings, and when

    /** Every hour of an alarm that has several, each where it next falls. */
    @Test
    fun `an alarm with two hours is two marks`() {
        val pills = alarm(12, 47, more = listOf(16 * 60 + 47))
        assertEquals(listOf(at(22, 12, 47), at(22, 16, 47)), marks(at(22, 9), pills))
        // Between the two of them, the first is tomorrow's.
        assertEquals(listOf(at(22, 16, 47), at(23, 12, 47)), marks(at(22, 13), pills))
    }

    /** One that does not ring in the day ahead is not on it. */
    @Test
    fun `a day it does not ring is a ring without it`() {
        val work = alarm(7, mask = Alarm.WEEKDAYS)
        assertEquals("Friday night, with Saturday ahead", emptyList<Long>(), marks(at(25, 20), work))
        assertEquals("Sunday night, with Monday ahead", listOf(at(28, 7)), marks(at(27, 20), work))
        assertEquals("switched off", emptyList<Long>(), marks(at(27, 20), work.copy(enabled = false)))
    }

    /** The morning it has been let off is a morning it does not ring. */
    @Test
    fun `the one it has been let off is not marked`() {
        val daily = alarm(7).apply { skippedOccurrence = at(23, 7) }
        assertEquals(emptyList<Long>(), marks(at(22, 20), daily))
        assertEquals("the day after is like any other", listOf(at(24, 7)), marks(at(23, 20), daily))
    }

    /** A one-off rings once, and a world turned to next week does not show it there. */
    @Test
    fun `a one-off is marked on the day it rings and on no other`() {
        val now = at(22, 20)
        val once = alarm(7, mask = 0).apply { armedAt = now }
        assertEquals(listOf(at(23, 7)), marks(now, once))
        assertEquals("next week", emptyList<Long>(), marks(at(29, 20), once, now = now))
        assertEquals("last week", emptyList<Long>(), marks(at(15, 20), once, now = now))
    }

    /**
     * An instant and not a time of day: the night the clocks go back has
     * an hour more in it.
     */
    @Test
    fun `the night the clocks change is as long as it is`() {
        val evening = at(24, 22, month = 10)
        val rings = marks(evening, alarm(7))
        assertEquals(listOf(evening + 10 * 3_600_000L), rings)
    }

    /** And the calendar's reminders that ring, when they ring. */
    @Test
    fun `a reminder that rings is marked when it rings`() {
        val dentist = Reminder(1, 2026, 12, 23, 10, 0, "", rings = true, leadMinutes = 60)
        fun on(r: Reminder) = AlarmScheduler.ringsInTheDayFrom(at(22, 20), emptyList(), listOf(r), at(22, 20))
        assertEquals(listOf(at(23, 9)), on(dentist))
        assertEquals("one that only marks the day", emptyList<Long>(), on(dentist.copy(rings = false)))
        assertEquals("one that is next week", emptyList<Long>(), on(dentist.copy(day = 30)))
    }

    // ---------------------------------------------------- where it is drawn

    private val size = 1000

    private fun globe(at: Long, rings: ((Long) -> List<Long>)?): HemisphereView =
        HemisphereView(context).apply {
            theme = ClockThemes.MIDNIGHT
            view = Hemisphere.View.NORTH
            latitude = 40.4
            longitude = -3.7
            located = true
            showSun = false
            showMoon = false
            alarmsOn = rings
            atMs = at
            measure(
                View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, size, size)
        }

    private fun shoot(v: View): Bitmap =
        Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            .also { v.draw(Canvas(it)) }

    /** Which way from the middle the green is, in degrees anticlockwise from the right, or null. */
    private fun bearingOfTheMark(map: Bitmap): Double? {
        var x = 0.0
        var y = 0.0
        var n = 0
        for (py in 0 until map.height) for (px in 0 until map.width) {
            val p = map.getPixel(px, py)
            if (kotlin.math.abs((p shr 16 and 0xFF) - 0x7C) < 24 &&
                kotlin.math.abs((p shr 8 and 0xFF) - 0xE0) < 24 &&
                kotlin.math.abs((p and 0xFF) - 0x8A) < 24
            ) {
                x += px + 0.5 - size / 2.0
                y += size / 2.0 - (py + 0.5)
                n++
            }
        }
        return if (n < 10) null else Math.toDegrees(kotlin.math.atan2(y, x))
    }

    /**
     * A mark stands where the sun will be over your head as it rings: the
     * ring is the sun's hours and an alarm is the phone's.
     */
    @Test
    fun `a mark stands at the hour the sun will be keeping`() {
        val from = at(22, 9)
        for (ring in listOf(at(22, 12, 47), at(22, 16, 47), at(23, 3, 30), at(23, 7))) {
            val seen = bearingOfTheMark(shoot(globe(from) { listOf(ring) }))
            assertTrue("no mark for ${java.util.Date(ring)}", seen != null)
            // The phone's hour for it and what the sundial says is
            // between that and the sun's, which is another way there.
            val civil = Calendar.getInstance().apply { timeInMillis = ring }
            val solar = civil.get(Calendar.HOUR_OF_DAY) + civil.get(Calendar.MINUTE) / 60.0 +
                SolarTime.offsetMs(-3.7, ring) / 3_600_000.0
            val due = Hemisphere.wrap((solar - 12.0) * 15.0)
            assertEquals(
                "the mark for ${java.util.Date(ring)}",
                0.0, Hemisphere.wrap(seen!! - due), 0.6
            )
        }
    }

    /** Nothing green where nothing rings, or where nobody was told. */
    @Test
    fun `nothing that rings is nothing on the ring`() {
        assertEquals(null, bearingOfTheMark(shoot(globe(at(22, 9)) { emptyList() })))
        assertEquals(null, bearingOfTheMark(shoot(globe(at(22, 9), null))))
    }

    /** Asked of the day the world has been turned to, and once a minute at the most. */
    @Test
    fun `it is asked about the day the world is showing`() {
        val asked = mutableListOf<Long>()
        val world = globe(at(22, 9)) { from -> asked.add(from); emptyList() }
        repeat(5) { shoot(world) }
        assertEquals("asked in one minute", listOf(at(22, 9)), asked)
        world.atMs = at(22, 9) + 60_000L
        shoot(world)
        assertEquals("asked a minute later", at(22, 9) + 60_000L, asked.last())
        world.windForTest(3 * 86_400_000L)
        shoot(world)
        assertEquals("asked three days on", at(25, 9) + 60_000L, asked.last())
        val before = asked.size
        world.alarmsChanged()
        shoot(world)
        assertEquals("asked once the alarms have changed", before + 1, asked.size)
    }

    // ---------------------------------------------------------- in the app

    private fun idle(seconds: Long = 1) =
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))

    /** Switched on from its card, and there without leaving the app. */
    @Test
    fun `an alarm switched on is on the ring at once`() {
        val now = System.currentTimeMillis()
        val soon = Calendar.getInstance().apply { timeInMillis = now + 5 * 3_600_000L }
        val list = AlarmStore.all(context)
        list.clear()
        list.add(
            alarm(soon.get(Calendar.HOUR_OF_DAY), soon.get(Calendar.MINUTE)).copy(enabled = false)
        )
        AlarmStore.save(context)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle(4)
            val app = c.get()
            val world = app.hemisphereForTest()!!
            // The world comes in opened out, over its ring: pinched shut, to
            // have the ring to look at.
            world.zoom = Hemisphere.ZOOM_MIN
            shoot(world)
            assertEquals("marked before it is on", emptyList<Long>(), world.ringsForTest())
            app.toggleAlarmForTest(app.alarmsForTest().first(), true)
            shoot(world)
            val marks = world.ringsForTest()
            assertEquals("marks once it is on", 1, marks.size)
            assertTrue("marked ${marks[0] - now} ms ahead", marks[0] - now in 4 * 3_600_000L..5 * 3_600_000L)
            // And the row that takes them off takes them off.
            prefs.edit().putBoolean(Prefs.HEMISPHERE_ALARMS, false).commit()
            app.applyPreferencesForTest()
            shoot(world)
            assertEquals("marked with the row off", emptyList<Long>(), world.ringsForTest())
        }
    }
}
