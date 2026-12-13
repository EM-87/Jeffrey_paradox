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

    private fun save(map: Bitmap, name: String) {
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT $name ${map.width}x${map.height}")
    }

    // ------------------------------------------------------------ the star

    /**
     * The star alone, [ms] on the clock, in a window [STAR_R] across
     * about the middle of a square [STAR_SIDE] wide: or one of its discs
     * alone, all its slots lit, when [part] says which.
     */
    private fun star(ms: Long, part: NeonStar.Part? = null): Bitmap {
        val map = Bitmap.createBitmap(STAR_SIDE, STAR_SIDE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(map)
        canvas.drawColor(Color.BLACK)
        val c = STAR_SIDE / 2f
        if (part == null) NeonStar.draw(canvas, c, c, STAR_R, ms, NEON, NeonStar.Scratch())
        else NeonStar.drawPartForTest(canvas, c, c, STAR_R, ms, part)
        return map
    }

    /** The red in [map] at [r] window radii out on the bearing [deg], clockwise from twelve. */
    private fun redAt(map: Bitmap, r: Double, deg: Double): Int {
        val c = STAR_SIDE / 2.0
        val a = Math.toRadians(deg)
        return Color.red(map.getPixel((c + sin(a) * r * STAR_R).toInt(), (c - cos(a) * r * STAR_R).toInt()))
    }

    /** How many separate runs of light a circle [r] radii out crosses, a tenth of a degree at a time. */
    private fun runs(map: Bitmap, r: Double): Int {
        var count = 0
        var was = redAt(map, r, -0.1) > 60
        for (tenth in 0 until 3600) {
            val on = redAt(map, r, tenth / 10.0) > 60
            if (on && !was) count++
            was = on
        }
        return count
    }

    /** Where the light between [from] and [to] radii out leans, as a bearing clockwise from twelve. */
    private fun leans(map: Bitmap, from: Double, to: Double): Double {
        val c = STAR_SIDE / 2.0
        var sx = 0.0
        var sy = 0.0
        for (y in 0 until STAR_SIDE) for (x in 0 until STAR_SIDE) {
            val dx = (x + 0.5 - c) / STAR_R
            val dy = (y + 0.5 - c) / STAR_R
            val r = kotlin.math.hypot(dx, dy)
            if (r < from || r > to) continue
            val v = Color.red(map.getPixel(x, y)).toDouble()
            val a = kotlin.math.atan2(dx, -dy)
            sx += v * sin(a)
            sy += v * cos(a)
        }
        return (Math.toDegrees(kotlin.math.atan2(sx, sy)) + 360.0) % 360.0
    }

    /** The mean red between [from] and [to] radii out. */
    private fun meanRed(map: Bitmap, from: Double, to: Double): Double {
        val c = STAR_SIDE / 2.0
        var sum = 0.0
        var n = 0
        for (y in 0 until STAR_SIDE) for (x in 0 until STAR_SIDE) {
            val r = kotlin.math.hypot((x + 0.5 - c) / STAR_R, (y + 0.5 - c) / STAR_R)
            if (r < from || r >= to) continue
            sum += Color.red(map.getPixel(x, y))
            n++
        }
        return sum / n
    }

    /**
     * "Ya he visto el diseño de Lumitime que has hecho y te aporto sobre
     * todo el patrón de la estrella, son dos discos." From the photographs:
     * the disc that turns has sixteen slots shaped like tears, thin at the
     * hub and round at the end, long and short by turns; the plate it
     * turns over has the same kind of slots, narrower, long and short by
     * turns too — fourteen of them, which is what puts two bright sides
     * on the star, opposite each other, as in the photograph of it lit.
     * The slots run straight out over the outer part and curl round as
     * they come in to the hub, one way on the disc and the other on the
     * plate.
     */
    @Test
    fun `the star is two discs, sixteen slots turning over a plate of fourteen`() {
        val disc = star(0L, NeonStar.Part.DISC)
        val plate = star(0L, NeonStar.Part.PLATE)
        save(disc, "lumitime-disc")
        save(plate, "lumitime-plate")
        val counts = listOf(runs(disc, 0.93), runs(disc, 0.70), runs(plate, 0.93), runs(plate, 0.70))
        println("MEASURE slots crossed at the long ends and at the short ones: the disc %d and %d, the plate %d and %d".format(
            counts[0], counts[1], counts[2], counts[3]
        ))
        assertEquals("the disc's long slots", 8, counts[0])
        assertEquals("the disc's slots, long and short", 16, counts[1])
        assertEquals("the plate's long slots", 7, counts[2])
        assertEquals("the plate's slots, long and short", 14, counts[3])
        // The curl: the long slot whose end is nearest twelve, followed in
        // to three tenths of the way, has come round — clockwise on the
        // disc, back on the plate. Where a slot crosses a circle is the
        // middle of its light there, looked for near where it was a little
        // further out.
        fun swing(map: Bitmap): Double {
            fun middle(r: Double, near: Double, within: Double): Double {
                var sum = 0.0
                var weight = 0.0
                var tenth = ((near - within) * 10).toInt()
                while (tenth <= ((near + within) * 10).toInt()) {
                    val deg = tenth / 10.0
                    val red = redAt(map, r, deg).toDouble()
                    sum += red * deg
                    weight += red
                    tenth++
                }
                return sum / weight
            }
            val end = middle(0.93, 0.0, 20.0)
            var at = end
            var r = 0.93
            while (r > 0.3) {
                r -= 0.01
                at = middle(r, at, 6.0)
            }
            return at - end
        }
        // Where a strip curls it keeps its width across itself, so a circle
        // crossing it slantwise cuts it longer: 0.034 of a radius wide,
        // leaning 19.3° off straight out at 0.3 (atan(0.3·2·0.7·0.5/0.6)),
        // the circle crosses 0.034/cos 19.3° of it — 9.37 pixels here.
        // The long slot at twelve, alone between its neighbours there.
        val lean = Math.toDegrees(NeonStar.curl(0.30))
        var chord = 0.0
        var tenth = ((lean - 10.0) * 100).toInt()
        while (tenth <= ((lean + 10.0) * 100).toInt()) {
            chord += redAt(disc, 0.30, tenth / 100.0) / 255.0 * (0.01 * Math.PI / 180.0 * 0.30 * STAR_R)
            tenth++
        }
        println("MEASURE a strip crossed at 0.3: %.2f pixels of it (9.37 by its width and lean)".format(chord))
        assertEquals("a curling strip does not keep its width", 9.37, chord, 0.25)
        // And from the ring out it widens towards its round end, a little
        // at first and then more — as the 1.3th power of the way from 0.45
        // to the end at 0.93, from 0.034 across to the end's 0.144: at
        // 0.7, 0.034 + 0.110·(0.25/0.48)^1.3 = 0.081 of a radius, 21.1
        // pixels.
        var across = 0.0
        tenth = -800
        while (tenth <= 800) {
            across += redAt(disc, 0.70, tenth / 100.0) / 255.0 * (0.01 * Math.PI / 180.0 * 0.70 * STAR_R)
            tenth++
        }
        println("MEASURE the long slot across at 0.7: %.2f pixels (21.1 by its shape)".format(across))
        assertEquals("the slot does not widen as it should", 21.1, across, 1.0)
        val discSwing = swing(disc)
        val plateSwing = swing(plate)
        println("MEASURE from the end of a long slot in to 0.3: the disc's turns %+.1f degrees, the plate's %+.1f".format(discSwing, plateSwing))
        assertTrue("the disc's slots do not curl", discSwing > 5.0)
        assertTrue("the plate's slots do not curl", plateSwing < -5.0)
    }

    /**
     * The disc crawls — once round in eight minutes, three quarters of a
     * degree a second — and the star's bright side, where the disc's long
     * slots come over the plate's, goes round sixty times as fast as it
     * does: once a minute, at twelve on the minute. Two slots a minute
     * bring the disc back to the same place on its pattern, so every
     * minute is the same as the last.
     */
    @Test
    fun `the bright side of the star goes round with the seconds`() {
        assertEquals("the disc in a second", 0.75, NeonStar.discAt(1_000L) - NeonStar.discAt(0L), 1e-9)
        assertEquals("the disc in a minute", 45.0, NeonStar.discAt(60_000L) - NeonStar.discAt(0L), 1e-9)
        val base = at(22, 15, 0)
        var worst = 0.0
        for (s in 0 until 60 step 5) {
            val ms = base + s * 1_000L
            val points = leans(star(ms), 0.86, 1.0)
            val off = abs(((points - 6.0 * s) % 360.0 + 540.0) % 360.0 - 180.0)
            worst = maxOf(worst, off)
            println("MEASURE at %2d s the star's long rays lean to %.1f degrees (the seconds at %.0f)".format(s, points, 6.0 * s))
            assertTrue("at $s s the star leans to $points", off < 8.0)
        }
        println("MEASURE the bright side is never more than %.1f degrees off the seconds".format(worst))
        // A minute on, and seven, the same picture.
        val now = star(base + 20_000L)
        for (later in listOf(60_000L, 420_000L)) {
            val then = star(base + 20_000L + later)
            var differ = 0
            for (y in 0 until STAR_SIDE) for (x in 0 until STAR_SIDE) {
                if (abs(Color.red(now.getPixel(x, y)) - Color.red(then.getPixel(x, y))) > 8) differ++
            }
            println("MEASURE %d minutes on, %d pixels of the star differ".format(later / 60_000L, differ))
            assertTrue("a minute does not bring the star back", differ < STAR_SIDE * STAR_SIDE / 500)
        }
    }

    /**
     * What the photograph of it lit shows, from the middle out: a burst of
     * small petals round the hub, where slots of the two discs cross at an
     * angle near the middle; a dark ring, where they are too thin to meet;
     * and the rays — every slot of the disc there, dim where the plate is
     * shut behind it and bright where the plate's slots meet it.
     */
    @Test
    fun `petals round the hub, a dark ring, and every slot a ray`() {
        val base = at(22, 15, 0)
        for (s in listOf(0, 13, 27, 44)) {
            val map = star(base + s * 1_000L)
            save(map, "lumitime-star-${s}s")
            // Over what is round the star, as in the photograph, whose
            // ring is 2.2 times darker than its petals over the backdrop.
            val round = meanRed(map, 1.05, 1.15)
            val petals = meanRed(map, 0.12, 0.34) - round
            val ring = meanRed(map, 0.40, 0.50) - round
            println("MEASURE at %d s over what is round the star (%.1f): petals %.1f, the ring %.1f".format(s, round, petals, ring))
            assertTrue("at $s s the ring is not darker than the petals", petals > ring * 1.8)
            // Each of the disc's sixteen slots, at the round end.
            val disc = NeonStar.discAt(base + s * 1_000L)
            val ends = (0 until 16).map { k ->
                val long = k % 2 == 0
                val r = if (long) 0.93 else 0.70
                val bearing = disc + k * 22.5
                redAt(map, r, bearing)
            }
            println("MEASURE at %d s the slots' ends: %s".format(s, ends.joinToString(" ")))
            assertTrue("at $s s a slot of the disc is dark: $ends", ends.min() > 12)
            assertTrue("at $s s the plate makes no bright side: $ends", ends.max() > ends.min() * 3)
            // And the thin strips, curling in, show nothing of their own:
            // along each slot's line inside the ring only what crosses it.
            val strips = (0 until 16).map { k ->
                redAt(map, 0.38, disc + k * 22.5 + Math.toDegrees(NeonStar.curl(0.38)))
            }.sorted()
            println("MEASURE at %d s along the strips inside the ring: %s".format(s, strips.joinToString(" ")))
            assertTrue("at $s s the thin strips show: $strips", strips[8] < 15)
        }
    }

    /**
     * The petals move with the disc, slowly — they are where its slots
     * cross the plate's, and it turns three quarters of a degree a second
     * — so a quarter of a minute on, a third of a slot, the burst round
     * the hub is another.
     */
    @Test
    fun `the petals move as the disc turns`() {
        val base = at(22, 15, 0)
        val now = star(base + 10_000L)
        val then = star(base + 25_000L)
        val c = STAR_SIDE / 2.0
        var lit = 0
        var moved = 0
        for (y in 0 until STAR_SIDE) for (x in 0 until STAR_SIDE) {
            val r = kotlin.math.hypot((x + 0.5 - c) / STAR_R, (y + 0.5 - c) / STAR_R)
            if (r < 0.10 || r > 0.36) continue
            val a = Color.red(now.getPixel(x, y))
            val b = Color.red(then.getPixel(x, y))
            if (maxOf(a, b) < 120) continue
            lit++
            if (abs(a - b) > 60) moved++
        }
        println("MEASURE in a quarter of a minute, %d of %d lit pixels among the petals changed".format(moved, lit))
        assertTrue("the petals stand still", moved > lit / 5)
    }

    /**
     * The light glows in the glass past its own edges, and the bead the
     * disc turns on catches the lamp in the middle. On the minute the long
     * slot at twelve lies over the plate's, a whole ray: four hundredths
     * of a radius past its edge there is only the glow. The glow is the
     * ray's own light spread — two fifths of it, by a Gaussian of 0.045 of
     * a radius — so the ray keeps most of its brightness along its middle
     * (worked out: 0.6 + 0.4·erf(0.047/(0.045·√2)) of the lamp, 225 of
     * 255) and puts some past its edge (0.4·½(erf(0.134/(0.045·√2)) −
     * erf(0.04/(0.045·√2))) of it, 19).
     */
    @Test
    fun `the light glows past its edges, and the bead in the middle is lit`() {
        val map = star(at(22, 15, 0))
        val middle = redAt(map, 0.80, 0.0)
        val past = redAt(map, 0.80, Math.toDegrees(kotlin.math.asin(0.087 / 0.80)))
        val bead = redAt(map, 0.0, 0.0)
        println("MEASURE the ray at twelve: %d along its middle, %d past its edge; the bead %d".format(middle, past, bead))
        assertTrue("the ray's middle is not near the lamp's brightness: $middle", middle in 205..245)
        assertTrue("no glow past the ray's edge: $past", past in 10..40)
        assertTrue("the bead is dark: $bead", bead > 200)
    }

    /** The star as drawn in the clock: its bright side where the seconds are. */
    @Test
    fun `the star is drawn where the seconds were`() {
        val view = face(atMs = at(22, 15, 15))
        val map = shoot(view, "lumitime-quarter-past")
        assertTrue("there is no star among the cells", view.cellsForTest().contains(Cell.Star))
        val key = "t" + view.cellsForTest().indexOf(Cell.Star)
        val box = view.cellDrawnForTest(key)!!
        val cx = box[0] + box[2] / 2.0
        val cy = box[1] + box[3] / 2.0
        val r = box[2] / 2.0 * 0.78
        var sx = 0.0
        var sy = 0.0
        for (y in (cy - r).toInt()..(cy + r).toInt()) for (x in (cx - r).toInt()..(cx + r).toInt()) {
            val dx = (x + 0.5 - cx) / r
            val dy = (y + 0.5 - cy) / r
            val d = kotlin.math.hypot(dx, dy)
            if (d < 0.86 || d > 1.0) continue
            val v = Color.red(map.getPixel(x, y)).toDouble()
            val a = kotlin.math.atan2(dx, -dy)
            sx += v * sin(a)
            sy += v * cos(a)
        }
        val points = (Math.toDegrees(kotlin.math.atan2(sx, sy)) + 360.0) % 360.0
        println("MEASURE the star at a quarter past leans to %.1f degrees".format(points))
        assertTrue("the star's bright side is not where a quarter past puts it: $points", abs(points - 90.0) < 10.0)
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

    /**
     * The star's light goes no further than [NeonStar.REACH] of its
     * window, and as far as that, as it comes round: the furthest pixel
     * lit at all over a minute, twenty-four moments of it, in which the
     * disc turns past one long slot to the next. The row the star ends
     * is laid out to there.
     */
    @Test
    fun `the star's light reaches as far as the row is laid out to, and no further`() {
        val size = 800
        val r = 200f
        val scratch = NeonStar.Scratch()
        var most = 0.0
        for (k in 0 until 24) {
            val map = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(map)
            c.drawColor(Color.BLACK)
            NeonStar.draw(c, size / 2f, size / 2f, r, 1_786_000_000_000L + k * 2_500L, DigitalClockView.NEON, scratch)
            for (y in 0 until size) for (x in 0 until size) {
                val p = map.getPixel(x, y)
                if (maxOf(Color.red(p), Color.green(p), Color.blue(p)) == 0) continue
                most = maxOf(most, Math.hypot(x + 0.5 - size / 2.0, y + 0.5 - size / 2.0))
            }
        }
        println("MEASURE the furthest the star's light goes over a minute: %.3f of its window, laid out to %.3f".format(most / r, NeonStar.REACH))
        assertTrue("the star's light goes past where its row ends: ${most / r}", most <= NeonStar.REACH * r + 1.0)
        assertTrue("the star's row ends a long way past its light: ${most / r}", most >= (NeonStar.REACH - 0.03) * r)
    }

    private companion object {
        const val STAR_SIDE = 600
        const val STAR_R = 260f
        val NEON = 0xFFFF6A1A.toInt()
    }
}
