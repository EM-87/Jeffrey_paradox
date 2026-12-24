package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The last night of a year on the dial: the hours that are grapes, the
 * ball down the hands and what is said of it — see [NewYear].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "es-w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NewYearDialTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val side = 560
    private val zone = TimeZone.getDefault()
    private val midnight = GregorianCalendar(zone).run { clear(); set(2027, Calendar.JANUARY, 1); timeInMillis }

    @Before
    fun wipe() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
    }

    @After
    fun time() {
        TimeKeeper.standingAtForTest = null
    }

    private fun at(h: Int, m: Int, s: Int = 0, ms: Int = 0): Long =
        ((h * 60L + m) * 60 + s) * 1000 + ms - if (h >= 12) 86_400_000L else 0L

    private fun dial(since: Long, keeps: Boolean = true, dress: ClockView.() -> Unit = {}): ClockView {
        TimeKeeper.standingAtForTest = midnight + since
        return ClockView(context).apply {
            theme = ClockThemes.MIDNIGHT
            shakeDropEnabled = false
            showDigitalReadout = false
            newYear = keeps
            dress()
            measure(
                View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, side, side)
        }
    }

    private fun shot(view: View): Bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).also {
        it.eraseColor(0xFF101014.toInt())
        view.draw(Canvas(it))
    }

    @Test
    fun `a sheet of it to look at`() {
        val shots = listOf(
            dial(at(23, 52, 30)) { showDate = true; showMoonPhase = true },
            dial(at(23, 59, 38)) { showDate = true; showMoonPhase = true },
            dial(at(23, 59, 50)) { showMoonPhase = true },
            dial(PuertaDelSol.strokeMs(5) + 90) { showMoonPhase = true },
            dial(at(0, 0, 41)) { showDate = true; showMoonPhase = true },
            dial(at(23, 59, 50)) { theme = ClockThemes.dim(ClockThemes.MIDNIGHT) },
            dial(at(23, 59, 50)) { theme = ClockThemes.DAYLIGHT; showDate = true },
            dial(at(0, 3, 0)) { theme = ClockThemes.IVORY; showDate = true; numeralStyle = ClockView.NumeralStyle.ROMAN },
            dial(at(23, 56, 30)) { hoursOnDial = 24; theme = ClockThemes.SUNSET },
            dial(at(23, 59, 40)) { dialShape = ClockView.DialShape.SQUARE; theme = ClockThemes.NEON },
            dial(at(0, 0, 20)) { mirrored = true; theme = ClockThemes.TERMINAL },
            dial(at(23, 55, 20)) { theme = ClockThemes.dim(ClockThemes.DAYLIGHT); showMoonPhase = true }
        )
        val across = 4
        val sheet = Bitmap.createBitmap(side * across, side * (shots.size / across), Bitmap.Config.ARGB_8888)
        val on = Canvas(sheet)
        for ((i, view) in shots.withIndex()) {
            TimeKeeper.standingAtForTest = midnight + when (i) {
                0 -> at(23, 52, 30); 1 -> at(23, 59, 38); 2 -> at(23, 59, 50); 3 -> PuertaDelSol.strokeMs(5) + 90
                4 -> at(0, 0, 41); 5 -> at(23, 59, 50); 6 -> at(23, 59, 50); 7 -> at(0, 3, 0)
                8 -> at(23, 56, 30); 9 -> at(23, 59, 40); 10 -> at(0, 0, 20); else -> at(23, 55, 20)
            }
            on.drawBitmap(shot(view), (i % across * side).toFloat(), (i / across * side).toFloat(), null)
        }
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "nochevieja-esferas.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // And as big as it is on a phone.
        val near = Bitmap.createBitmap(900, 560, Bitmap.Config.ARGB_8888)
        val close = Canvas(near)
        val art = NewYearArt()
        close.drawColor(ClockThemes.MIDNIGHT.face)
        close.drawRect(450f, 0f, 900f, 560f, android.graphics.Paint().apply { color = Color.WHITE })
        for (x in listOf(110f, 560f)) {
            art.grape(close, x, 110f, 46f, 0f, 1f, false)
            art.grape(close, x + 220f, 110f, 46f, 150f, 1f, false)
            art.grape(close, x + 50f, 340f, 120f, 40f, 1f, false)
            art.ball(close, x + 260f, 300f, 60f, 1f, false)
            art.grape(close, x + 260f, 460f, 46f, 0f, 0.35f, false)
        }
        File(dir, "nochevieja-uvas.png").outputStream().use { near.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // --------------------------------------------- what there is, and when

    private val bare: ClockView.() -> Unit = {
        showSecondHand = false
        showMinuteHand = false
    }

    /** Where the dial's hour [k] is, of twelve, on the picture. */
    private fun place(k: Number, view: ClockView, out: Double = 0.76): Pair<Int, Int> {
        val a = Math.toRadians(k.toDouble() * 30.0) * if (view.mirrored) -1 else 1
        val r = view.dialRadiusForTest() * out
        return (side / 2 + r * sin(a)).toInt() to (side / 2 - r * cos(a)).toInt()
    }

    /** The mean colour of what is about ([x], [y]). */
    private fun mean(map: Bitmap, x: Int, y: Int, reach: Int = 9): IntArray {
        val sum = IntArray(3)
        var n = 0
        for (j in -reach..reach) for (i in -reach..reach) {
            val c = map.getPixel(x + i, y + j)
            sum[0] += Color.red(c); sum[1] += Color.green(c); sum[2] += Color.blue(c)
            n++
        }
        return IntArray(3) { sum[it] / n }
    }

    private fun isGrape(c: IntArray) = c[1] > 130 && c[1] > c[0] && c[1] > c[2] + 50

    private fun grapes(since: Long, out: Double = 0.76, dress: ClockView.() -> Unit = {}): List<Int> {
        val view = dial(since) { bare(); dress() }
        val map = shot(view)
        return (1..12).filter { k -> place(k, view, out).let { (x, y) -> isGrape(mean(map, x, y)) } }
    }

    private fun pixels(view: View): IntArray =
        IntArray(side * side).also { shot(view).getPixels(it, 0, side, 0, 0, side, side) }

    @Test
    fun `the hours are grapes one by one, and are eaten one by one`() {
        assertEquals(emptyList<Int>(), grapes(at(23, 47, 30)))
        assertEquals((1..5).toList(), grapes(at(23, 52, 30)))
        assertEquals((1..12).toList(), grapes(at(23, 59, 30)))
        assertEquals("one is eaten at the quarters", (1..12).toList(), grapes(-300L))
        assertEquals((5..12).toList(), grapes(PuertaDelSol.strokeMs(4) + 400L))
        assertEquals(listOf(12), grapes(PuertaDelSol.strokeMs(12) - 100L))
        assertEquals(emptyList<Int>(), grapes(PuertaDelSol.strokeMs(12) + 400L))
        // The dial that runs the other way has them the other way; and the
        // one of twenty-four hours has twelve, and not twenty-four.
        assertEquals((1..5).toList(), grapes(at(23, 52, 30)) { mirrored = true })
        assertEquals((1..12).toList(), grapes(at(23, 59, 30), 0.68) { hoursOnDial = 24 })
        assertEquals((5..12).toList(), grapes(PuertaDelSol.strokeMs(4) + 400L, 0.68) { hoursOnDial = 24 })
    }

    @Test
    fun `a grape is instead of its numeral, and of no other`() {
        fun same(a: IntArray, b: IntArray, view: ClockView, k: Number, out: Double, reach: Int = 28): Boolean {
            val (x, y) = place(k, view, out)
            for (j in -reach..reach) for (i in -reach..reach) {
                val at = (y + j) * side + x + i
                if (a[at] != b[at]) return false
            }
            return true
        }
        for ((hours, out) in listOf(12 to 0.76, 24 to 0.68)) {
            // Five of them are grapes: with the numerals and with none, the same five.
            val dress: ClockView.() -> Unit = { bare(); hoursOnDial = hours }
            val view = dial(at(23, 52, 30), dress = dress)
            val with = pixels(view)
            val none = pixels(dial(at(23, 52, 30)) { dress(); numeralStyle = ClockView.NumeralStyle.NONE })
            val plain = pixels(dial(at(23, 52, 30), keeps = false, dress = dress))
            for (k in 1..5) assertTrue("the numeral shows through the grape $k of $hours", same(with, none, view, k, out))
            for (k in 6..11) assertTrue("the hour $k of $hours has changed", same(with, plain, view, k, out))
        }
        // On a dial of sixteen hours the numerals are not all where the grapes are: one that is between two of them stays.
        val sixteen: ClockView.() -> Unit = { bare(); hoursOnDial = 16 }
        val odd = dial(at(23, 52, 30), dress = sixteen)
        val with = pixels(odd)
        val none = pixels(dial(at(23, 52, 30)) { sixteen(); numeralStyle = ClockView.NumeralStyle.NONE })
        val before = pixels(dial(at(23, 52, 30), keeps = false, dress = sixteen))
        assertTrue("the four, under the third grape", same(with, none, odd, 3, 0.68))
        assertFalse(same(before, none, odd, 1.5, 0.68, 8))
        assertTrue("the two, between the first and the second", same(with, before, odd, 1.5, 0.68, 8))
        // And the widest there are, that stick out from behind any grape.
        val roman = pixels(dial(at(23, 59, 30)) { bare(); numeralStyle = ClockView.NumeralStyle.ROMAN })
        assertArrayEquals(pixels(dial(at(23, 59, 30)) { bare(); numeralStyle = ClockView.NumeralStyle.NONE }), roman)
        // On its way, there is some of each.
        val coming = grapes(at(23, 48, 0, 350))
        val view = dial(at(23, 48, 0, 350), dress = bare)
        val map = pixels(view)
        val plain = pixels(dial(at(23, 48, 0, 350), keeps = false, dress = bare))
        assertFalse(same(map, plain, view, 1, 0.76))
        assertTrue("$coming", coming.isEmpty() || coming == listOf(1))
    }

    @Test
    fun `any other night the dial is what it was`() {
        for (since in listOf(at(17, 0), at(23, 47, 59), at(0, 10, 1), 60 * 86_400_000L, -100 * 86_400_000L)) {
            assertArrayEquals("at $since", pixels(dial(since, keeps = false)), pixels(dial(since)))
        }
        // And one that is not telling the time has nothing of it on the night itself.
        val setting: ClockView.() -> Unit = { chronoProvider = { 7 * 3_600_000L }; chronoWrapsDay = true; chronoSettable = true }
        assertArrayEquals(pixels(dial(-20_000L, keeps = false, dress = setting)), pixels(dial(-20_000L, dress = setting)))
        assertNull(dial(-20_000L, dress = setting).sinceNewYearForTest())
        assertNull(dial(-20_000L) { staticFace = true }.sinceNewYearForTest())
    }

    @Test
    fun `the ball comes down the hands to the middle`() {
        fun gold(since: Long, up: Double): Boolean {
            val view = dial(since)
            val c = mean(shot(view), side / 2, (side / 2 - up * view.dialRadiusForTest()).toInt(), 3)
            return c[0] > 170 && c[1] in 110..225 && c[2] < 150 && c[0] > c[2] + 60
        }
        assertTrue("not up its mast", gold(at(23, 59, 20), 0.60))
        assertFalse(gold(at(23, 58, 59), 0.60))
        val half = (PuertaDelSol.BALL_FROM_MS + PuertaDelSol.BALL_TO_MS) / 2
        assertTrue("not half way", gold(half, 0.30))
        assertFalse(gold(half, 0.60))
        assertTrue("not at the foot of it", gold(-10_000L, 0.0))
        assertTrue("gone before the last stroke", gold(PuertaDelSol.LAST_STROKE_MS, 0.0))
        assertFalse(gold(at(0, 1), 0.0))
    }

    @Test
    fun `what is said is under the middle, and in the phone's language`() {
        // What the night puts on the dial in the band the words are in, clear of the ball.
        fun said(since: Long): Int {
            val a = pixels(dial(since, dress = bare))
            val b = pixels(dial(since, keeps = false, dress = bare))
            val y = (side / 2 + 0.24 * dial(since).dialRadiusForTest()).toInt()
            var n = 0
            for (j in -22..22) for (i in -140..140) {
                val at = (y + j) * side + side / 2 + i
                if (a[at] != b[at]) n++
            }
            return n
        }
        assertEquals(0, said(at(23, 59, 38)))
        assertTrue(said(-8_000L) > 1_000)
        assertEquals("over the first stroke", 0, said(0L))
        assertTrue(said(at(0, 5)) > said(-8_000L))
        assertEquals("Los cuartos: ¡todavía no!", NewYearArt.said(context, NewYear.Words.QUARTERS, 2027))
        assertEquals("¡Feliz 2027!", NewYearArt.said(context, NewYear.Words.HAPPY, 2027))
    }

    /** One with something moving on it is drawn sixty times a second; and its second hand goes on by seconds. */
    @Test
    fun `frames when there is something to see, and the second hand its own way`() {
        fun fast(since: Long) = dial(since).wantsFastFrames()
        assertFalse(fast(at(23, 52, 30)))
        assertFalse(fast(at(18, 0)))
        assertFalse(fast(at(0, 5)))
        assertTrue(fast(at(23, 52, 0, 300)))
        assertTrue(fast(-20_000L))
        assertTrue(fast(PuertaDelSol.strokeMs(7)))
        assertArrayEquals(
            dial(-20_000L).bareHandForTest(ClockView.Hand.SECOND),
            dial(-19_400L).bareHandForTest(ClockView.Hand.SECOND), 0f
        )
    }

    /** Wound to it, on the thirty-first; and in another zone, by the time it is there. */
    @Test
    fun `it goes by what the dial shows`() {
        val view = dial(at(23, 0)) { timeZone = TimeZone.getTimeZone("GMT+3") }
        val there = view.sinceNewYearForTest()!!
        val home = dial(at(23, 0)).sinceNewYearForTest()!!
        assertEquals(TimeZone.getTimeZone("GMT+3").rawOffset - zone.getOffset(midnight).toLong(), there - home)
        view.timeZone = zone
        assertEquals("the zone is another and the midnight is not", home, view.sinceNewYearForTest())
    }

    @Test
    fun `a dial sent ahead is let go of by whoever was winding it`() {
        val view = dial(at(17, 40))
        view.freezeAtForTest(midnight + at(17, 38))
        view.goAhead(1_000_000L)
        assertFalse(view.mechanismFrozenForTest())
        // Shown what it was, to begin with; and the rest of the way is what the spring has to go.
        assertEquals(0L, Math.floorMod(view.shownWallMs() - (midnight + at(17, 38)), 43_200_000L))
        assertTrue("back, or by more than a turn: ${view.handWindForTest()}", view.handWindForTest() in -43_200.0..0.0)
        view.goAhead(0L)
        assertTrue("the long way back: ${view.handWindForTest()}", abs(view.handWindForTest()) <= 21_600.0)
        assertNotEquals(0.0, view.handWindForTest(), 0.0)
    }

    @Test
    fun `and a finger on one of its hands is left with nothing in it`() {
        val view = dial(at(17, 40))
        val down = SystemClock.uptimeMillis()
        fun touch(action: Int, hour: Int) {
            val (x, y) = place(hour, view, 0.65)
            val e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x.toFloat(), y.toFloat(), 0)
            view.dispatchTouchEvent(e)
            e.recycle()
        }
        touch(MotionEvent.ACTION_DOWN, 8)
        assertEquals(ClockView.Hand.MINUTE, view.grabbedHandForTest())
        view.goAhead(1_000_000L)
        assertNull("it is still in hand", view.grabbedHandForTest())
        val wound = view.handWindForTest()
        touch(MotionEvent.ACTION_MOVE, 10)
        assertEquals("wound by a finger that has let it go", wound, view.handWindForTest(), 0.0)
    }
}
