package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The months round the solar system's year, measured on the glass.
 *
 * "En el orrery en modo calendario por algún motivo jun y jul están más
 * separados del perímetro que dic y nov, ¿es mi ignorancia ajustando la
 * elipse o se trata de un glitch?" A glitch, and not the ellipse: the ring
 * the days and the months are on is a circle, and the Earth's place on it
 * the true one. The names are bent along the ring, over the top walking it
 * one way and under the bottom the other so that none of them is upside
 * down — and the two directions hang a word off opposite sides of its
 * line, so the offset that puts it in the band is not one number twice.
 * The one under the bottom had been set a text height too far in.
 * Measured here on each month's own ink: how far in from the middle of the
 * dial its letters begin and end.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OrreryMonthsTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    @After
    fun now() {
        TimeKeeper.standingAtForTest = null
    }

    private val size = 1200

    private fun luminance(c: Int): Double = 0.2126 * Color.red(c) + 0.7152 * Color.green(c) + 0.0722 * Color.blue(c)

    @Test
    fun `the months stand as far from the rim under the year as over it`() {
        TimeKeeper.standingAtForTest = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.AUGUST, 27, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val view = ClockView(context).apply {
            theme = ClockThemes.MIDNIGHT
            skyOnly = true
            measure(
                View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, size, size)
            zoomOrrery(Orrery.MAX_ZOOM)
        }
        // The sky fades in as it opens: drawn once it is all there.
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(3))
        val map = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(map))
        java.io.File("build/screenshots").apply { mkdirs() }.let { dir ->
            java.io.File(dir, "orrery-months.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val cx = size / 2.0
        val cy = size / 2.0
        val r = view.dialRadiusForTest().toDouble()
        fun at(angle: Double, radius: Double): Int {
            val a = Math.toRadians(angle)
            val x = (cx + radius * Math.cos(a)).toInt().coerceIn(0, size - 1)
            val y = (cy + radius * Math.sin(a)).toInt().coerceIn(0, size - 1)
            return map.getPixel(x, y)
        }
        val bands = ArrayList<Triple<Int, Double, Double>>()
        for (month in 1..12) {
            val mid = AstroCalendar.epochDayOf(2026, month, 15)
            // Screen angles run the other way round from the sky's.
            val angle = -Orrery.longitude(Orrery.Body.EARTH, mid * CivilDays.DAY_MS + CivilDays.DAY_MS / 2)
            // The ground under the names, just inside them.
            val ground = luminance(at(angle, 0.62 * r))
            var inner = Double.MAX_VALUE
            var outer = 0.0
            var a = angle - 5.0
            while (a <= angle + 5.0) {
                // Clear of Venus's ring, which at this zoom runs at 0.68.
                var rho = 0.73 * r
                while (rho <= 0.862 * r) {
                    if (luminance(at(a, rho)) > ground + 45.0) {
                        inner = minOf(inner, rho)
                        outer = maxOf(outer, rho)
                    }
                    rho += 0.5
                }
                a += 0.2
            }
            val over = Math.sin(Math.toRadians(angle)) < 0.0
            println("MEASURE month %2d %s the middle: its letters from %.4f to %.4f of the radius".format(month, if (over) "over" else "under", inner / r, outer / r))
            assertTrue("month $month has no ink where its name goes", outer > 0.0)
            bands += Triple(month, inner, outer)
        }
        // Every name's letters in one band: the middles of the twelve no
        // further apart than a fiftieth of the radius.
        val middles = bands.map { (it.second + it.third) / 2.0 }
        val spread = (middles.maxOrNull()!! - middles.minOrNull()!!) / r
        val june = middles[5] / r
        val december = middles[11] / r
        println("MEASURE the middles of the names spread over %.4f of the radius; June's %.4f, December's %.4f".format(spread, june, december))
        assertTrue("June's name is not where December's is: %.4f against %.4f".format(june, december), Math.abs(june - december) < 0.01)
        assertTrue("the names are not in one band: they spread over %.4f of the radius".format(spread), spread < 0.02)
    }
}
