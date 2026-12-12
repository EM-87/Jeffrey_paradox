package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The Lumitime: Tamura's clock with no electronics in it, as a mechanism
 * for the face made of digits.
 *
 * Asked for from a phone: segments that light and go out by a sweep, and
 * a psychedelic star made of two radial patterns turning opposite ways,
 * for a second hand — after its classic design, the way the Comet was
 * after its own. The original lit its digits with neon behind a mask and
 * changed them with turning shutters, and out to one side had a spinning
 * star whose moiré showed the seconds going by.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LumitimeTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private fun at(hour: Int, minute: Int, second: Int, ms: Int = 0): Long =
        java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.AUGUST, 27, hour, minute, second)
            set(java.util.Calendar.MILLISECOND, ms)
        }.timeInMillis

    private fun face(seconds: Boolean = true, atMs: Long = at(22, 15, 47)): DigitalClockView =
        DigitalClockView(context).apply {
            theme = ClockThemes.MIDNIGHT
            style = DigitStyle.LUMITIME
            hour24 = true
            showSeconds = seconds
            showDate = false
            this.atMs = atMs
            measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1400, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, 1080, 1400)
        }

    private fun shoot(view: View, name: String? = null): Bitmap {
        val map = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(map))
        if (name != null) {
            val dir = File("build/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT $name ${view.width}x${view.height}")
        }
        return map
    }

    /** How far apart two bearings are, round the short way. */
    private fun between(a: Double, b: Double): Double {
        val d = abs(((a - b) % 360.0 + 360.0) % 360.0)
        return minOf(d, 360.0 - d)
    }

    // ------------------------------------------------------------ the star

    @Test
    fun `the star is where both wheels let the light through, and goes round once a minute`() {
        assertEquals("points", 6, NeonStar.POINTS)
        for (s in listOf(0.0, 7.5, 15.0, 37.5, 59.9)) {
            val rays = NeonStar.rays(s)
            assertEquals(NeonStar.POINTS, rays.size)
            // A point of it where a second hand would be.
            assertTrue("no point at $s seconds", rays.any { between(it, 6.0 * s) < 1e-9 })
            // And the light goes through along the rays and not between
            // them: that is the moiré, made of two wheels that are both
            // half slit everywhere.
            var near = 0
            var nearAll = 0
            var far = 0
            var farAll = 0
            for (tenth in 0 until 3600) {
                val deg = tenth / 10.0
                val gap = rays.minOf { between(it, deg) }
                val lit = NeonStar.through(deg, s)
                if (gap < 5.0) {
                    nearAll++
                    if (lit) near++
                } else if (gap > 25.0) {
                    farAll++
                    if (lit) far++
                }
            }
            println("MEASURE at %.1f s: light through %.0f%% of the way along the rays, %.0f%% well away from them".format(
                s, 100.0 * near / nearAll, 100.0 * far / farAll
            ))
            assertTrue("the rays are dark at $s s", near.toDouble() / nearAll > 0.35)
            assertTrue("between the rays is lit at $s s", far.toDouble() / farAll < 0.12)
        }
        // The wheels turn opposite ways, and much slower than the star.
        assertTrue("the outer wheel goes clockwise", NeonStar.outerAt(10.0) > 0.0)
        assertTrue("the inner wheel goes anticlockwise", NeonStar.innerAt(10.0) < 0.0)
        println("MEASURE the wheels turn %.2f and %.2f degrees a second; the star 6".format(
            NeonStar.outerAt(1.0), NeonStar.innerAt(1.0)
        ))
        assertTrue("a wheel is as quick as the star", abs(NeonStar.outerAt(1.0)) < 1.0 && abs(NeonStar.innerAt(1.0)) < 1.0)
        // And a minute brings each wheel round to a slit for a slit, so the
        // next minute starts where this one did and nothing jumps.
        assertEquals("the outer wheel after a minute", 0.0, NeonStar.outerAt(60.0) % (360.0 / NeonStar.OUTER), 1e-9)
        assertEquals("the inner wheel after a minute", 0.0, abs(NeonStar.innerAt(60.0)) % (360.0 / NeonStar.INNER), 1e-9)
    }

    /** The star as drawn: bright along its rays and dark between them, in the window beside the digits. */
    @Test
    fun `the star is drawn where the seconds were`() {
        val view = face(atMs = at(22, 15, 15))
        val map = shoot(view, "lumitime-quarter-past")
        assertTrue("there is no star among the cells", view.cellsForTest().contains(Cell.Star))
        val key = "t" + view.cellsForTest().indexOf(Cell.Star)
        val box = view.cellDrawnForTest(key)!!
        val cx = box[0] + box[2] / 2f
        val cy = box[1] + box[3] / 2f
        val r = box[2] / 2f * 0.78f
        fun brightness(deg: Double): Int {
            var sum = 0
            for (k in 0 until 7) {
                val d = r * (0.45f + 0.08f * k)
                val a = Math.toRadians(deg)
                val p = map.getPixel((cx + sin(a) * d).toInt(), (cy - cos(a) * d).toInt())
                sum += Color.red(p) + Color.green(p)
            }
            return sum / 7
        }
        // Fifteen seconds: a point at three o'clock, and others every sixty degrees.
        val on = listOf(90.0, 150.0, 210.0, 270.0, 330.0, 30.0).map { brightness(it) }
        val off = listOf(120.0, 180.0, 240.0, 300.0, 0.0, 60.0).map { brightness(it) }
        println("MEASURE the star at a quarter past: %d along its rays, %d between them".format(on.average().toInt(), off.average().toInt()))
        assertTrue("the star's rays are not where a quarter past puts them", on.average() > off.average() * 1.6)
    }

    @Test
    fun `the Lumitime's seconds are its star, and it turns thirty frames a second`() {
        val star = face()
        assertTrue("no star", star.cellsForTest().contains(Cell.Star))
        assertEquals(
            "numbers on the row", 4,
            star.cellsForTest().count { it is Cell.Number }
        )
        assertEquals("a frame every", 33L, star.frameDelayForTest())
        val none = face(seconds = false)
        assertFalse("a star with the seconds off", none.cellsForTest().contains(Cell.Star))
        assertTrue("a star's frames without a star", none.frameDelayForTest() > 33L)
        // The other mechanisms still write their seconds in digits.
        val segments = face().apply { style = DigitStyle.SEGMENT }
        assertFalse("the bars have a star", segments.cellsForTest().contains(Cell.Star))
        assertEquals("the bars' numbers", 6, segments.cellsForTest().count { it is Cell.Number })
    }

    // ------------------------------------------------------------ the neon

    /** Where the bar of the seven that crosses the middle is, in [box]: its two ends. */
    private fun middleBar(box: FloatArray): FloatArray {
        val bar = Segments.bars(Segments.Kind.SEVEN).first { abs(it.y0 - 0.5f) < 0.05f && abs(it.y1 - 0.5f) < 0.05f }
        return floatArrayOf(
            box[0] + bar.x0 * box[2], box[1] + bar.y0 * box[3],
            box[0] + bar.x1 * box[2], box[1] + bar.y1 * box[3]
        )
    }

    /** And the lower left one. */
    private fun lowerLeft(box: FloatArray): FloatArray {
        val bar = Segments.bars(Segments.Kind.SEVEN).filter { abs(it.x0 - it.x1) < 0.05f && it.y0 > 0.45f }
            .minBy { it.x0 }
        return floatArrayOf(
            box[0] + bar.x0 * box[2], box[1] + bar.y0 * box[3],
            box[0] + bar.x1 * box[2], box[1] + bar.y1 * box[3]
        )
    }

    private fun mid(bar: FloatArray): Pair<Int, Int> =
        ((bar[0] + bar[2]) / 2f).toInt() to ((bar[1] + bar[3]) / 2f).toInt()

    @Test
    fun `the neon is orange, hot along its middle and glowing round it`() {
        // 22:15 — the five in the last place has its middle bar lit and
        // its lower left one out.
        val view = face(seconds = false)
        val map = shoot(view, "lumitime-neon")
        val box = view.cellDrawnForTest("t4")!!
        val bar = middleBar(box)
        val (mx, my) = mid(bar)
        val middle = map.getPixel(mx, my)
        // How thick a bar is, found on the picture: lit rows above and below the middle.
        var half = 0
        while (Color.red(map.getPixel(mx, my - half)) > 200) half++
        val body = map.getPixel(mx, my - (half * 0.6f).toInt())
        val glow = map.getPixel(mx, my - half - 4)
        val faceColour = ClockThemes.MIDNIGHT.face
        val off = lowerLeft(box)
        val (ox, oy) = mid(off)
        val unlit = map.getPixel(ox, oy)
        println("MEASURE the neon: middle %06X, body %06X, glow past the edge %06X, an unlit bar %06X, the face %06X".format(
            middle and 0xFFFFFF, body and 0xFFFFFF, glow and 0xFFFFFF, unlit and 0xFFFFFF, faceColour and 0xFFFFFF
        ))
        // Orange: red full, green half of it or less, hardly any blue.
        assertTrue("the body is not orange", Color.red(body) > 230 && Color.green(body) in 70..150 && Color.blue(body) < 80)
        assertTrue("the middle is not hotter than the body", Color.green(middle) > Color.green(body) + 40)
        assertTrue("there is no glow past the bar", Color.red(glow) > Color.red(faceColour) + 25)
        assertTrue("an unlit bar is lit", Color.red(unlit) < 120)
    }

    @Test
    fun `a number changes by a shutter sweeping round it`() {
        // 22:59 to 23:00: in the last place a nine becomes a nought, which
        // puts out the middle bar and lights the lower left one.
        val view = face(seconds = false, atMs = at(22, 59, 59))
        shoot(view)
        view.atMs = at(23, 0, 0)
        val start = shoot(view, "lumitime-sweep-0")
        val box = view.cellDrawnForTest("t4")!!
        val bar = middleBar(box)
        val y = ((bar[1] + bar[3]) / 2f).toInt()
        val left = (bar[0] + (bar[2] - bar[0]) * 0.2f).toInt()
        val right = (bar[0] + (bar[2] - bar[0]) * 0.8f).toInt()
        val (ex, ey) = mid(lowerLeft(box))
        fun lit(map: Bitmap, x: Int, y: Int) = Color.red(map.getPixel(x, y)) > 200
        assertTrue("the nine's middle bar is out at the start", lit(start, left, y) && lit(start, right, y))
        assertFalse("the nought's lower left is lit at the start", lit(start, ex, ey))
        // Half way round: the shutter has crossed the right half, where
        // the nought shows, and not the left, where the nine still does.
        ShadowSystemClock.advanceBy(Duration.ofMillis(270))
        val half = shoot(view, "lumitime-sweep-half")
        println("MEASURE half way round: the middle bar's left %s, its right %s, the lower left %s".format(
            lit(half, left, y), lit(half, right, y), lit(half, ex, ey)
        ))
        assertTrue("half way round, the left of the middle bar went out before the shutter got there", lit(half, left, y))
        assertFalse("half way round, the right of the middle bar is still lit behind the shutter", lit(half, right, y))
        assertFalse("half way round, the lower left is lit before the shutter got there", lit(half, ex, ey))
        // And round: the nought.
        ShadowSystemClock.advanceBy(Duration.ofMillis(400))
        val done = shoot(view)
        assertFalse("the middle bar is still lit", lit(done, left, y) || lit(done, right, y))
        assertTrue("the lower left is not lit", lit(done, ex, ey))
    }

    /**
     * At night the neon is turned down with the rest of the face; and the
     * day beside the date is a number, as it is on the bars, because a
     * display that lights numbers cannot spell THU.
     */
    @Test
    fun `at night the neon is turned down, and the day is a number`() {
        fun brightest(view: DigitalClockView, key: String = "t4"): Int {
            val map = shoot(view)
            val box = view.cellDrawnForTest(key)!!
            var most = 0
            for (y in box[1].toInt() until (box[1] + box[3]).toInt()) for (x in box[0].toInt() until (box[0] + box[2]).toInt()) {
                most = maxOf(most, Color.red(map.getPixel(x, y)))
            }
            return most
        }
        val day = brightest(face(seconds = false))
        val night = brightest(face(seconds = false).apply { theme = ClockThemes.dim(ClockThemes.MIDNIGHT) })
        println("MEASURE the neon's brightest red: $day by day, $night at night")
        assertTrue("the neon is not turned down at night", night < day * 0.45)
        // And the star with it: its window is the fifth cell.
        val starDay = brightest(face(), "t5")
        val starNight = brightest(face().apply { theme = ClockThemes.dim(ClockThemes.MIDNIGHT) }, "t5")
        println("MEASURE the star's brightest red: $starDay by day, $starNight at night")
        assertTrue("the star is not turned down at night", starNight < starDay * 0.45)

        val dated = face(seconds = false).apply {
            showDate = true
            showWeekday = true
        }
        val datedMap = shoot(dated, "lumitime-dated")
        // The twenty-seventh of August 2026 is a Thursday: the fourth day.
        assertEquals("the day of the week", "4", dated.weekdayDrawnForTest())
        // And it is neon like the rest: its middle bar hotter than its body.
        val day4 = dated.cellDrawnForTest("w")!!
        val (dx, dy) = mid(middleBar(day4))
        var half = 0
        while (Color.red(datedMap.getPixel(dx, dy - half)) > 200) half++
        val core = datedMap.getPixel(dx, dy)
        val body = datedMap.getPixel(dx, dy - (half * 0.6f).toInt())
        println("MEASURE the four of Thursday: middle %06X, body %06X".format(core and 0xFFFFFF, body and 0xFFFFFF))
        assertTrue("the day is not lit as neon", Color.green(core) > Color.green(body) + 30)
    }

    /** The neon's digits keep the proportions of the display they are lamps behind. */
    @Test
    fun `the neon digits are the seven bars' shape`() {
        val view = face(seconds = false)
        shoot(view)
        val box = view.cellDrawnForTest("t4")!!
        println("MEASURE a neon digit is %.4f as wide as it is tall; the seven bars' display %.4f".format(
            box[2] / box[3], Segments.aspect(Segments.Kind.SEVEN)
        ))
        assertEquals("a neon digit's proportions", Segments.aspect(Segments.Kind.SEVEN), box[2] / box[3], 0.002f)
    }

    // ------------------------------------------------------------ the list

    @Test
    fun `it is offered with the other mechanisms, in both languages`() {
        assertEquals(DigitStyle.LUMITIME, DigitStyle.of("lumitime"))
        val res = context.resources
        val values = res.getStringArray(R.array.digit_style_values)
        assertTrue("not on the list", values.contains("lumitime"))
        assertEquals(values.size, res.getStringArray(R.array.digit_style_entries).size)
        val spanish = android.content.res.Configuration(res.configuration).apply {
            setLocale(java.util.Locale("es"))
        }
        val es = context.createConfigurationContext(spanish).resources.getStringArray(R.array.digit_style_entries)
        assertEquals("the Spanish list", values.size, es.size)
        assertTrue("the Spanish list does not name it", es.any { it.contains("Lumitime") })
    }
}
