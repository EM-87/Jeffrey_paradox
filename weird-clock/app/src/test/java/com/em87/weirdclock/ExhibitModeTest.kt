package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration
import java.util.Calendar

/**
 * The month beside the dial, on a phone lying on its side.
 *
 * "El reloj analógico en horizontal debería mostrar el calendario a
 * pantalla partida, igual que el modo hemisférico en horizontal,
 * calendario a la izquierda, esfera a la derecha, son modos de
 * exposición, buscan más dar buena presencia que ser útiles."
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w891dp-h411dp-land-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExhibitModeTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @Before
    fun clean() = settle(Face.ANALOG)

    @After
    fun cleanAgain() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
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

    private fun shoot(app: MainActivity, name: String): Bitmap {
        val screen = app.findViewById<View>(android.R.id.content)
        relaid(app)
        val map = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888)
        screen.draw(Canvas(map))
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT $name ${screen.width}x${screen.height}")
        return map
    }

    private fun tap(view: View, x: Float, y: Float) {
        val down = android.os.SystemClock.uptimeMillis()
        fun one(action: Int) {
            val e = MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, x, y, 0)
            view.dispatchTouchEvent(e)
            e.recycle()
        }
        one(MotionEvent.ACTION_DOWN)
        ShadowSystemClock.advanceBy(Duration.ofMillis(60))
        one(MotionEvent.ACTION_UP)
        idle()
    }

    private fun door(app: MainActivity, id: Int): Int = app.findViewById<View>(id).visibility

    @Test
    fun `it is the dial's clock and the digits', on its side, and nothing else`() {
        for (face in Face.entries) for (card in Card.entries + null) for (landscape in listOf(true, false)) {
            assertEquals(
                "$face, $card, on its side $landscape",
                (face == Face.ANALOG || face == Face.DIGITAL) && card == Card.CLOCK && landscape,
                Exhibit.wanted(face, card, landscape)
            )
        }
    }

    /**
     * On its side: the month on the left half and the dial on the right,
     * the dial no smaller than it was across the whole screen, dressed as
     * the month's own card is, on this month; the card's furniture out of
     * the way, and no door to the month's card or the alarms' — and the
     * swipe the stage's, not the pager's: see [StageTest].
     */
    @Test
    fun `on its side the month has the left half and the dial the right`() = app { app ->
        assertTrue("the phone is on its side on the dial's clock and nothing happened", app.exhibitForTest())
        val dial = app.clockForTest()
        val month = app.exhibitCalendarForTest()!!
        val screen = app.findViewById<View>(android.R.id.content)
        assertEquals(View.VISIBLE, month.visibility)
        assertEquals("the month's half", screen.width / 2, month.width)
        assertEquals("where the month's half begins", 0, month.left)
        assertEquals("the dial's half", screen.width - screen.width / 2, dial.width)
        assertEquals("where the dial's half ends", screen.width, dial.right)
        assertEquals(dial.height, month.height)
        // No smaller for it: the same dial given the whole screen again.
        val halved = dial.dialRadiusForTest()
        val was = dial.layoutParams
        dial.layoutParams = android.widget.FrameLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT
        )
        relaid(app)
        val whole = dial.dialRadiusForTest()
        dial.layoutParams = was
        relaid(app)
        println("MEASURE on a screen ${screen.width}x${screen.height}: the dial %.1f px in radius in its half, %.1f across the whole".format(halved, whole))
        assertEquals("the dial in its half against the whole screen", whole, halved, 0.5f)
        // Dressed as the card is: the dial's theme, and this month.
        assertEquals(dial.theme, month.theme)
        val now = Calendar.getInstance().apply { timeInMillis = TimeKeeper.nowMs() }
        assertEquals(now.get(Calendar.YEAR), month.shownYear)
        assertEquals(now.get(Calendar.MONTH) + 1, month.shownMonth1)
        // And the card's furniture out of the way.
        assertEquals(View.GONE, app.findViewById<View>(R.id.settings_button).visibility)
        assertEquals(View.GONE, app.findViewById<View>(R.id.home_button_row).visibility)
        assertEquals("the door to the month's card", View.GONE, door(app, R.id.to_calendar_button))
        assertEquals("the door to the alarms", View.GONE, door(app, R.id.to_alarms_button))
        assertFalse("the pager takes the stage's swipe", app.findViewById<androidx.viewpager2.widget.ViewPager2>(R.id.pager).isUserInputEnabled)
        assertTrue("nothing takes the swipe", app.findViewById<StageLayout>(R.id.clock_container).listener != null)
        val map = shoot(app, "exhibit-as-it-comes")
        // Something drawn in each half.
        fun lit(x0: Int, x1: Int): Int {
            var n = 0
            for (y in 0 until map.height step 4) for (x in x0 until x1 step 4) {
                val p = map.getPixel(x, y)
                if ((p shr 16 and 0xFF) + (p shr 8 and 0xFF) + (p and 0xFF) > 200) n++
            }
            return n
        }
        assertTrue("nothing is drawn in the month's half", lit(0, map.width / 2) > 200)
        assertTrue("nothing is drawn in the dial's half", lit(map.width / 2, map.width) > 200)
    }

    /**
     * "Si hago tap una vez sale del modo expo, me figuran las barras … el
     * engranaje de opciones y los cronómetros, esto no debería pasar." A
     * tap anywhere on the month is nothing: it opens no day, and brings
     * back neither the buttons nor the bars. This is a month put up to be
     * looked at. On a day to come and on one gone alike.
     */
    @Test
    fun `a tap on the month is nothing`() = app { app ->
        val month = app.exhibitCalendarForTest()!!
        fun away() {
            assertEquals("the gear", View.GONE, app.findViewById<View>(R.id.settings_button).visibility)
            assertEquals("the row of buttons", View.GONE, app.findViewById<View>(R.id.home_button_row).visibility)
            assertFalse("the bars", app.window.decorView.rootWindowInsets.isVisible(android.view.WindowInsets.Type.statusBars()))
        }
        away()
        // The grid of days is the lower four fifths: the middle of it.
        tap(month, month.width * 0.5f, month.height * 0.6f)
        away()
        assertNull("a tap on the month opened something", org.robolectric.shadows.ShadowDialog.getLatestDialog())
        assertEquals("and clicked as if it had", -1, org.robolectric.Shadows.shadowOf(month).lastHapticFeedbackPerformed())
        // And the top left of the grid, a day gone or not one at all.
        tap(month, month.width * 0.1f, month.height * 0.3f)
        away()
    }

    /** Stood up, it is the dial's card as it was: the whole screen, the doors and the swipe back. */
    /**
     * "En analógico en modo exposición he roto las agujas de un golpe y
     * salta el reloj digital debajo, pero no tiene espacio; en este modo
     * exposición mejor quitarlo." Beside the month a dial with its hands
     * knocked off spells out no time under itself; stood up, it does, as
     * it always has; and laid down again, not.
     */
    @Test
    fun `beside the month a dial with its hands knocked off spells out no time under itself`() = app { app ->
        val dial = app.clockForTest()
        assertTrue(app.exhibitForTest())
        dial.knockHandsOff()
        idle()
        assertTrue("the hands did not come off", dial.isDisarranged())
        assertNull("digits under the dial beside the month", dial.readoutText())
        val screen = app.findViewById<View>(android.R.id.content)
        val w = screen.width
        val h = screen.height
        turned(app, h, w)
        assertFalse(app.exhibitForTest())
        assertTrue("stood up, no digits for the hands lying in the case", dial.readoutText()?.matches(Regex("\\d\\d:\\d\\d:\\d\\d")) == true)
        turned(app, w, h)
        assertTrue(app.exhibitForTest())
        assertNull("laid down again, digits under the dial", dial.readoutText())
    }

    @Test
    fun `stood up the dial has the screen again`() = app { app ->
        val screen = app.findViewById<View>(android.R.id.content)
        val w = screen.width
        val h = screen.height
        turned(app, h, w)
        assertFalse("stood up and still beside the month", app.exhibitForTest())
        val dial = app.clockForTest()
        val month = app.exhibitCalendarForTest()!!
        assertEquals(View.GONE, month.visibility)
        assertEquals("the dial's width upright", h, dial.width)
        assertEquals(View.VISIBLE, door(app, R.id.to_calendar_button))
        assertEquals(View.VISIBLE, door(app, R.id.to_alarms_button))
        assertTrue("the cards cannot be swiped to upright", app.findViewById<androidx.viewpager2.widget.ViewPager2>(R.id.pager).isUserInputEnabled)
        // And on its side again.
        turned(app, w, h)
        assertTrue(app.exhibitForTest())
        assertEquals(w - w / 2, dial.width)
        assertEquals(View.VISIBLE, month.visibility)
    }

    /**
     * On its side the dial is told it is exhibited — its paint keeps its
     * own light at night as the screen goes down — and the month beside it
     * goes down as far as the dial does; stood up, neither.
     */
    @Test
    fun `on its side the dial is exhibited and the month goes down with it`() = app { app ->
        val dial = app.clockForTest()
        val month = app.exhibitCalendarForTest()!!
        assertTrue("on its side and not exhibited", dial.exhibit)
        dial.onDialLeft!!(0.3f)
        assertEquals("the month not gone down with the dial", 0.3f, month.alpha, 1e-6f)
        val screen = app.findViewById<View>(android.R.id.content)
        turned(app, screen.height, screen.width)
        assertFalse("stood up and still exhibited", dial.exhibit)
        assertEquals("stood up and still told", null, dial.onDialLeft)
        assertEquals("the month left gone down", 1f, month.alpha, 0f)
    }

    /**
     * Only the dial has the month beside it on a stage; the digits are a
     * stage too — see [StageTest] — but the month there is beside the
     * alarms; the world is not one. The sundial has it beside its wall,
     * which is not a stage either — see [SundialOnTheWallTest].
     */
    @Test
    fun `no other face has a month beside it`() {
        for (face in listOf(Face.DIGITAL, Face.SUNDIAL, Face.HEMISPHERE)) {
            settle(face)
            app { app ->
                assertEquals("$face is a stage", face == Face.DIGITAL, app.exhibitForTest())
                if (face == Face.SUNDIAL) {
                    assertTrue("the month is not beside the wall", app.wallForTest())
                    assertEquals(View.VISIBLE, app.exhibitCalendarForTest()?.visibility)
                } else {
                    assertNull("$face has the month in its layout", app.exhibitCalendarForTest())
                    assertNull(app.findViewById<View>(R.id.exhibit_calendar_view))
                }
            }
        }
    }

    /** What is on the month's card is on this one: a reminder today, at ten in the morning, is a morning's mark on today. */
    @Test
    fun `the month beside the dial carries the card's marks`() {
        val now = Calendar.getInstance().apply { timeInMillis = TimeKeeper.nowMs() }
        val y = now.get(Calendar.YEAR)
        val m = now.get(Calendar.MONTH) + 1
        val d = now.get(Calendar.DAY_OF_MONTH)
        ReminderStore.all(context).apply {
            clear()
            add(Reminder(1, y, m, d, 10, 0, "Dentist"))
        }
        ReminderStore.save(context)
        try {
            app { app ->
                val month = app.exhibitCalendarForTest()!!
                assertTrue("today's reminder is not on the month beside the dial: ${month.morningDays}", d in month.morningDays)
            }
        } finally {
            ReminderStore.all(context).clear()
            ReminderStore.save(context)
        }
    }

    /**
     * Put up on its side and then asked for — a widget touched, a tile, an
     * alarm's notice: the same clock or a card that is on it already — it
     * stays as it was put up, on every face there is. Going to a card
     * brings back the buttons of the card upright, and the gear and the
     * doors came back over the exhibit and stayed there.
     */
    @Test
    fun `asked for on its side it keeps its buttons put away`() {
        for (face in Face.entries) for (card in listOf(Card.CLOCK, Card.CALENDAR, Card.ALARM)) {
            if (card !in face.cards) continue
            settle(face)
            app { app ->
                fun away(): List<Boolean> = listOf(R.id.settings_button, R.id.home_button_row).map { !app.findViewById<View>(it).isShown }
                val what = "${face.key}, asked for ${card.name.lowercase()}"
                // The world's alarms stand upright whichever way the phone
                // is held — see [OnItsSide] — and are not put up at all.
                if (OnItsSide.upright(face, card)) return@app
                assertEquals("$what: before", listOf(true, true), away())
                app.goToForTest(card)
                idle(3)
                assertEquals("$what: the gear and the doors, put away", listOf(true, true), away())
            }
        }
    }
}
