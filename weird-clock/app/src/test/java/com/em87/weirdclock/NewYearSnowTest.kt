package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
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
            { dial(at(11, 20)) { showDate = true; showMoonPhase = true }.also { it.play(5.0) } },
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
            { dial(at(20, 45)) { showDate = true }.also { it.play(2.0); it.snowForTest()!!.stir(1.0); it.play(1.0) } }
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
}
