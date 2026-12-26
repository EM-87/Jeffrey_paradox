package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
import org.robolectric.shadows.ShadowChoreographer
import java.io.File
import java.time.Duration
import java.util.Calendar

/**
 * An alarm's hour set on the big clock with the phone on its side, by
 * holding its little one: "ya tenemos la esfera y las tarjetas lado a lado,
 * quizás una pulsación larga sobre el minireloj para que la esfera grande
 * entre en modo configuración". And nothing else about an alarm there: "no
 * se deberían configurar o crear en horizontal, solo activar o desactivar".
 *
 * The fingers are real ones, put down on the window.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "es-w891dp-h411dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SetFromTheStageTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    private val hour = 3_600_000L
    private val minute = 60_000L

    /** Ten in the morning, so that what is next to ring is known. */
    @Before
    fun clean() {
        AlarmStore.forget()
        TimeKeeper.standingAtForTest = at(10)
    }

    private fun at(hour: Int): Long =
        Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 24, hour, 0, 0) }.timeInMillis

    @After
    fun cleanAgain() {
        TimeKeeper.standingAtForTest = null
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    private fun idle(ms: Long = 1000) =
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    /** Three alarms: one at 7:10 that is off, one at 8:20, a quarter to one and five past six that is on, and one at 9:30. */
    private fun app(
        face: Face = Face.ANALOG,
        stand: Int = Stage.DIAL_AND_ALARMS,
        also: (android.content.SharedPreferences.Editor) -> Unit = {},
        look: (MainActivity) -> Unit
    ) {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, face.key)
            .putInt(Prefs.EXHIBIT_STAND, stand)
            .apply { also(this) }
            .commit()
        AlarmStore.forget()
        AlarmStore.all(context).apply {
            clear()
            add(Alarm(id = 1, hour = 7, minute = 10, enabled = false, sound = Prefs.ALARM_SOUND_BELLS))
            add(
                Alarm(id = 2, hour = 8, minute = 20, enabled = true, sound = Prefs.ALARM_SOUND_BELLS, label = "Gimnasio")
                    .also { it.extraTimes.addAll(listOf(12 * 60 + 45, 18 * 60 + 5)) }
            )
            add(Alarm(id = 3, hour = 9, minute = 30, enabled = true, sound = Prefs.ALARM_SOUND_BELLS))
        }
        AlarmStore.save(context)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle()
            c.get().applyExhibitForTest()
            idle()
            relaid(c.get())
            look(c.get())
        }
    }

    private fun relaid(app: MainActivity) = app.findViewById<View>(android.R.id.content).let { lay(app, it.width, it.height) }

    private fun lay(app: MainActivity, w: Int, h: Int) {
        val screen = app.findViewById<View>(android.R.id.content)
        screen.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        screen.layout(0, 0, w, h)
    }

    /** The screen become [w] by [h]: the phone stood up or laid down. */
    private fun turned(app: MainActivity, w: Int, h: Int) {
        lay(app, w, h)
        app.applyExhibitForTest()
        idle()
        lay(app, w, h)
        idle()
    }

    private fun upright(app: MainActivity) = turned(app, 822, 1782)
    private fun onItsSide(app: MainActivity) = turned(app, 1782, 822)

    /** A finger put down on the window at ([x], [y]), moved, or lifted. */
    private fun send(app: MainActivity, action: Int, x: Float, y: Float, down: Long) {
        val e = MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, x, y, 0)
        app.window.decorView.dispatchTouchEvent(e)
        e.recycle()
    }

    /** Where [view] is on the window, moved as it is. */
    private fun place(view: View): RectF {
        val at = IntArray(2).also { view.getLocationInWindow(it) }
        return RectF(at[0].toFloat(), at[1].toFloat(), at[0].toFloat() + view.width, at[1].toFloat() + view.height)
    }

    /** A finger held on [view], at a share of its width and height, until it is a long press, and lifted. */
    private fun hold(app: MainActivity, view: View, fx: Float = 0.5f, fy: Float = 0.5f) {
        val at = place(view)
        val x = at.left + at.width() * fx
        val y = at.top + at.height() * fy
        val down = android.os.SystemClock.uptimeMillis()
        send(app, MotionEvent.ACTION_DOWN, x, y, down)
        idle(ViewConfiguration.getLongPressTimeout() + 60L)
        send(app, MotionEvent.ACTION_UP, x, y, down)
        relaid(app)
        idle()
        relaid(app)
        idle()
    }

    private fun card(app: MainActivity, id: Int): View {
        val at = AlarmStore.all(context).indexOfFirst { it.id == id }
        return app.findViewById<RecyclerView>(R.id.alarms_recycler).findViewHolderForAdapterPosition(at)!!.itemView
    }

    private fun dials(card: View): View = card.findViewById(R.id.alarm_dials)

    /** The little clocks of a card, in the order they are read. */
    private fun faces(card: View): List<ClockView> {
        val found = ArrayList<ClockView>()
        fun look(v: View) {
            if (v is ClockView) found += v else if (v is ViewGroup) for (i in 0 until v.childCount) look(v.getChildAt(i))
        }
        look(dials(card))
        return found
    }

    private fun alarm(id: Int) = AlarmStore.all(context).first { it.id == id }

    private fun <T : View> shown(app: MainActivity, id: Int): T? = app.findViewById<T>(id)?.takeIf { it.isShown && it.alpha > 0f }

    /** That what is being set is said beside the dial and nowhere else, and all of it whole and clear of the dial. */
    private fun assertBesideTheDial(app: MainActivity, why: String) {
        val sign = shown<View>(app, R.id.alarm_sign)
        assertNotNull("$why: nothing beside the dial", sign)
        assertNull("$why: the banner is over the dial", shown(app, R.id.alarm_set_banner))
        assertFalse("$why: the list is under it", app.findViewById<View>(R.id.alarms_list_column).isShown)
        val screen = place(app.findViewById(android.R.id.content))
        val dial = place(app.clockForTest())
        val rim = dial.centerX() + minOf(dial.width(), dial.height()) / 2f
        for (id in intArrayOf(R.id.alarm_sign_label, R.id.alarm_sign_reading, R.id.alarm_sign_confirm, R.id.alarm_sign_cancel)) {
            val part = shown<View>(app, id)
            assertNotNull("$why: ${context.resources.getResourceEntryName(id)} is not there", part)
            val at = place(part!!)
            assertTrue("$why: ${context.resources.getResourceEntryName(id)} at $at is off the screen $screen", screen.contains(at))
            assertTrue("$why: ${context.resources.getResourceEntryName(id)} at $at is over the dial, to $rim", at.left >= rim)
        }
    }

    private fun assertNothingBeingSet(app: MainActivity, why: String) {
        assertFalse("$why: a time is being set", app.settingForTest())
        assertNull("$why: the sign is up", shown(app, R.id.alarm_sign))
        assertNull("$why: the banner is up", shown(app, R.id.alarm_set_banner))
        val column = app.findViewById<View>(R.id.alarms_list_column)
        assertEquals("$why: the list is not back", 1f, column.alpha, 0f)
        assertEquals("$why: the list is not back", View.VISIBLE, column.visibility)
    }

    private fun shoot(app: MainActivity, name: String): Bitmap {
        val screen = app.findViewById<View>(android.R.id.content)
        val map = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888)
        screen.draw(Canvas(map))
        File(File("build/screenshots").apply { mkdirs() }, "$name.png").outputStream().use {
            map.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        return map
    }

    // ------------------------------------------------------------- held

    @Test
    fun `an alarm's little clock held puts its hour on the big dial`() = app { app ->
        hold(app, dials(card(app, 1)))
        assertTrue("nothing is being set", app.settingForTest())
        assertEquals(7 * hour + 10 * minute, app.clockForTest().settingValueMs())
        assertBesideTheDial(app, "held")
        assertEquals(context.getString(R.string.set_alarm_time), app.findViewById<TextView>(R.id.alarm_sign_label).text)
        assertEquals("the digits are not its hour", 7 * hour + 10 * minute, app.findViewById<DigitalClockView>(R.id.alarm_sign_reading).frozenMs)
        assertEquals("the digits are under the dial as well", null, app.clockForTest().readoutText())
        // Its card with it, to be looked at: no switch on it.
        val card = app.findViewById<View>(R.id.alarm_sign_card)
        assertTrue(card.isShown)
        assertFalse("a switch on the sign", card.findViewById<View>(R.id.alarm_enabled).isShown)
        assertEquals("a sheet opened", null, app.openSheetForTest())
        shoot(app, "set-stage")
    }

    /** "Alarmas de hasta cuatro horas": each of them is a little clock of its own, and the one held is the one set. */
    @Test
    fun `each of an alarm's hours has its own little clock to hold`() = app { app ->
        val said = ArrayList<Long?>()
        for (i in 0 until 3) {
            hold(app, faces(card(app, 2))[i])
            said += app.clockForTest().settingValueMs()
            assertBesideTheDial(app, "hour $i")
            app.findViewById<View>(R.id.alarm_sign_cancel).performClick()
            relaid(app)
            idle()
        }
        assertEquals(listOf<Long?>(8 * hour + 20 * minute, 12 * hour + 45 * minute, 18 * hour + 5 * minute), said)
    }

    /** And in digits the hour under the finger: the first stands over the others, which are one line. */
    @Test
    fun `an alarm's hours in digits are held one by one too`() = app(also = { it.putString(Prefs.ALARM_STYLE, Prefs.ALARM_STYLE_DIGITAL) }) { app ->
        val said = ArrayList<Long?>()
        val more = { card(app, 2).findViewById<TextView>(R.id.alarm_extra_times) }
        for (i in 0 until 3) {
            when (i) {
                0 -> hold(app, card(app, 2).findViewById(R.id.alarm_time))
                1 -> hold(app, more(), more().layout.getPrimaryHorizontal(2) / more().width)
                else -> hold(app, more(), (more().layout.getPrimaryHorizontal(more().text.length - 2)) / more().width)
            }
            said += app.clockForTest().settingValueMs()
            app.findViewById<View>(R.id.alarm_sign_cancel).performClick()
            relaid(app)
            idle()
        }
        assertEquals(listOf<Long?>(8 * hour + 20 * minute, 12 * hour + 45 * minute, 18 * hour + 5 * minute), said)
    }

    /** Only its clock: the rest of a card held is nothing, as a tap on it is, and its switch goes on being one. */
    @Test
    fun `held anywhere but on its clock a card does nothing`() = app { app ->
        val card = card(app, 2)
        for (id in intArrayOf(R.id.alarm_name, R.id.alarm_days, R.id.alarm_enabled)) {
            hold(app, card.findViewById(id))
            assertFalse("${context.resources.getResourceEntryName(id)} held sets a time", app.settingForTest())
        }
        assertNotNull("the stage does not swipe", app.findViewById<StageLayout>(R.id.clock_container).listener)
    }

    /** On their own card the alarms are carried by holding them, and opened to be changed: nothing there is held to be set. */
    @Test
    fun `upright a little clock held sets nothing`() = app { app ->
        upright(app)
        app.goToForTest(Card.ALARM)
        idle()
        relaid(app)
        val card = card(app, 1)
        hold(app, dials(card))
        assertFalse(app.settingForTest())
        assertFalse("it says it can be held to be set", saysHold(card))
        onItsSide(app)
        assertTrue("on its side it does not say so", saysHold(card(app, 1)))
        upright(app)
        app.goToForTest(Card.ALARM)
        idle()
        assertFalse("stood up again it still says so", saysHold(card(app, 1)))
        assertFalse("stood up again a screen reader still offers to hold it", card(app, 1).isLongClickable)
        relaid(app)
        hold(app, dials(card(app, 1)))
        assertFalse("stood up again it is still held to be set", app.settingForTest())
    }

    /** Whether a screen reader is told what holding [card] does, which is the only way to know there. */
    private fun saysHold(card: View): Boolean {
        val node = AccessibilityNodeInfo.obtain()
        card.onInitializeAccessibilityNodeInfo(node)
        return node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_LONG_CLICK && it.label == context.getString(R.string.alarm_hold_to_set) }
    }

    @Test
    fun `asked for by a screen reader, it is the alarm's first hour`() = app { app ->
        card(app, 2).performAccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, null)
        idle()
        assertTrue(app.settingForTest())
        assertEquals(8 * hour + 20 * minute, app.clockForTest().settingValueMs())
    }

    // ------------------------------------------------------------- wound

    /**
     * The minute hand of the big dial taken by its middle and turned
     * [degrees] with a finger that is still down after it: what is beside
     * the dial is read while it is being wound and not when it is let go.
     */
    private fun wind(app: MainActivity, degrees: Int): () -> Unit {
        val dial = app.clockForTest()
        val at = place(dial)
        val hand = dial.handBounds(ClockView.Hand.MINUTE)!!
        val dx = hand.exactCenterX() - dial.width / 2f
        val dy = hand.exactCenterY() - dial.height / 2f
        val down = android.os.SystemClock.uptimeMillis()
        fun to(deg: Int, action: Int) {
            val a = Math.toRadians(deg.toDouble())
            val x = (dx * Math.cos(a) - dy * Math.sin(a)).toFloat()
            val y = (dx * Math.sin(a) + dy * Math.cos(a)).toFloat()
            send(app, action, at.centerX() + x, at.centerY() + y, down)
        }
        to(0, MotionEvent.ACTION_DOWN)
        for (deg in 6..degrees step 6) to(deg, MotionEvent.ACTION_MOVE)
        shoot(app, "set-stage-wound")
        idle(50)
        return { to(degrees, MotionEvent.ACTION_UP); idle() }
    }

    /** To the nearest minute: hands wound by a finger that goes round in floats. */
    private fun nearest(ms: Long?): Long = Math.round((ms ?: -1L) / minute.toDouble()) * minute

    @Test
    fun `its card and the digits turn as the hands do`() = app { app ->
        hold(app, faces(card(app, 2))[1])
        val sign = app.findViewById<View>(R.id.alarm_sign_card)
        val reading = app.findViewById<DigitalClockView>(R.id.alarm_sign_reading)
        fun drawn(face: ClockView): Bitmap =
            Bitmap.createBitmap(face.width, face.height, Bitmap.Config.ARGB_8888).also { face.draw(Canvas(it)) }
        val was = faces(sign).map(::drawn)
        for (face in faces(sign)) shadowOf(face as View).clearWasInvalidated()
        val lift = wind(app, 120)
        assertTrue("nobody asks for the little clock to be drawn again", shadowOf(faces(sign)[1] as View).wasInvalidated())
        assertEquals(13 * hour + 5 * minute, nearest(app.clockForTest().settingValueMs()))
        assertEquals("the digits wait for the finger", 13 * hour + 5 * minute, nearest(reading.frozenMs))
        val now = faces(sign).map(::drawn)
        assertFalse("the little clock does not turn", was[1].sameAs(now[1]))
        assertTrue("another of its clocks turns", was[0].sameAs(now[0]) && was[2].sameAs(now[2]))
        lift()
        assertEquals(13 * hour + 5 * minute, nearest(reading.frozenMs))
        assertEquals("the alarm is changed already", 12 to 45, alarm(2).timeAt(1))
    }

    /** And what its card says of when it rings is of the hour on the dial, not of the one it had. */
    @Test
    fun `its card says when it is going to ring as the hands turn`() = app { app ->
        hold(app, dials(card(app, 3)))
        val next = app.findViewById<View>(R.id.alarm_sign_card).findViewById<TextView>(R.id.alarm_next)
        val before = next.text.toString()
        assertTrue("it says nothing of when", before.isNotEmpty())
        wind(app, 120)
        assertNotEquals("twenty minutes later it still says so", before, next.text.toString())
    }

    /** Asked for by a screen reader after a touch on one of the others, it is the first all the same. */
    @Test
    fun `a touch is forgotten when it is lifted`() = app { app ->
        val card = card(app, 2)
        val at = place(faces(card)[2])
        val down = android.os.SystemClock.uptimeMillis()
        send(app, MotionEvent.ACTION_DOWN, at.centerX(), at.centerY(), down)
        send(app, MotionEvent.ACTION_UP, at.centerX(), at.centerY(), down)
        idle()
        card.performAccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, null)
        idle()
        assertEquals(8 * hour + 20 * minute, app.clockForTest().settingValueMs())
    }

    // ------------------------------------------------- the tick and the cross

    /** The tick is the end of it: there is no sheet to save from. And what is changed is the hour, not whether it rings. */
    @Test
    fun `the tick keeps the hour, and the alarm on or off as it was`() = app { app ->
        hold(app, dials(card(app, 1)))
        wind(app, 60)()
        app.findViewById<View>(R.id.alarm_sign_confirm).performClick()
        relaid(app)
        idle()
        assertEquals(7 to 20, alarm(1).timeAt(0))
        assertFalse("the alarm is turned on", alarm(1).enabled)
        assertNothingBeingSet(app, "set")
        assertEquals("a sheet opened", null, app.openSheetForTest())
        assertTrue("the stage was taken down", app.exhibitForTest())
        assertEquals("not back beside the alarms", 2f, app.stageForTest(), 0f)
        assertNotNull("the stage does not swipe again", app.findViewById<StageLayout>(R.id.clock_container).listener)
        assertEquals("its other hours are gone", listOf(8 to 20, 12 to 45, 18 to 5), alarm(2).allTimes())
        // Kept, and not only on the screen.
        AlarmStore.forget()
        assertEquals("not stored", 7 to 20, alarm(1).timeAt(0))
    }

    @Test
    fun `one of several hours is changed and the others are not`() = app { app ->
        // It rings once, and has been waiting for that for five hours.
        val since = System.currentTimeMillis() - 5 * hour
        alarm(2).daysMask = 0
        alarm(2).armedAt = since
        hold(app, faces(card(app, 2))[1])
        wind(app, 60)()
        app.findViewById<View>(R.id.alarm_sign_confirm).performClick()
        idle()
        assertEquals(listOf(8 to 20, 12 to 55, 18 to 5), alarm(2).allTimes())
        assertTrue(alarm(2).enabled)
        assertTrue("it goes on from where it had got to, with an hour it did not have", alarm(2).armedAt > since)
    }

    @Test
    fun `the cross and Back leave the alarm as it was`() = app { app ->
        for (way in listOf("the cross", "Back")) {
            hold(app, dials(card(app, 1)))
            wind(app, 60)()
            assertTrue(app.settingForTest())
            if (way == "Back") app.onBackPressedDispatcher.onBackPressed()
            else app.findViewById<View>(R.id.alarm_sign_cancel).performClick()
            relaid(app)
            idle()
            assertEquals("$way changed it", 7 to 10, alarm(1).timeAt(0))
            assertNothingBeingSet(app, way)
            assertEquals("$way: a sheet opened", null, app.openSheetForTest())
            assertTrue("$way: the stage was taken down", app.exhibitForTest())
        }
    }

    @Test
    fun `an alarm that has gone in the meantime does not come back`() = app { app ->
        hold(app, dials(card(app, 1)))
        AlarmStore.all(context).removeAll { it.id == 1 }
        app.findViewById<View>(R.id.alarm_sign_confirm).performClick()
        idle()
        assertEquals(listOf(2, 3), AlarmStore.all(context).map { it.id }.sorted())
        assertNothingBeingSet(app, "gone")
    }

    // ------------------------------------------------ from its other stands

    /**
     * Turned over with a time being set upright, it is set beside the dial
     * from wherever the dial was left, and the dial is left there after:
     * beside the month and alone there is nowhere to say what is being set
     * but over it.
     */
    @Test
    fun `from its other stands the dial goes to where it can be set, and back`() {
        for (stand in listOf(Stage.MONTH_AND_DIAL, Stage.DIAL)) app(stand = stand) { app ->
            assertEquals(stand.toFloat(), app.stageForTest(), 0f)
            app.windNewAlarmForTest(7, 30)
            idle()
            relaid(app)
            assertEquals("stand $stand", 2f, app.stageForTest(), 0f)
            assertBesideTheDial(app, "from stand $stand")
            assertEquals("the stand it is set at is written down as its own", stand, prefs.getInt(Prefs.EXHIBIT_STAND, -1))
            app.confirmAlarmSetForTest()
            idle()
            assertEquals("not back at stand $stand", stand.toFloat(), app.stageForTest(), 0f)
            assertEquals(stand, prefs.getInt(Prefs.EXHIBIT_STAND, -1))
            app.openSheetForTest()?.dismiss()
            idle()
            assertNothingBeingSet(app, "from stand $stand, set")
        }
    }

    /**
     * How long a thing lasts, begun upright and the phone laid down half
     * way: hours and minutes, on a clock of twelve hours as well.
     */
    @Test
    fun `a length is said beside the dial in hours and minutes`() = app(also = { it.putBoolean(Prefs.HOUR_24, false) }) { app ->
        upright(app)
        app.showAlarmSheetForTest(alarm(2))
        idle()
        app.openSheetForTest()!!.findViewById<View>(R.id.sheet_row_duration)!!.performClick()
        idle()
        onItsSide(app)
        assertBesideTheDial(app, "a length")
        assertEquals(context.getString(R.string.set_alarm_duration), app.findViewById<TextView>(R.id.alarm_sign_label).text)
        val reading = app.findViewById<DigitalClockView>(R.id.alarm_sign_reading)
        assertEquals("not the length", 15 * minute, reading.frozenMs)
        assertEquals("a morning in a length", 0, reading.cellsForTest().count { it is Cell.Token })
    }

    /** With no name before it, when a card rings starts where the lines under it do, and not a gap further on. */
    @Test
    fun `a card with no name starts where its days do`() = app { app ->
        for (id in listOf(1, 2)) {
            val card = card(app, id)
            val next = card.findViewById<View>(R.id.alarm_next)
            if (id == 1) toggle(app, 1)
            relaid(app)
            idle()
            relaid(app)
            assertTrue("card $id does not say when it rings", next.isShown)
            val from = place(next).left - place(card.findViewById(R.id.alarm_days)).left
            if (id == 1) assertEquals("a gap where the name is not", 0f, from, 0.5f) else {
                val name = place(card.findViewById(R.id.alarm_name))
                assertEquals("no gap after the name", 6 * context.resources.displayMetrics.density, place(next).left - name.right, 1f)
            }
        }
    }

    private fun toggle(app: MainActivity, id: Int) {
        app.toggleAlarmForTest(alarm(id), true)
        idle()
    }

    @Test
    fun `turned over while it is being set, it is said where the dial then is`() = app(stand = Stage.DIAL) { app ->
        upright(app)
        app.windNewAlarmForTest(7, 30)
        idle()
        for (turn in 0..1) {
            assertNotNull("upright: no banner", shown(app, R.id.alarm_set_banner))
            assertNull("upright: the sign", shown(app, R.id.alarm_sign))
            assertEquals("upright: no digits at the dial's foot", "07:30", app.clockForTest().readoutText())
            onItsSide(app)
            assertTrue(app.settingForTest())
            assertBesideTheDial(app, "turned over")
            shoot(app, "set-stage-turned")
            upright(app)
        }
        onItsSide(app)
        app.findViewById<View>(R.id.alarm_sign_confirm).performClick()
        relaid(app)
        idle()
        assertEquals("not back where it was left", Stage.DIAL.toFloat(), app.stageForTest(), 0f)
        // Begun on the alarm's sheet, and back to it, where it is saved.
        assertNotNull("the alarm's sheet did not come back", app.openSheetForTest())
    }

    /** Held on its side and stood up, the tick is the banner's, and shows it on the alarms' own card. */
    @Test
    fun `held on its side and set upright, it is kept all the same`() = app { app ->
        hold(app, dials(card(app, 1)))
        upright(app)
        assertTrue(app.settingForTest())
        assertNotNull(shown(app, R.id.alarm_set_banner))
        wind(app, 60)()
        app.findViewById<View>(R.id.alarm_set_confirm).performClick()
        idle()
        relaid(app)
        assertEquals(7 to 20, alarm(1).timeAt(0))
        assertEquals("a sheet opened", null, app.openSheetForTest())
        assertEquals("not on the alarms' card", Card.ALARM, app.showingCardForTest())
        assertNothingBeingSet(app, "set upright")
    }

    // ------------------------------------------------------------- moving

    /**
     * The card goes from its place in the list to its place beside the dial,
     * and back to where its new hour has put it — watched frame by frame,
     * since a frame in a test runs into the next.
     */
    @Test
    fun `the card held goes to its place and back to its new one`() = app { app ->
        val held = card(app, 3)
        val from = place(held).top
        val face = place(dials(held))
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        try {
            /** Where the card on the sign is at each frame that it is seen at. */
            fun watched(): List<Float> {
                val sign = app.findViewById<View>(R.id.alarm_sign)
                val card = app.findViewById<View>(R.id.alarm_sign_card)
                val seen = ArrayList<Float>()
                for (i in 0 until 40) {
                    relaid(app)
                    if (sign.isShown && sign.alpha > 0f) seen += place(card).top
                    idle(16)
                }
                return seen
            }
            val down = android.os.SystemClock.uptimeMillis()
            send(app, MotionEvent.ACTION_DOWN, face.centerX(), face.centerY(), down)
            idle(ViewConfiguration.getLongPressTimeout() + 1L)
            send(app, MotionEvent.ACTION_UP, face.centerX(), face.centerY(), down)
            assertTrue(app.settingForTest())
            val there = watched()
            val rest = there.last()
            val high = held.height.toFloat()
            assertTrue("it has nowhere to go: $from to $rest", Math.abs(rest - from) > high / 2f)
            assertTrue("the card at $from in the list begins at ${there.take(4)}", there.take(4).any { Math.abs(it - from) < high * 0.1f })
            assertTrue("it jumps: $there", there.drop(4).zipWithNext().all { (a, b) -> Math.abs(b - a) < high * 0.5f })

            // To six in the morning, before all the others: to the top of the list.
            app.clockForTest().onChronoAdjusted!!(6 * hour)
            app.findViewById<View>(R.id.alarm_sign_confirm).performClick()
            val back = watched()
            assertEquals("not first in the list", 3, AlarmStore.all(context).first().id)
            val to = place(card(app, 3)).top
            assertTrue("its new place is its old one", Math.abs(to - from) > high / 2f)
            assertEquals("back from $rest, it does not go to its new place: $back", to, back.last(), high * 0.1f)
            assertNothingBeingSet(app, "back")
        } finally {
            ShadowChoreographer.setPaused(false)
        }
    }

    // ------------------------------------------------- on the digits, too

    /**
     * The digits' card has no dial beside its list: the digits come on over
     * the whole screen, and what says so stands clear of them, arrows and
     * all.
     */
    @Test
    fun `on the digits the hour held comes on in them, clear of what says so`() = app(Face.DIGITAL) { app ->
        val stage = app.findViewById<StageLayout>(R.id.clock_container)
        stage.listener!!.let { it.onStageStart(); it.onStageMove(-900f); it.onStageRelease(-900f, -3000f) }
        idle()
        relaid(app)
        assertEquals(1f, app.stageForTest(), 0f)
        hold(app, card(app, 1).findViewById(R.id.alarm_time))
        assertTrue(app.settingForTest())
        assertEquals("the digits are not brought on", 0f, app.stageForTest(), 0f)
        val digits = app.findViewById<DigitalClockView>(R.id.digital_view)
        assertEquals(7 * hour + 10 * minute, digits.settingMs)
        val banner = shown<View>(app, R.id.alarm_set_banner)
        assertNotNull("nothing says it is being set", banner)
        shoot(app, "set-digits")
        // What is drawn of them, from the arrows over them to those under.
        val map = Bitmap.createBitmap(digits.width, digits.height, Bitmap.Config.ARGB_8888)
        digits.draw(Canvas(map))
        val rows = (0 until map.height).filter { y -> (0 until map.width step 3).any { x -> map.getPixel(x, y) != map.getPixel(0, 0) } }
        val under = place(banner!!).bottom - place(digits).top
        assertTrue("the digits go up to ${rows.first()}, under the banner's $under", rows.first() > under)
        assertTrue("and down to ${rows.last()} of ${map.height}", rows.last() < map.height - 1)
        val over = rows.first() - under
        val below = map.height - 1 - rows.last()
        assertEquals("not in the middle of what is left", over, below.toFloat(), map.height * 0.05f)

        app.findViewById<View>(R.id.alarm_set_cancel).performClick()
        idle()
        assertEquals("not back beside the month", 1f, app.stageForTest(), 0f)
        assertEquals("their room is still taken", 0f, digits.headroom, 0f)
        assertNothingBeingSet(app, "given up")
    }

    // ------------------------------------------------- by night, and small

    /**
     * The words of it at night, which are drawn in the page's colours: the
     * list's are turned round for the dark, and these were not — "Ajusta la
     * hora de la alarma" in the dark grey of a light page on black.
     */
    @Test
    fun `at night what says it is being set can be read`() {
        TimeKeeper.standingAtForTest = at(23)
        val contrasts = ArrayList<Double>()
        for (face in listOf(Face.ANALOG, Face.DIGITAL)) {
            app(face, also = { it.putBoolean(Prefs.NIGHT_DIM, true).putInt(Prefs.NIGHT_FROM, 22).putInt(Prefs.NIGHT_TO, 7) }) { app ->
                if (face == Face.ANALOG) hold(app, dials(card(app, 1))) else {
                    app.windNewAlarmForTest(7, 30)
                    idle()
                    relaid(app)
                }
                val map = shoot(app, "set-night-${face.key}")
                fun contrast(view: View): Double {
                    val at = place(view)
                    val lights = ArrayList<Double>()
                    for (y in at.top.toInt() until at.bottom.toInt()) for (x in at.left.toInt() until at.right.toInt()) lights += light(map.getPixel(x, y))
                    assertTrue("$face: the dark is not dark: ${lights.min()}", lights.min() < 0.01)
                    return (lights.max() + 0.05) / (lights.min() + 0.05)
                }
                val words = shown<View>(app, if (face == Face.ANALOG) R.id.alarm_sign_label else R.id.alarm_set_label)
                assertNotNull("$face: nothing says it", words)
                val said = contrast(words!!)
                println("MEASURE night ${face.key}: the words %.2f to 1 of what they are on".format(said))
                contrasts += said
            }
        }
        assertTrue("$contrasts", contrasts.all { it > 2.0 })
    }

    private fun light(p: Int): Double {
        fun linear(c: Int): Double = (c / 255.0).let { if (it <= 0.04045) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
        return 0.2126 * linear(Color.red(p)) + 0.7152 * linear(Color.green(p)) + 0.0722 * linear(Color.blue(p))
    }

    @Test
    @Config(qualifiers = "es-w640dp-h360dp-land-xhdpi")
    fun `on a small phone all of it is there`() = app { app ->
        hold(app, faces(card(app, 2))[2])
        assertEquals(18 * hour + 5 * minute, app.clockForTest().settingValueMs())
        assertBesideTheDial(app, "small")
        shoot(app, "set-stage-small")
    }
}
