package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Calendar

/**
 * The cycle's bar keeps its shape with the phone on its side.
 *
 * Asked for from a phone: the stripes of the cycle stretched a long way
 * across the month lying down. The bar under a day's number was as long
 * as a share of the width of its square and as thick as a share of the
 * shorter side, and the number itself is sized by the shorter side too;
 * lying down a square is wide and low, and the bar ran out under its
 * neighbours. Measured as the bar's length against its own thickness,
 * which goes with the number: the same, upright and lying down.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CycleBarLyingDownTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val august: Long =
        Calendar.getInstance().apply {
            set(2026, Calendar.AUGUST, 15, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Before
    fun then() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
        TimeKeeper.standingAtForTest = august
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(2))
    }

    @After
    fun now() {
        TimeKeeper.standingAtForTest = null
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
    }

    private fun shoot(w: Int, h: Int, sky: Boolean, phases: Map<Int, Cycle.Phase>, name: String? = null): Bitmap {
        val view = CalendarPageView(context).apply {
            theme = ClockThemes.MIDNIGHT
            showsSky = sky
            cyclePhases = phases
            measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, w, h)
        }
        val map = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(map))
        if (name != null) {
            val dir = File("build/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT $name ${w}x$h")
        }
        return map
    }

    /** Length over thickness of what a day of the period adds to the page. */
    private fun barShape(w: Int, h: Int, sky: Boolean, name: String): Double {
        val bare = shoot(w, h, sky, emptyMap())
        val dressed = shoot(w, h, sky, mapOf(20 to Cycle.Phase.PERIOD), name)
        var left = w
        var right = -1
        var top = h
        var bottom = -1
        for (y in 0 until h) for (x in 0 until w) {
            if (bare.getPixel(x, y) == dressed.getPixel(x, y)) continue
            left = minOf(left, x)
            right = maxOf(right, x)
            top = minOf(top, y)
            bottom = maxOf(bottom, y)
        }
        return (right - left + 1).toDouble() / (bottom - top + 1)
    }

    @Test
    fun `the cycle's bar is the same shape upright and lying down`() {
        for (sky in listOf(true, false)) {
            val what = if (sky) "the dial's month" else "the digits' month"
            val upright = barShape(1000, 1600, sky, "cycle-bar-upright-${if (sky) "sky" else "plain"}")
            val lying = barShape(2400, 1000, sky, "cycle-bar-lying-${if (sky) "sky" else "plain"}")
            println("MEASURE $what: the bar %.1f times as long as it is thick upright, %.1f lying down".format(upright, lying))
            assertEquals("$what: the bar's shape lying down", upright, lying, upright * 0.12)
        }
    }
}
