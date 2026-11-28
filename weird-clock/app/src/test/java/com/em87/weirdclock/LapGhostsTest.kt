package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.hypot

/**
 * The ghosts a lap leaves on the dial: the hands where they stood.
 *
 * Seen while looking for something else, in a picture of a stopwatch
 * with a screen in it — the chronograph of the clock made of digits —
 * with two laps taken: three hands across the face behind the screen for
 * each of them, on a dial that has never had a hand. A lap's ghosts are
 * drawn as hands, and the one question nobody had asked before drawing
 * them was whether this dial draws hands.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LapGhostsTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val w = 1000
    private val h = 1400

    /** A stopwatch read at 1:23.45, with laps taken at twenty seconds and at fifty, or with none. */
    private fun stopwatch(screen: Boolean, laps: Boolean, name: String? = null): Pair<ClockView, Bitmap> {
        var reading = 0L
        val dial = ClockView(context).apply {
            theme = ClockThemes.MIDNIGHT
            chronoProvider = { reading }
            chronoButtons = true
            chronoRunning = true
            lcdChrono = screen
            measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, w, h)
            ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
            draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
        }
        if (laps) {
            reading = 20_000L
            dial.recordLap()
            reading = 50_000L
            dial.recordLap()
        }
        reading = 83_450L
        val map = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        dial.draw(Canvas(map))
        if (name != null) {
            val dir = File("build/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT $name ${w}x$h")
        }
        return dial to map
    }

    /** How many pixels of the face two pictures differ in. */
    private fun changed(dial: ClockView, a: Bitmap, b: Bitmap): Int {
        val r = dial.dialRadiusForTest()
        var n = 0
        for (y in 0 until h) for (x in 0 until w) {
            if (hypot(x - w / 2f, y - h / 2f) <= r && a.getPixel(x, y) != b.getPixel(x, y)) n++
        }
        return n
    }

    @Test
    fun `a lap leaves no ghost of a hand on a dial that has a screen for hands`() {
        val (dial, lapped) = stopwatch(screen = true, laps = true, name = "laps-on-a-screen")
        val (_, bare) = stopwatch(screen = true, laps = false)
        val n = changed(dial, lapped, bare)
        println("MEASURE pixels of a screen's face two laps have changed: $n")
        assertEquals("pixels of the face two laps have changed, on a dial with no hands", 0, n)
    }

    @Test
    fun `and on a dial that has hands they are there, as they were`() {
        val (dial, lapped) = stopwatch(screen = false, laps = true)
        val (_, bare) = stopwatch(screen = false, laps = false)
        val n = changed(dial, lapped, bare)
        println("MEASURE pixels of a dial with hands two laps have changed: $n")
        assertTrue("two laps leave their ghosts on a dial with hands: $n pixels", n > 3_000)
    }
}
