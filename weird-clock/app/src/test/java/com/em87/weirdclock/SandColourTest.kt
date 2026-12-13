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

/**
 * "Sé que es una tontería, pero haz que la arena del reloj de arena sea
 * color arena." The sand in both glasses — the one whose grains fall, and
 * the plain one on the home screen and in the notification — is the colour
 * of sand, grain by grain where there are grains, in every theme, and
 * turned down at night with the rest of the dial; see [Sand].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SandColourTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private fun pixels(view: View, w: Int, h: Int, name: String? = null): IntArray {
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, w, h)
        val map = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        map.eraseColor(((view as? SandHourglassView)?.theme ?: (view as? HourglassView)?.theme)?.face ?: 0)
        view.draw(Canvas(map))
        if (name != null) {
            val dir = java.io.File("build/screenshots").apply { mkdirs() }
            java.io.File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return IntArray(w * h).also { map.getPixels(it, 0, w, 0, 0, w, h) }
    }

    /** Half run through, in [theme]: the falling sand's pixels. */
    private fun fallingSand(theme: ClockTheme): IntArray {
        val view = SandHourglassView(context).apply {
            this.theme = theme
            frozen = true
        }
        view.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, 400, 600)
        view.setTime(600_000L, 300_000L)
        return pixels(view, 400, 600, "sand-%08x".format(theme.face))
    }

    /** The grains' shades, a hundred rolls of the die: as many of each as [Sand.SHARES] says. */
    @Test
    fun `so many grains in a hundred of each shade`() {
        val counts = IntArray(Sand.SHADES.size)
        for (roll in 0 until 100) counts[Sand.shadeFor(roll)]++
        assertEquals(Sand.SHARES.toList(), counts.toList())
        assertEquals(100, Sand.SHARES.sum())
    }

    /**
     * Every grain of the falling sand is one of the sand's shades, in
     * every theme the dial comes in — never the dial's own accent — and
     * as many of each, near enough, as the shares say.
     */
    @Test
    fun `the falling sand is the colour of sand`() {
        for (theme in listOf(ClockThemes.MIDNIGHT, ClockThemes.DAYLIGHT, ClockThemes.SUNSET)) {
            val drawn = fallingSand(theme)
            val counts = IntArray(Sand.SHADES.size)
            var accent = 0
            for (p in drawn) {
                val k = Sand.SHADES.indexOf(p)
                if (k >= 0) counts[k]++
                if (p == theme.decimal) accent++
            }
            val all = counts.sum()
            val shares = counts.map { 100.0 * it / all }
            println("MEASURE the falling sand in %08x: %d pixels of sand, shares %s against %s; %d of the accent".format(
                theme.face, all, shares.joinToString { "%.1f".format(it) }, Sand.SHARES.toList(), accent
            ))
            assertTrue("hardly any sand drawn: $all", all > 5_000)
            assertEquals("the dial's accent in the glass", 0, accent)
            for (k in counts.indices) {
                assertEquals("the shade $k not in its share", Sand.SHARES[k].toDouble(), shares[k], 5.0)
            }
        }
    }

    /**
     * At night the sand is turned down with the rest of the dial: every
     * grain its own shade turned down, in the same shares, none at full
     * strength.
     */
    @Test
    fun `at night the sand is turned down with the dial`() {
        val drawn = fallingSand(ClockThemes.dim(ClockThemes.MIDNIGHT))
        val dimmed = Sand.SHADES.map { ClockThemes.dimColour(it) }
        val counts = IntArray(dimmed.size)
        for (p in drawn) {
            val k = dimmed.indexOf(p)
            if (k >= 0) counts[k]++
        }
        val dim = counts.sum()
        val bright = drawn.count { it in Sand.SHADES }
        println("MEASURE the falling sand at night: %d grains' pixels turned down, shares %s; %d at full strength".format(
            dim, counts.map { "%.1f".format(100.0 * it / dim) }, bright
        ))
        assertTrue("no sand at night: $dim", dim > 5_000)
        assertEquals("sand at full strength at night", 0, bright)
        for (k in counts.indices) {
            assertEquals("the shade $k turned down not in its share", Sand.SHARES[k].toDouble(), 100.0 * counts[k] / dim, 5.0)
        }
    }

    /**
     * The plain glass's one colour is what the grains make together from
     * far enough off: their shades averaged by their shares in light —
     * sRGB's curve undone, averaged, put back — worked out again here.
     */
    @Test
    fun `the plain sand is the grains' colour from afar`() {
        fun light(c: Int): Double {
            val v = c / 255.0
            return if (v <= 0.04045) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
        }
        fun code(l: Double): Int = Math.round(255.0 * if (l <= 0.0031308) 12.92 * l else 1.055 * Math.pow(l, 1 / 2.4) - 0.055).toInt()
        val worked = (0..2).map { channel ->
            val shift = 16 - 8 * channel
            code(Sand.SHADES.indices.sumOf { Sand.SHARES[it] * light((Sand.SHADES[it] shr shift) and 0xFF) } / 100.0)
        }
        val made = listOf((Sand.MIDDLE shr 16) and 0xFF, (Sand.MIDDLE shr 8) and 0xFF, Sand.MIDDLE and 0xFF)
        println("MEASURE the plain sand %s, the grains' average in light %s".format(made, worked))
        assertEquals(worked, made)
        assertEquals(0xFF, Sand.MIDDLE ushr 24)
    }

    /**
     * The plain glass, on the home screen and in the notification: its
     * sand the middle shade, and at night that turned down; and with a
     * screen in it instead of glass, the screen is still a screen, in the
     * dial's own colour.
     */
    @Test
    fun `the plain glass pours sand, and its screen stays a screen`() {
        fun glass(theme: ClockTheme, lcd: Boolean): IntArray = pixels(HourglassView(context).apply {
            this.theme = theme
            this.lcd = lcd
            totalMs = 600_000L
            remainingMs = 187_000L
        }, 340, 460, "sand-plain-%08x-%s".format(theme.face, if (lcd) "screen" else "glass"))
        val day = glass(ClockThemes.MIDNIGHT, false)
        val sand = day.count { it == Sand.MIDDLE }
        val accent = day.count { it == ClockThemes.MIDNIGHT.decimal }
        println("MEASURE the plain glass: %d pixels of sand, %d of the accent".format(sand, accent))
        assertTrue("no sand in the plain glass: $sand", sand > 2_000)
        assertEquals("the accent in the plain glass", 0, accent)
        val night = glass(ClockThemes.dim(ClockThemes.MIDNIGHT), false)
        val dimSand = night.count { it == ClockThemes.dimColour(Sand.MIDDLE) }
        assertTrue("no sand turned down at night: $dimSand", dimSand > 2_000)
        assertEquals("sand at full strength at night", 0, night.count { it == Sand.MIDDLE })
        val screen = glass(ClockThemes.MIDNIGHT, true)
        assertTrue("the screen lost its colour", screen.count { it == ClockThemes.MIDNIGHT.decimal } > 500)
        assertEquals("sand on the screen", 0, screen.count { it == Sand.MIDDLE })
    }
}
