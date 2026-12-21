package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * "Hay problemas de renderizado en su reloj mundial" — the cards'. The
 * cities' names are written right-aligned against their times, and the
 * same ink then wrote the times with the alignment still on: every digit
 * on every small card stood with its right edge at the card's middle, half
 * of it cut off by the card's left edge — Tokyo's 03:19 read ") 3 :1 9".
 * Measured as where each digit's ink is across its own cell: in the
 * middle, on the cards, the type and the drums alike.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CityCardsTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val w = 1233
    private val h = 2673

    private val cities = listOf(WorldClocks.City("Asia/Tokyo"), WorldClocks.City("America/Lima"), WorldClocks.City("Australia/Sydney"))

    private fun at(hour: Int, minute: Int): Long = java.util.Calendar.getInstance().apply {
        set(2026, java.util.Calendar.AUGUST, 27, hour, minute, 30)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Whether a pixel is the digits' ink: midnight's cyan, at any strength worth counting. */
    private fun inked(p: Int): Boolean = Color.blue(p) > 110 && Color.green(p) > 110 && Color.red(p) < 110

    @Test
    fun `the cities' digits stand in the middle of their cells`() {
        val sheet = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val row = IntArray(w)
        for (style in listOf(DigitStyle.CARD, DigitStyle.PLAIN, DigitStyle.ROLLER)) {
            val view = DigitalClockView(context).apply {
                theme = ClockThemes.MIDNIGHT
                this.style = style
                hour24 = true
                this.cities = this@CityCardsTest.cities
                atMs = at(18, 19)
                measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                layout(0, 0, w, h)
            }
            sheet.eraseColor(0xFF10121A.toInt())
            view.draw(Canvas(sheet))
            val dir = File("build/screenshots").apply { mkdirs() }
            File(dir, "city-cells-${style.name.lowercase()}.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
            var worst = 0f
            for (city in cities) {
                var i = 0
                while (true) {
                    val box = view.cellDrawnForTest("w${city.tzId}$i") ?: break
                    i++
                    val (x, top, cw, ch) = box
                    var sum = 0.0
                    var n = 0
                    for (y in top.toInt() until (top + ch).toInt()) {
                        sheet.getPixels(row, 0, w, 0, y, w, 1)
                        for (px in x.toInt().coerceAtLeast(0) until (x + cw).toInt().coerceAtMost(w)) {
                            if (inked(row[px])) { sum += px + 0.5; n++ }
                        }
                    }
                    if (n == 0) continue
                    val off = (sum / n - (x + cw / 2f)).toFloat() / cw
                    worst = maxOf(worst, Math.abs(off))
                    assertTrue("$style: ${city.name}'s cell $i has its ink %.2f of a cell from its middle".format(off), Math.abs(off) < 0.12f)
                }
                assertNotNull("$style: no cells drawn for ${city.name}", view.cellDrawnForTest("w${city.tzId}0"))
            }
            println("MEASURE $style: the cities' ink at worst %.3f of a cell from the middle of its cell".format(worst))
        }
    }

    /**
     * The names are a caption, in the caption's type, whatever face the
     * digits beside them are printed in, and a column justified to its
     * right edge, a gutter short of the times. The time of the first city
     * left the digits' face on the ink, and its centring too: the second
     * city's name was written in the face the owner chose for the numbers,
     * and centred on the column's edge, half of it over the gutter and the
     * hours.
     */
    @Test
    fun `the cities' names keep their own type whatever the digits are printed in`() {
        val sheet = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val row = IntArray(w)
        val ground = 0xFF10121A.toInt()
        fun names(face: DigitLook.Print): List<Int> {
            val ends = ArrayList<Float>()
            val view = DigitalClockView(context).apply {
                theme = ClockThemes.MIDNIGHT
                style = DigitStyle.PLAIN
                printFace = face
                hour24 = true
                this.cities = this@CityCardsTest.cities
                atMs = at(18, 19)
                measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                layout(0, 0, w, h)
            }
            sheet.eraseColor(ground)
            view.draw(Canvas(sheet))
            File(File("build/screenshots").apply { mkdirs() }, "city-names-${face.key}.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return cities.map { city ->
                val (x0, top, _, ch) = view.cellDrawnForTest("w${city.tzId}0")!!
                var from = Int.MAX_VALUE
                var to = -1
                for (y in top.toInt() until (top + ch).toInt()) {
                    sheet.getPixels(row, 0, w, 0, y, w, 1)
                    for (px in 0 until x0.toInt()) {
                        val p = row[px]
                        val apart = maxOf(Math.abs(Color.red(p) - Color.red(ground)), Math.abs(Color.green(p) - Color.green(ground)), Math.abs(Color.blue(p) - Color.blue(ground)))
                        if (apart > 40) { from = minOf(from, px); to = maxOf(to, px) }
                    }
                }
                assertTrue("${face.key}: no name written for ${city.name}", to >= from)
                // A gutter is 0.55 of a city's digit high; at least most of
                // it is left between the name's last letter and the time.
                assertTrue(
                    "${face.key}: ${city.name}'s name ends %.2f of a digit before its time".format((x0 - to) / ch),
                    x0 - to > 0.4f * ch
                )
                ends += (to + 1) / ch
                to - from + 1
            }.also {
                val spread = ends.max() - ends.min()
                println("MEASURE ${face.key}: the names' right edges within %.3f of a digit".format(spread))
                assertTrue("${face.key}: the names end %.2f of a digit apart".format(spread), spread < 0.1f)
            }
        }
        val bold = names(DigitLook.Print.BOLD)
        val mono = names(DigitLook.Print.MONO)
        println("MEASURE names' ink widths, digits in bold $bold, in monospace $mono")
        for ((i, city) in cities.withIndex()) {
            assertTrue(
                "${city.name}'s name is ${bold[i]} px wide beside bold digits and ${mono[i]} px beside monospace ones",
                Math.abs(bold[i] - mono[i]) <= 1
            )
        }
    }
}
