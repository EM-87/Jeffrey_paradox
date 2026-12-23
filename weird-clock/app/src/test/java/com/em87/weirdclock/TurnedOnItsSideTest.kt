package com.em87.weirdclock

import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

/**
 * What each card becomes, turned on its side — see [OnItsSide].
 *
 * "El calendario en horizontal también debería llevar al modo exposición
 * pero a la card Calendario|Hora. La alarma en horizontal debería llevar a
 * la card Hora|Alarmas, actualmente lleva a una card inesperada de
 * Calendario|Alarma. Por tanto reloj en horizontal, el primer uso debería
 * llevar a la card Hora, y a partir de ahí memoriza la última posición
 * seleccionada" — of the dial; and of the digits, "el calendario en
 * horizontal también debería llevar al modo exposición pero a la card
 * Calendario|Alarma, actualmente abre el calendario a pantalla completa.
 * Poniendo alarmas en horizontal ya hace esto actualmente (solo que con
 * botón de añadir alarma que no debería estar ahí)". And of the world,
 * "desde el orrery, si se pone en horizontal, también se debería entrar al
 * modo exposición".
 *
 * Turned from the phone upright, through the built activity: what is
 * measured is the card that shows and where the stage stands, and stood up
 * again, the card it was turned from.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class TurnedOnItsSideTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    private fun settle(face: Face) {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, face.key)
            .commit()
        AlarmStore.forget()
    }

    @After
    fun clean() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    private fun idle(ms: Long = 1000) =
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun app(look: (MainActivity) -> Unit) {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle()
            look(c.get())
        }
    }

    /** The screen become [w] by [h]: the phone laid down or stood up. */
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
        app.applyExhibitForTest()
        idle()
        lay()
    }

    private fun onItsSide(app: MainActivity) = turned(app, 2673, 1233)

    private fun upright(app: MainActivity) = turned(app, 1233, 2673)

    private fun on(app: MainActivity, card: Card) {
        app.goToForTest(card)
        idle(2)
        assertEquals("not on the $card to begin with", card, app.showingCardForTest())
    }

    /** A finger across the stage from [from] to [to] of its width, and the settling run out, unless it is not to be [settled]. */
    private fun swipe(app: MainActivity, from: Float, to: Float, settled: Boolean = true) {
        val stage = app.findViewById<View>(R.id.clock_container)
        val down = android.os.SystemClock.uptimeMillis()
        fun send(action: Int, fx: Float) {
            val e = android.view.MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, stage.width * fx, stage.height * 0.5f, 0)
            stage.dispatchTouchEvent(e)
            e.recycle()
        }
        send(android.view.MotionEvent.ACTION_DOWN, from)
        for (i in 1..8) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(25))
            send(android.view.MotionEvent.ACTION_MOVE, from + (to - from) * i / 8f)
        }
        send(android.view.MotionEvent.ACTION_UP, to)
        if (settled) idle(3000)
    }

    /**
     * The dial's own card, turned the first time: the dial alone in the
     * middle. Swiped from there to the month beside it, stood up, and
     * turned again: the month beside it, where it was left.
     */
    @Test
    fun `the dial turned from its own card stands alone the first time, and where it was left after`() {
        settle(Face.ANALOG)
        app { app ->
            onItsSide(app)
            assertTrue("no stage", app.exhibitForTest())
            assertEquals("the first time", Stage.DIAL.toFloat(), app.stageForTest(), 0f)
            swipe(app, 0.3f, 0.8f)
            assertEquals("swiped to the month", Stage.MONTH_AND_DIAL.toFloat(), app.stageForTest(), 0f)
            upright(app)
            assertFalse(app.exhibitForTest())
            assertEquals(Card.CLOCK, app.showingCardForTest())
            onItsSide(app)
            assertEquals("not where it was left", Stage.MONTH_AND_DIAL.toFloat(), app.stageForTest(), 0f)
        }
    }

    /**
     * The month turned on its side is the month beside the dial; stood up,
     * the month again. And what the dial's own card turns to is not what
     * the month's did: that was not chosen, only arrived at.
     */
    @Test
    fun `the month turned on its side is the month beside the dial, and stood up the month again`() {
        settle(Face.ANALOG)
        app { app ->
            on(app, Card.CALENDAR)
            onItsSide(app)
            assertEquals("not the clock's card", Card.CLOCK, app.showingCardForTest())
            assertTrue("no stage", app.exhibitForTest())
            assertEquals("not the month beside the dial", Stage.MONTH_AND_DIAL.toFloat(), app.stageForTest(), 0f)
            assertEquals("the month beside the dial not on the screen", 0f, app.exhibitCalendarForTest()!!.x, 1f)
            upright(app)
            assertEquals("stood up, not the month", Card.CALENDAR, app.showingCardForTest())
            assertFalse(app.exhibitForTest())
            on(app, Card.CLOCK)
            onItsSide(app)
            assertEquals("the dial's own card took the month's", Stage.DIAL.toFloat(), app.stageForTest(), 0f)
        }
    }

    /** The alarms turned on their side are the alarms beside the dial; stood up, the alarms again. */
    @Test
    fun `the alarms turned on their side are the alarms beside the dial, and stood up the alarms again`() {
        settle(Face.ANALOG)
        app { app ->
            on(app, Card.ALARM)
            onItsSide(app)
            assertEquals("not the clock's card", Card.CLOCK, app.showingCardForTest())
            assertTrue("no stage", app.exhibitForTest())
            assertEquals("not the alarms beside the dial", Stage.DIAL_AND_ALARMS.toFloat(), app.stageForTest(), 0f)
            assertEquals("no way to add one on the stage", View.GONE, app.findViewById<View>(R.id.add_alarm_fab).visibility)
            upright(app)
            assertEquals("stood up, not the alarms", Card.ALARM, app.showingCardForTest())
            assertFalse(app.exhibitForTest())
            assertEquals("and no way to add one", View.VISIBLE, app.findViewById<View>(R.id.add_alarm_fab).visibility)
        }
    }

    /**
     * Asked for the alarms while the dial lies on its side — from a
     * notification, say — the stage goes to them, shown as they are on
     * it; and stood up, the alarms' own card.
     */
    @Test
    fun `the alarms asked for on its side are the alarms beside the dial`() {
        settle(Face.ANALOG)
        app { app ->
            onItsSide(app)
            assertEquals(Stage.DIAL.toFloat(), app.stageForTest(), 0f)
            app.goToForTest(Card.ALARM)
            idle(2)
            assertEquals("not the clock's card", Card.CLOCK, app.showingCardForTest())
            assertEquals("not the alarms beside the dial", Stage.DIAL_AND_ALARMS.toFloat(), app.stageForTest(), 0f)
            // Laid out on its side again, as the window here would not.
            onItsSide(app)
            val alarms = app.findViewById<View>(R.id.alarms_container)
            assertEquals("the alarms not shown", View.VISIBLE, alarms.visibility)
            assertEquals("the alarms not lit", 1f, alarms.alpha, 0.01f)
            // Where the stage has them: the list on the right half, the dial on the left.
            val at = IntArray(2)
            app.findViewById<View>(R.id.alarms_list_column).getLocationOnScreen(at)
            assertEquals("the list not on the right half", 2673f / 2, at[0].toFloat(), 2f)
            app.clockForTest().getLocationOnScreen(at)
            assertEquals("the dial not on the left half", 0f, at[0].toFloat(), 2f)
            upright(app)
            assertEquals("stood up, not the alarms", Card.ALARM, app.showingCardForTest())
        }
    }

    /**
     * And asked for while the stage is still on its way somewhere else, as
     * a swipe left it: it goes to the alarms, and not on to where it was
     * going.
     */
    @Test
    fun `asked for as the stage is moving, the alarms are where it ends`() {
        settle(Face.ANALOG)
        app { app ->
            onItsSide(app)
            swipe(app, 0.3f, 0.8f, settled = false)
            assertTrue("at rest already", app.settlingForTest() != null)
            app.goToForTest(Card.ALARM)
            idle(3000)
            assertEquals("not beside the alarms", Stage.DIAL_AND_ALARMS.toFloat(), app.stageForTest(), 0f)
        }
    }

    /**
     * Stood up, the alarms' card is theirs again after the stage had them:
     * the title over them, the switch for the dial and its line, the
     * button to add one; "none" in its own words; room at the foot of the
     * list for the button; cards asking for the labels they have not got;
     * and a card held is carried, which says the hold is a real one.
     */
    @Test
    fun `stood up, the alarms' card is theirs again`() {
        for (face in listOf(Face.ANALOG, Face.DIGITAL)) {
            settle(face)
            prefs.edit().putBoolean(Prefs.ALARM_EXAMPLES, true).commit()
            AlarmStore.all(context).apply {
                clear()
                for (i in 0 until 4) add(Alarm(i + 1, 6 + i, 0, false, Prefs.ALARM_SOUND_BELLS))
            }
            AlarmStore.save(context)
            app { app ->
                on(app, Card.ALARM)
                onItsSide(app)
                val alarms = app.findViewById<View>(R.id.alarms_container)
                assertTrue("$face: the alarms not on the stage", alarms.parent === app.findViewById<View>(R.id.clock_container))
                upright(app)
                assertEquals(Card.ALARM, app.showingCardForTest())
                assertTrue("$face: the alarms still lent", alarms.parent !== app.findViewById<View>(R.id.clock_container))
                for (id in listOf(R.id.alarms_header, R.id.alarms_rule, R.id.add_alarm_fab)) {
                    assertEquals("$face: ${app.resources.getResourceEntryName(id)} on the alarms' card", View.VISIBLE, app.findViewById<View>(id).visibility)
                }
                assertEquals(app.getString(R.string.alarms_empty), app.findViewById<android.widget.TextView>(R.id.alarms_empty).text.toString())
                val list = app.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.alarms_recycler)
                val density = app.resources.displayMetrics.density
                assertEquals("$face: no room at the foot of the list for its button", Math.round(96 * density), list.paddingBottom)
                val asking = (0 until list.childCount).count { list.getChildAt(it).findViewById<View>(R.id.alarm_name).visibility == View.VISIBLE }
                assertTrue("$face: no card drawn", list.childCount > 0)
                assertEquals("$face: cards on their own card not asking for a label", list.childCount, asking)
                val order = AlarmStore.all(context).map { it.id }
                carry(app, list)
                assertTrue("$face: a card held on the alarms' card was not carried", order != AlarmStore.all(context).map { it.id })
            }
        }
    }

    /** A card at the top of [list] held, and carried down a card and a half. */
    private fun carry(app: MainActivity, list: androidx.recyclerview.widget.RecyclerView) {
        val view = list.getChildAt(0)
        val by = 1.5f * view.height
        val at = IntArray(2).also { view.getLocationInWindow(it) }
        val x = at[0] + view.width * 0.3f
        val y = at[1] + view.height * 0.5f
        val down = android.os.SystemClock.uptimeMillis()
        fun send(action: Int, dy: Float) {
            val e = android.view.MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, x, y + dy, 0)
            app.window.decorView.dispatchTouchEvent(e)
            e.recycle()
        }
        send(android.view.MotionEvent.ACTION_DOWN, 0f)
        idle(android.view.ViewConfiguration.getLongPressTimeout() + 100L)
        for (i in 1..12) {
            send(android.view.MotionEvent.ACTION_MOVE, by * i / 12f)
            idle(32)
        }
        send(android.view.MotionEvent.ACTION_UP, by)
        idle()
    }

    /**
     * The digits: their own card turns to the digits, as it always has;
     * the month and the alarms to the month beside the alarms, without the
     * way to add one; stood up, each its own card again.
     */
    @Test
    fun `the digits' month and alarms turn to the month beside the alarms`() {
        settle(Face.DIGITAL)
        app { app ->
            onItsSide(app)
            assertTrue(app.exhibitForTest())
            assertEquals("their own card", Stage.DIGITS.toFloat(), app.stageForTest(), 0f)
            upright(app)
            for (card in listOf(Card.CALENDAR, Card.ALARM)) {
                on(app, card)
                onItsSide(app)
                assertEquals("$card: not the clock's card", Card.CLOCK, app.showingCardForTest())
                assertTrue("$card: no stage", app.exhibitForTest())
                assertEquals("$card: not the month beside the alarms", Stage.MONTH_AND_ALARMS.toFloat(), app.stageForTest(), 0f)
                assertEquals("$card: the month beside the alarms not shown", View.VISIBLE, app.alarmsMonthForTest()!!.visibility)
                assertEquals("$card: a way to add one on the stage", View.GONE, app.findViewById<View>(R.id.add_alarm_fab).visibility)
                upright(app)
                assertEquals("$card: stood up, not its own card", card, app.showingCardForTest())
                assertFalse(app.exhibitForTest())
            }
        }
    }

    /** The world's solar system turned on its side is the desk, the sky beside the world; stood up, the sky again. */
    @Test
    fun `the world's sky turned on its side is the desk`() {
        settle(Face.HEMISPHERE)
        app { app ->
            on(app, Card.CALENDAR)
            onItsSide(app)
            assertEquals("not the clock's card", Card.CLOCK, app.showingCardForTest())
            assertTrue("no desk", app.exhibitForTest())
            upright(app)
            assertEquals("stood up, not the sky", Card.CALENDAR, app.showingCardForTest())
            assertFalse(app.exhibitForTest())
        }
    }

    /**
     * "Las alarmas no deberían ponerse en horizontal" — of the world. Its
     * alarms stand upright whichever way the phone is held, as the
     * watches do: asked for as the card comes, by its button or by a
     * swipe, and given back as it goes. The dial's and the digits' turn
     * into the stage instead, and are the phone's to turn.
     */
    @Test
    fun `the world's alarms stand upright`() {
        val upright = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        val free = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        settle(Face.HEMISPHERE)
        app { app ->
            assertEquals("the clock held upright", free, app.requestedOrientation)
            on(app, Card.ALARM)
            assertEquals("the alarms not held upright", upright, app.requestedOrientation)
            // Swiped back to the clock, and across to the alarms again.
            val pager = app.findViewById<androidx.viewpager2.widget.ViewPager2>(R.id.pager)
            pager.setCurrentItem(Cards.positionOf(Card.CLOCK.page, Face.HEMISPHERE), false)
            idle()
            assertEquals("swiped to the clock, still held upright", free, app.requestedOrientation)
            pager.setCurrentItem(Cards.positionOf(Card.ALARM.page, Face.HEMISPHERE), false)
            idle()
            assertEquals("swiped to the alarms, not held upright", upright, app.requestedOrientation)
        }
        for (face in listOf(Face.ANALOG, Face.DIGITAL)) {
            settle(face)
            app { app ->
                on(app, Card.ALARM)
                assertEquals("$face: the alarms held upright", free, app.requestedOrientation)
            }
        }
    }

    /**
     * The month beside the alarms is only ever on the stage, put up to be
     * looked at — the alarms' own card is never on its side now — so a day
     * touched on it opens nothing, and the dial, whose stage has the dial
     * beside its alarms, has no month to put there at all.
     */
    @Test
    fun `the month beside the alarms is the digits' alone, and opens nothing`() {
        settle(Face.ANALOG)
        app { app -> assertNull("the dial has a month beside its alarms", app.alarmsMonthForTest()) }
        settle(Face.DIGITAL)
        app { app -> assertNull("a day on it opens something", app.alarmsMonthForTest()!!.onDayTap) }
    }
}
