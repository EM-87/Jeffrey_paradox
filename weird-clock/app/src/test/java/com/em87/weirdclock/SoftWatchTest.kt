package com.em87.weirdclock

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PointF
import android.view.MotionEvent
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
import java.util.Calendar
import java.util.GregorianCalendar

/**
 * The dial gone soft — see [SoftWatch].
 *
 * "El reloj analógico se derrite como los de Dalí. En su aniversario, todo
 * el día. Y también cuando la temperatura pase de 30 °C, más derretido
 * cuanto más calor. Que se siga pudiendo leer la hora, y con un
 * interruptor." And: "El día de su muerte mejor. Para el resto del año, la
 * temperatura de la tarjeta de clima, la de la calle."
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SoftWatchTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @Before
    fun clean() {
        prefs.edit().clear().commit()
        WeatherStore.forget(context)
    }

    @After
    fun tidy() {
        prefs.edit().clear().commit()
        WeatherStore.forget(context)
        TimeKeeper.standingAtForTest = null
    }

    private fun on(month: Int, day: Int, hour: Int = 12, minute: Int = 0): Long =
        GregorianCalendar(2027, month, day, hour, minute).timeInMillis

    // ------------------------------------------------------------- when

    /** The twenty-third of January, the day he died: all of it, by the phone's own clock, as soft as can be, whatever the cold. */
    @Test
    fun `it is soft all of the day he died`() {
        for (hour in listOf(0, 7, 12, 23)) for (c in listOf(null, -5.0, 12.0, 38.0)) {
            assertEquals("at $hour h with $c", 1f, SoftWatch.softness(on(Calendar.JANUARY, 23, hour), c, false), 0f)
        }
        assertEquals(1f, SoftWatch.softness(on(Calendar.JANUARY, 23, 23, 59), null, false), 0f)
        for (ms in listOf(on(Calendar.JANUARY, 22, 23, 59), on(Calendar.JANUARY, 24, 0, 0), on(Calendar.MAY, 11), on(Calendar.FEBRUARY, 23))) {
            assertEquals("it is not the day", 0f, SoftWatch.softness(ms, 12.0, false), 0f)
        }
    }

    /** Past thirty in the street it goes soft, to be seen at once, and softer the hotter it is; without a word of the heat it does not. */
    @Test
    fun `the hotter the street the softer`() {
        val summer = on(Calendar.JULY, 14)
        fun soft(c: Double?, was: Boolean = false) = SoftWatch.softness(summer, c, was)
        assertEquals("nobody has said", 0f, soft(null), 0f)
        for (c in listOf(-10.0, 0.0, 25.0, 29.9, 30.0)) assertEquals("at $c", 0f, soft(c), 0f)
        assertTrue("at thirty and a bit it is not seen", soft(30.1) >= 0.18f)
        var last = soft(30.1)
        for (tenth in 302..450) {
            val now = soft(tenth / 10.0)
            assertTrue("at ${tenth / 10.0} it is no softer", now > last)
            last = now
        }
        assertEquals(1f, soft(45.0), 1e-6f)
        assertEquals(1f, soft(52.0), 1e-6f)
        // On the line it does not set and run all afternoon.
        assertTrue("it set as soon as it was thirty", soft(29.8, was = true) > 0f)
        assertEquals("it never sets", 0f, soft(29.2, was = true), 0f)
    }

    // -------------------------------------------------------- the shape

    private val softs = listOf(0.05, 0.18, 0.4, 0.7, 1.0)
    private val out = DoubleArray(2)

    private fun at(x: Double, y: Double, soft: Double): Pair<Double, Double> {
        SoftWatch.at(x, y, soft, out)
        return out[0] to out[1]
    }

    /** Firm it is the dial as it is; and however soft, it hangs from where it was: the twelve does not come down. */
    @Test
    fun `it runs down from where it was`() {
        for (a in 0 until 360 step 15) {
            val x = Math.sin(Math.toRadians(a.toDouble()))
            val y = -Math.cos(Math.toRadians(a.toDouble()))
            val (u, v) = at(x, y, 0.0)
            assertEquals(x, u, 1e-9)
            assertEquals(y, v, 1e-9)
        }
        for (soft in softs) assertEquals("the top of it, $soft soft", -1.0, at(0.0, -1.0, soft).second, 1e-9)
        val hangs = softs.map { at(0.28, Math.sqrt(1 - 0.28 * 0.28), it).second }
        println("MEASURE how far down the lower edge has come, in radii, by how soft: " + softs.zip(hangs).joinToString(" ") { "%.2f:%.2f".format(it.first, it.second) })
        assertEquals("the softer the longer", hangs.sorted(), hangs)
        assertTrue("on the day it hangs by no more than a sixth", hangs.last() - 0.96 > 0.35)
    }

    /** It never folds over itself, so nothing on it is ever hidden, or twice; and every place on it has one on the firm dial, which is where a finger is. */
    @Test
    fun `it never folds, and a finger on it finds its way back`() {
        val back = DoubleArray(2)
        var least = 9.0
        for (soft in softs) for (i in -23..23) for (j in -23..23) {
            val x = i / 20.0
            val y = j / 20.0
            if (Math.hypot(x, y) > 1.16) continue
            val h = 1e-5
            val (ax, ay) = at(x, y, soft)
            val (rx, ry) = at(x + h, y, soft)
            val (bx, by) = at(x, y + h, soft)
            val area = ((rx - ax) * (by - ay) - (bx - ax) * (ry - ay)) / (h * h)
            least = minOf(least, area)
            assertTrue("$soft soft it folds at $x, $y", area > 0.2)
            assertTrue("$soft soft, no way back from $x, $y", SoftWatch.back(ax, ay, soft, back))
            assertEquals(x, back[0], 1e-5)
            assertEquals(y, back[1], 1e-5)
        }
        println("MEASURE the least a piece of the dial is squeezed to: %.2f of itself".format(least))
    }

    /** It goes soft in its own time and sets in a moment; and it runs the way the phone is held, round by the short way, and not at every tremble. */
    @Test
    fun `it runs, and the way the phone is held`() {
        val flow = SoftWatch.Flow()
        fun run(seconds: Double, wanted: Double, gx: Double, gy: Double): Boolean {
            var more = false
            repeat((seconds * 60).toInt()) { more = flow.carry(1 / 60.0, wanted, gx, gy) }
            return more
        }
        run(1.0, 1.0, 0.0, 1.0)
        assertTrue("a second on it is ${flow.soft} soft", flow.soft in 0.2..0.5)
        run(17.0, 1.0, 0.0, 1.0)
        assertEquals(1.0, flow.soft, 0.0)
        assertFalse("it never comes to rest", run(0.1, 1.0, 0.0, 1.0))
        // Lying on its side, down is across the screen.
        assertTrue(flow.stirs(1.0, 0.0))
        run(8.0, 1.0, 1.0, 0.0)
        assertEquals(1.0, flow.downX, 0.01)
        assertEquals(0.0, flow.downY, 0.01)
        // A hand that trembles by a degree or two does not stir it, and a phone laid flat says nothing of down.
        assertFalse(flow.stirs(1.0, 0.02))
        assertFalse(run(0.5, 1.0, 1.0, 0.02))
        assertFalse(flow.stirs(0.02, 0.05))
        run(3.0, 1.0, 0.02, 0.05)
        assertEquals(1.0, flow.downX, 0.01)
        // Turned upside down it has to go by one side or the other, and does.
        run(9.0, 1.0, -1.0, 0.0)
        assertEquals(-1.0, flow.downX, 0.01)
        run(1.0, 0.0, 0.0, 1.0)
        assertTrue("a second after it is to be firm it is ${flow.soft} soft", flow.soft < 0.08)
        run(2.0, 0.0, 0.0, 1.0)
        assertEquals(0.0, flow.soft, 0.0)
    }

    // --------------------------------------------------------- the dial

    private fun dial(w: Int = 300, h: Int = 540, soft: Float = 1f, more: ClockView.() -> Unit = {}): ClockView {
        TimeKeeper.standingAtForTest = on(Calendar.JANUARY, 23, 16, 37) + 22_000L
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val v = ClockView(activity).apply {
            theme = ClockThemes.IVORY
            more()
        }
        activity.setContentView(android.widget.FrameLayout(activity).apply { addView(v, w, h) })
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        v.softness = soft
        return v
    }

    private fun ClockView.held(gx: Float, gy: Float) {
        for ((name, value) in listOf("tiltX" to gx, "tiltY" to gy)) {
            ClockView::class.java.getDeclaredField(name).apply { isAccessible = true }.setFloat(this, value)
        }
    }

    private fun ClockView.shot(): Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }

    /** Run for [ms], a frame each tenth of a second, which is as long as one of the dial's steps is; and the last of them. */
    private fun ClockView.run(ms: Int): Bitmap {
        // On a corner of the glass: what is worked out for a frame is worked out whole.
        val corner = Canvas(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888))
        repeat(ms / 100) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(100))
            draw(corner)
        }
        return shot()
    }

    /** As long as it takes to be all the way there, from firm. */
    private val settled = 17_000

    private fun near(a: Int, b: Int, by: Int): Boolean =
        Math.abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)) <= by && Math.abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) <= by && Math.abs((a and 0xFF) - (b and 0xFF)) <= by

    /**
     * What keeps the hour to be read: whatever is on the firm dial is on
     * the soft one, where the map says, hand and numeral and mark alike —
     * so the hand that is at the four is at the four. Held upright, aslant,
     * and on a phone on its side, where it has to be made smaller to be all
     * on the screen.
     */
    @Test
    fun `the hands are at the numerals they were at`() {
        for ((what, w, h) in listOf(Triple("upright", 460, 800), Triple("wide", 800, 460))) for ((gx, gy) in listOf(0f to 1f, 0.5f to 0.86f, -1f to 0f)) {
            val firm = dial(w, h, 0f)
            val of = firm.shot()
            val soft = dial(w, h, 1f)
            soft.held(gx, gy)
            val on = soft.run(settled)
            assertEquals(1.0, soft.softForTest()[0], 0.0)
            val r = firm.dialRadiusForTest()
            var dark = 0
            var right = 0
            for (ring in listOf(0.3f, 0.5f, 0.62f, 0.76f, 0.93f)) for (degrees in 0 until 360 step 2) {
                val a = Math.toRadians(degrees.toDouble())
                val x = (w / 2 + r * ring * Math.sin(a)).toFloat()
                val y = (h / 2 - r * ring * Math.cos(a)).toFloat()
                val was = of.getPixel(x.toInt(), y.toInt())
                // What is dark on the ivory: a hand, a numeral, a mark.
                if ((was shr 8 and 0xFF) > 90) continue
                dark++
                val p = soft.softPointForTest(x, y)
                var seen = false
                for (dx in -2..2) for (dy in -2..2) {
                    val px = (p.x + dx).toInt()
                    val py = (p.y + dy).toInt()
                    if (px in 0 until w && py in 0 until h && (on.getPixel(px, py) shr 8 and 0xFF) < 135) seen = true
                }
                if (seen) right++
            }
            println("MEASURE $what, held $gx $gy: $right of $dark dark places of the firm dial are where they are to be on the soft one")
            assertTrue("$dark places are too few to tell", dark > 40)
            assertTrue("$what, held $gx $gy: only $right of $dark", right >= dark * 95 / 100)
        }
    }

    /** All of it is on the screen, whichever way it runs, upright and on its side. */
    @Test
    fun `none of it runs off the screen`() {
        for ((w, h) in listOf(200 to 360, 360 to 200, 200 to 200)) for ((gx, gy) in listOf(0f to 1f, 1f to 0f, -0.7f to 0.7f, 0f to -1f)) {
            val v = dial(w, h, 1f)
            v.held(gx, gy)
            v.run(settled)
            val r = v.dialRadiusForTest()
            for (degrees in 0 until 360 step 3) {
                val a = Math.toRadians(degrees.toDouble())
                val p = v.softPointForTest((w / 2 + r * Math.sin(a)).toFloat(), (h / 2 - r * Math.cos(a)).toFloat())
                assertTrue("$w by $h held $gx $gy: $degrees is at ${p.x}, ${p.y}", p.x >= -1f && p.x <= w + 1f && p.y >= -1f && p.y <= h + 1f)
            }
        }
    }

    private fun ClockView.touch(action: Int, p: PointF, down: Long) {
        val e = MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, p.x, p.y, 0)
        dispatchTouchEvent(e)
        e.recycle()
    }

    /** A finger put on a hand of the soft dial has that hand, and not what is there on the firm one. */
    @Test
    fun `a finger on the soft hand has the hand`() {
        val v = dial()
        v.held(0f, 1f)
        v.run(settled)
        val r = v.dialRadiusForTest()
        for (hand in listOf(ClockView.Hand.MINUTE, ClockView.Hand.HOUR)) {
            val a = Math.toRadians(v.handAngleForTest(hand).toDouble())
            val on = PointF((v.width / 2 + r * 0.45f * Math.sin(a)).toFloat(), (v.height / 2 - r * 0.45f * Math.cos(a)).toFloat())
            val seen = v.softPointForTest(on.x, on.y)
            val back = v.firmPoint(seen.x, seen.y)
            assertEquals(on.x, back.x, 0.1f)
            assertEquals(on.y, back.y, 0.1f)
            val down = android.os.SystemClock.uptimeMillis()
            v.touch(MotionEvent.ACTION_DOWN, seen, down)
            // Round a little, along the soft dial, which is what takes hold of a hand.
            for (step in 1..6) {
                ShadowSystemClock.advanceBy(Duration.ofMillis(16))
                val b = a + Math.toRadians(step * 2.0)
                v.touch(MotionEvent.ACTION_MOVE, v.softPointForTest((v.width / 2 + r * 0.45f * Math.sin(b)).toFloat(), (v.height / 2 - r * 0.45f * Math.cos(b)).toFloat()), down)
            }
            assertEquals("the finger on the soft $hand", hand, v.draggedHandForTest())
            v.releaseForTest()
            v.windForTest(0.0)
        }
    }

    /** Only the clock melts, and only with its hands on: the stopwatch, the small dials of the alarms and the sky are as firm as ever. */
    @Test
    fun `only a dial that is telling the time is soft`() {
        val chrono = dial(more = { chronoProvider = { 0L } })
        chrono.run(4_000)
        assertEquals("a stopwatch", 0.0, chrono.softForTest()[0], 0.0)
        val still = dial(more = { staticFace = true })
        still.run(4_000)
        assertEquals("an alarm's dial", 0.0, still.softForTest()[0], 0.0)
        val sky = dial(more = { skyOnly = true })
        sky.run(4_000)
        assertEquals("the solar system", 0.0, sky.softForTest()[0], 0.0)
        val clock = dial()
        clock.run(4_000)
        assertTrue("the clock", clock.softForTest()[0] > 0.7)
        // With the planets on it, it sets, and what it was made with is let go.
        assertNotNull(clock.softSheetForTest())
        clock.softness = 0f
        clock.run(3_000)
        assertEquals(0.0, clock.softForTest()[0], 0.0)
        assertNull("four megabytes kept for a firm dial", clock.softSheetForTest())
        assertTrue("and it is not the firm dial again", clock.shot().sameAs(dial(soft = 0f).shot()))
    }

    /**
     * That the sheet [byItself] is made of is the one that has been drawn
     * [whole]. The minute hand and the hour's have gone on by a fraction of
     * a degree at the most since the last time all of it was, which is a
     * grey or two along their edges and in their shadows: away from them
     * there is nothing to tell the two apart. A second hand left behind, or
     * its shadow, would be thirty or more away from them, and its red is
     * half as much again as those edges over them.
     */
    private fun assertSameSheet(what: String, byItself: ClockView, whole: ClockView) {
        val one = byItself.softSheetForTest()!!
        val other = whole.softSheetForTest()!!
        val hands = listOf(ClockView.Hand.MINUTE, ClockView.Hand.HOUR).map { byItself.handAngleForTest(it) }
        val middle = one.width / 2
        for (y in 0 until one.height step 2) for (x in 0 until one.width step 2) {
            val p = one.getPixel(x, y)
            val q = other.getPixel(x, y)
            if (p == q) continue
            // As they are seen: the colour of what is all but clear is nothing.
            fun seen(c: Int, at: Int) = if (at == 24) c ushr 24 else (c shr at and 0xFF) * (c ushr 24) / 255
            val d = listOf(0, 8, 16, 24).maxOf { Math.abs(seen(p, it) - seen(q, it)) }
            val here = Math.toDegrees(Math.atan2((x - middle).toDouble(), (middle - y).toDouble()))
            val byAHand = Math.hypot((x - middle).toDouble(), (y - middle).toDouble()) < middle * 0.25 ||
                hands.any { hand -> Math.abs(Math.IEEEremainder(here - hand, 180.0)) < 14.0 }
            assertTrue("$what: $d of 255 at $x, $y of ${one.width}", d <= if (byAHand) 90 else 8)
        }
    }

    /** Where the second hand is on the sheet a dial is made of: its red is all the red there is on it. */
    private fun reds(of: ClockView): Set<Int> {
        val b = of.softSheetForTest()!!
        return (0 until b.width * b.height).filterTo(HashSet()) {
            val p = b.getPixel(it % b.width, it / b.width)
            (p ushr 24) > 200 && (p shr 16 and 0xFF) - (p shr 8 and 0xFF) > 60
        }
    }

    /** While the dial is still running a hand that ticks is drawn by itself too, and has gone further each time than there is room for round it: it is not left where it was. */
    @Test
    fun `a hand that jumps does not stay where it was`() {
        val ticker = ClockView::class.java.getDeclaredField("ticker").apply { isAccessible = true }
        val v = dial().apply { held(0f, 1f) }
        val from = TimeKeeper.nowMs()
        v.run(1_500)
        assertTrue("it is there already", v.softForTest()[0] in 0.1..0.9)
        for (seconds in listOf(2, 4)) {
            TimeKeeper.standingAtForTest = from + seconds * 1_000L
            ShadowSystemClock.advanceBy(Duration.ofMillis(700))
            (ticker.get(v) as Runnable).run()
            v.shot()
            // And once it has come to rest: it ticks with a swing.
            idle(600)
            v.shot()
            val whole = dial().apply { held(0f, 1f) }
            TimeKeeper.standingAtForTest = from + seconds * 1_000L
            whole.run(300)
            val left = reds(v) - reds(whole)
            assertTrue("there is no second hand", reds(whole).size > 100)
            assertTrue("after $seconds seconds there are ${left.size} of its reds where it is not", left.size <= 3)
        }
    }

    /** Between two seconds a hand that sweeps is all that is drawn again, and it is as if all of it had been. */
    @Test
    fun `a sweeping hand is drawn by itself, and leaves nothing behind`() {
        val ticker = ClockView::class.java.getDeclaredField("ticker").apply { isAccessible = true }
        fun sweeping() = dial(more = {
            secondMotion = ClockView.SecondMotion.SMOOTH
            handShadows = true
            glassGlint = true
            showDate = true
        }).apply { held(0f, 1f) }
        val byItself = sweeping()
        val whole = sweeping()
        val from = TimeKeeper.nowMs()
        byItself.run(settled)
        whole.run(settled)
        var partly = 0
        for (step in 0 until 130) {
            // Eighths of a second, over a quarter of the round.
            TimeKeeper.standingAtForTest = from + step * 131L
            ShadowSystemClock.advanceBy(Duration.ofMillis(131))
            (ticker.get(byItself) as Runnable).run()
            whole.invalidate()
            val a = byItself.shot()
            val b = whole.shot()
            if (step % 11 != 0) partly++
            assertSameSheet("step $step", byItself, whole)
        }
        assertTrue(partly > 100)
    }

    /** Whoever opens the clock sees it run: seen again it is firm, and goes soft before them. */
    @Test
    fun `seen again, it melts again`() {
        val v = dial()
        v.run(settled)
        assertEquals(1.0, v.softForTest()[0], 0.0)
        v.dispatchWindowVisibilityChanged(View.GONE)
        v.dispatchWindowVisibilityChanged(View.VISIBLE)
        assertEquals("it is as it was left", 0.0, v.softForTest()[0], 0.0)
        v.run(1_000)
        assertTrue(v.softForTest()[0] in 0.1..0.6)
        // One that has nothing to melt it is left alone.
        val firm = dial(soft = 0f)
        firm.dispatchWindowVisibilityChanged(View.GONE)
        firm.dispatchWindowVisibilityChanged(View.VISIBLE)
        firm.run(500)
        assertEquals(0.0, firm.softForTest()[0], 0.0)
    }

    /** Which way it runs is asked of the phone, and only while it is soft; and turned over, it wakes and runs the other way. */
    @Test
    fun `the phone is asked which way is down only while it is soft`() {
        val sensors = shadowOf(context.getSystemService(android.hardware.SensorManager::class.java))
        sensors.addSensor(org.robolectric.shadows.ShadowSensor.newInstance(android.hardware.Sensor.TYPE_ACCELEROMETER))
        val v = dial(soft = 0f, more = { shakeDropEnabled = false })
        v.dispatchWindowVisibilityChanged(View.VISIBLE)
        fun listening() = sensors.listeners.size
        val firm = listening()
        v.softness = 1f
        assertTrue("soft, it does not ask", listening() > firm)
        v.run(settled)
        val before = v.softForTest()
        assertEquals("it hangs down the screen", 1.0, before[2], 0.01)
        // Turned onto its side: gravity along the screen's own width.
        fun reading(x: Float, y: Float) {
            val event = sensors.createSensorEvent()
            android.hardware.SensorEvent::class.java.getField("values").apply { isAccessible = true }.set(event, floatArrayOf(x, y, 0f))
            sensors.sendSensorEventToListeners(event)
        }
        // It has come to rest, and no frame is drawn of it while it is held as it was; turned, it is woken by that.
        val frameAsked = ClockView::class.java.getDeclaredField("frameAsked").apply { isAccessible = true }
        idle(50)
        assertFalse("at rest it goes on having itself drawn", frameAsked.getBoolean(v))
        repeat(60) { reading(0f, 9.81f) }
        assertFalse("held as it was it has itself drawn", frameAsked.getBoolean(v))
        repeat(60) { reading(9.81f, 0f) }
        assertTrue("turned onto its side it does not wake", frameAsked.getBoolean(v))
        idle(50)
        v.run(8_000)
        assertTrue("it goes on hanging down a screen on its side: ${v.softForTest().toList()}", Math.abs(v.softForTest()[1]) > 0.95)
        v.softness = 0f
        assertEquals("firm again it goes on asking", firm, listening())
    }

    /** The light in the glass stirs at every tremble of the hand that holds the phone, and all of the dial is not drawn again for each. */
    @Test
    fun `a tremble does not have all of it drawn again`() {
        val v = dial(more = { glassGlint = true })
        v.run(settled)
        val sheet = v.softSheetForTest()!!
        val drawn = HashSet<Int>()
        for (frame in 0 until 60) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(16))
            v.invalidate()
            v.shot()
            drawn += sheet.generationId
        }
        println("MEASURE the sheet drawn ${drawn.size} times in a second of trembling")
        assertTrue("$drawn", drawn.size in 5..10)
        // And the last of it is drawn, once the hand is still.
        v.theme = ClockThemes.MIDNIGHT
        val before = sheet.generationId
        ShadowSystemClock.advanceBy(Duration.ofMillis(200))
        v.shot()
        assertTrue("what was new last is not on it", v.softSheetForTest()!!.generationId != before)
        // A hand that is being turned has it at every frame.
        v.windForTest(1.0)
        ClockView::class.java.getDeclaredField("draggedHand").apply { isAccessible = true }.set(v, ClockView.Hand.MINUTE)
        val turned = HashSet<Int>()
        for (frame in 0 until 12) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(16))
            v.windForTest(60.0 * frame)
            v.invalidate()
            v.shot()
            turned += v.softSheetForTest()!!.generationId
        }
        assertEquals("a hand being turned, by the frame", 12, turned.size)
        v.releaseForTest()
    }

    /** What is said in a bubble is said over the soft dial and not on it: flat, whole and by the finger. */
    @Test
    fun `a bubble is not melted`() {
        val v = dial(400, 700)
        v.held(0f, 1f)
        v.run(settled)
        val bare = v.softSheetForTest()!!.copy(Bitmap.Config.ARGB_8888, false)
        val r = v.dialRadiusForTest()
        val x = v.width / 2 + r * 0.3f
        val y = v.height / 2 + r * 0.8f
        ClockView::class.java.getDeclaredMethod("showMarkBubble", String::class.java, Float::class.java, Float::class.java, Boolean::class.java, Boolean::class.java)
            .apply { isAccessible = true }.invoke(v, "Una cita", x, y, false, false)
        ShadowSystemClock.advanceBy(Duration.ofMillis(200))
        v.shot()
        val box = ClockView::class.java.getDeclaredField("bubbleBox").apply { isAccessible = true }.get(v) as android.graphics.RectF
        val at = v.softPointForTest(x, y)
        assertTrue("the soft dial has not taken the place far enough to tell: ${at.y - y}", at.y - y > r * 0.15f)
        assertEquals("over the finger", at.x, box.centerX(), 1f)
        assertEquals("over the finger", at.y - r * 0.09f, box.bottom, 1f)
        assertTrue("it is on the sheet, to be melted", bare.sameAs(v.softSheetForTest()!!))
    }

    // ---------------------------------------------------------- the app

    private fun idle(ms: Long = 1_000L) = shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun app(face: Face = Face.ANALOG, look: (MainActivity) -> Unit) {
        prefs.edit().putBoolean(Prefs.OVERLAY_ASKED, true).putBoolean(Prefs.FACE_ASKED, true).putString(Prefs.FACE, face.key).commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle()
            look(c.get())
        }
    }

    /** The app's dial on the day, and on any other; and switched off, on neither. */
    @Test
    fun `the clock knows the day, and has a switch`() {
        TimeKeeper.standingAtForTest = on(Calendar.JANUARY, 23, 9)
        app { assertEquals(1f, it.clockForTest().softness, 0f) }
        TimeKeeper.standingAtForTest = on(Calendar.JANUARY, 24, 9)
        app { app ->
            assertEquals("the day after", 0f, app.clockForTest().softness, 0f)
            // The day comes with the clock open.
            TimeKeeper.standingAtForTest = on(Calendar.JANUARY, 23, 0)
            idle(2_500)
            assertEquals("the day came and it did not notice", 1f, app.clockForTest().softness, 0f)
        }
        prefs.edit().putBoolean(Prefs.SOFT_WATCH, false).commit()
        TimeKeeper.standingAtForTest = on(Calendar.JANUARY, 23, 9)
        app { assertEquals("switched off", 0f, it.clockForTest().softness, 0f) }
    }

    /** The heat is the street's, off the weather's card: as hot as that says it melts, and what is old, or switched off, says nothing. */
    @Test
    fun `the heat is what the weather's card says of the street`() {
        val real = WeatherStore.fetch
        try {
            prefs.edit().putBoolean(Prefs.WEATHER, true).commit()
            val july = on(Calendar.JULY, 20, 16)
            fun told(degrees: Double) {
                TimeKeeper.standingAtForTest = july
                val body = """{"current":{"interval":900,"temperature_2m":$degrees,"pressure_msl":1009.0,"cloud_cover":10,"weather_code":0,"precipitation":0.0}}"""
                WeatherStore.fetch = WeatherStore.Fetch { url -> if ("open-meteo" in url) body else null }
                WeatherStore.refresh(context, 40.4, -3.7)
                WeatherStore.fetch = WeatherStore.Fetch { null }
                assertEquals(degrees, WeatherStore.cached(context).temperatureC.value!!, 0.01)
            }
            told(27.0)
            app { assertEquals("27 in the street", 0f, it.clockForTest().softness, 0f) }
            told(33.0)
            app { assertEquals("33 in the street", SoftWatch.softness(july, 33.0, true), it.clockForTest().softness, 1e-3f) }
            told(41.0)
            app { app ->
                assertEquals("41 in the street", SoftWatch.softness(july, 41.0, true), app.clockForTest().softness, 1e-3f)
                assertTrue(app.clockForTest().softness > 0.7f)
                // Left open into the night with nobody to say otherwise, it does not go on being four in the afternoon.
                TimeKeeper.standingAtForTest = july + 7 * 3_600_000L
                idle(2_500)
                assertEquals("the afternoon's heat at eleven at night", 0f, app.clockForTest().softness, 0f)
            }
            // Said four hours ago, it is not what the street is at now.
            TimeKeeper.standingAtForTest = july + 4 * 3_600_000L
            app { assertEquals("a heat of four hours ago", 0f, it.clockForTest().softness, 0f) }
            // And with the weather switched off nobody says anything.
            TimeKeeper.standingAtForTest = july
            prefs.edit().putBoolean(Prefs.WEATHER, false).commit()
            app { assertEquals("the weather switched off", 0f, it.clockForTest().softness, 0f) }
        } finally {
            WeatherStore.fetch = real
        }
    }

    /**
     * "Apágalo y enciéndelo para verlo unos segundos." In the settings, one
     * after the other, with the clock behind them where it cannot see it:
     * and shown when it is come back to, for as long as it takes to look.
     */
    @Test
    fun `switched on, it is shown`() {
        TimeKeeper.standingAtForTest = on(Calendar.MARCH, 3, 9)
        prefs.edit().putBoolean(Prefs.OVERLAY_ASKED, true).putBoolean(Prefs.FACE_ASKED, true).putString(Prefs.FACE, Face.ANALOG.key).commit()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            idle(2_000)
            assertEquals("as it opens", 0f, c.get().clockForTest().softness, 0f)
            c.pause()
            val settings = Robolectric.buildActivity(SettingsActivity::class.java).setup()
            c.stop()
            val advanced = SettingsActivity.AdvancedSettingsFragment()
            settings.get().supportFragmentManager.beginTransaction().replace(R.id.settings_container, advanced).commitNow()
            val row = advanced.findPreference<androidx.preference.SwitchPreferenceCompat>(Prefs.SOFT_WATCH)!!
            assertTrue("it does not come switched on", row.isChecked)
            row.performClick()
            assertFalse(prefs.getBoolean(Prefs.SOFT_WATCH, true))
            row.performClick()
            assertTrue(prefs.getBoolean(Prefs.SOFT_WATCH, true))
            // The weather may land meanwhile, which dresses the dial where nobody sees it; and however long is spent in the settings after.
            MainActivity::class.java.getDeclaredMethod("showWeather").apply { isAccessible = true }.invoke(c.get())
            idle(30_000)
            settings.pause()
            c.restart().start().resume()
            settings.stop().destroy()
            idle(2_000)
            assertEquals("it is not shown", 1f, c.get().clockForTest().softness, 0f)
            idle(9_000)
            assertEquals("for a moment only", 1f, c.get().clockForTest().softness, 0f)
            idle(8_000)
            assertEquals("it stays", 0f, c.get().clockForTest().softness, 0f)
            // And that was that: left and come back to it is as it is.
            c.pause().stop()
            c.restart().start().resume()
            idle(2_000)
            assertEquals("shown again to somebody who had not asked", 0f, c.get().clockForTest().softness, 0f)
        }
    }
}
