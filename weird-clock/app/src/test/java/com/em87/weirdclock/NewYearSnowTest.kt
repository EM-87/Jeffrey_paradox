package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorManager
import android.view.MotionEvent
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSensor
import org.robolectric.shadows.ShadowSensorManager
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

/**
 * The snow of the last day of the year on the dial, and the paper after
 * it: when there is any, how much, and what it costs.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "es-w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NewYearSnowTest {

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

    private fun dial(since: Long, dress: ClockView.() -> Unit = {}): ClockView {
        TimeKeeper.standingAtForTest = midnight + since
        return ClockView(context).apply {
            theme = ClockThemes.MIDNIGHT
            shakeDropEnabled = false
            showDigitalReadout = false
            newYear = true
            dress()
            measure(
                View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, side, side)
        }
    }

    private val map = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)

    private fun shot(view: View): Bitmap = map.also {
        it.eraseColor(0xFF101014.toInt())
        view.draw(Canvas(it))
    }

    /** Frames of it, for [seconds], the clock going on as they go. */
    private fun ClockView.play(seconds: Double, frame: Long = 16L) {
        repeat((seconds * 1000 / frame).toInt()) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(frame))
            TimeKeeper.standingAtForTest = TimeKeeper.standingAtForTest!! + frame
            shot(this)
        }
    }

    @Test
    fun `a sheet of it to look at`() {
        val shots = listOf<() -> ClockView>(
            { dial(at(14, 20)) { showDate = true; showMoonPhase = true }.also { it.play(5.0) } },
            { dial(at(18, 7)) { showDate = true; theme = ClockThemes.DAYLIGHT }.also { it.play(5.0) } },
            { dial(at(23, 55, 20)) { theme = ClockThemes.IVORY; numeralStyle = ClockView.NumeralStyle.ROMAN }.also { it.play(5.0) } },
            { dial(at(23, 59, 26)) { showMoonPhase = true }.also { it.play(5.0) } },
            { dial(at(0, 0, 33)) { showMoonPhase = true }.also { it.play(3.0) } },
            { dial(at(0, 0, 33)) { theme = ClockThemes.DAYLIGHT }.also { it.play(3.0) } },
            { dial(at(22, 10)) { theme = ClockThemes.dim(ClockThemes.MIDNIGHT) }.also { it.play(5.0) } },
            { dial(at(22, 10)) { theme = ClockThemes.dim(ClockThemes.DAYLIGHT) }.also { it.play(5.0) } },
            { dial(at(20, 45)) { dialShape = ClockView.DialShape.SQUARE; theme = ClockThemes.NEON }.also { it.play(5.0) } },
            { dial(at(20, 45)) { dialShape = ClockView.DialShape.TRIANGLE; theme = ClockThemes.SUNSET }.also { it.play(5.0) } },
            { dial(at(20, 45)) { hoursOnDial = 24; theme = ClockThemes.TERMINAL }.also { it.play(5.0) } },
            { dial(at(20, 45)) { showDate = true }.also { it.play(2.0); it.snowForTest()!!.globe!!.stir(1.0); it.play(1.0) } }
        )
        val across = 4
        val sheet = Bitmap.createBitmap(side * across, side * (shots.size / across), Bitmap.Config.ARGB_8888)
        val on = Canvas(sheet)
        for ((i, make) in shots.withIndex()) {
            on.drawBitmap(shot(make()), (i % across * side).toFloat(), (i / across * side).toFloat(), null)
        }
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "nochevieja-nieve.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // ------------------------------------------------- when, and how much

    private val day = 86_400_000L
    private val hour = 3_600_000L

    private fun ClockView.globe(): SnowGlobe = snowForTest()!!.globe!!

    @Test
    fun `it comes with the last day, and is gone ten minutes after it`() {
        val before = dial(-day - 3_000L)
        before.play(2.0, 100L)
        assertNull("snow on the thirtieth", before.snowForTest())
        before.play(4.0, 40L)
        assertEquals("it has not begun with the day", 1f, before.snowForTest()!!.seen, 0f)
        assertTrue(before.globe().flying > 30)
        assertEquals("it lies from the first minute", 0.0, before.globe().lying(), 0.01)
        val after = dial(NewYear.OVER_MS - 4_000L)
        after.play(3.0, 40L)
        assertTrue(after.globe().papers() > 0)
        after.play(4.0, 40L)
        assertNull("still there after ten minutes", after.snowForTest())
        // And nothing of it is left on the dial.
        val plain = dial(0L) { newYear = false }
        TimeKeeper.standingAtForTest = midnight + NewYear.OVER_MS + 60_000L
        val was = IntArray(side * side).also { shot(after).getPixels(it, 0, side, 0, 0, side, side) }
        assertArrayEquals(IntArray(side * side).also { shot(plain).getPixels(it, 0, side, 0, 0, side, side) }, was)
    }

    @Test
    fun `it is as deep as the day is long gone, and the second hand touches it at midnight`() {
        for ((h, much) in listOf(6 to 0.25, 12 to 0.5, 18 to 0.75)) {
            val view = dial(-day + h * hour)
            view.play(1.5, 50L)
            assertEquals("at $h", much, view.globe().lying(), 0.02)
            assertEquals(1f, view.snowForTest()!!.seen, 0f)
            // It has been snowing since before it was looked at: all the way down.
            assertTrue("only at the top", view.globe().bits.count { it.y > 0.3 } > 8)
        }
        val last = dial(-40_000L)
        last.play(1.0, 50L)
        val top = (57..62).map { last.globe().top[it] * 0.99 }.average()
        println("MEASURE at midnight it is up to %.3f of the dial, and the second hand is 0.82 long".format(top))
        assertEquals(0.82, top, 0.02)
        // Wound to another hour of that day, what lies goes with it in a few seconds.
        TimeKeeper.standingAtForTest = midnight - day + 6 * hour
        last.play(5.0, 50L)
        assertEquals(0.25, last.globe().lying(), 0.02)
    }

    @Test
    fun `frames while there is something falling, and none while it lies`() {
        val view = dial(-9 * hour + 20_000L)
        view.play(1.0, 64L)
        assertTrue("falling at a frame a second", view.wantsFastFrames())
        view.play(85.0, 64L)
        assertTrue("not a minute and a half for whoever opened it", view.wantsFastFrames())
        // Down by now, and by the second hand of the next minute, that has its own.
        view.play(54.0, 64L)
        assertTrue(Math.floorMod(TimeKeeper.nowMs(), 60_000L) in 38_000L..42_000L)
        assertEquals(0, view.globe().flying)
        assertFalse("frames for snow that lies", view.wantsFastFrames())
        assertEquals("not at the next second", 1_000L - Math.floorMod(TimeKeeper.nowMs(), 1_000L), view.tickDelayMs())
        // A little at the beginning of every minute.
        view.play(21.5, 100L)
        assertTrue("none on the minute", view.globe().flying > 0)
        assertTrue(view.wantsFastFrames())
        view.play(28.0, 64L)
        assertFalse(view.wantsFastFrames())
        // Touched, it snows for whoever is there.
        val down = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, side * 0.62f, side * 0.62f, 0)
        view.touchHandsEnabled = true
        view.dispatchTouchEvent(down)
        view.dispatchTouchEvent(MotionEvent.obtain(0L, 40L, MotionEvent.ACTION_CANCEL, side * 0.62f, side * 0.62f, 0))
        view.play(4.0, 64L)
        assertFalse(view.isAnimatingForTest())
        assertTrue("not for a finger", view.globe().flying > 20)
        assertTrue(view.wantsFastFrames())
        // And not drawn, it does not ask to be for ever.
        ShadowSystemClock.advanceBy(Duration.ofMillis(1_600))
        assertFalse("frames for nobody", view.wantsFastFrames())
        // From before the first grape on, there is no end to it.
        val late = dial(at(23, 47, 20))
        late.play(100.0, 100L)
        late.play(0.2)
        assertTrue(late.globe().flying > 60)
    }

    @Test
    fun `the paper is thrown at the last stroke, once, and by who opens it after`() {
        val view = dial(PuertaDelSol.LAST_STROKE_MS - 1_000L)
        view.play(1.1, 50L)
        assertEquals("before the last grape is down", 0, view.globe().papers())
        view.play(0.5, 50L)
        assertEquals(130, view.globe().papers())
        view.play(12.0, 50L)
        assertEquals("thrown again", 130, view.globe().papers())
        assertEquals("it snows on the new year", 0, view.globe().flying)
        assertFalse(view.wantsFastFrames())
        val late = dial(5 * 60_000L)
        late.play(0.3, 50L)
        assertEquals(130, late.globe().papers())
    }

    // ------------------------------------------------------------ and not

    @Test
    fun `none on a dial that is not telling the time, or gone soft, or that does not keep it`() {
        val wound = dial(-5 * hour)
        wound.play(1.5, 50L)
        assertNotNull(wound.snowForTest())
        wound.chronoProvider = { 7 * hour }
        wound.play(1.6, 50L)
        assertNull("over an alarm being set", wound.snowForTest())
        assertFalse(wound.wantsFastFrames() && !wound.chronoRunning)
        wound.chronoProvider = null
        wound.play(1.6, 50L)
        assertEquals("it does not come back", 1f, wound.snowForTest()!!.seen, 0f)
        val soft = dial(-5 * hour) { softness = 1f }
        soft.play(1.5, 50L)
        assertNull("on one gone soft", soft.snowForTest()?.globe)
        val still = dial(-5 * hour) { staticFace = true }
        still.play(0.5, 50L)
        assertNull(still.snowForTest())
        val sky = dial(-5 * hour) { orreryEnabled = true }
        sky.play(1.5, 50L)
        sky.toggleOrrery()
        sky.play(3.0, 50L)
        assertNull("among the planets", sky.snowForTest())
    }

    @Test
    fun `the case is the dial's, whatever its shape`() {
        val square = dial(-5 * hour) { dialShape = ClockView.DialShape.SQUARE }
        square.play(0.1, 50L)
        val globe = square.globe()
        assertEquals("the foot of it", 1.0, globe.wall[60], 0.01)
        assertEquals("its corner", 1.414, globe.wall[30], 0.03)
        // The way up it is: a triangle is as deep again over the middle as under it.
        val triangle = dial(-5 * hour) { dialShape = ClockView.DialShape.TRIANGLE }
        triangle.play(0.1, 50L)
        assertEquals("not standing on its foot", 1.0, triangle.globe().wall[60], 0.02)
        assertTrue("its top is ${triangle.globe().wall[180]}", triangle.globe().wall[180] > 1.5)
        square.dialShape = ClockView.DialShape.CIRCLE
        square.play(0.1, 50L)
        assertEquals("it goes on in the old case", 1.0, globe.wall[30], 1e-6)
    }

    /** Away for a moment, as on a dial that begins to go soft and thinks better of it: what is left of it comes back, frame by frame. */
    @Test
    fun `half gone, it comes back`() {
        val fall = Snowfall(0.17)
        val on = Canvas(Bitmap.createBitmap(50, 50, Bitmap.Config.ARGB_8888))
        val from = -9 * hour + 20_000L
        var now = 0L
        fun look(seconds: Double, there: Boolean = true) = repeat((seconds * 20).toInt()) {
            now += 50L
            fall.draw(
                on, 25f, 25f, 20f, if (there) from + now else null, now,
                0, { DoubleArray(SnowGlobe.BINS) { 1.0 } }, 0f, 1f, pale = false, dimmed = false
            )
        }
        look(140.0)
        assertFalse(fall.moving(from + now, now))
        look(0.6, there = false)
        assertEquals(0.5f, fall.seen, 0.01f)
        assertTrue(fall.moving(null, now))
        look(0.1)
        assertTrue("half there for ever", fall.moving(from + now, now))
        look(1.0)
        assertEquals(1f, fall.seen, 0f)
        assertFalse(fall.moving(from + now, now))
    }

    // ---------------------------------------------------------- in the hand

    private fun reading(sensors: ShadowSensorManager, x: Float, y: Float, z: Float) {
        val event = sensors.createSensorEvent()
        SensorEvent::class.java.getField("values").apply { isAccessible = true }.set(event, floatArrayOf(x, y, z))
        sensors.sendSensorEventToListeners(event)
    }

    @Test
    fun `shaken it goes up, and turned it goes down to where down is`() {
        val sensors = shadowOf(context.getSystemService(SensorManager::class.java))
        sensors.addSensor(ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER))
        val none = sensors.listeners.size
        val view = dial(-5 * hour - 20_000L)
        view.dispatchWindowVisibilityChanged(View.VISIBLE)
        assertEquals("asked which way is down on a day with nothing to fall", none, sensors.listeners.size)
        view.play(0.1, 50L)
        assertTrue("snow, and nobody asks which way is down", sensors.listeners.size > none)
        // Let it stop: nothing in the air but what is shaken.
        view.play(135.0, 64L)
        assertEquals(0, view.globe().flying)
        // The first readings are not a blow, whatever they say; nor is a hand that takes it up.
        repeat(4) { reading(sensors, 0f, 9.81f, 0f) }
        reading(sensors, 9f, 9.81f, 12f)
        assertEquals("before it knows how it is held", 0, view.globe().flying)
        repeat(60) { reading(sensors, 0f, 9.81f, 0f) }
        reading(sensors, 0f, 9.81f, 3.5f)
        assertEquals("at a tremble", 0, view.globe().flying)
        val kicks = view.tickerKicks
        reading(sensors, 8f, 9.81f, 6f)
        val some = view.globe().flying
        assertTrue("at a shake: $some", some in 5..150)
        assertTrue("and seen to be a second later", view.tickerKicks > kicks)
        reading(sensors, 8f, 9.81f, 6f)
        assertEquals("the same shake, twice", some, view.globe().flying)
        assertFalse("the hands have come off for the snow", view.isDisarranged())
        view.play(0.4, 50L)
        reading(sensors, -20f, 9.81f, 20f)
        assertTrue("no more at a hard one", view.globe().flying > some + 60)
        // And it goes on coming down for whoever has shaken it: what was up is down by then.
        view.play(20.0, 64L)
        assertTrue("nothing more for a shake", view.globe().flying > 20)
        // On its side, the left of it down.
        repeat(120) { reading(sensors, 9.81f, 0f, 0f) }
        view.play(9.0, 64L)
        val globe = view.globe()
        var x = 0.0
        for (i in 0 until SnowGlobe.BINS) x += globe.ux[i] * (globe.wall[i] - globe.top[i])
        var all = 0.0
        for (i in 0 until SnowGlobe.BINS) all += globe.wall[i] - globe.top[i]
        assertTrue("it lies at ${x / all}", x / all < -0.75)
        // When there is no more of it nobody goes on asking.
        view.play(110.0, 64L)
        view.newYear = false
        view.play(0.2, 50L)
        assertTrue("it goes in steps of a second", view.wantsFastFrames())
        view.play(1.3, 50L)
        assertNull(view.snowForTest())
        assertEquals("still asking which way is down", none, sensors.listeners.size)
    }
}
