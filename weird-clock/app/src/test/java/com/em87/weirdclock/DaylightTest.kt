package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Two bars of a drawn display never touch on the glass.
 *
 * "Cuida también que los segmentos no se fusionen (lo digo sobre todo por
 * el modo vertical y los segmentos romanos)." Two things were closing the
 * daylight. Rome's module is drawn with a fifth of a bar between its
 * pieces, which on a rail a hundred and fifteen pixels tall — the date on
 * the panel, upright — is under two pixels, and two antialiased edges two
 * pixels apart share the pixel between them. And the heavy weight widened
 * every bar by moving its vertices off its own axis, ends included, so on
 * Rome the corners of the X ran into each other at any size at all.
 *
 * Measured on the glass rather than on the arithmetic: each bar painted on
 * its own, and for every pair, whether some pixel one of them touches is
 * the same as, or beside, a pixel the other touches. A pair that passes has
 * at least one pixel of nothing between them, which is the least a display
 * can have and still be a display.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DaylightTest {

    private class Ink(val alpha: IntArray, val width: Int)

    private fun ink(kind: Segments.Kind, bit: Int, height: Float, weight: Float): Ink {
        val cell = height * Segments.aspect(kind)
        val pad = (height * 0.25f).toInt() + 4
        val w = (cell + 2 * pad).toInt()
        val h = (height + 2 * pad).toInt()
        val map = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val painter = SegmentPainter().also {
            it.weight = weight
            it.ghosts = false
        }
        // Off the pixel grid on purpose: a bar that only clears its
        // neighbour when its edges happen to land on whole pixels is not
        // clearing it.
        painter.row(
            Canvas(map), kind, intArrayOf(bit), pad + 0.37f, pad + 0.21f,
            cell, height, Color.WHITE, Color.WHITE
        )
        val px = IntArray(w * h)
        map.getPixels(px, 0, w, 0, 0, w, h)
        return Ink(IntArray(px.size) { px[it] ushr 24 }, w)
    }

    private fun touch(a: Ink, b: Ink): Boolean {
        val w = a.width
        val h = a.alpha.size / w
        for (y in 0 until h) for (x in 0 until w) {
            if (a.alpha[y * w + x] == 0) continue
            if (b.alpha[y * w + x] != 0) return true
            if (x > 0 && b.alpha[y * w + x - 1] != 0) return true
            if (x < w - 1 && b.alpha[y * w + x + 1] != 0) return true
            if (y > 0 && b.alpha[(y - 1) * w + x] != 0) return true
            if (y < h - 1 && b.alpha[(y + 1) * w + x] != 0) return true
        }
        return false
    }

    private fun fused(kind: Segments.Kind, height: Float, weight: Float): List<String> {
        val bars = Segments.bars(kind)
        val inks = bars.map { ink(kind, it.bit, height, weight) }
        val out = ArrayList<String>()
        for (i in bars.indices) for (j in i + 1 until bars.size) {
            if (touch(inks[i], inks[j])) out += "${bars[i].bit}/${bars[j].bit}"
        }
        return out
    }

    private fun check(kind: Segments.Kind, heights: List<Float>) {
        val bad = ArrayList<String>()
        for (weight in listOf(0.70f, 1f, 1.45f)) for (height in heights) {
            val pairs = fused(kind, height, weight)
            println("MEASURE daylight $kind weight $weight height $height fused ${pairs.size} $pairs")
            if (pairs.isNotEmpty()) bad += "$kind at $height px, weight $weight: $pairs"
        }
        assertTrue("bars touch: $bad", bad.isEmpty())
    }

    /**
     * Rome's module: the date rails on the panel, upright and lying down,
     * and the size the date takes on a dial.
     */
    @Test
    fun `rome keeps its daylight upright, lying down and on a dial`() {
        check(Segments.Kind.SIXTEEN, listOf(60f, 115f, 250f))
    }

    /**
     * The Comet's nine: small seconds upright, the main digits upright,
     * and the digits lying down.
     */
    @Test
    fun `the comet keeps its daylight at every size the panel draws it`() {
        check(Segments.Kind.NINE, listOf(70f, 130f, 265f, 555f))
    }
}
