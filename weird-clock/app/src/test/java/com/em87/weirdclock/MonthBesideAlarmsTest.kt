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
        assertEquals("the list's half", screen.width / 2, column.width)
        assertEquals("the month on the left", 0, onScreen(month)[0])
        assertEquals("the list on the right", screen.width - screen.width / 2, onScreen(column)[0])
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
     * The exhibit: beside the month, the dial's card can be swiped to the
     * alarms; and as it goes, the month stands still — the one beside the
     * dial held where it was and the one beside the alarms coming up over
     * it in the same place — while the dial goes left under them. A real
     * drag of the pager, two fifths of the way.
     */
    @Test
    fun `from beside the month the dial gives way to the alarms, the month standing still`() {
        settle(Face.ANALOG)
        app { app ->
            assertTrue("not standing beside the month", app.exhibitForTest())
            val pager = app.findViewById<ViewPager2>(R.id.pager)
            assertTrue("the alarms cannot be swiped to from beside the month", pager.isUserInputEnabled)
            val screen = app.findViewById<View>(android.R.id.content)
            val beside = app.exhibitCalendarForTest()!!
            val alarmsMonth = app.alarmsMonthForTest()!!
            assertEquals("no month waiting beside the alarms", View.VISIBLE, alarmsMonth.visibility)
            val dial = app.clockForTest()
            val dialWas = onScreen(dial)[0]
            assertEquals("the month beside the dial", 0, onScreen(beside)[0])
            pager.beginFakeDrag()
            pager.fakeDragBy(-0.4f * pager.width)
            idle()
            val besideAt = onScreen(beside)[0]
            val alarmsMonthAt = onScreen(alarmsMonth)[0]
            val dialAt = onScreen(dial)[0]
            println("MEASURE two fifths of the way: the month beside the dial at %d, beside the alarms at %d (seen %.2f); the dial from %d to %d".format(
                besideAt, alarmsMonthAt, alarmsMonth.alpha, dialWas, dialAt
            ))
            assertEquals("the month beside the dial moved", 0, besideAt)
            assertEquals("the month beside the alarms is not where it was", 0, alarmsMonthAt)
            assertEquals("the month beside the alarms comes up as the swipe goes", 0.4f, alarmsMonth.alpha, 0.02f)
            assertEquals("the dial does not go with the swipe", (dialWas - 0.4 * pager.width), dialAt.toDouble(), 2.0)
            // Held outside their pages, nothing between them and the screen clips them.
            assertTrue("the month beside the alarms is cut off by its page", !(alarmsMonth.parent as android.view.ViewGroup).clipChildren)
            assertTrue("the month beside the dial is cut off by its page", !(beside.parent as android.view.ViewGroup).clipChildren)
            shoot(app, "exhibit-to-alarms-two-fifths")
            // On past half way, and let go: it settles on the alarms.
            pager.fakeDragBy(-0.3f * pager.width)
            idle()
            pager.endFakeDrag()
            idle(2)
            // At rest on the alarms, where its page put it.
            assertEquals(Card.ALARM, app.showingCardForTest())
            assertEquals(0f, alarmsMonth.translationX, 0f)
            assertEquals(1f, alarmsMonth.alpha, 0f)
            assertTrue("at rest, still drawn outside its page", (alarmsMonth.parent as android.view.ViewGroup).clipChildren)
            assertEquals(0, onScreen(alarmsMonth)[0])
            shoot(app, "exhibit-to-alarms-there")
        }
    }

    /**
     * And the swipe is still there after going down to the stopwatch and
     * back up: the row the clock is on says so, as the month beside it
     * does.
     */
    @Test
    fun `back from the stopwatch beside the month the swipe is still there`() {
        settle(Face.ANALOG)
        app { app ->
            val pager = app.findViewById<ViewPager2>(R.id.pager)
            app.goToForTest(Card.STOPWATCH)
            idle(2)
            assertTrue("the stopwatch's row swipes", !pager.isUserInputEnabled)
            app.goToForTest(Card.CLOCK)
            idle(2)
            assertTrue("back beside the month and the alarms cannot be swiped to", pager.isUserInputEnabled)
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
