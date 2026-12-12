package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * The Comet's nine as they come out on the glass: curves that are curves,
 * and a colon the size of the strokes beside it.
 *
 * "Los segmentos de este modo están algo poligonados, y el segmento
 * inferior tiene una especie de cuña en la base que parece un glich
 * gráfico." The drawing's arcs had been handed over as polygons — walked
 * at thirty and sixty degrees a step round the tips and the floor's
 * bulge — and the painter joined the dots with straight lines. The wedge
 * is the floor's outer edge doing that three times in a row.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CometShapeTest {

    /**
     * The floor's outer edge bends; it does not break.
     *
     * Painted alone at six hundred pixels, and read row by row: where the
     * leftmost ink is, to a fraction of a pixel out of the edge pixel's
     * coverage. A curve's position changes its slope a little every row;
     * a polygon keeps its slope and then changes it all at once at a
     * vertex, and the second difference of the edge — taken over four
     * rows, so the coverage's own rounding stays out of it — is where
     * that shows. The rows are the steep part of the bulge, between the
     * cut at its top and the turn into the bottom rail, where the
     * wedge was.
     */
    @Test
    fun `the floor's outer edge has no corner in it`() {
        val k = Segments.Kind.NINE
        val h = 600f
        val cell = h * Segments.aspect(k)
        val w = (cell + 200).toInt()
        val map = Bitmap.createBitmap(w, (h + 200).toInt(), Bitmap.Config.ARGB_8888)
        val painter = SegmentPainter().also { it.ghosts = false }
        painter.row(Canvas(map), k, intArrayOf(Segments.FLOOR), 100.37f, 100.21f, cell, h, Color.WHITE, Color.WHITE)
        val from = (100 + h * 0.878f).toInt()
        val to = (100 + h * 0.955f).toInt()
        val edge = DoubleArray(to - from + 1)
        for (y in from..to) {
            var x = 0
            while (x < w && (map.getPixel(x, y) ushr 24) == 0) x++
            val cover = (map.getPixel(x, y) ushr 24) / 255.0
            edge[y - from] = x + (1.0 - cover)
        }
        val s = 4
        var worst = 0.0
        for (i in s until edge.size - s) {
            val d2 = (edge[i + s] - 2 * edge[i] + edge[i - s]) / (s * s)
            worst = maxOf(worst, abs(d2))
        }
        println("MEASURE floor edge worst second difference %.4f px per row squared".format(worst))
        assertTrue("the floor's edge breaks: %.4f".format(worst), worst < 0.06)
    }

    /**
     * The colon's lamps are no wider than the widest stroke of the digit
     * beside them.
     *
     * "Tiene un doble punto de colon tremendamente grande, proporciónalos,
     * aunque en modo vertical también están desproporcionados." They were
     * a hundred and fifty-one thousandths of a digit across — nearly twice
     * the broadest piece of metal on the display, and five times its pen.
     * Measured on the glass: the two round blobs between the hours and
     * the minutes, against the height of the ink of the digits.
     */
    @Test
    fun `the colon is the size of the metal beside it`() {
        for ((w, h) in listOf(2340 to 900, 1080 to 1400)) {
            val v = DigitalClockView(ApplicationProvider.getApplicationContext()).apply {
                theme = ClockThemes.MIDNIGHT
                style = DigitStyle.COMET
                hour24 = true
                showSeconds = false
                showDate = false
                atMs = java.util.Calendar.getInstance().apply { set(2026, 7, 27, 20, 58, 9) }.timeInMillis
                measure(
                    View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
                )
                layout(0, 0, w, h)
            }
            val map = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(map))
            val (dots, inkTall) = lamps(map)
            val ratio = dots.average() / inkTall
            println("MEASURE colon ${w}x$h dots $dots ink $inkTall ratio %.4f".format(ratio))
            assertTrue("found ${dots.size} lamps", dots.size == 2)
            assertTrue("the colon is %.4f of a digit".format(ratio), ratio in 0.050..0.090)
        }
    }

    // The lit pixels, split into blobs; the two round ones are the lamps
    // and everything else is the digits.
    private fun lamps(map: Bitmap): Pair<List<Double>, Int> {
        val w = map.width
        val h = map.height
        val px = IntArray(w * h)
        map.getPixels(px, 0, w, 0, 0, w, h)
        val lit = BooleanArray(px.size) {
            val c = px[it]
            Color.green(c) > 160 && Color.blue(c) > 160 && Color.red(c) < 120
        }
        val seen = BooleanArray(px.size)
        val dots = ArrayList<Double>()
        var top = h
        var bottom = 0
        val stack = IntArray(px.size)
        for (start in px.indices) {
            if (!lit[start] || seen[start]) continue
            var n = 0
            var sp = 0
            stack[sp++] = start
            seen[start] = true
            var x0 = w; var x1 = 0; var y0 = h; var y1 = 0
            while (sp > 0) {
                val p = stack[--sp]
                n++
                val x = p % w
                val y = p / w
                x0 = minOf(x0, x); x1 = maxOf(x1, x); y0 = minOf(y0, y); y1 = maxOf(y1, y)
                for (q in intArrayOf(p - 1, p + 1, p - w, p + w)) {
                    if (q < 0 || q >= px.size || seen[q] || !lit[q]) continue
                    if ((q == p - 1 || q == p + 1) && q / w != y) continue
                    seen[q] = true
                    stack[sp++] = q
                }
            }
            val bw = x1 - x0 + 1
            val bh = y1 - y0 + 1
            val round = abs(bw - bh) <= 2 && n > 0.70 * Math.PI / 4 * bw * bh && n > 30
            if (round) dots += (bw + bh) / 2.0 else if (n > 30) {
                top = minOf(top, y0)
                bottom = maxOf(bottom, y1)
            }
        }
        return dots to (bottom - top + 1)
    }
}
