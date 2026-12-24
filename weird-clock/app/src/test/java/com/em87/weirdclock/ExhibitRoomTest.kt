package com.em87.weirdclock

import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.viewpager2.widget.ViewPager2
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
 * What every clock does alike when it is put up to be looked at, asked of
 * all of them.
 *
 * There was a mode for each, and each was tested on the clock it was
 * written for, so that what one did and the others did not was nobody's
 * failure: a time set with the phone on its side brought the gear and the
 * doors back over the dial and over the digits, and left them there. Each
 * clock's own half of it is in the tests of its own — [BedsideTest],
 * [StageTest], [DeskModeTest], [SundialOnTheWallTest].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-notnight-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExhibitRoomTest {

    private val context: android.content.Context get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @After
    fun clean() {
        TimeKeeper.standingAtForTest = null
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    private fun idle(ms: Long = 3000) = shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun app(face: Face, more: (android.content.SharedPreferences.Editor) -> Unit = {}, look: (MainActivity) -> Unit) {
        prefs.edit().clear().putBoolean(Prefs.OVERLAY_ASKED, true).putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, face.key).also(more).commit()
        AlarmStore.forget()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle()
            look(c.get())
        }
    }

    private fun lay(app: MainActivity, w: Int, h: Int) {
        val screen = app.findViewById<View>(android.R.id.content)
        screen.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        screen.layout(0, 0, w, h)
    }

    private fun turned(app: MainActivity, w: Int, h: Int) {
        lay(app, w, h)
        app.applyExhibitForTest()
        idle()
        lay(app, w, h)
        idle()
    }

    private fun onItsSide(app: MainActivity) = turned(app, 1337, 617)
    private fun upright(app: MainActivity) = turned(app, 617, 1337)

    private fun shown(app: MainActivity, id: Int): Boolean = app.findViewById<View>(id).isShown
    private fun pager(app: MainActivity): ViewPager2 = app.findViewById(R.id.pager)
    private fun room(app: MainActivity): StageLayout = app.findViewById(R.id.clock_container)

    private fun barsHidden(app: MainActivity): Boolean =
        !app.window.decorView.rootWindowInsets.isVisible(android.view.WindowInsets.Type.statusBars())

    /** Nothing on the clock but the clock. */
    private fun bare(app: MainActivity, what: String) {
        assertFalse("$what: the gear", shown(app, R.id.settings_button))
        assertFalse("$what: the row of doors", shown(app, R.id.home_button_row))
        assertFalse("$what: the pager's swipe", pager(app).isUserInputEnabled)
    }

    /** The card, with every way out of it that the clock has. */
    private fun furnished(app: MainActivity, face: Face, what: String) {
        assertTrue("$what: no gear", shown(app, R.id.settings_button))
        assertTrue("$what: no row of doors", shown(app, R.id.home_button_row))
        assertEquals("$what: the door to the month", Card.CALENDAR in face.cards, shown(app, R.id.to_calendar_button))
        assertEquals("$what: the door to the alarms", Card.ALARM in face.cards, shown(app, R.id.to_alarms_button))
        assertTrue("$what: no swipe", pager(app).isUserInputEnabled)
        assertFalse("$what: the bars", barsHidden(app))
        assertNull("$what: the stage's swipe", room(app).listener)
    }

    @Test
    fun `every clock on its side is put up bare, and stood up has its card back`() {
        for (face in Face.entries) app(face) { app ->
            upright(app)
            assertFalse("$face, upright", app.exhibitForTest())
            furnished(app, face, "$face, upright")
            val clock = room(app).getChildAt(0)
            for (time in 1..2) {
                onItsSide(app)
                assertTrue("$face on its side, not put up", app.exhibitForTest())
                bare(app, "$face on its side")
                assertTrue("$face on its side: the bars", barsHidden(app))
                // The two that are stages have the swipe, and the alarms lent
                // to them; the others have neither.
                val staged = face == Face.ANALOG || face == Face.DIGITAL
                assertEquals("$face on its side: the stage's swipe", staged, room(app).listener != null)
                assertEquals(
                    "$face on its side: the alarms lent to it", staged,
                    app.findViewById<View>(R.id.alarms_container)?.parent === room(app)
                )
                upright(app)
                assertFalse("$face, stood up", app.exhibitForTest())
                furnished(app, face, "$face, stood up")
                assertEquals("$face, stood up: the clock's width", 617, clock.width)
                assertEquals("$face, stood up: the clock moved", 0f, clock.translationX, 0f)
                // And still, as the screen gives room to the keypad or takes
                // it back: the stage that put it where its width had it is
                // gone.
                lay(app, 610, 900)
                assertEquals("$face, stood up and made smaller: the clock moved", 0f, clock.translationX, 0f)
            }
        }
    }

    /**
     * A card gone to from it, on the clock's own page, where the pager has
     * nothing to say: the watches are under the clock, and the clock has to
     * make room for them there and then, not when the screen has turned
     * upright for them; and put up again as it is come back to.
     */
    @Test
    fun `gone from to a watch it is taken down, and come back to it is put up`() {
        for (face in Face.entries) {
            if (Card.STOPWATCH !in face.cards) continue
            app(face) { app ->
                onItsSide(app)
                assertTrue("$face on its side, not put up", app.exhibitForTest())
                app.goToForTest(Card.STOPWATCH)
                assertFalse("$face: the stopwatch over a clock still put up", app.exhibitForTest())
                app.goToForTest(Card.CLOCK)
                assertTrue("$face: come back to, not put up", app.exhibitForTest())
                bare(app, "$face, come back to")
            }
        }
    }

    /**
     * Asked again while a finger has the stage — a minute turning, a card
     * come to elsewhere — it leaves the swipe as it is: under the finger.
     */
    @Test
    fun `asked again under a finger, the stage goes on with it`() {
        for (face in listOf(Face.ANALOG, Face.DIGITAL)) app(face) { app ->
            onItsSide(app)
            val room = room(app)
            val began = android.os.SystemClock.uptimeMillis()
            fun finger(action: Int, x: Float) {
                org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMillis(20))
                val e = android.view.MotionEvent.obtain(began, android.os.SystemClock.uptimeMillis(), action, x, 300f, 0)
                room.dispatchTouchEvent(e)
                e.recycle()
            }
            finger(android.view.MotionEvent.ACTION_DOWN, 900f)
            for (x in listOf(860f, 820f, 780f)) finger(android.view.MotionEvent.ACTION_MOVE, x)
            val stood = app.stageForTest()
            app.applyExhibitForTest()
            assertEquals("$face: asked again, the stage jumped", stood, app.stageForTest(), 0f)
            for (x in listOf(740f, 700f)) finger(android.view.MotionEvent.ACTION_MOVE, x)
            // As far on as the finger has gone since, and no further: taken
            // up anew, it went the whole of the swipe over again.
            val stand = if (face == Face.ANALOG) room.width / 2f else room.width.toFloat()
            assertEquals("$face: the stage under the finger", stood + 80f / stand, app.stageForTest(), 0.002f)
            finger(android.view.MotionEvent.ACTION_UP, 700f)
            idle()
        }
    }

    /**
     * While a time is set the clock is what it is set on: no buttons, and
     * nothing that would carry it off from under the finger — neither the
     * pager's swipe nor the stage's — and the phone turned over meanwhile
     * changes none of it. The pager's swipe was put back a line after it was
     * taken away; and stood up again, the gear and the doors came back over
     * the time being set.
     */
    @Test
    fun `while a time is set there are no buttons and no swipe, however the phone is turned`() {
        for (face in listOf(Face.ANALOG, Face.DIGITAL)) app(face) { app ->
            upright(app)
            app.windNewAlarmForTest(7, 30)
            idle()
            for (way in listOf("begun upright", "turned on its side", "stood up again")) {
                if (way == "turned on its side") onItsSide(app)
                if (way == "stood up again") upright(app)
                assertTrue("$face, $way: no time is being set", app.settingForTest())
                // Over the clock, or beside the dial where it is on its side.
                val beside = face == Face.ANALOG && way == "turned on its side"
                assertEquals("$face, $way: nothing to say it is set with", !beside, shown(app, R.id.alarm_set_banner))
                if (face == Face.ANALOG) assertEquals("$face, $way: beside it", beside, app.findViewById<View>(R.id.alarm_sign)?.isShown == true)
                bare(app, "$face, $way")
                assertNull("$face, $way: the stage's swipe", room(app).listener)
            }
            app.confirmAlarmSetForTest()
            app.openSheetForTest()?.dismiss()
            idle()
            app.goToForTest(Card.CLOCK)
            idle()
            furnished(app, face, "$face, set")
        }
    }

    /**
     * And set, with the phone on its side, the clock is as it was put up:
     * the row of cards is laid out again when a time has been set, and
     * brought back the buttons of the card upright — "me figuran las barras
     * … el engranaje de opciones y los cronómetros, esto no debería pasar".
     */
    @Test
    fun `a time set on its side leaves the clock as bare as it was`() {
        for (face in listOf(Face.ANALOG, Face.DIGITAL)) app(face) { app ->
            onItsSide(app)
            app.windNewAlarmForTest(7, 30)
            idle()
            bare(app, "$face, being set")
            app.confirmAlarmSetForTest()
            idle()
            assertNotNull("$face: the alarm's sheet did not come back", app.openSheetForTest())
            bare(app, "$face, set")
            app.openSheetForTest()?.dismiss()
            idle()
            bare(app, "$face, set, and its sheet put away")
            assertNotNull("$face, set: the stage does not swipe again", room(app).listener)
        }
    }

    /**
     * At night with the screen turned down the dial on its side goes down
     * round its paint, and the alarms beside it as far. Stood up, their card
     * is as light as the night leaves it, whatever the dial had left, and at
     * once: it was given back with the dial's share taken off as well, a
     * list at a seventh of its light until the cards were next laid out.
     */
    @Test
    fun `stood up at night, the alarms are as light as they were`() {
        TimeKeeper.standingAtForTest = java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.DECEMBER, 13, 23, 30, 0) }.timeInMillis
        app(Face.ANALOG, { it.putBoolean(Prefs.NIGHT_DIM, true).putInt(Prefs.NIGHT_FROM, 22).putInt(Prefs.NIGHT_TO, 7) }) { app ->
            upright(app)
            val alarms = app.findViewById<View>(R.id.alarms_container)
            val card = alarms.alpha
            assertTrue("the night takes nothing off the alarms' card: $card", card < 1f)
            onItsSide(app)
            assertEquals("in the night's ink, and as light as the dial", 1f, alarms.alpha, 0f)
            app.clockForTest().onDialLeft!!(0.3f)
            assertEquals("not gone down with the dial", 0.3f, alarms.alpha, 1e-6f)
            lay(app, 617, 1337)
            app.applyExhibitForTest()
            assertEquals("the alarms' card, given back", card, alarms.alpha, 1e-6f)
        }
    }
}
