package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.viewpager2.widget.ViewPager2
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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

/**
 * The exhibit as a stage — see [Stage] — swiped across with a finger.
 *
 * "En el modo exposición del digital, haz que se pueda hacer swipe a
 * izquierda o derecha, y siempre aparezca otra card con el calendario a la
 * izquierda y las alarmas a la derecha … En el modo exposición analógico
 * haz que swipe a la izquierda expulse el calendario a la izquierda y la
 * esfera de reloj se centre en pantalla, otro swipe a la izquierda
 * descentraría el reloj hacia la izquierda y entrarían por la derecha las
 * alarmas … y lo viceversa swipeando a la derecha."
 *
 * The swipes are real ones: a finger put down on the card, moved across it
 * in steps over a fifth of a second, and lifted, and the settling after it
 * run to its end.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w891dp-h411dp-land-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StageTest {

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

    private fun idle(ms: Long = 1000) =
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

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

    private fun card(app: MainActivity): StageLayout = app.findViewById(R.id.clock_container)

    /**
     * A finger across [view] from [from] to [to] of its width, at [y] of
     * its height, in eight steps over [ms]; and, unless [lift] is false,
     * lifted and the settling run out.
     */
    private fun swipe(view: View, from: Float, to: Float, y: Float = 0.5f, ms: Long = 200, lift: Boolean = true) {
        val down = android.os.SystemClock.uptimeMillis()
        val py = view.height * y
        fun send(action: Int, fx: Float) {
            val e = MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, view.width * fx, py, 0)
            view.dispatchTouchEvent(e)
            e.recycle()
        }
        send(MotionEvent.ACTION_DOWN, from)
        for (i in 1..8) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(ms / 8))
            send(MotionEvent.ACTION_MOVE, from + (to - from) * i / 8f)
        }
        if (!lift) return
        send(MotionEvent.ACTION_UP, to)
        idle()
    }

    /**
     * A finger at ([x], [y]) of [view], sent to the window as the phone
     * sends it — down through everything above the view, so that what
     * turns a touch down is not handed the rest of it.
     */
    private fun touch(app: MainActivity, view: View, action: Int, x: Float, y: Float, down: Long) {
        val at = IntArray(2).also { view.getLocationInWindow(it) }
        val e = MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, at[0] + view.width * x, at[1] + view.height * y, 0)
        app.window.decorView.dispatchTouchEvent(e)
        e.recycle()
    }

    /** Where [view] is on the screen, its left edge, moved as it is. */
    private fun x(view: View): Float = IntArray(2).also { view.getLocationOnScreen(it) }[0].toFloat()

    private fun shoot(app: MainActivity, name: String) {
        val screen = app.findViewById<View>(android.R.id.content)
        val map = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888)
        screen.draw(Canvas(map))
        File(File("build/screenshots").apply { mkdirs() }, "$name.png").outputStream().use {
            map.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun `the dial's three stands, as the swipe moves them`() {
        val out = FloatArray(3)
        val w = 2000f
        Stage.dial(0f, w, out)
        assertArrayEquals(floatArrayOf(0f, 0f, 1000f), out, 0.01f)
        // Half way to the middle: the month half gone, the dial an eighth on.
        Stage.dial(0.5f, w, out)
        assertArrayEquals(floatArrayOf(-500f, -250f, 1000f), out, 0.01f)
        Stage.dial(1f, w, out)
        assertArrayEquals(floatArrayOf(-1000f, -500f, 1000f), out, 0.01f)
        Stage.dial(1.5f, w, out)
        assertArrayEquals(floatArrayOf(-1000f, -750f, 500f), out, 0.01f)
        Stage.dial(2f, w, out)
        assertArrayEquals(floatArrayOf(-1000f, -1000f, 0f), out, 0.01f)
    }

    @Test
    fun `the digits' two stands go round`() {
        val out = FloatArray(2)
        val w = 2000f
        Stage.digits(0f, w, out)
        assertArrayEquals(floatArrayOf(0f, 2000f), out, 0.01f)
        // To the left: the digits go left and the card comes in from the right.
        Stage.digits(0.25f, w, out)
        assertArrayEquals(floatArrayOf(-500f, 1500f), out, 0.01f)
        Stage.digits(1f, w, out)
        assertArrayEquals(floatArrayOf(2000f, 0f), out, 0.01f)
        // To the right from the digits: the card comes in from the left.
        Stage.digits(-0.25f, w, out)
        assertArrayEquals(floatArrayOf(500f, -1500f), out, 0.01f)
        // And on from the card, either way, the digits come back.
        Stage.digits(1.25f, w, out)
        assertArrayEquals(floatArrayOf(1500f, -500f), out, 0.01f)
        Stage.digits(0.75f, w, out)
        assertArrayEquals(floatArrayOf(-1500f, 500f), out, 0.01f)
    }

    @Test
    fun `a swipe settles a stand on, or back, and no further`() {
        val fling = 0.4f
        // Slow and short: back. Slow past half way: on. Flung: on, however short.
        assertEquals(0, Stage.settle(Face.ANALOG, 0, 0.3f, 0.1f, fling))
        assertEquals(1, Stage.settle(Face.ANALOG, 0, 0.6f, 0.1f, fling))
        assertEquals(1, Stage.settle(Face.ANALOG, 0, 0.1f, 2f, fling))
        // Flung back the way it came: back — whichever way that was.
        assertEquals(0, Stage.settle(Face.ANALOG, 0, 0.6f, -2f, fling))
        assertEquals(1, Stage.settle(Face.ANALOG, 1, 0.6f, 2f, fling))
        // Past the ends, nowhere.
        assertEquals(0, Stage.settle(Face.ANALOG, 0, 0f, -2f, fling))
        assertEquals(2, Stage.settle(Face.ANALOG, 2, 2f, 2f, fling))
        // Round the digits' two, either way is the other one.
        assertEquals(-1, Stage.settle(Face.DIGITAL, 0, -0.6f, -2f, fling))
        assertEquals(1, Stage.rest(Face.DIGITAL, -1))
        assertEquals(2, Stage.settle(Face.DIGITAL, 1, 1.7f, 0f, fling))
        assertEquals(0, Stage.rest(Face.DIGITAL, 2))
        // And a finger takes it one stand at most, and not past the dial's ends.
        assertEquals(1f, Stage.held(Face.ANALOG, 0, 3f), 0f)
        assertEquals(0f, Stage.held(Face.ANALOG, 0, -0.5f), 0f)
        assertEquals(-0.5f, Stage.held(Face.DIGITAL, 0, -0.5f), 0f)
    }

    /**
     * The dial: the month and the dial; a swipe left and the month goes off
     * to the left and the dial comes to the middle; another and the dial
     * goes on to the left half and the alarms come in on the right — the
     * alarms' own list, lent; a third, nothing. And back by two to the
     * right, and a third to the right nothing.
     */
    @Test
    fun `beside the dial a swipe to the left goes along the stands, and to the right back`() = app { app ->
        val stage = card(app)
        val w = stage.width.toFloat()
        val month = app.exhibitCalendarForTest()!!
        val dial = app.clockForTest()
        val alarms = app.findViewById<View>(R.id.alarms_container)
        val pager = app.findViewById<ViewPager2>(R.id.pager)
        val page = pager.currentItem
        assertTrue(app.exhibitForTest())
        assertFalse("the pager would take the swipe", pager.isUserInputEnabled)
        assertSame("the alarms are not lent to the stage", stage, alarms.parent)
        assertEquals(0f, app.stageForTest(), 0f)
        assertEquals("the month on the left", 0f, x(month), 1f)
        assertEquals("the dial on the right", w / 2, x(dial), 1f)
        val column = app.findViewById<View>(R.id.alarms_list_column)
        assertTrue("the alarms on the screen", x(column) >= w - 1)
        shoot(app, "stage-dial-0")

        swipe(stage, 0.8f, 0.3f)
        assertEquals(1f, app.stageForTest(), 0f)
        assertEquals("the month not gone", -w / 2, x(month), 1f)
        assertEquals("the dial not in the middle", w / 4, x(dial), 1f)
        assertTrue("the alarms on the screen", x(column) >= w - 1)
        shoot(app, "stage-dial-1")

        swipe(stage, 0.8f, 0.3f)
        assertEquals(2f, app.stageForTest(), 0f)
        assertEquals("the dial not on the left half", 0f, x(dial), 1f)
        assertEquals("the alarms not in", 0f, x(alarms), 1f)
        assertEquals("the list not on the right half", w / 2, x(column), 1f)
        assertEquals("the list's half", stage.width - stage.width / 2, column.width)
        assertEquals("the month beside the alarms is beside the dial", View.GONE, app.alarmsMonthForTest()!!.visibility)
        assertEquals("the alarms' card covers the dial", null, alarms.background)
        assertEquals("a way to add an alarm on the stage", View.GONE, app.findViewById<View>(R.id.add_alarm_fab).visibility)
        shoot(app, "stage-dial-2")
        // And so it stays when the card is dressed again — the pages
        // painted, the month beside the alarms asked for on its side.
        app.applyPreferencesForTest()
        app.applyBedsideForTest()
        idle()
        assertEquals("painted over the dial", null, alarms.background)
        assertEquals("the month beside the alarms came back over the dial", View.GONE, app.alarmsMonthForTest()!!.visibility)
        assertEquals("the list moved", w / 2, x(column), 1f)
        // At night the alarms beside the dial go down as far as the dial
        // does, as the month beside it does — see [Lume].
        val lit = alarms.alpha
        app.clockForTest().onDialLeft!!(0.3f)
        assertEquals("the alarms not gone down with the dial", 0.3f * lit, alarms.alpha, 1e-6f)
        app.clockForTest().onDialLeft!!(1f)
        assertEquals(lit, alarms.alpha, 1e-6f)

        swipe(stage, 0.8f, 0.3f)
        assertEquals("on past the last stand", 2f, app.stageForTest(), 0f)

        swipe(stage, 0.3f, 0.8f)
        assertEquals(1f, app.stageForTest(), 0f)
        swipe(stage, 0.3f, 0.8f)
        assertEquals(0f, app.stageForTest(), 0f)
        assertEquals("the month not back", 0f, x(month), 1f)
        assertEquals("the dial not back on the right", w / 2, x(dial), 1f)
        swipe(stage, 0.3f, 0.8f)
        assertEquals("back past the first stand", 0f, app.stageForTest(), 0f)
        assertEquals("the pager moved", page, pager.currentItem)
    }

    /**
     * "El digital nada más poner en horizontal salta un glitch, se ve como
     * medio centímetro de calendario por la derecha; cuando haces swipe ya
     * se coloca." The stage was put up on the first layout on its side,
     * with the navigation bar still taking its strip of the screen; then
     * the bars went, the screen widened by the strip, and what had been
     * put a screen's width away — and the halves, half of the screen — were
     * so for the narrower screen. Laid out for the screen it has, whenever
     * it comes to have it.
     */
    @Test
    fun `as the bars go and the screen widens, the stage is laid out for the screen it has`() {
        for (face in listOf(Face.DIGITAL, Face.ANALOG)) {
            settle(face)
            app { app ->
                val screen = app.findViewById<View>(android.R.id.content)
                val w = screen.width
                val h = screen.height
                val strip = (48 * app.resources.displayMetrics.density).toInt()
                fun lay(width: Int) {
                    screen.measure(
                        View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
                    )
                    screen.layout(0, 0, width, h)
                }
                // Put up with the bar in its strip, as on the first layout.
                lay(w - strip)
                app.applyBedsideForTest()
                idle()
                lay(w - strip)
                // And the bars go, with nobody asking anything again.
                for (width in listOf(w, w - 1)) {
                    lay(width)
                    idle(100)
                    assertEquals(width, card(app).width)
                    val alarms = app.findViewById<View>(R.id.alarms_container)
                    val column = app.findViewById<View>(R.id.alarms_list_column)
                    if (face == Face.DIGITAL) {
                        val digits = app.findViewById<View>(R.id.digital_view)
                        val month = app.alarmsMonthForTest()!!
                        println("MEASURE $width wide: the digits at ${x(digits)}, the month beside the alarms at ${x(alarms)}, the halves ${month.width} and ${column.width}")
                        assertEquals("the digits", 0f, x(digits), 0.5f)
                        assertEquals("the digits' width", width, digits.width)
                        assertTrue("the month beside the alarms peeks in at the right: ${x(alarms)} of $width", x(alarms) >= width)
                        assertEquals("the month's half", 0, month.left)
                        assertEquals("the halves do not meet", month.right, column.left)
                        assertEquals("the list's half does not reach the edge", width, column.right)
                        assertTrue("halves not halves: ${month.width} and ${column.width}", Math.abs(month.width - column.width) <= 1)
                    } else {
                        val month = app.exhibitCalendarForTest()!!
                        val dial = app.clockForTest()
                        println("MEASURE $width wide: the month ${month.left}..${month.right}, the dial ${dial.left}..${dial.right}, the alarms at ${x(column)}")
                        assertEquals("the month's half", 0, month.left)
                        assertEquals("the month and the dial do not meet", month.right, dial.left)
                        assertEquals("the dial's half does not reach the edge", width, dial.right)
                        assertTrue("halves not halves: ${month.width} and ${dial.width}", Math.abs(month.width - dial.width) <= 1)
                        assertEquals("the month moved", 0f, x(month), 0.5f)
                        assertEquals("the dial moved", dial.left.toFloat(), x(dial), 0.5f)
                        assertTrue("the alarms peek in at the right: ${x(column)} of $width", x(column) >= width)
                    }
                }
            }
        }
    }

    /**
     * The spring the stage comes to rest on — see [Stage.Spring]: it starts
     * where it was let go and as fast as it was going, comes to the stand,
     * and never past it, however hard it was flung; and is still by then.
     */
    @Test
    fun `let go, the stage goes on as fast as it was going, and comes to its stand without passing it`() {
        for (stiffness in springs) for (from in listOf(-0.8, -0.5, -0.2, -0.05, 0.3, 0.7)) {
            for (going in listOf(-12.0, -4.0, -1.0, 0.0, 1.0, 4.0, 12.0)) {
                val spring = Stage.Spring(from, going, stiffness)
                assertEquals("where it starts", from, spring.offset(0.0), 1e-12)
                assertEquals("how fast it starts", going, spring.speed(0.0), 1e-9)
                // The speed is the way the distance changes, everywhere.
                for (t in listOf(0.0, 0.01, 0.05, 0.2)) {
                    val h = 1e-6
                    val slope = (spring.offset(t + h) - spring.offset(t - h).let { if (t == 0.0) spring.offset(0.0) else it }) / (if (t == 0.0) h else 2 * h)
                    assertEquals("$from at $going: its speed at $t", spring.speed(t), slope, 1e-3 * (1 + Math.abs(going)))
                }
                var t = 0.0
                while (t < spring.seconds + 0.2) {
                    assertTrue("$from at $going: past the stand at $t (${spring.offset(t)})", spring.offset(t) * from >= -1e-12)
                    t += 0.002
                }
                assertTrue("$from at $going: not there in ${spring.seconds} s", Math.abs(spring.offset(spring.seconds)) < 1e-3)
                // Eleven and a half of its own time constants, at most: from
                // a whole stand short and going the other way at twelve.
                assertTrue("$from at $going: too long, ${spring.seconds} s at $stiffness", spring.seconds * stiffness < 11.5)
            }
        }
        // Let go at its stand but going away from it, it goes out and comes
        // back — it is not stopped dead for being, that instant, there.
        val away = Stage.Spring(-3e-4, -4.0, springs[0])
        val furthest = (0..1000).maxOf { Math.abs(away.offset(it / 1000.0)) }
        assertTrue("stopped dead at its stand: ${away.seconds} s", away.seconds > 0.2 && furthest > 0.05)
    }

    /** The springs of the dial's stand and the digits' on this test's screen, and the digits' on a wide tablet's. */
    private val springs = listOf(Stage.stiffness(445.5f), Stage.stiffness(891f), Stage.stiffness(1280f))

    /**
     * "La animación, lo que es el muelle es un poco tenso, podrías
     * aflojarlo que vaya más suave" — and of the digits, "la animación de
     * cambio de card resulta algo violenta". Flung towards its stand, the
     * stage is not taken hold of as the finger leaves it: no jolt — it goes
     * on slowing as smoothly as it was going — and it never goes faster
     * than it was flung. Only a stage let go slower than its spring would
     * take it is pulled on, and no harder than the spring pulls from
     * there.
     */
    @Test
    fun `flung towards its stand, it is neither jolted nor thrown on as the finger leaves it`() {
        for (stiffness in springs) for (from in listOf(-0.9, -0.6, -0.3, -0.1, 0.2, 0.5, 0.8)) {
            for (fast in listOf(0.5, 1.0, 2.5, 5.0, 12.0)) {
                val going = -Math.signum(from) * fast
                val spring = Stage.Spring(from, going, stiffness)
                val h = 1e-6
                val jolt = (spring.speed(h) - spring.speed(0.0)) / h
                val what = "%.2f stands short going %.1f, on a spring of %.2f".format(-from, fast, stiffness)
                if (2 * fast >= stiffness * Math.abs(from)) {
                    assertEquals("$what: jolted as it was let go", 0.0, jolt, 1e-3 * fast * stiffness * (1 + 2 * fast / Math.abs(from) / stiffness))
                    var t = 0.0
                    while (t < spring.seconds) {
                        assertTrue("$what: going ${spring.speed(t)} at $t", Math.abs(spring.speed(t)) <= fast * (1 + 1e-9))
                        t += 0.001
                    }
                } else {
                    // Pulled on, the way it was going, by the spring.
                    assertTrue("$what: pulled the wrong way, $jolt", jolt * going >= 0.0)
                    assertTrue("$what: pulled at $jolt", Math.abs(jolt) <= stiffness * stiffness * Math.abs(from) + 1e-6)
                }
            }
        }
    }

    /**
     * And how stiff it is goes with how far a stand is: the same pull a
     * whole stand short, so the digits' card, a whole screen across, takes
     * √2 times as long as the dial's half screen rather than going twice
     * as fast. Looser than it was for both: the dial let go still half a
     * stand short was half way there in 0.12 s, and the digits' card went
     * twice as fast as that.
     */
    @Test
    fun `the spring is as soft as its stand is far`() {
        val dial = Stage.stiffness(445.5f)
        val digits = Stage.stiffness(891f)
        fun halfWay(stiffness: Double): Double {
            val slow = Stage.Spring(-0.5, 0.0, stiffness)
            return (0..3000).first { Math.abs(slow.offset(it / 1000.0)) <= 0.25 } / 1000.0
        }
        fun fastest(stiffness: Double, stand: Double): Double {
            val slow = Stage.Spring(-0.5, 0.0, stiffness)
            return (0..3000).maxOf { Math.abs(slow.speed(it / 1000.0)) } * stand
        }
        println("MEASURE half a stand short, let go still: the dial half way in %.0f ms and at most %.0f dp/s, the digits' card in %.0f ms and %.0f dp/s".format(
            halfWay(dial) * 1000, fastest(dial, 445.5), halfWay(digits) * 1000, fastest(digits, 891.0)
        ))
        assertEquals("the digits' card not √2 as long as the dial", Math.sqrt(2.0), halfWay(digits) / halfWay(dial), 0.02)
        assertTrue("the dial as tense as it was: half way in ${halfWay(dial)} s", halfWay(dial) in 0.15..0.25)
        assertTrue("the digits' card as fast as it was: ${fastest(digits, 891.0)} dp/s", fastest(digits, 891.0) < 1200.0)
    }

    /**
     * A flick, as it is let go: the stage goes on from there as fast as
     * the finger was going — not faster, not slower — and comes to its
     * stand without passing it. A light one let go near where it began,
     * which the curve it used to settle on threw on at nearly three times
     * the finger's speed, and a hard one let go past half way, which it
     * caught at less than half. The settling is run through by hand: a
     * frame in these tests is not a frame on a phone.
     */
    @Test
    fun `a flick goes on from the finger as fast as it was going`() = app { app ->
        val stage = card(app)
        val w = stage.width
        val stand = w / 2f
        for ((case, gesture) in listOf("light, near where it began" to Triple(0.6f, 0.55f, 40L), "hard, past half way" to Triple(0.7f, 0.4f, 40L))) {
            val (from, to, ms) = gesture
            val begun = app.stageForTest()
            swipe(stage, from, to, ms = ms, lift = false)
            val at = app.stageForTest()
            val now = android.os.SystemClock.uptimeMillis()
            val e = MotionEvent.obtain(now, now, MotionEvent.ACTION_UP, w * to, stage.height * 0.5f, 0)
            stage.dispatchTouchEvent(e)
            e.recycle()
            val finger = (from - to) * w / (ms / 1000f) / stand
            val settling = app.settlingForTest()!!
            settling.currentPlayTime = 0L
            val s0 = app.stageForTest()
            settling.currentPlayTime = 2L
            val s2 = app.stageForTest()
            val going = (s2 - s0) / 0.002f
            val stand1 = begun + 1f
            var past = 0f
            var t = 0L
            while (t <= settling.duration) {
                settling.currentPlayTime = t
                past = maxOf(past, app.stageForTest() - stand1)
                t += 4L
            }
            println("MEASURE %s: let go at %.3f, the finger going %.2f stands a second; the stage went on at %.2f, and past its stand by %.5f".format(case, at, finger, going, past))
            assertEquals("$case: where it went on from", at, s0, 1e-4f)
            assertTrue("$case: it went on at $going, the finger was going $finger", going in finger * 0.75f..finger * 1.25f)
            assertTrue("$case: past its stand by $past", past <= 1e-4f)
            idle()
            assertEquals(stand1, app.stageForTest(), 0f)
        }
    }

    /**
     * Flung on past the dial's last stand, or back past its first, where
     * nothing is drawn — the things on it go no further than their ends —
     * the stage does not go out there unseen and back: it was still as it
     * was let go, however fast the finger was going. It used to go out a
     * third of a stand and back, and a finger put down in that time found
     * the stage stuck until it had come back the same third.
     */
    @Test
    fun `flung past an end of the dial, the stage does not go out where nothing is drawn`() {
        for ((stand, way) in listOf(Stage.DIAL_AND_ALARMS to 1, Stage.MONTH_AND_DIAL to -1)) {
            settle(Face.ANALOG)
            prefs.edit().putInt(Prefs.EXHIBIT_STAND, stand).commit()
            app { app ->
                val stage = card(app)
                assertEquals(stand.toFloat(), app.stageForTest(), 0f)
                val (from, to) = if (way > 0) 0.7f to 0.4f else 0.3f to 0.6f
                swipe(stage, from, to, ms = 40, lift = false)
                val now = android.os.SystemClock.uptimeMillis()
                val e = MotionEvent.obtain(now, now, MotionEvent.ACTION_UP, stage.width * to, stage.height * 0.5f, 0)
                stage.dispatchTouchEvent(e)
                e.recycle()
                var out = 0f
                app.settlingForTest()?.let { settling ->
                    var t = 0L
                    while (t <= settling.duration) {
                        settling.currentPlayTime = t
                        out = maxOf(out, (app.stageForTest() - stand) * way)
                        t += 4L
                    }
                }
                println("MEASURE flung past stand $stand: out past it by %.4f stands".format(out))
                assertTrue("flung past stand $stand, it went out $out stands where nothing is drawn", out <= 1e-4f)
                idle()
                assertEquals(stand.toFloat(), app.stageForTest(), 0f)
            }
        }
    }

    /**
     * And the digits' card, flicked: it goes on no faster than the finger
     * left it going — "la animación de cambio de card resulta algo
     * violenta": it used to be thrown on at a third as fast again.
     */
    @Test
    fun `a flick on the digits takes the card on no faster than it was flicked`() {
        settle(Face.DIGITAL)
        app { app ->
            val stage = card(app)
            assertEquals(0f, app.stageForTest(), 0f)
            swipe(stage, 0.6f, 0.45f, ms = 40, lift = false)
            val at = app.stageForTest()
            val now = android.os.SystemClock.uptimeMillis()
            val e = MotionEvent.obtain(now, now, MotionEvent.ACTION_UP, stage.width * 0.45f, stage.height * 0.5f, 0)
            stage.dispatchTouchEvent(e)
            e.recycle()
            val settling = app.settlingForTest()!!
            settling.currentPlayTime = 0L
            val s0 = app.stageForTest()
            settling.currentPlayTime = 1L
            val going = (app.stageForTest() - s0) / 0.001f
            var fastest = 0f
            var last = s0
            var t = 1L
            while (t <= settling.duration) {
                settling.currentPlayTime = t
                fastest = maxOf(fastest, (app.stageForTest() - last) / 0.001f)
                last = app.stageForTest()
                t += 1L
            }
            println("MEASURE the digits flicked from %.3f: let go going %.2f stands a second, at the most %.2f".format(at, going, fastest))
            assertEquals("where it went on from", at, s0, 1e-4f)
            assertTrue("not flicked on at all: $going", going > 1f)
            assertTrue("thrown on at $fastest, let go at $going", fastest <= going * 1.01f)
            idle()
            assertEquals(1f, app.stageForTest(), 0f)
        }
    }

    /**
     * Let go still, the dial and the digits' card come to their stands on
     * the springs their stands are as wide as — see [Stage.stiffness]: on
     * this screen, 891 dp across, the dial's half a screen and the digits'
     * whole one. Measured on the activity, from the finger, so that the
     * stand it is given is the one it has and in the units it is asked in.
     */
    @Test
    fun `let go still, the stage comes to its stand as softly as its stand is far`() {
        for ((face, drag) in listOf(Face.ANALOG to 0.3f, Face.DIGITAL to 0.6f)) {
            settle(face)
            prefs.edit().putInt(Prefs.EXHIBIT_STAND, Stage.DIAL).commit()
            app { app ->
                val stage = card(app)
                val begun = app.stageForTest()
                // Taken across and held there a moment, so that it is let go still.
                swipe(stage, 0.7f, 0.7f - drag, ms = 300, lift = false)
                val down = android.os.SystemClock.uptimeMillis()
                for (i in 1..12) {
                    ShadowSystemClock.advanceBy(Duration.ofMillis(25))
                    val e = MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE, stage.width * (0.7f - drag), stage.height * 0.5f, 0)
                    stage.dispatchTouchEvent(e)
                    e.recycle()
                }
                val at = app.stageForTest()
                val now = android.os.SystemClock.uptimeMillis()
                val e = MotionEvent.obtain(now, now, MotionEvent.ACTION_UP, stage.width * (0.7f - drag), stage.height * 0.5f, 0)
                stage.dispatchTouchEvent(e)
                e.recycle()
                // On to the next stand: let go still, past half way.
                val to = begun + 1f
                assertEquals("not past half way: $at", to, Math.round(at).toFloat(), 0f)
                val settling = app.settlingForTest()!!
                settling.currentPlayTime = 1L
                assertEquals("$face: not let go still", at, app.stageForTest(), 1e-4f)
                val short = to - at
                var half = -1L
                var t = 0L
                while (t <= settling.duration && half < 0) {
                    settling.currentPlayTime = t
                    if (to - app.stageForTest() <= short / 2f) half = t
                    t += 1L
                }
                val stiffness = Stage.stiffness(if (face == Face.ANALOG) 445.5f else 891f)
                // Half way from still: (1 + ωt) e^(−ωt) = ½, at ωt = 1.6783.
                val expected = 1678.3 / stiffness
                println("MEASURE $face let go still %.3f stands short: half way in %d ms, its spring says %.0f".format(short, half, expected))
                assertEquals("$face: half way in $half ms", expected, half.toDouble(), 3.0)
                idle()
                assertEquals(to, app.stageForTest(), 0f)
            }
        }
    }

    /**
     * Taken up, the stage moves from where it was with the finger, not by
     * the slop the finger had to go before it was the stage's.
     */
    @Test
    fun `taken up, the stage does not jump the slop`() = app { app ->
        val stage = card(app)
        val slop = android.view.ViewConfiguration.get(context).scaledPagingTouchSlop
        val down = android.os.SystemClock.uptimeMillis()
        val x0 = stage.width * 0.7f
        val y = stage.height * 0.5f
        fun send(action: Int, x: Float) {
            val e = MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, x, y, 0)
            stage.dispatchTouchEvent(e)
            e.recycle()
        }
        send(MotionEvent.ACTION_DOWN, x0)
        ShadowSystemClock.advanceBy(Duration.ofMillis(16))
        send(MotionEvent.ACTION_MOVE, x0 - slop - 6f)
        assertTrue("not taken up", stage.draggingForTest())
        ShadowSystemClock.advanceBy(Duration.ofMillis(16))
        send(MotionEvent.ACTION_MOVE, x0 - slop - 10f)
        val stand = stage.width / 2f
        println("MEASURE taken up %d px past the slop of %d: at %.4f stands".format(10, slop, app.stageForTest()))
        assertEquals("it jumped the slop", 10f / stand, app.stageForTest(), 1f / stand)
        send(MotionEvent.ACTION_CANCEL, x0 - slop - 10f)
        idle()
    }

    /** A short slow drag goes back where it was; a short quick one goes on. */
    @Test
    fun `a short drag goes back, a flick goes on`() = app { app ->
        val stage = card(app)
        swipe(stage, 0.6f, 0.5f, ms = 1600)
        assertEquals("a slow fifth of a stand went on", 0f, app.stageForTest(), 0f)
        swipe(stage, 0.6f, 0.5f, ms = 80)
        assertEquals("a flick did not go on", 1f, app.stageForTest(), 0f)
    }

    /** And it stays where it was left: stood up and laid down again, or another day. */
    @Test
    fun `the dial's stand is kept`() {
        app { app ->
            val stage = card(app)
            swipe(stage, 0.8f, 0.3f)
            swipe(stage, 0.8f, 0.3f)
            assertEquals(2, prefs.getInt(Prefs.EXHIBIT_STAND, -1))
            val screen = app.findViewById<View>(android.R.id.content)
            val w = screen.width
            val h = screen.height
            // Stood up: the alarms back on their own card, the list across it, and the dial the whole screen.
            turned(app, h, w)
            assertFalse(app.exhibitForTest())
            val alarms = app.findViewById<View>(R.id.alarms_container)
            assertTrue("the alarms not given back", alarms.parent !== stage)
            assertEquals(0f, alarms.translationX, 0f)
            assertEquals("the list stood up", h, app.findViewById<View>(R.id.alarms_list_column).width)
            assertEquals(h, app.clockForTest().width)
            assertEquals(0f, app.clockForTest().translationX, 0f)
            assertTrue("the cards cannot be swiped to upright", app.findViewById<ViewPager2>(R.id.pager).isUserInputEnabled)
            // And laid out again narrower, a bar at its side: the stage is
            // down, and nothing on the card is moved where a stage would.
            screen.measure(
                View.MeasureSpec.makeMeasureSpec(h - 100, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY)
            )
            screen.layout(0, 0, h - 100, w)
            assertEquals("the dial moved by a stage that is down", 0f, app.clockForTest().translationX, 0f)
            turned(app, h, w)
            // Laid down again: the alarms beside the dial, as it was left.
            turned(app, w, h)
            assertEquals(2f, app.stageForTest(), 0f)
            assertSame(stage, alarms.parent)
        }
        app { app ->
            assertEquals("another day, not where it was left", 2f, app.stageForTest(), 0f)
            assertEquals(0f, IntArray(2).also { app.clockForTest().getLocationOnScreen(it) }[0].toFloat(), 1f)
        }
    }

    /**
     * Up and down on the dial is not the stage's either, a little aslant
     * as a thumb goes, though it begins on something that does not scroll.
     */
    @Test
    fun `a swipe up the dial is not the stage's`() = app { app ->
        val stage = card(app)
        val slop = android.view.ViewConfiguration.get(context).scaledPagingTouchSlop
        val down = android.os.SystemClock.uptimeMillis()
        val dial = app.clockForTest()
        touch(app, dial, MotionEvent.ACTION_DOWN, 0.5f, 0.8f, down)
        for (i in 1..8) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(20))
            val at = IntArray(2).also { dial.getLocationInWindow(it) }
            val e = MotionEvent.obtain(
                down, android.os.SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE,
                at[0] + dial.width * 0.5f - 2f * slop * i / 8f, at[1] + dial.height * (0.8f - 0.06f * i), 0
            )
            app.window.decorView.dispatchTouchEvent(e)
            e.recycle()
        }
        assertFalse("the stage took a swipe up the dial", stage.draggingForTest())
        touch(app, dial, MotionEvent.ACTION_CANCEL, 0.5f, 0.32f, down)
        idle()
        assertEquals(0f, app.stageForTest(), 0f)
    }

    /**
     * Back from the alarms' own card, where on its side the month stands
     * beside them, the dial's stage lends the list without that month:
     * beside the dial, the dial is what is beside them.
     */
    @Test
    fun `back from the alarms' card the month beside them stays there`() = app { app ->
        app.goToForTest(Card.ALARM)
        idle(2000)
        app.applyBedsideForTest()
        idle()
        relaid(app)
        assertEquals("no month beside the alarms on their card", View.VISIBLE, app.alarmsMonthForTest()!!.visibility)
        // Back as the swipe or the button brings it: the page arrives, and
        // the card is put up once.
        app.goToForTest(Card.CLOCK)
        idle(2000)
        relaid(app)
        assertTrue(app.exhibitForTest())
        val stage = card(app)
        val w = stage.width.toFloat()
        val column = app.findViewById<View>(R.id.alarms_list_column)
        assertTrue("the list over the dial: at ${x(column)}", x(column) >= w - 1)
        assertEquals("the list's half", stage.width - stage.width / 2, column.width)
        assertEquals("the month beside the alarms came over the month beside the dial", View.GONE, app.alarmsMonthForTest()!!.visibility)
        swipe(stage, 0.8f, 0.3f)
        swipe(stage, 0.8f, 0.3f)
        assertEquals(2f, app.stageForTest(), 0f)
        assertEquals("the month beside the alarms came over the dial", View.GONE, app.alarmsMonthForTest()!!.visibility)
        assertEquals(0f, x(app.clockForTest()), 1f)
    }

    /** The alarms on the stage are the alarms' card: what is on it is on the list, and up and down is the list's. */
    @Test
    fun `on the stage the alarms are the alarms`() {
        AlarmStore.all(context).apply {
            clear()
            for (i in 0 until 12) add(Alarm(i + 1, 6 + i, 0, true, Prefs.ALARM_SOUND_BELLS))
        }
        AlarmStore.save(context)
        app { app ->
            val stage = card(app)
            swipe(stage, 0.8f, 0.3f)
            swipe(stage, 0.8f, 0.3f)
            val list = app.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.alarms_recycler)
            relaid(app)
            assertEquals(12, list.adapter!!.itemCount)
            assertTrue("no alarm drawn on the stage", list.childCount > 0)
            // Up the list, a little aslant as a thumb goes: the stage leaves
            // it alone.
            val slop = android.view.ViewConfiguration.get(context).scaledPagingTouchSlop
            val e = { action: Int, i: Int ->
                MotionEvent.obtain(
                    0, android.os.SystemClock.uptimeMillis(), action,
                    stage.width * 0.75f - 2f * slop * i / 8f, stage.height * (0.8f - 0.06f * i), 0
                )
            }
            stage.dispatchTouchEvent(e(MotionEvent.ACTION_DOWN, 0))
            for (i in 1..8) {
                ShadowSystemClock.advanceBy(Duration.ofMillis(20))
                stage.dispatchTouchEvent(e(MotionEvent.ACTION_MOVE, i))
            }
            assertFalse("the stage took a swipe up the list", stage.draggingForTest())
            stage.dispatchTouchEvent(e(MotionEvent.ACTION_UP, 8))
            idle()
            assertEquals(2f, app.stageForTest(), 0f)
        }
    }

    /**
     * "En este modo exposición quita el cabecero de Alarms, y el botón show
     * alarms on dial, esta pantalla es solo para activar o desactivar
     * alarmas, no para configurar … quita también el botón de crear alarma
     * de ambas." On the stage the alarms are a list of switches: no title
     * over them, no switch for the dial and no line under it, no button to
     * add one; a card touched opens nothing and brings nothing back — the
     * stage is to be looked at; a card held is not picked up to
     * be carried; and the month beside them, on the digits, is to be
     * looked at. On their own card all of it is theirs again — and a card
     * held there is carried, which says the hold is a real one.
     */
    @Test
    fun `on the stage the alarms are only turned on and off`() {
        for (face in listOf(Face.ANALOG, Face.DIGITAL)) {
            settle(face)
            // Whatever the face before opened is that face's.
            org.robolectric.shadows.ShadowDialog.reset()
            prefs.edit().putBoolean(Prefs.ALARM_EXAMPLES, true).commit()
            AlarmStore.all(context).apply {
                clear()
                for (i in 0 until 4) add(Alarm(i + 1, 6 + i, 0, false, Prefs.ALARM_SOUND_BELLS))
            }
            AlarmStore.save(context)
            app { app ->
                val stage = card(app)
                // Stood up and laid down again with the app open, which is
                // how a stage is usually put up: nothing else comes round
                // to draw the cards again.
                val screen = app.findViewById<View>(android.R.id.content)
                val w = screen.width
                val h = screen.height
                turned(app, h, w)
                turned(app, w, h)
                swipe(stage, 0.8f, 0.3f)
                if (face == Face.ANALOG) swipe(stage, 0.8f, 0.3f)
                relaid(app)
                val alarms = app.findViewById<View>(R.id.alarms_container)
                assertSame("the alarms not on the stage", stage, alarms.parent)
                val furniture = listOf(R.id.alarms_header, R.id.alarms_rule, R.id.add_alarm_fab)
                for (id in furniture) {
                    assertEquals("$face: ${app.resources.getResourceEntryName(id)} on the stage", View.GONE, app.findViewById<View>(id).visibility)
                }
                val empty = app.findViewById<android.widget.TextView>(R.id.alarms_empty)
                assertEquals("$face: none, on the stage", app.getString(R.string.alarms_empty_stage), empty.text.toString())
                shoot(app, "stage-alarms-${face.key}")
                val settings = app.findViewById<View>(R.id.settings_button)
                val list = app.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.alarms_recycler)
                assertTrue("no alarm drawn on the stage", list.childCount > 0)
                val density = app.resources.displayMetrics.density
                assertTrue("$face: room kept at the foot of the list for a button not there", list.paddingBottom < 48 * density)
                // And no card asks for a label it cannot be given there.
                fun asking(on: androidx.recyclerview.widget.RecyclerView) = (0 until on.childCount).count {
                    on.getChildAt(it).findViewById<View>(R.id.alarm_name).visibility == View.VISIBLE
                }
                assertEquals("$face: cards on the stage asking for a label", 0, asking(list))
                // A card touched: nothing opened, and the buttons still away.
                list.getChildAt(0).performClick()
                idle()
                assertNull("$face: a card on the stage opened its sheet", org.robolectric.shadows.ShadowDialog.getLatestDialog())
                assertEquals("$face: a card touched brought the buttons back", View.GONE, settings.visibility)
                // A card held and carried down: left where it was.
                val order = AlarmStore.all(context).map { it.id }
                carry(app, list)
                assertEquals("$face: a card carried on the stage", order, AlarmStore.all(context).map { it.id })
                val year = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
                if (face == Face.DIGITAL) {
                    // A day touched on the month beside them: one to come,
                    // which on their card opens a reminder, and one gone,
                    // which is nothing to open anywhere.
                    val month = app.alarmsMonthForTest()!!
                    for ((what, y) in listOf("a day to come" to year + 1, "a day gone" to year - 1)) {
                        month.showMonth(y, 6)
                        relaid(app)
                        tap(app, month, 0.5f, 0.6f)
                        assertNull("$what beside the alarms on the stage opened something", org.robolectric.shadows.ShadowDialog.getLatestDialog())
                        assertEquals("$what beside the alarms on the stage clicked", -1, shadowOf(month).lastHapticFeedbackPerformed())
                        assertEquals("$what touched beside the alarms brought the buttons back", View.GONE, settings.visibility)
                    }
                }
                // And on their own card, theirs again.
                app.goToForTest(Card.ALARM)
                idle(2000)
                app.applyBedsideForTest()
                idle()
                relaid(app)
                assertTrue("the alarms still lent", alarms.parent !== stage)
                for (id in furniture) {
                    assertEquals("$face: ${app.resources.getResourceEntryName(id)} on the alarms' card", View.VISIBLE, app.findViewById<View>(id).visibility)
                }
                assertEquals(app.getString(R.string.alarms_empty), empty.text.toString())
                val home = app.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.alarms_recycler)
                assertEquals("$face: no room at the foot of the list for its button", Math.round(96 * density), home.paddingBottom)
                assertEquals("$face: cards on their own card not asking for a label", home.childCount, asking(home))
                carry(app, home)
                assertTrue("$face: a card held on the alarms' card was not carried", order != AlarmStore.all(context).map { it.id })
                // And a day to come beside them opens, as it always has.
                val month = app.alarmsMonthForTest()!!
                month.showMonth(year + 1, 6)
                relaid(app)
                tap(app, month, 0.5f, 0.6f)
                assertTrue("$face: a day to come beside the alarms on their card opened nothing", org.robolectric.shadows.ShadowDialog.getLatestDialog() != null)
            }
        }
    }

    /** A tap at ([x], [y]) of [view], sent through the window. */
    private fun tap(app: MainActivity, view: View, x: Float, y: Float) {
        val down = android.os.SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            touch(app, view, action, x, y, down)
            ShadowSystemClock.advanceBy(Duration.ofMillis(60))
        }
        idle()
    }

    /**
     * A finger held on the first card of [list] until it is a long press,
     * carried down a card and a half — past the middle of the next, and
     * short of the foot of the list, where the list would scroll under a
     * card held there for as long as it was held — and lifted.
     */
    private fun carry(app: MainActivity, list: androidx.recyclerview.widget.RecyclerView) {
        val view = list.getChildAt(0)
        val by = 1.5f * view.height
        assertTrue("a card carried that far reaches the foot of the list", view.bottom + by < list.height - list.paddingBottom)
        val at = IntArray(2).also { view.getLocationInWindow(it) }
        val x = at[0] + view.width * 0.3f
        val y = at[1] + view.height * 0.5f
        val down = android.os.SystemClock.uptimeMillis()
        fun send(action: Int, dy: Float) {
            val e = MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, x, y + dy, 0)
            app.window.decorView.dispatchTouchEvent(e)
            e.recycle()
        }
        send(MotionEvent.ACTION_DOWN, 0f)
        idle(android.view.ViewConfiguration.getLongPressTimeout() + 100L)
        for (i in 1..12) {
            send(MotionEvent.ACTION_MOVE, by * i / 12f)
            idle(32)
        }
        send(MotionEvent.ACTION_UP, by)
        idle()
    }

    /** A tap beside the dial alone is nothing, as one on the dial is: the buttons stay away. */
    @Test
    fun `a tap beside the dial in the middle is nothing`() = app { app ->
        val stage = card(app)
        swipe(stage, 0.8f, 0.3f)
        assertEquals(1f, app.stageForTest(), 0f)
        assertEquals(View.GONE, app.findViewById<View>(R.id.settings_button).visibility)
        val down = android.os.SystemClock.uptimeMillis()
        // Beside the dial, where nothing is: the left eighth.
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            touch(app, stage, action, 0.06f, 0.5f, down)
            ShadowSystemClock.advanceBy(Duration.ofMillis(60))
        }
        idle()
        assertEquals("a tap beside the dial brought the buttons back", View.GONE, app.findViewById<View>(R.id.settings_button).visibility)
        assertEquals("or the row of them", View.GONE, app.findViewById<View>(R.id.home_button_row).visibility)
        // And one on the dial itself, between its middle and its rim.
        val dial = app.clockForTest()
        val at = IntArray(2).also { dial.getLocationInWindow(it) }
        val root = IntArray(2).also { stage.getLocationInWindow(it) }
        val x = (at[0] - root[0] + dial.width * 0.5f) / stage.width
        val y = (at[1] - root[1] + dial.height * 0.3f) / stage.height
        val again = android.os.SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            touch(app, stage, action, x, y, again)
            ShadowSystemClock.advanceBy(Duration.ofMillis(60))
        }
        idle()
        assertEquals("a tap on the dial brought the buttons back", View.GONE, app.findViewById<View>(R.id.settings_button).visibility)
    }

    /**
     * The digits: the whole screen, and a swipe either way brings the month
     * beside the alarms across it — from the side the finger came from —
     * and a swipe either way from there brings the digits back.
     */
    @Test
    fun `on the digits a swipe either way brings the month beside the alarms, and either way back`() {
        settle(Face.DIGITAL)
        // The dial's stand, left beside its alarms, is the dial's: the
        // digits begin at the digits.
        prefs.edit().putInt(Prefs.EXHIBIT_STAND, Stage.DIAL_AND_ALARMS).commit()
        app { app ->
            val stage = card(app)
            val w = stage.width.toFloat()
            val digits = app.findViewById<View>(R.id.digital_view)
            val alarms = app.findViewById<View>(R.id.alarms_container)
            val pager = app.findViewById<ViewPager2>(R.id.pager)
            val page = pager.currentItem
            assertTrue(app.exhibitForTest())
            assertFalse(pager.isUserInputEnabled)
            assertSame(stage, alarms.parent)
            assertEquals("the digits did not begin at the digits", 0f, app.stageForTest(), 0f)
            assertEquals(0f, x(digits), 1f)
            assertEquals(w, x(alarms), 1f)
            // To the right: the card in from the left, as the finger goes.
            swipe(stage, 0.3f, 0.6f, lift = false)
            assertTrue("the card is not coming in from the left: ${x(alarms)}", x(alarms) < 0f && x(alarms) > -w)
            assertTrue("the digits are not going right: ${x(digits)}", x(digits) > 0f)
            val up = MotionEvent.obtain(0, android.os.SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, w * 0.6f, stage.height * 0.5f, 0)
            stage.dispatchTouchEvent(up)
            idle()
            assertEquals(1f, app.stageForTest(), 0f)
            assertEquals("the card not on the screen", 0f, x(alarms), 1f)
            val month = app.alarmsMonthForTest()!!
            assertEquals(View.VISIBLE, month.visibility)
            assertEquals("the month not on the left half", 0f, x(month), 1f)
            assertEquals("the list not on the right half", w / 2, x(app.findViewById(R.id.alarms_list_column)), 1f)
            shoot(app, "stage-digits-1")
            // To the right again: the digits back, from the left.
            swipe(stage, 0.3f, 0.8f)
            assertEquals(0f, app.stageForTest(), 0f)
            assertEquals(0f, x(digits), 1f)
            // To the left: the card in from the right; to the left again: the digits.
            swipe(stage, 0.8f, 0.3f)
            assertEquals(1f, app.stageForTest(), 0f)
            assertEquals(0f, x(alarms), 1f)
            swipe(stage, 0.8f, 0.3f)
            assertEquals(0f, app.stageForTest(), 0f)
            assertEquals(0f, x(digits), 1f)
            assertEquals("the pager moved", page, pager.currentItem)
        }
    }

    /**
     * A time set from the month beside the alarms is set on the digits:
     * they come on while it is wound, the swipe is not the stage's in the
     * meantime, and after it the stage is back where it was — not the
     * alarms' own card, which the pager went to and took the stage down.
     */
    @Test
    fun `a time set from beside the alarms is set on the digits, and the stage comes back`() {
        settle(Face.DIGITAL)
        app { app ->
            val stage = card(app)
            val pager = app.findViewById<ViewPager2>(R.id.pager)
            val page = pager.currentItem
            swipe(stage, 0.8f, 0.3f)
            assertEquals(1f, app.stageForTest(), 0f)
            app.windNewAlarmForTest(7, 30)
            idle()
            assertTrue(app.settingForTest())
            assertEquals("the digits not brought on to be set", 0f, app.stageForTest(), 0f)
            assertEquals(0f, x(app.findViewById(R.id.digital_view)), 1f)
            assertEquals("the stage swipes while a time is set", null, stage.listener)
            app.confirmAlarmSetForTest()
            idle()
            assertFalse(app.settingForTest())
            assertTrue("the stage was taken down", app.exhibitForTest())
            assertEquals("the pager went to the alarms' card", page, pager.currentItem)
            assertEquals("not back beside the alarms", 1f, app.stageForTest(), 0f)
            assertEquals(0f, x(app.findViewById(R.id.alarms_container)), 1f)
            assertTrue("the stage does not swipe again", stage.listener != null)
            assertTrue("the alarm's sheet did not come back", app.openSheetForTest() != null)
        }
    }

    /** And beside the dial, where the dial is on the screen with the alarms, the stage does not move at all. */
    @Test
    fun `a time set beside the dial leaves the stage where it was`() = app { app ->
        val stage = card(app)
        val pager = app.findViewById<ViewPager2>(R.id.pager)
        val page = pager.currentItem
        swipe(stage, 0.8f, 0.3f)
        swipe(stage, 0.8f, 0.3f)
        assertEquals(2f, app.stageForTest(), 0f)
        app.windNewAlarmForTest(7, 30)
        idle()
        assertEquals(2f, app.stageForTest(), 0f)
        app.confirmAlarmSetForTest()
        idle()
        assertTrue(app.exhibitForTest())
        assertEquals(page, pager.currentItem)
        assertEquals(2f, app.stageForTest(), 0f)
    }
}
