package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * "…independizar el movimiento de la aguja del de la sombra para que la
 * sombra tenga una respuesta más física, como las agujas reposicionándose,
 * mientras que la flecha pueda tener una lectura rápida que indique al
 * usuario el norte." The dial in the hand turned a quarter at once: the
 * arrow says so on the next frame; the shadow sets off from where it was,
 * goes the rest of the way over the frames after, without passing where it
 * is going, and asks for frames only while it is on its way.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SundialSteadyTest {

    private val side = 1000

    private fun highSun(): Long =
        java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            set(2026, java.util.Calendar.JUNE, 21, 14, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

    /** The phone lying flat with its top at [heading]. */
    private fun flat(heading: Double): FloatArray {
        val h = Math.toRadians(-heading)
        return floatArrayOf(cos(h).toFloat(), (-sin(h)).toFloat(), 0f, sin(h).toFloat(), cos(h).toFloat(), 0f, 0f, 0f, 1f)
    }

    private fun dial(heading: Double) = SundialView(ApplicationProvider.getApplicationContext()).apply {
        theme = ClockThemes.IVORY
        kind = Sundial.Kind.HORIZONTAL
        plate = Sundial.Plate.ROUND
        latitude = 40.4
        longitude = -3.7
        motto = false
        halfHours = false
        compass = true
        phoneBearing = heading
        phoneOrientation = flat(heading)
        atMs = highSun()
        measure(View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY))
        layout(0, 0, side, side)
    }

    private val sheet = Bitmap.createBitmap(1000, 1000, Bitmap.Config.ARGB_8888)

    /** Which way the shadow was last drawn, in degrees on the screen. */
    private fun SundialView.shadowAngle(): Double {
        draw(Canvas(sheet))
        val ray = shadowRay!!
        return Math.toDegrees(atan2(ray[3].toDouble(), ray[2].toDouble()))
    }

    private fun apart(a: Double, b: Double): Double = abs(((a - b + 540.0) % 360.0) - 180.0)

    @Test
    fun `turned at once, the arrow follows at once and the shadow with the dial's weight`() {
        val whereItGoes = dial(90.0).shadowAngle()
        // On a window, as on the phone: a view that is on none is never
        // given the frames it asks for.
        val view = dial(0.0)
        org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
            .setContentView(view, android.view.ViewGroup.LayoutParams(side, side))
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        val whereItWas = view.shadowAngle()
        println("MEASURE the shadow at %.1f° with the phone's top north, %.1f° with it east".format(whereItWas, whereItGoes))
        // A style leaned to the pole: a quarter turn of the plate moves
        // its shadow by rather less than a quarter.
        assertTrue("set up wrong: the turn does not move the shadow", apart(whereItWas, whereItGoes) > 15.0)
        val arrowBefore = view.arrowOffForTest!!
        view.phoneBearing = 90.0
        view.phoneOrientation = flat(90.0)
        val first = view.shadowAngle()
        assertEquals("the arrow waited", 90.0, apart(arrowBefore, view.arrowOffForTest!!), 0.5)
        assertTrue("the shadow jumped with the phone: ${apart(first, whereItWas)}° on the first frame", apart(first, whereItWas) < 2.0)
        // Frame by frame: on its way, never past where it is going, and
        // asking for the next frame until it is there.
        var furthest = 0.0
        var asked = 0
        var frames = 0
        var angle = first
        var hardest = 0.0
        while (frames < 200) {
            // The compass reads on, every fourth frame or so, as it does
            // with the phone held still.
            if (frames % 4 == 3) {
                view.phoneBearing = 90.0
                view.phoneOrientation = flat(90.0)
            }
            Shadows.shadowOf(view).clearWasInvalidated()
            ShadowSystemClock.advanceBy(Duration.ofMillis(16))
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (Shadows.shadowOf(view).wasInvalidated()) asked++ else break
            val next = view.shadowAngle()
            hardest = maxOf(hardest, apart(next, angle))
            angle = next
            furthest = maxOf(furthest, apart(angle, whereItWas) - apart(whereItGoes, whereItWas))
            frames++
        }
        val way = apart(whereItGoes, whereItWas)
        println("MEASURE the shadow went the quarter turn over %d frames, asking for %d, at most %.1f%% of the way in one; past where it went by %.2f°, and ended %.2f° from it".format(frames, asked, 100.0 * hardest / way, furthest, apart(angle, whereItGoes)))
        // With the dial's weight it gathers speed and loses it: no frame
        // carries it far, whatever a reading does.
        assertTrue("one frame carried it ${100.0 * hardest / way}% of the way", hardest < 0.1 * way)
        assertTrue("it did not take its time: $frames frames", frames in 20..150)
        assertTrue("it went past by $furthest°", furthest < 0.5)
        assertTrue("it ended ${apart(angle, whereItGoes)}° away", apart(angle, whereItGoes) < 0.5)
        // At rest it asks for nothing.
        Shadows.shadowOf(view).clearWasInvalidated()
        ShadowSystemClock.advanceBy(Duration.ofMillis(16))
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertFalse("at rest it still asks for frames", Shadows.shadowOf(view).wasInvalidated())
    }
}
