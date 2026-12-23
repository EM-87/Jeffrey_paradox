package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * A comet at its closest goes round the Sun, and is seen doing it.
 *
 * It is the only day a comet has, and on it all four were behind the Sun:
 * a tail coming out from under a yellow disc, and no comet. Their orbits
 * are drawn to where their far ends come and the Sun to be seen, and the
 * near end of every one of them was inside it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CometsRoundTheSunTest {

    private val r = 400f
    private val c = 450f
    private val day = 86_400_000L

    private fun sky(atMs: Long, comets: Boolean, zoom: Float = 1f, sweptMs: Long = 0L): Bitmap {
        val map = Bitmap.createBitmap(900, 900, Bitmap.Config.ARGB_8888)
        map.eraseColor(ClockThemes.SKY.face)
        OrreryDial.draw(Canvas(map), c, c, r, ClockThemes.SKY, atMs, 1f, 30.0, comets = comets, zoom = zoom, sweptMs = sweptMs)
        return map
    }

    private fun apart(a: Int, b: Int): Int =
        maxOf(Math.abs(Color.red(a) - Color.red(b)), Math.abs(Color.green(a) - Color.green(b)), Math.abs(Color.blue(a) - Color.blue(b)))

    private fun closest(comet: Comets.Comet) = Comets.orbitOf(comet).perihelionMs

    /** The whole of its head on the glass, clear of the Sun's edge, however far the sky is opened out. */
    @Test
    fun `at its closest a comet is beside the Sun, not behind it`() {
        for (comet in Comets.all) for (zoom in listOf(1f, 1.5f, Orrery.MAX_ZOOM)) {
            val at = closest(comet)
            val p = OrreryDial.placeOf(comet, c, c, r, at, zoom)
            if (p == null) {
                // Opened out until its way is off the dial it is not drawn,
                // and there is nothing for a finger to be on.
                assertTrue("$comet, $zoom out: not drawn", Comets.orbitOf(comet).aphelionRing * zoom > 1.35f)
                assertNull("$comet, $zoom out: a finger on what is not there", OrreryDial.cometAt(c + r * 0.085f, c, c, c, r, at, zoom))
                continue
            }
            val with = sky(at, comets = true, zoom = zoom)
            val without = sky(at, comets = false, zoom = zoom)
            val head = r * 0.022f
            assertTrue(
                "$comet, $zoom out: its head is ${hypot(p.x - c, p.y - c)} px from the middle, and the Sun is ${r * 0.055f}",
                hypot(p.x - c, p.y - c) - head > r * 0.055f
            )
            var seen = 0
            var all = 0
            for (y in 0 until 900) for (x in 0 until 900) {
                if (hypot(x + 0.5f - p.x, y + 0.5f - p.y) > head - 1f) continue
                all++
                if (apart(with.getPixel(x, y), without.getPixel(x, y)) > 60) seen++
            }
            assertTrue("$comet, $zoom out: $seen of its head's $all pixels are seen", seen > all * 0.95)
            // Its tail blown away from the Sun, and nothing on the side of it.
            fun beyond(by: Float): Int {
                val d = hypot(p.x - c, p.y - c)
                val x = p.x + (p.x - c) / d * by
                val y = p.y + (p.y - c) / d * by
                return apart(with.getPixel(x.toInt(), y.toInt()), without.getPixel(x.toInt(), y.toInt()))
            }
            assertTrue("$comet, $zoom out: no tail away from the Sun", beyond(r * 0.06f) > 30)
            assertTrue("$comet, $zoom out: a tail into the Sun", beyond(-r * 0.03f) < 30)
            assertEquals("$comet, $zoom out: a finger on it", comet, OrreryDial.cometAt(p.x, p.y, c, c, r, at, zoom))
            if (zoom == 1f) File("build/screenshots").apply { mkdirs() }.resolve("comet-closest-$comet.png").outputStream().use {
                with.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }

    /** And it is on its way all the way round: bent out by the Sun as the comet is, and by as much. */
    @Test
    fun `a comet is on its own way, near the Sun and far from it`() {
        for (comet in Comets.all) for (zoom in listOf(1f, 1.3f)) {
            val period = (Comets.orbitOf(comet).periodYears * 365.25).toLong()
            // Going by too fast to be seen, there is its way and no comet on it.
            val swept = period * day
            val ways = sky(closest(comet), comets = true, zoom = zoom, sweptMs = swept)
            val bare = sky(closest(comet), comets = false, zoom = zoom, sweptMs = swept)
            for (days in listOf(0L, 5L, 12L, 25L, 45L, 80L, 200L, period / 6, period / 3, period / 2, period * 5 / 6, period - 30, period - 9)) {
                val p = OrreryDial.placeOf(comet, c, c, r, closest(comet) + days * day, zoom) ?: continue
                var nearest = Float.MAX_VALUE
                for (y in (p.y - 6).toInt()..(p.y + 6).toInt()) for (x in (p.x - 6).toInt()..(p.x + 6).toInt()) {
                    if (apart(ways.getPixel(x, y), bare.getPixel(x, y)) > 2) nearest = minOf(nearest, hypot(x + 0.5f - p.x, y + 0.5f - p.y))
                }
                assertTrue("$comet, $zoom out, $days days on: its way is $nearest px from it", nearest < 1.2f)
            }
        }
    }

    /** Well clear of the Sun it is where its orbit has it: the ellipse is the shape a comet's is. */
    @Test
    fun `far from the Sun its orbit is the one it has`() {
        for (comet in Comets.all) {
            val o = Comets.orbitOf(comet)
            var last = 0f
            for (part in 0..50) {
                val at = o.perihelionMs + (part / 100.0 * o.periodYears * 365.25 * day).toLong()
                val where = Comets.positionAt(comet, at)
                val p = OrreryDial.placeOf(comet, c, c, r, at)!!
                val d = hypot(p.x - c, p.y - c)
                assertTrue("$comet comes nearer as it leaves", d >= last)
                last = d
                // The way it is seen in, exactly.
                val lon = Math.toRadians(where.longitude)
                assertEquals("$comet, $part hundredths round", c + d * cos(lon).toFloat(), p.x, 0.01f)
                assertEquals("$comet, $part hundredths round", c - d * sin(lon).toFloat(), p.y, 0.01f)
                if (where.radius > Orrery.ringFraction(Orrery.Body.EARTH)) {
                    assertEquals("$comet, at ${where.radius} of the dial", where.radius * r, d, r * 0.01f)
                }
            }
            assertEquals("$comet at its far end", o.aphelionRing * r, last, r * 0.01f)
        }
    }
}
