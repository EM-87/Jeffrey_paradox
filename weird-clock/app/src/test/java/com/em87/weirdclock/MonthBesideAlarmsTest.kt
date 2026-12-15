package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.viewpager2.widget.ViewPager2
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import java.util.Calendar

/**
 * The month beside the alarms, on a phone lying on its side.
 *
 * "En digital en horizontal, permite hacer swipe a una pantalla mixta
 * calendario/alarmas. Me gustaría poder swipear a las alarmas en el modo
 * exposición del reloj analógico también pero ocuparían toda la pantalla y
 * no sé qué más poner a pantalla partida para justificarlo, si se te
 * ocurre algo estoy abierto a ideas."
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w891dp-h411dp-land-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MonthBesideAlarmsTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @Before
    fun clean() = settle(Face.DIGITAL)

    @After
    fun cleanAgain() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
        ReminderStore.forget()
    }

    private fun settle(face: Face) {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, face.key)
            .commit()
        AlarmStore.forget()
    }

    private fun idle(seconds: Long = 1) =
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))

    private fun app(look: (MainActivity) -> Unit) {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle()
            c.get().applyBedsideForTest()
            idle()
            relaid(c.get())
            look(c.get())
        }
    }

    private fun relaid(app: MainActivity) {
        val screen = app.findViewById<View>(android.R.id.content)
        screen.measure(
            View.MeasureSpec.makeMeasureSpec(screen.width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(screen.height, View.MeasureSpec.EXACTLY)
        )
        screen.layout(0, 0, screen.width, screen.height)
    }

    /** The screen become [w] by [h]: the phone stood up or laid down. */
    private fun turned(app: MainActivity, w: Int, h: Int) {
        val screen = app.findViewById<View>(android.R.id.content)
        fun lay() {
            screen.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            screen.layout(0, 0, w, h)
        }
        lay()
        app.applyBedsideForTest()
        idle()
        lay()
    }

    private fun toAlarms(app: MainActivity) {
        app.goToForTest(Card.ALARM)
        idle(2)
        app.applyBedsideForTest()
        idle()
        relaid(app)
    }

    private fun shoot(app: MainActivity, name: String): Bitmap {
        val screen = app.findViewById<View>(android.R.id.content)
        val map = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888)
        screen.draw(Canvas(map))
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT $name ${map.width}x${map.height}")
        return map
    }

    private fun onScreen(view: View): IntArray = IntArray(2).also { view.getLocationOnScreen(it) }

    /**
     * On the digits, on its side, the alarms' card is the month on the
     * left half and the alarms on the right — this month, marked as the
     * calendar's card is — reached by the swipe that always reached the
     * alarms; stood up, the list across the card again.
     */
    @Test
    fun `on its side the alarms' card is the month beside the alarms`() = app { app ->
        toAlarms(app)
        val screen = app.findViewById<View>(android.R.id.content)
        val month = app.alarmsMonthForTest()
        assertNotNull("no month beside the alarms", month)
        val column = app.findViewById<View>(R.id.alarms_list_column)
        assertEquals(View.VISIBLE, month!!.visibility)
        assertEquals("the month's half", screen.width / 2, month.width)
        assertEquals("the list's half", screen.width - screen.width / 2, column.width)
        assertEquals("the month on the left", 0, onScreen(month)[0])
        assertEquals("the list on the right, where the month ends", screen.width / 2, onScreen(column)[0])
        val fab = app.findViewById<View>(R.id.add_alarm_fab)
        assertTrue("the way to add an alarm is not on the alarms' half", onScreen(fab)[0] >= screen.width / 2)
        // With none, the word for none in the middle of the alarms' half.
        val empty = app.findViewById<android.widget.TextView>(R.id.alarms_empty)
        assertEquals(View.VISIBLE, empty.visibility)
        assertTrue("'no alarms' over the month", onScreen(empty)[0] >= screen.width / 2)
        val now = Calendar.getInstance().apply { timeInMillis = TimeKeeper.nowMs() }
        assertEquals(now.get(Calendar.YEAR), month.shownYear)
        assertEquals(now.get(Calendar.MONTH) + 1, month.shownMonth1)
        assertTrue("the swipe to it is gone", app.findViewById<ViewPager2>(R.id.pager).isUserInputEnabled)
        shoot(app, "month-beside-alarms")
        // Stood up: the list across the card, and no month.
        turned(app, screen.height, screen.width)
        assertEquals(View.GONE, month.visibility)
        assertEquals("the list stood up", screen.width, column.width)
        assertEquals("'no alarms' stood up, in the middle", (screen.width - empty.width) / 2.0, onScreen(empty)[0].toDouble(), 2.0)
    }

    /**
     * A day touched on that month opens the day, as the calendar's card
     * does — that day of the month it shows, paged on to next month.
     */
    @Test
    fun `a day touched on the month beside the alarms opens it`() = app { app ->
        toAlarms(app)
        val month = app.alarmsMonthForTest()!!
        val next = Calendar.getInstance().apply { timeInMillis = TimeKeeper.nowMs(); add(Calendar.MONTH, 1) }
        month.showMonth(next.get(Calendar.YEAR), next.get(Calendar.MONTH) + 1)
        month.onDayTap!!.invoke(15)
        idle()
        val sheet = app.openSheetForTest()
        assertNotNull("touching a day opened nothing", sheet)
        val date = sheet!!.findViewById<android.widget.TextView>(R.id.rsheet_date).text.toString()
        assertEquals("the day opened", "15/%02d/%04d".format(next.get(Calendar.MONTH) + 1, next.get(Calendar.YEAR)), date)
    }

    /**
     * And it is the calendar's month: dressed as the dial is, and with
     * what is on each day marked on it — a reminder at nine in the
     * morning on the twentieth, in the morning's half.
     */
    @Test
    fun `the month beside the alarms is dressed and marked as the calendar's`() {
        settle(Face.ANALOG)
        val now = Calendar.getInstance().apply { timeInMillis = TimeKeeper.nowMs() }
        val next = (now.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
        ReminderStore.all(context).apply {
            clear()
            add(Reminder(1, now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1, 20, 9, 0, "Dentist"))
            add(Reminder(2, next.get(Calendar.YEAR), next.get(Calendar.MONTH) + 1, 10, 9, 0, "Barber"))
        }
        ReminderStore.save(context)
        app { app ->
            toAlarms(app)
            val month = app.alarmsMonthForTest()!!
            assertEquals("dressed otherwise than the dial", app.clockForTest().theme, month.theme)
            assertTrue("the twentieth's reminder is not marked: ${month.morningDays}", 20 in month.morningDays)
            // Paged on, next month's marks.
            month.showMonth(next.get(Calendar.YEAR), next.get(Calendar.MONTH) + 1)
            assertTrue("next month's tenth is not marked: ${month.morningDays}", 10 in month.morningDays)
            assertTrue("this month's twentieth is marked on next month", 20 !in month.morningDays)
        }
    }

    /** The world keeps its solar system where the calendar's card is, and so has no month to stand there. */
    @Test
    fun `the world has no month beside its alarms`() {
        settle(Face.HEMISPHERE)
        app { app ->
            toAlarms(app)
            assertNull(app.alarmsMonthForTest())
        }
    }

    /**
     * Back from the stopwatch, the clock's card is a stage again: the swipe
     * the stage's and not the pager's, as the row the clock is on and the
     * month beside it both say.
     */
    @Test
    fun `back from the stopwatch beside the month the stage is there again`() {
        settle(Face.ANALOG)
        app { app ->
            val pager = app.findViewById<ViewPager2>(R.id.pager)
            app.goToForTest(Card.STOPWATCH)
            idle(2)
            assertTrue("the stopwatch's row swipes", !pager.isUserInputEnabled)
            app.goToForTest(Card.CLOCK)
            idle(2)
            assertTrue("back beside the month and no stage", app.exhibitForTest())
            assertTrue("back beside the month and the pager has the swipe", !pager.isUserInputEnabled)
            assertNotNull(app.findViewById<StageLayout>(R.id.clock_container).listener)
        }
    }

    /**
     * And they start their weeks on one day: turned on any of the three
     * months, the other two turn with it.
     */
    @Test
    fun `the week turned on one month is turned on the others`() {
        settle(Face.ANALOG)
        app { app ->
            val beside = app.exhibitCalendarForTest()!!
            val alarmsMonth = app.alarmsMonthForTest()!!
            val card = app.findViewById<CalendarPageView>(R.id.calendar_view)
            for ((turned, monday) in listOf(beside to true, alarmsMonth to false, card to true, beside to false)) {
                turned.weekStartsMonday = monday
                turned.onWeekStartChanged!!.invoke(monday)
                for (month in listOf(beside, alarmsMonth, card)) {
                    assertEquals("turned on one, not on another", monday, month.weekStartsMonday)
                }
                assertEquals(monday, prefs.getBoolean(Prefs.WEEK_START_MONDAY, !monday))
            }
        }
    }

    /** The two months are one page: paged on one, the other shows the same. */
    @Test
    fun `the month beside the dial and the month beside the alarms are the same page`() {
        settle(Face.ANALOG)
        app { app ->
            val beside = app.exhibitCalendarForTest()!!
            val alarmsMonth = app.alarmsMonthForTest()!!
            val next = Calendar.getInstance().apply { timeInMillis = TimeKeeper.nowMs(); add(Calendar.MONTH, 1) }
            beside.showMonth(next.get(Calendar.YEAR), next.get(Calendar.MONTH) + 1)
            assertEquals(next.get(Calendar.MONTH) + 1, alarmsMonth.shownMonth1)
            next.add(Calendar.MONTH, 1)
            alarmsMonth.showMonth(next.get(Calendar.YEAR), next.get(Calendar.MONTH) + 1)
            assertEquals(next.get(Calendar.MONTH) + 1, beside.shownMonth1)
        }
    }
}
