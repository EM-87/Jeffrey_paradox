package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.timepicker.MaterialTimePicker
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 * How long a thing lasts, set on the digits.
 *
 * Asked "¿cuánto dura?" they said the hour it ends at: 08:35 for a quarter
 * of an hour begun at twenty past eight, which reads as eight hours and a
 * half. The hands may, because the number under them says the length. Shown
 * the two ways out, Eduardo took the one where the digits answer what they
 * are asked — and wondered whether this was the three minutes of the menus,
 * which are how long an alarm *rings*. So the words say what it is that
 * lasts, too.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "es-w411dp-h891dp-xxhdpi")
class LengthOnTheDigitsTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    private val minute = 60_000L

    @Before
    fun clean() {
        AlarmStore.forget()
        TimeKeeper.standingAtForTest =
            Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 26, 10, 9, 0) }.timeInMillis
    }

    @After
    fun cleanAgain() {
        TimeKeeper.standingAtForTest = null
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    private fun idle(ms: Long = 1000) =
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    /** The app with one alarm: the gym, at twenty past eight, for [lasts] minutes. */
    private fun app(face: Face, lasts: Int = 15, hour24: Boolean = true, at: Pair<Int, Int> = 8 to 20, look: (MainActivity) -> Unit) {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putBoolean(Prefs.HOUR_24, hour24)
            .putString(Prefs.FACE, face.key)
            .commit()
        AlarmStore.forget()
        AlarmStore.all(context).apply {
            clear()
            add(
                Alarm(id = 1, hour = at.first, minute = at.second, enabled = true, sound = Prefs.ALARM_SOUND_BELLS, label = "Gimnasio")
                    .also { it.durationMinutes = lasts }
            )
        }
        AlarmStore.save(context)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle()
            look(c.get())
        }
    }

    /** A row of the sheet that is up, pressed. */
    private fun press(app: MainActivity, row: Int) {
        app.openSheetForTest()!!.findViewById<View>(row)!!.performClick()
        idle()
    }

    /** The alarm's sheet opened, and how long it lasts asked for. */
    private fun askHowLong(app: MainActivity) {
        app.showAlarmSheetForTest(AlarmStore.all(context).first { it.id == 1 })
        idle()
        press(app, R.id.sheet_row_duration)
        assertTrue("nothing is being set", app.settingForTest())
    }

    /** What the digits have on them, as it is read: a sun or a moon is a star. */
    private fun read(digits: DigitalClockView): String = digits.cellsForTest().joinToString("") {
        when (it) {
            is Cell.Number -> it.text
            is Cell.Colon -> ":"
            is Cell.Token -> "*"
            else -> "?"
        }
    }

    private fun said(app: MainActivity, id: Int): String =
        app.openSheetForTest()!!.findViewById<TextView>(id)!!.text.toString()

    // --------------------------------------------------------- the digits

    @Test
    fun `asked how long an alarm lasts, the digits say how long`() = app(Face.DIGITAL) { app ->
        askHowLong(app)
        val digits = app.digitalForTest()!!
        assertEquals("00:15", read(digits))
        // Half an hour more, on the drum of the tens of minutes.
        digits.rollForTest(10, 3)
        assertEquals("00:45", read(digits))
        app.confirmAlarmSetForTest()
        idle()
        assertEquals("45 min", said(app, R.id.sheet_duration_value))
        assertEquals("back to telling the time", null, digits.settingMs)
    }

    /** Kept as it is, it is what it was: an hour and a half is not wound from anywhere. */
    @Test
    fun `the tick alone changes nothing`() {
        for (at in listOf(8 to 20, 0 to 0, 23 to 50)) app(Face.DIGITAL, lasts = 90, at = at) { app ->
            askHowLong(app)
            assertEquals("at $at", "01:30", read(app.digitalForTest()!!))
            app.confirmAlarmSetForTest()
            idle()
            assertEquals("at $at", "90 min", said(app, R.id.sheet_duration_value))
        }
    }

    @Test
    fun `how long a reminder lasts is said the same way`() = app(Face.DIGITAL) { app ->
        app.showReminderSheetForTest(2026, 12, 28)
        idle()
        press(app, R.id.rsheet_row_duration)
        val digits = app.digitalForTest()!!
        assertEquals("00:15", read(digits))
        digits.rollForTest(60, 2)
        assertEquals("02:15", read(digits))
        app.confirmAlarmSetForTest()
        idle()
        assertEquals("135 min", said(app, R.id.rsheet_duration_value))
    }

    /** Built again half way, or turned over, the digits go on from where they were. */
    @Test
    fun `laid out again, it is the length still`() = app(Face.DIGITAL) { app ->
        askHowLong(app)
        app.digitalForTest()!!.rollForTest(1, 5)
        app.applyPreferencesForTest()
        idle()
        assertEquals("00:20", read(app.digitalForTest()!!))
    }

    /** A length is no hour of any day: on twelve hours as well there is no morning in it. */
    @Test
    fun `a length is neither in the morning nor in the afternoon`() = app(Face.DIGITAL, hour24 = false) { app ->
        askHowLong(app)
        val digits = app.digitalForTest()!!
        assertEquals("00:15", read(digits))
        app.confirmAlarmSetForTest()
        idle()
        assertTrue("the clock lost its morning: ${read(digits)}", read(digits).endsWith("*"))
        app.openSheetForTest()!!.dismiss()
        idle()
        // Nor is the hour the thing is at a length.
        app.windNewAlarmForTest(19, 30)
        idle()
        assertEquals("07:30*", read(digits))
    }

    // --------------------------------------------------------- its ends

    private fun face(at: Long, length: Boolean): DigitalClockView = DigitalClockView(context).apply {
        settingLength = length
        settingMs = at
        measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1400, View.MeasureSpec.EXACTLY)
        )
        layout(0, 0, 1080, 1400)
        draw(Canvas(Bitmap.createBitmap(1080, 1400, Bitmap.Config.ARGB_8888)))
    }

    /** [view] thrown as hard as can be on the drum worth [weight], and come to rest. */
    private fun thrown(view: DigitalClockView, weight: Int, up: Boolean) {
        view.flingForTest(weight, if (up) 1_000_000f else -1_000_000f)
        view.glideForTest()!!.let { it.standAtForTest(it.lastsMs) }
    }

    /**
     * Nothing is less than nothing. The day is round and a length is not:
     * a flick down from a quarter of an hour went by nought and came to
     * rest at twenty-three hours and something.
     */
    @Test
    fun `a length stops at nothing, and short of a day`() {
        val view = face(15 * minute, length = true)
        thrown(view, 1, up = false)
        assertEquals("thrown down", "00:00", read(view))
        view.rollForTest(1, -1)
        assertEquals("00:00", read(view))
        val long = face((23 * 60 + 50) * minute, length = true)
        thrown(long, 1, up = true)
        assertEquals("thrown up", "23:59", read(long))
        long.rollForTest(1, 1)
        assertEquals("23:59", read(long))
        // And the hour of a thing goes round as it did.
        val hour = face(15 * minute, length = false)
        hour.rollForTest(1, -16)
        assertEquals("23:59", read(hour))
    }

    /** The digit a finger throws comes to its nought, or its last, and the ones nobody touched stay as they are. */
    @Test
    fun `thrown to the end, a drum leaves the others alone`() {
        for ((weight, down, up) in listOf(Triple(60, "00:45", "23:45"), Triple(600, "03:45", "23:45"), Triple(10, "00:05", "05:25"))) {
            val from = if (weight == 10) 25 * minute else (13 * 60 + 45) * minute
            assertEquals("$weight down", down, face(from, length = true).also { thrown(it, weight, up = false) }.let(::read))
            // Twenty-two clicks is as far as a drum runs on by itself.
            val high = if (weight == 10) (1 * 60 + 45) * minute else from
            assertEquals("$weight up", up, face(high, length = true).also { thrown(it, weight, up = true) }.let(::read))
        }
    }

    /** Dragged past nothing and back in one go it is where it was, as a drag that comes back always is. */
    @Test
    fun `dragged past nothing and back, it is where it was`() {
        val view = face((1 * 60 + 45) * minute, length = true)
        val told = ArrayList<Long>()
        view.onSettingChanged = { told += it / minute }
        var clicks = 0
        view.onDetent = { clicks++ }
        val (x, y) = view.grabForTest(60)
        val click = context.resources.displayMetrics.density * 26f
        fun send(action: Int, at: Float) = view.onTouchEvent(MotionEvent.obtain(0, 0, action, x, at, 0))
        send(MotionEvent.ACTION_DOWN, y)
        send(MotionEvent.ACTION_MOVE, y + click * 1.4f)
        assertEquals("00:45", read(view))
        send(MotionEvent.ACTION_MOVE, y + click * 3.4f)
        assertEquals("00:45", read(view))
        assertEquals("it clicks against its stop", 1, clicks)
        send(MotionEvent.ACTION_MOVE, y)
        assertEquals("01:45", read(view))
        send(MotionEvent.ACTION_UP, y)
        assertEquals("what the app was told", listOf(45L, 105L), told)
    }

    // --------------------------------------------------------- the words

    /**
     * What lasts is what the alarm is for, and not its ringing, which has
     * a setting of its own — three minutes, unless told otherwise.
     */
    @Test
    fun `what lasts is the thing, and not the ringing`() {
        for (face in listOf(Face.ANALOG, Face.DIGITAL)) app(face) { app ->
            app.showAlarmSheetForTest(AlarmStore.all(context).first { it.id == 1 })
            idle()
            val row = app.openSheetForTest()!!.findViewById<android.view.ViewGroup>(R.id.sheet_row_duration)!!
            assertEquals("$face", "La actividad dura", (row.getChildAt(0) as TextView).text.toString())
            press(app, R.id.sheet_row_duration)
            assertEquals("$face", "¿Cuánto dura la actividad?", app.findViewById<TextView>(R.id.alarm_set_label).text.toString())
        }
        // Typed, on the globe, it is the hour it ends at, and says so.
        app(Face.HEMISPHERE) { app ->
            askHowLong(app)
            val keys = app.supportFragmentManager.findFragmentByTag(MainActivity.TYPED_TIME) as? MaterialTimePicker
            assertNotNull("no keypad", keys)
            val title = keys!!.dialog!!.findViewById<TextView>(com.google.android.material.R.id.header_title)
            assertEquals("La actividad termina a las", title.text.toString())
            assertEquals(8 to 35, keys.hour to keys.minute)
        }
        // How long it rings is another thing, and is in the menus.
        assertEquals("Cuánto suena una alarma", context.getString(R.string.pref_ring_timeout_title))
    }

    /** A reminder is of a thing, and there it goes without saying. */
    @Test
    fun `a reminder's words are the ones it had`() = app(Face.ANALOG) { app ->
        app.showReminderSheetForTest(2026, 12, 28)
        idle()
        val row = app.openSheetForTest()!!.findViewById<android.view.ViewGroup>(R.id.rsheet_row_duration)!!
        assertEquals("Dura", (row.getChildAt(0) as TextView).text.toString())
        press(app, R.id.rsheet_row_duration)
        assertEquals("¿Cuánto dura?", app.findViewById<TextView>(R.id.alarm_set_label).text.toString())
        assertFalse(app.clockForTest().readoutText() == null)
        assertEquals("the hands have the length under them", "00:15", app.clockForTest().readoutText())
    }
}
