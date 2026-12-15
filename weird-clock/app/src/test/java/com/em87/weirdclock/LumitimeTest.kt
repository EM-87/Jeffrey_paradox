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
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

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

    /**
     * How much of the pixel round the point ([x], [y]) of [map] is lit,
     * out of one, read between the four pixels round it — as a picture's
     * light is between its samples — for where an edge is to a fraction
     * of a pixel.
     */
    private fun litNear(map: Bitmap, x: Double, y: Double): Double {
        val x0 = floor(x - 0.5).toInt()
        val y0 = floor(y - 0.5).toInt()
        val fx = x - 0.5 - x0
        val fy = y - 0.5 - y0
        fun at(px: Int, py: Int) = Color.red(map.getPixel(px, py)) / 255.0
        return (1 - fy) * ((1 - fx) * at(x0, y0) + fx * at(x0 + 1, y0)) +
            fy * ((1 - fx) * at(x0, y0 + 1) + fx * at(x0 + 1, y0 + 1))
    }

    /**
     * A long tear's line by the owner's words, worked out here by halving
     * and not by the drawing's own algebra: straight, and over the last
     * tenth of the tear's length — from its inner end round the hook and
     * up to the far side of its round end — turning thirty degrees on an
     * arc, to end as near the middle as [s] says. How long the hook is,
     * the arc's radius, how far out the hook begins, and how long the
     * line is from the round end's middle in.
     */
    private class Hook(s: NeonStar.Slot) {
        val turn = Math.toRadians(30.0)
        val length: Double
        val bend: Double
        val from: Double
        val total: Double

        init {
            fun start(h: Double): Double {
                val b = h / turn
                val over = b * (1.0 - cos(turn))
                return b * sin(turn) + sqrt(s.inner * s.inner - over * over)
            }
            var lo = 0.0
            var hi = 0.12
            repeat(80) {
                val h = (lo + hi) / 2.0
                if (h < 0.1 * (h + s.end - start(h) + s.round)) lo = h else hi = h
            }
            length = (lo + hi) / 2.0
            bend = length / turn
            from = start(length)
            total = s.end - from + length
        }
    }

    /**
     * "Ya he visto el diseño de Lumitime que has hecho y te aporto sobre
     * todo el patrón de la estrella, son dos discos." From the photographs:
     * the disc that turns has sixteen tears, long and short by turns; the
     * plate it turns over has the same, narrower — fourteen of them, which
     * is what puts two bright sides on the star, opposite each other; and
     * round them the plate has a hole at each hour, the disc a ring of
     * forty. "Las lágrimas son rectas": from a thin strip widening evenly
     * to a round end, so their edges are straight; and the short ones stop
     * well short of the middle.
     */
    @Test
    fun `the star is two discs, sixteen tears turning over a plate of fourteen, ringed with holes`() {
        val disc = star(0L, NeonStar.Part.DISC)
        val plate = star(0L, NeonStar.Part.PLATE)
        save(disc, "lumitime-disc")
        save(plate, "lumitime-plate")
        val c = STAR_SIDE / 2.0
        val widths = mutableMapOf<String, Double>()
        for ((map, name, tears) in listOf(Triple(disc, "disc", 16), Triple(plate, "plate", 14))) {
            val holes = if (name == "disc") 40 else 12
            val counts = listOf(runs(map, 0.20), runs(map, 0.42), runs(map, 0.60), runs(map, NeonStar.RING.toDouble()))
            println("MEASURE the %s crossed at 0.2, 0.42 and 0.6, and round its ring of holes: %s".format(name, counts))
            assertEquals("the $name's long tears in to the middle", tears / 2, counts[0])
            assertEquals("the $name's tears, long and short", tears, counts[1])
            assertEquals("the $name's long tears out to their ends", tears / 2, counts[2])
            assertEquals("the $name's holes", holes, counts[3])
            // Straight and widening evenly: the long tear at twelve, a row
            // of pixels across it at a time — how wide it is at the row's
            // middle, and where its middle is.
            val s = if (name == "disc") NeonStar.DISC_LONG else NeonStar.PLATE_LONG
            val hook = Hook(s)
            for (r in listOf(0.2, 0.35, 0.5)) {
                val row = floor(c - r * STAR_R).toInt()
                val out = (c - (row + 0.5)) / STAR_R
                var width = 0.0
                var moment = 0.0
                for (x in (c - 0.08 * STAR_R).toInt()..(c + 0.08 * STAR_R).toInt()) {
                    val v = Color.red(map.getPixel(x, row)) / 255.0
                    width += v
                    moment += v * (x + 0.5 - c)
                }
                val wide = (2.0 * s.round + (s.strip - 2.0 * s.round) * (s.end - out) / hook.total) * STAR_R
                println("MEASURE the %s's long tear %.3f out: %.2f pixels across (%.2f by its widening), %+.3f off twelve".format(
                    name, out, width, wide, moment / width
                ))
                widths["$name $r"] = width
                assertEquals("the $name's long tear $out out: how wide", wide, width, 0.3)
                assertEquals("the $name's long tear $out out: off twelve", 0.0, moment / width, 0.1)
            }
            // The short tears stop well short of the middle.
            val short = 360.0 / tears
            val inside = (7..22).maxOf { redAt(map, it / 100.0, short) }
            val there = redAt(map, 0.26, short)
            println("MEASURE the %s's short tear: %d at most from 0.07 to 0.22 out, %d at 0.26".format(name, inside, there))
            assertEquals("the $name's short tear comes in to the middle", 0, inside)
            assertTrue("the $name's short tear is not there: $there", there > 200)
        }
        // The plate's tears are the narrower, as in the photographs: the
        // ray where two meet is as wide as the plate's.
        for (r in listOf(0.2, 0.35, 0.5)) {
            val d = widths["disc $r"]!!
            val p = widths["plate $r"]!!
            assertTrue("the plate's long tear $r out is no narrower than the disc's: $p and $d", p < d - 0.4)
        }
    }

    /**
     * "Solo las lágrimas largas tocan el centro, que está iluminado, y
     * antes de tocar centro giran como 30 grados, como 1/10 o menos de su
     * longitud." Close up on the hub, a window radius three thousand
     * pixels across: across each long tear's hook, a tenth, three tenths
     * and so on of the way round it, the tear is as wide as its even
     * widening makes it there and centred on the line — its edges stand off
     * the line along the line's own normal, so it keeps its width where it
     * turns — turning clockwise on the disc and back on the plate; and it
     * ends at the bead, the lit middle.
     */
    @Test
    fun `the long tears turn thirty degrees into the lit hub over the last tenth of their length`() {
        assertEquals("the long tears do not end at the bead", NeonStar.BEAD, NeonStar.DISC_LONG.inner, 0f)
        assertEquals("the plate's long tears do not end at the bead", NeonStar.BEAD, NeonStar.PLATE_LONG.inner, 0f)
        val c = HUB_SIDE / 2.0
        for (part in NeonStar.Part.values()) {
            val name = part.name.lowercase()
            val map = Bitmap.createBitmap(HUB_SIDE, HUB_SIDE, Bitmap.Config.ARGB_8888)
            Canvas(map).apply {
                drawColor(Color.BLACK)
                NeonStar.drawPartForTest(this, c.toFloat(), c.toFloat(), HUB_R, 0L, part)
            }
            save(map, "lumitime-hub-$name")
            val s = if (part == NeonStar.Part.DISC) NeonStar.DISC_LONG else NeonStar.PLATE_LONG
            val way = if (part == NeonStar.Part.DISC) 1.0 else -1.0
            val hook = Hook(s)
            fun point(q: Double): DoubleArray {
                val a = q * hook.turn
                return doubleArrayOf(
                    c + way * hook.bend * (1.0 - cos(a)) * HUB_R, c - (hook.from - hook.bend * sin(a)) * HUB_R,
                    way * sin(a), cos(a)
                )
            }
            for (q in listOf(0.1, 0.3, 0.5, 0.7, 0.9)) {
                val (x, y, dx, dy) = point(q).toList()
                // The normal: the heading turned a quarter.
                val nx = -dy
                val ny = dx
                val along = s.end - hook.from + q * hook.length
                val wide = (2.0 * s.round + (s.strip - 2.0 * s.round) * along / hook.total) * HUB_R
                var width = 0.0
                var moment = 0.0
                var u = -1.1 * wide
                while (u <= 1.1 * wide) {
                    val v = litNear(map, x + nx * u, y + ny * u)
                    width += v * 0.05
                    moment += v * u * 0.05
                    u += 0.05
                }
                println("MEASURE the %s's hook %.0f%% round: %.2f pixels across (%.2f by its widening), %+.3f off its line".format(
                    name, q * 100, width, wide, moment / width
                ))
                assertEquals("the $name's hook ${q * 100}% round: how wide", wide, width, 0.35)
                assertEquals("the $name's hook ${q * 100}% round: off its line", 0.0, moment / width, 0.25)
            }
            // And it ends there: lit just short of its end, and nothing just past it.
            val (x, y, dx, dy) = point(1.0).toList()
            val short = litNear(map, x - dx * 6.0, y - dy * 6.0)
            val past = litNear(map, x + dx * 6.0, y + dy * 6.0)
            println("MEASURE the %s's tear six pixels short of its end %.2f lit, six past it %.2f".format(name, short, past))
            assertTrue("the $name's tear stops short of its end: $short", short > 0.95)
            assertTrue("the $name's tear goes on past its end: $past", past < 0.05)
        }
    }

    /**
     * The disc crawls — once round in eight minutes, three quarters of a
     * degree a second — and the star's bright side, where the disc's long
     * tears come over the plate's, goes round sixty times as fast as it
     * does: once a minute, at twelve on the minute. Two tears a minute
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
            val points = leans(star(ms), 0.48, 0.66)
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
     * How much of the plate's hole at the hour [j] the light through both
     * comes through, in [map] of the star: the share of the pixels in it
     * lit as brightly as that light is, past what the glow and the faint
     * lamp behind the disc alone come to.
     */
    private fun hourLit(map: Bitmap, j: Int): Double {
        val c = STAR_SIDE / 2.0
        val a = Math.toRadians(30.0 * j)
        val hx = c + sin(a) * NeonStar.RING * STAR_R
        val hy = c - cos(a) * NeonStar.RING * STAR_R
        val size = NeonStar.PLATE_HOLE * STAR_R
        var inside = 0
        var lit = 0
        for (y in floor(hy - size).toInt()..ceil(hy + size).toInt()) for (x in floor(hx - size).toInt()..ceil(hx + size).toInt()) {
            if (hypot(x + 0.5 - hx, y + 0.5 - hy) > size) continue
            inside++
            if (Color.red(map.getPixel(x, y)) > 128) lit++
        }
        return lit.toDouble() / inside
    }

    /**
     * The same worked out, at [ms]: the lens each of the disc's forty holes
     * makes with the plate's where they overlap — two circles of radius ρ
     * a distance d apart share 2ρ²·acos(d/2ρ) − (d/2)·√(4ρ² − d²) — over
     * the hole's πρ².
     */
    private fun hourShare(ms: Long, j: Int): Double {
        val disc = NeonStar.discAt(ms)
        val rho = NeonStar.PLATE_HOLE.toDouble()
        var shared = 0.0
        for (k in 0 until 40) {
            val off = ((30.0 * j - disc - 9.0 * k) % 360.0 + 540.0) % 360.0 - 180.0
            val d = 2.0 * NeonStar.RING * sin(Math.toRadians(abs(off)) / 2.0)
            if (d < 2.0 * rho) shared += 2.0 * rho * rho * acos(d / (2.0 * rho)) - d / 2.0 * sqrt(4.0 * rho * rho - d * d)
        }
        return shared / (Math.PI * rho * rho)
    }

    /**
     * What the photograph of it lit shows, from the middle out: the hub
     * lit; every tear of the disc a ray — dim where the plate is shut
     * behind it, bright where the plate's tears meet it — and every hole
     * of the disc showing; and round them the hours, each lit as much as
     * the holes of the disc over it let through.
     */
    @Test
    fun `a lit hub, every tear a ray, and each hour lit as much as the holes over it let through`() {
        val base = at(22, 15, 0)
        for (s in listOf(0, 13, 27, 44)) {
            val ms = base + s * 1_000L
            val map = star(ms)
            save(map, "lumitime-star-${s}s")
            val hub = redAt(map, 0.0, 0.0)
            assertTrue("at $s s the hub is dark: $hub", hub > 200)
            val disc = NeonStar.discAt(ms)
            val ends = (0 until 16).map { k -> redAt(map, if (k % 2 == 0) 0.62 else 0.45, disc + k * 22.5) }
            val holes = (0 until 40).map { k -> redAt(map, NeonStar.RING.toDouble(), disc + k * 9.0) }
            println("MEASURE at %d s the tears' ends: %s; the dimmest hole of the disc %d".format(s, ends.joinToString(" "), holes.min()))
            assertTrue("at $s s a tear of the disc is dark: $ends", ends.min() > 12)
            assertTrue("at $s s the plate makes no bright side: $ends", ends.max() > ends.min() * 3)
            assertTrue("at $s s a hole of the disc is dark: ${holes.min()}", holes.min() > 12)
            val seen = (0 until 12).map { hourLit(map, it) }
            val worked = (0 until 12).map { hourShare(ms, it) }
            val worst = (0 until 12).maxOf { abs(seen[it] - worked[it]) }
            println("MEASURE at %d s the hours lit %s, worked out %s: at worst %.3f apart".format(
                s, seen.joinToString(" ") { "%.3f".format(it) }, worked.joinToString(" ") { "%.3f".format(it) }, worst
            ))
            for (j in 0 until 12) assertEquals("at $s s the hour $j", worked[j], seen[j], 0.05)
        }
    }

    /**
     * And the bites go round: forty holes against twelve are a vernier.
     * While one hour is under a hole of the disc, the next is three
     * degrees short of one; so every three degrees the disc turns, four
     * seconds, the hours lit whole move on by one, clockwise — round the
     * dial in forty-eight seconds — and the rest are bitten into.
     */
    @Test
    fun `the bites go round the hours as the disc turns`() {
        val base = at(22, 15, 0)
        for ((s, whole) in listOf(0 to setOf(0, 3, 6, 9), 4 to setOf(1, 4, 7, 10), 8 to setOf(2, 5, 8, 11))) {
            val map = star(base + s * 1_000L)
            val lit = (0 until 12).map { hourLit(map, it) }
            val seen = (0 until 12).filter { lit[it] > 0.95 }.toSet()
            println("MEASURE at %d s the hours lit whole: %s, of %s".format(s, seen, lit.joinToString(" ") { "%.2f".format(it) }))
            assertEquals("at $s s the hours lit whole", whole, seen)
            assertTrue("at $s s the others are not bitten into: $lit", (0 until 12).filter { it !in whole }.all { lit[it] < 0.85 })
        }
    }

    /**
     * The light glows in the glass past its own edges, and the bead the
     * disc turns on catches the lamp in the middle. On the minute the long
     * tear at twelve lies over the plate's, a whole ray as wide as the
     * plate's tear — half a width h of 0.0251 of a radius half way out.
     * The glow is the ray's own light spread, two fifths of it, by a
     * Gaussian of 0.045 of a radius, in a picture a sixth of the size
     * blown back up — at most 96 pixels for 2.3 radii, each a box the
     * light is drawn into and spread out again between, which spreads it
     * as a Gaussian of √(0.045² + (1/12 + 1/6)·p²) for a pixel p of it,
     * σ = 0.0466. So along its middle the ray keeps three fifths of the
     * lamp, sharp, over the fifty of the faint lamp behind the disc's tear
     * — 153 + 0.4·50 — and gets erf(h/σ√2) of the glow's two fifths; four
     * hundredths of a radius past its edge, a distance p from its line,
     * there is only the glow: ½(erf((p+h)/σ√2) − erf((p−h)/σ√2)) of it.
     */
    @Test
    fun `the light glows past its edges, and the bead in the middle is lit`() {
        val map = star(at(22, 15, 0))
        val plate = NeonStar.PLATE_LONG
        val h = (2.0 * plate.round + (plate.strip - 2.0 * plate.round) * (plate.end - 0.5) / Hook(plate).total) / 2.0
        val pixel = 2.3 / 96.0
        val sigma = sqrt(0.045 * 0.045 + (1.0 / 12.0 + 1.0 / 6.0) * pixel * pixel)
        val spread = sigma * sqrt(2.0)
        val middle = 153.0 + 0.4 * 50.0 + 102.0 * erf(h / spread)
        val p = h + 0.04
        val past = 102.0 * 0.5 * (erf((p + h) / spread) - erf((p - h) / spread))
        val seenMiddle = redAt(map, 0.50, 0.0)
        val seenPast = redAt(map, 0.50, Math.toDegrees(asin(p / 0.50)))
        val bead = redAt(map, 0.0, 0.0)
        println("MEASURE the ray at twelve: %d along its middle (%.1f worked out), %d past its edge (%.1f); the bead %d".format(
            seenMiddle, middle, seenPast, past, bead
        ))
        assertEquals("the ray's middle", middle, seenMiddle.toDouble(), 6.0)
        assertEquals("the glow past the ray's edge", past, seenPast.toDouble(), 4.0)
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
        // The window's middle is half its cell's old width in, and the
        // cell ends where the star's light does: (1 + 0.78·REACH)/2 of it.
        val half = box[2] / (1.0 + 0.78 * NeonStar.REACH)
        val cx = box[0] + half
        val cy = box[1] + box[3] / 2.0
        val r = half * 0.78
        var sx = 0.0
        var sy = 0.0
        for (y in (cy - r).toInt()..(cy + r).toInt()) for (x in (cx - r).toInt()..(cx + r).toInt()) {
            val dx = (x + 0.5 - cx) / r
            val dy = (y + 0.5 - cy) / r
            val d = kotlin.math.hypot(dx, dy)
            if (d < 0.48 || d > 0.66) continue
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
        // Without the star it waits for the next second of the phone's own
        // clock, which within a thirtieth of a second of the next one is as
        // short as the star's frame: asked away from that, so the two
        // cannot be mistaken for each other.
        while (Ticker.delayToNext(System.currentTimeMillis()) < 200L) Thread.sleep(5L)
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

        /** The hub close up: a square this wide about it, a window radius this many pixels. */
        const val HUB_SIDE = 640
        const val HUB_R = 3000f

        /** The error function, by its series, which at the few sigmas needed here is good to a part in 10¹⁵. */
        fun erf(x: Double): Double {
            var term = x
            var sum = x
            var n = 0
            while (abs(term) > 1e-17) {
                n++
                term *= -x * x / n
                sum += term / (2 * n + 1)
            }
            return 2.0 / sqrt(Math.PI) * sum
        }
    }
}
