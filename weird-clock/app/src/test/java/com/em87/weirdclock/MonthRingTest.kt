package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The months round the planetarium's year in the years of the clay and of
 * Egypt, which had none: see [MonthRing].
 *
 * "Mira qué escribe la corona de los meses del planetario en los años de la
 * arcilla y de Egipto. Si salen nuestros nombres, ponlos como se escribían
 * entonces: en arcilla, el sol con el número del mes dentro; en Egipto, el
 * mes y su estación. … Corona y fecha, siempre de acuerdo: los meses de la
 * corona van donde caen ese año."
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class MonthRingTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun wipe() {
        PhoneZone.move("UTC")
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().putBoolean(Prefs.ORRERY, true).commit()
    }

    /** The sky at noon of a day, close enough in to have the year round it, on a glass so wide and tall enough for the date to be under it. */
    private fun skyOn(year: Int, month: Int, day: Int, size: Int = 2000): ClockView {
        val clock = ClockView(context)
        // One of them went by right over a day.
        clock.cometsEnabled = false
        val tall = size * 7 / 5
        clock.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(tall, View.MeasureSpec.EXACTLY))
        clock.layout(0, 0, size, tall)
        clock.toggleOrrery()
        clock.zoomOrrery(Orrery.MAX_ZOOM)
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(3000))
        clock.nudgeOrreryForTest(AstroCalendar.msOf(year, month, day) + CivilDays.DAY_MS / 2 - clock.orreryMsForTest())
        return clock
    }

    private fun ClockView.drawn(): Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }

    /** What month the date under the dial is in, in its own calendar, from one; nought for a day upon the year. */
    private fun monthOfTheDate(script: OrreryYear.Script, day: Int): Int = when (script) {
        OrreryYear.Script.PROTO_CUNEIFORM -> UrukCalendar.dateOf(day).month
        OrreryYear.Script.EGYPTIAN -> EgyptianCalendar.dateOf(day * CivilDays.DAY_MS, 0).let { d -> d.season?.let { it.ordinal * 4 + d.monthOfSeason } ?: 0 }
        else -> AstroCalendar.dateOfEpochDay(day).second
    }

    /** Every day of a ring is in the month of the ring that the date would put it in, and they follow one another round it. */
    @Test
    fun `the ring and the date are in the same month every day of the year`() {
        for (year in listOf(-3500, -3400, -3351, -3100, -3001, -3000, -2999, -2200, -1249, -500, -195, 0, 1, 79, 1582, 1600, 2026)) {
            val script = OrreryYear.scriptFor(year)
            val first = OrreryDial.yearStart(AstroCalendar.epochDayOf(year, 6, 1))
            val end = first + OrreryDial.yearLength(first)
            val months = MonthRing.months(script, first, end)
            assertTrue("$year begins on day $first and its first month on ${months.first().from}", months.first().from <= first)
            assertTrue("$year goes on until $end and its last month until ${months.last().until}", months.last().until >= end)
            for ((one, next) in months.zipWithNext()) assertEquals("a gap in $year", one.until, next.from)
            for (day in first until end) {
                val month = months.single { day >= it.from && day < it.until }
                assertEquals("$year, day $day", monthOfTheDate(script, day), month.number)
            }
            val lengths = months.map { it.until - it.from }.toSet()
            val wanted = when (script) {
                OrreryYear.Script.PROTO_CUNEIFORM -> setOf(29, 30)
                OrreryYear.Script.EGYPTIAN -> setOf(30, 5)
                // And the October that lost ten days.
                else -> setOf(21, 28, 29, 30, 31)
            }
            assertTrue("months of $lengths days in $year", wanted.containsAll(lengths))
        }
    }

    /** Nobody knows what months there were before there was writing, or whether there were any. */
    @Test
    fun `before writing there are days and no months`() {
        assertTrue(MonthRing.months(OrreryYear.Script.NONE, -2_200_000, -2_199_635).isEmpty())
        assertNull(MonthRing.monthOf(OrreryYear.Script.NONE, -2_200_000))
    }

    /**
     * The ring goes from one December solstice to the next in every
     * century, by the Sun: it went by the calendar's year, and before 1300
     * BC the solstice is not in December.
     */
    @Test
    fun `the ring begins where the sun turns in every century`() {
        for (year in listOf(-3999, -3100, -2200, -1401, -1249, -584, 79, 1000, 1582, 1800, 2026)) for (month in listOf(1, 5, 12)) {
            val day = AstroCalendar.epochDayOf(year, month, 20)
            val first = OrreryDial.yearStart(day)
            val length = OrreryDial.yearLength(first)
            assertTrue("$year-$month: day $day is not in the year from $first of $length days", day >= first && day < first + length)
            assertTrue("a year of $length days", length in 365..366)
            for (turn in listOf(first, first + length)) {
                val before = Ephemeris.sunLongitudeOfDate(turn * CivilDays.DAY_MS)
                val after = Ephemeris.sunLongitudeOfDate((turn + 1) * CivilDays.DAY_MS)
                assertTrue("$year-$month: on day $turn the Sun goes from $before to $after", before < 270.0 && after >= 270.0)
            }
            assertEquals("asked for its last day it is another year", first, OrreryDial.yearStart(first + length - 1))
            assertEquals("asked for the day before it is the same", first - 1, (OrreryDial.yearStart(first - 1)).let { it + OrreryDial.yearLength(it) - 1 })
        }
    }

    // ----------------------------------------------------------- on the glass

    /** The middle of a month on the ring, as a canvas counts angles: where the Earth is half way through it. */
    private fun angleOf(from: Int, until: Int): Double {
        val a = Orrery.longitude(Orrery.Body.EARTH, from * CivilDays.DAY_MS)
        val b = Orrery.longitude(Orrery.Body.EARTH, (until - 1) * CivilDays.DAY_MS)
        return -(a + Orrery.wrap(b - a) / 2.0)
    }

    private fun luminance(c: Int): Double = 0.2126 * Color.red(c) + 0.7152 * Color.green(c) + 0.0722 * Color.blue(c)

    /**
     * What is on a picture of the ring at an angle, turned upright: a card
     * so wide and so high with the middle of it so far out, and black
     * outside of so many degrees to either side of that, which are the days
     * of the month: whatever is there is its neighbour's.
     */
    private fun cardAt(map: Bitmap, r: Double, angle: Double, out: Double, half: Double = 15.0): DoubleArray {
        val over = sin(Math.toRadians(angle)) < 0.0
        val turn = Math.toRadians(angle + if (over) 90.0 else -90.0)
        val up = if (over) -out * r else out * r
        return DoubleArray(WIDE * HIGH) { i ->
            val x = i % WIDE - WIDE / 2.0 + 0.5
            val y = up + i / WIDE - HIGH / 2.0 + 0.5
            // As far out as the signs go, and no further: past that are the
            // Earth's road and the days.
            if (hypot(x, y) > r * 0.862 || Math.toDegrees(kotlin.math.atan2(kotlin.math.abs(x), kotlin.math.abs(y))) > half) return@DoubleArray 0.0
            // Between the four points it falls among: a line is two of them wide.
            val px = map.width / 2.0 + x * cos(turn) - y * sin(turn) - 0.5
            val py = map.height / 2.0 + x * sin(turn) + y * cos(turn) - 0.5
            val left = kotlin.math.floor(px).toInt()
            val top = kotlin.math.floor(py).toInt()
            var sum = 0.0
            for (dy in 0..1) for (dx in 0..1) {
                sum += luminance(map.getPixel(left + dx, top + dy)) * (1 - kotlin.math.abs(px - left - dx)) * (1 - kotlin.math.abs(py - top - dy))
            }
            sum
        }
    }

    /** The same card with one month drawn on it by itself, as the date under the dial draws it. */
    private fun cardOf(draw: (Canvas) -> Unit): DoubleArray {
        val map = Bitmap.createBitmap(WIDE, HIGH, Bitmap.Config.ARGB_8888)
        draw(Canvas(map).apply { drawColor(Color.BLACK) })
        return DoubleArray(WIDE * HIGH) { luminance(map.getPixel(it % WIDE, it / WIDE)) }
    }

    /** How alike two cards are: one for the same picture whatever its colours, nought for two that have nothing to do with each other. */
    private fun alike(a: DoubleArray, b: DoubleArray): Double {
        val ma = a.average()
        val mb = b.average()
        var ab = 0.0
        var aa = 0.0
        var bb = 0.0
        for (i in a.indices) {
            ab += (a[i] - ma) * (b[i] - mb)
            aa += (a[i] - ma) * (a[i] - ma)
            bb += (b[i] - mb) * (b[i] - mb)
        }
        return if (aa == 0.0 || bb == 0.0) 0.0 else ab / sqrt(aa * bb)
    }

    /**
     * Each month's own sign, upright in the middle of its days, and no
     * other's: looked at on the glass, turned upright, and held against
     * every sign it could have been. The one the Earth is standing on is
     * left out, and looked at on another date.
     */
    private fun assertSigns(dates: List<Triple<Int, Int, Int>>, numbers: IntRange, out: Double, draw: (Canvas, Int, Float) -> Unit) {
        val seen = sortedSetOf<Int>()
        var least = 1.0
        for ((year, month, day) in dates) {
            val sky = skyOn(year, month, day)
            val map = sky.drawn()
            val r = sky.dialRadiusForTest().toDouble()
            val shown = AstroCalendar.epochDayOf(year, month, day)
            val first = OrreryDial.yearStart(shown)
            val end = first + OrreryDial.yearLength(first)
            val cards = numbers.associateWith { n -> cardOf { draw(it, n, r.toFloat()) } }
            val earth = -Math.toRadians(Orrery.longitude(Orrery.Body.EARTH, sky.orreryMsForTest()))
            for (it in MonthRing.months(OrreryYear.scriptFor(year), first, end)) {
                // Whole ones: what becomes of the one the solstice cuts is looked at by itself.
                if (it.from < first || it.until > end) continue
                val angle = angleOf(it.from, it.until)
                val at = Math.toRadians(angle)
                if (hypot(cos(at) - cos(earth), sin(at) - sin(earth)) < 0.45) continue
                val card = cardAt(map, r, angle, out, half = (it.until - it.from) * 0.49)
                val likeness = cards.mapValues { (_, of) -> alike(card, of) }
                val best = likeness.maxByOrNull { (_, a) -> a }!!
                assertEquals("month ${it.number} of ${1 - year} BC looks like ${best.key}: ${likeness.mapValues { (_, a) -> "%.2f".format(a) }}", it.number, best.key)
                assertTrue("month ${it.number} of ${1 - year} BC is ${best.value} like its sign", best.value > 0.8)
                least = minOf(least, best.value)
                seen += it.number
            }
        }
        println("MEASURE the signs on the ring are at least %.3f like the ones they are, months $seen".format(least))
        assertEquals("not every month was looked at", numbers.toSortedSet(), seen)
    }

    /** In clay, the sun with the number of the month inside it. */
    @Test
    fun `in clay each month is the sun with its number inside`() {
        // A year with a month put in, looked at from either side of it.
        assertSigns(listOf(Triple(-3149, 1, 20), Triple(-3150, 7, 20), Triple(-3150, 10, 20)), 1..13, OrreryDial.PRESSED_RADIUS.toDouble()) { canvas, month, r ->
            DateScripts().drawClayMonth(canvas, month, true, WIDE / 2f, HIGH / 2f, r * OrreryDial.PRESSED_TALL, Color.WHITE, 255)
        }
    }

    /** And before there were signs, its number and nothing round it. */
    @Test
    fun `before there were signs each month is its number`() {
        assertSigns(listOf(Triple(-3399, 1, 20), Triple(-3400, 7, 20), Triple(-3400, 10, 20)), 1..13, OrreryDial.PRESSED_RADIUS.toDouble()) { canvas, month, r ->
            DateScripts().drawClayMonth(canvas, month, false, WIDE / 2f, HIGH / 2f, r * OrreryDial.PRESSED_TALL, Color.WHITE, 255)
        }
    }

    /** In Egypt, the moon, which of its season it is and the season, and a star for the five days that are in none. */
    @Test
    fun `in Egypt each month is its number and its season`() {
        assertSigns(listOf(Triple(-1249, 1, 20), Triple(-1249, 7, 20), Triple(-195, 8, 20)), 0..12, OrreryDial.CARVED_RADIUS.toDouble()) { canvas, month, r ->
            DateScripts().drawEgyptianMonth(canvas, month, WIDE / 2f, HIGH / 2f, r * OrreryDial.CARVED_TALL, Color.WHITE, 255)
        }
    }

    /** Everything in a picture that touches, from left to right: where each begins and ends, across and down. */
    private fun shapes(map: Bitmap): List<Pair<IntRange, IntRange>> {
        val w = map.width
        val pixels = IntArray(w * map.height).also { map.getPixels(it, 0, w, 0, 0, w, map.height) }
        val out = ArrayList<Pair<IntRange, IntRange>>()
        for (from in pixels.indices) {
            if (Color.alpha(pixels[from]) < 100) continue
            var (left, right) = from % w to from % w
            var (top, foot) = from / w to from / w
            val stack = ArrayDeque(listOf(from)).also { pixels[from] = 0 }
            while (stack.isNotEmpty()) {
                val at = stack.removeLast()
                left = minOf(left, at % w); right = maxOf(right, at % w)
                top = minOf(top, at / w); foot = maxOf(foot, at / w)
                for (dy in -1..1) for (dx in -1..1) {
                    val next = at + dy * w + dx
                    if (next in pixels.indices && Color.alpha(pixels[next]) >= 100) { pixels[next] = 0; stack.add(next) }
                }
            }
            out += (left..right) to (top..foot)
        }
        return out.sortedBy { it.first.first }
    }

    /**
     * What one of Egypt's months is written with, counted: a moon lying on
     * its back, as many strokes as it is of its season, and the season —
     * three ripples of water, a shoot coming out of the ground, or an ear of
     * grain on a stalk that has none.
     */
    @Test
    fun `Egypt's months are the moon and which it is of which season`() {
        val tall = 240
        for (month in 1..12) {
            val map = Bitmap.createBitmap(700, 300, Bitmap.Config.ARGB_8888)
            DateScripts().drawEgyptianMonth(Canvas(map), month, 350f, 150f, tall.toFloat(), Color.WHITE, 255)
            val of = (month - 1) % 4 + 1
            val all = shapes(map)
            val moon = all.first()
            assertTrue("month $month begins with no moon: $moon", moon.first.count() > tall * 0.2 && moon.second.count() < tall * 0.45)
            val strokes = all.drop(1).takeWhile { it.first.count() < tall * 0.08 }
            assertEquals("strokes in month $month", of, strokes.size)
            assertEquals("how tall they are, for one or two rows of them", if (of == 4) tall * 0.42 else tall * 0.85, strokes.map { it.second.count() }.average(), tall * 0.09)
            val season = all.drop(1 + of)
            // The ear has its topmost grains clear of the stalk.
            assertEquals("month $month: its season is ${season.size} things", listOf(3, 1, 2)[(month - 1) / 4], season.size)
            // How wide it is where the ground would be.
            val ground = (season.minOf { it.first.first }..season.maxOf { it.first.last }).count { x -> Color.alpha(map.getPixel(x, 30 + (tall * 0.82).toInt())) > 100 }
            if (month in 5..8) assertTrue("month $month comes out of no ground: $ground", ground > tall * 0.2)
            else assertTrue("month $month has ground under it: $ground", ground < tall * 0.08)
            // And it stands in the middle of where it was asked for.
            assertEquals("the middle of month $month", 350.0, (moon.first.first + season.maxOf { it.first.last }) / 2.0, tall * 0.04)
        }
    }

    /**
     * The month the solstice falls in the middle of is written once, in the
     * middle of its own days and across the mark, and not in each half.
     */
    @Test
    fun `the month the solstice cuts is one month`() {
        val sky = skyOn(-195, 6, 20)
        val map = sky.drawn()
        val r = sky.dialRadiusForTest().toDouble()
        val first = OrreryDial.yearStart(AstroCalendar.epochDayOf(-195, 6, 20))
        val end = first + OrreryDial.yearLength(first)
        val months = MonthRing.months(OrreryYear.Script.EGYPTIAN, first, end)
        val (a, b) = months.first() to months.last()
        assertEquals("the third of the flood is not cut by the solstice in 196 BC", 3 to 3, a.number to b.number)
        assertTrue("neither half is wide enough to have been written in", a.until - first > 13 && end - b.from > 13)
        val sign = cardOf { DateScripts().drawEgyptianMonth(it, 3, WIDE / 2f, HIGH / 2f, r.toFloat() * OrreryDial.CARVED_TALL, Color.WHITE, 255) }
        // From the first day it has, at the far end of the ring, to the last, at the near.
        val from = Orrery.longitude(Orrery.Body.EARTH, b.from * CivilDays.DAY_MS)
        val to = Orrery.longitude(Orrery.Body.EARTH, (a.until - 1) * CivilDays.DAY_MS)
        val middle = -(from + Orrery.wrap(to - from) / 2.0)
        assertTrue("it is not in the middle of its days: ${alike(cardAt(map, r, middle, OrreryDial.CARVED_RADIUS.toDouble()), sign)}", alike(cardAt(map, r, middle, OrreryDial.CARVED_RADIUS.toDouble()), sign) > 0.8)
        for (half in listOf(angleOf(first, a.until), angleOf(b.from, end))) {
            assertTrue("it is in a half of them too", alike(cardAt(map, r, half, OrreryDial.CARVED_RADIUS.toDouble()), sign) < 0.5)
        }
        // And our own December, which has always been cut on the 21st, in the middle of December.
        val ours = skyOn(2026, 6, 20)
        val now = ours.drawn()
        val christmas = -Orrery.longitude(Orrery.Body.EARTH, AstroCalendar.epochDayOf(2025, 12, 16) * CivilDays.DAY_MS)
        val ink = (-60..60).filter { tenth ->
            val at = Math.toRadians(christmas + tenth / 10.0)
            (0 until 40).any {
                val rho = r * (0.822 + it * 0.0008)
                luminance(now.getPixel((now.width / 2.0 + rho * cos(at)).toInt(), (now.height / 2.0 + rho * sin(at)).toInt())) > 70.0
            }
        }
        assertTrue("December is not written in the middle of it: $ink", ink.isNotEmpty() && (ink.first() + ink.last()) / 20.0 in -0.6..0.6)
    }

    /**
     * Two months of the Moon that the solstice cuts are two, a year apart,
     * and each is written in its own part of the ring if there is room in
     * it: ten days of the ninth of one year are none for a nine, which
     * stood on the tenth, and twenty-nine of the next one's are plenty.
     */
    @Test
    fun `a month is written where there is room for it`() {
        val sky = skyOn(-3400, 7, 20)
        val map = sky.drawn()
        val r = sky.dialRadiusForTest().toDouble()
        val first = OrreryDial.yearStart(AstroCalendar.epochDayOf(-3400, 7, 20))
        val end = first + OrreryDial.yearLength(first)
        val months = MonthRing.months(OrreryYear.Script.PROTO_CUNEIFORM, first, end)
        val (short, long) = months.first() to months.last()
        assertEquals("the ninth is not at both ends of 3401 BC", 9 to 9, short.number to long.number)
        assertTrue("${short.until - first} and ${end - long.from} days of them", short.until - first in 8..12 && end - long.from > 25)
        val nine = cardOf { DateScripts().drawClayMonth(it, 9, false, WIDE / 2f, HIGH / 2f, r.toFloat() * OrreryDial.PRESSED_TALL, Color.WHITE, 255) }
        val out = OrreryDial.PRESSED_RADIUS.toDouble()
        assertTrue("it is not written where there is room", alike(cardAt(map, r, angleOf(long.from, end), out), nine) > 0.8)
        assertTrue("there is something where there is none", cardAt(map, r, angleOf(first, short.until), out, half = 4.0).all { it < 30.0 })
    }

    /**
     * The longer lines of the ring are at the first of a month of the
     * century's, and nowhere else: in clay and in Egypt they were at the
     * first of ours.
     */
    @Test
    fun `the long lines are at the first of their months and not of ours`() {
        for ((year, script) in listOf(-3100 to OrreryYear.Script.PROTO_CUNEIFORM, -1249 to OrreryYear.Script.EGYPTIAN, 1000 to OrreryYear.Script.ROMAN, -3999 to OrreryYear.Script.NONE)) {
            val sky = skyOn(year, 6, 20, size = 2600)
            val map = sky.drawn()
            val r = sky.dialRadiusForTest().toDouble()
            val shown = AstroCalendar.epochDayOf(year, 6, 20)
            val first = OrreryDial.yearStart(shown)
            val end = first + OrreryDial.yearLength(first)
            // The Sun comes to a corner of its year on the days of the four longest, which are something else.
            val corners = (first until end).filter { d ->
                (Ephemeris.sunLongitudeOfDate(d * CivilDays.DAY_MS) / 90.0).toInt() != (Ephemeris.sunLongitudeOfDate((d + 1) * CivilDays.DAY_MS) / 90.0).toInt()
            // And the last day is next to the first.
            } + end
            val earth = -Orrery.longitude(Orrery.Body.EARTH, sky.orreryMsForTest())
            val long = (first until end).filter { day ->
                val angle = -Orrery.longitude(Orrery.Body.EARTH, day * CivilDays.DAY_MS)
                if (kotlin.math.abs(Orrery.wrapSigned(angle - earth)) < 11.0 || corners.any { kotlin.math.abs(it - day) <= 1 }) return@filter false
                // Half way along what a long line has and a short one has not.
                (-2..2).any { n ->
                    val at = Math.toRadians(angle + n * 0.06)
                    val rho = r * (0.94 - 0.034)
                    luminance(map.getPixel((map.width / 2.0 + rho * cos(at)).toInt(), (map.height / 2.0 + rho * sin(at)).toInt())) > 60.0
                }
            }
            val wanted = MonthRing.months(script, first, end).map { it.from }.filter { day ->
                val angle = -Orrery.longitude(Orrery.Body.EARTH, day * CivilDays.DAY_MS)
                day >= first && kotlin.math.abs(Orrery.wrapSigned(angle - earth)) >= 11.0 && corners.none { kotlin.math.abs(it - day) <= 1 }
            }
            assertEquals("the long lines of $year", wanted, long)
            assertTrue("$year has ${long.size} of them", if (script == OrreryYear.Script.NONE) long.isEmpty() else long.size >= 9)
        }
    }

    /** The words that go along the ring, in the order they are written. */
    private fun words(sky: ClockView): List<String> {
        val latin = context.resources.getStringArray(R.array.lat_months)
        val ours = java.text.DateFormatSymbols.getInstance().shortMonths.filter { it.isNotEmpty() }
        val seen = ArrayList<String>()
        sky.draw(object : Canvas(Bitmap.createBitmap(sky.width, sky.height, Bitmap.Config.ARGB_8888)) {
            override fun drawTextOnPath(text: String, path: android.graphics.Path, hOffset: Float, vOffset: Float, paint: android.graphics.Paint) {
                if (text in latin || text in ours) seen += text
                super.drawTextOnPath(text, path, hOffset, vOffset, paint)
            }
        })
        return seen
    }

    /**
     * And the ring changes hands on the day the date does. It went by the
     * solstice it began at, which is in the year before: all through the
     * year one the date was Rome's and the ring had no months, and all
     * through 1600 the date was in figures and the months in Latin.
     */
    @Test
    fun `the ring changes its writing with the date`() {
        val latin = context.resources.getStringArray(R.array.lat_months).toSet()
        for ((date, words) in listOf(
            Triple(0, 12, 30) to emptySet(), Triple(1, 1, 2) to latin, Triple(1, 12, 30) to latin,
            Triple(1599, 12, 30) to latin, Triple(1600, 1, 2) to java.text.DateFormatSymbols.getInstance().shortMonths.filter { it.isNotEmpty() }.toSet(),
            Triple(-3001, 12, 30) to emptySet(), Triple(-3000, 1, 2) to emptySet()
        )) {
            val sky = skyOn(date.first, date.second, date.third, size = 700)
            assertEquals("the ring on $date", words, words(sky).toSet())
            assertEquals("a month twice on $date", words.size, words(sky).size)
        }
        // Between clay and stone there are no words to tell them by. The
        // clay of the last day of 3002 BC, and Egypt's months on the next.
        for ((date, script) in listOf(Triple(-3001, 12, 31) to OrreryYear.Script.PROTO_CUNEIFORM, Triple(-3000, 1, 1) to OrreryYear.Script.EGYPTIAN)) {
            val sky = skyOn(date.first, date.second, date.third)
            assertEquals(script, sky.orreryScript())
            val map = sky.drawn()
            val r = sky.dialRadiusForTest().toDouble()
            val first = OrreryDial.yearStart(AstroCalendar.epochDayOf(date.first, date.second, date.third))
            val summer = MonthRing.months(script, first, first + 365).first { it.from > first + 200 && it.number != 0 }
            val pressed = script == OrreryYear.Script.PROTO_CUNEIFORM
            val sign = cardOf {
                if (pressed) DateScripts().drawClayMonth(it, summer.number, true, WIDE / 2f, HIGH / 2f, r.toFloat() * OrreryDial.PRESSED_TALL, Color.WHITE, 255)
                else DateScripts().drawEgyptianMonth(it, summer.number, WIDE / 2f, HIGH / 2f, r.toFloat() * OrreryDial.CARVED_TALL, Color.WHITE, 255)
            }
            val out = (if (pressed) OrreryDial.PRESSED_RADIUS else OrreryDial.CARVED_RADIUS).toDouble()
            val likeness = alike(cardAt(map, r, angleOf(summer.from, summer.until), out), sign)
            assertTrue("on $date month ${summer.number} is $likeness like its sign", likeness > 0.8)
        }
    }

    /** To be looked at. */
    @Test
    fun `the ring in clay and in Egypt`() {
        val out = File("build/screenshots").apply { mkdirs() }
        for ((name, date) in listOf("clay" to Triple(-3100, 1, 1), "numbers" to Triple(-3399, 9, 9), "egypt" to Triple(-1273, 5, 12))) {
            val sky = skyOn(date.first, date.second, date.third)
            File(out, "ring-$name.png").outputStream().use { sky.drawn().compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT ring-$name ${sky.captionsForTest()}")
        }
    }

    private companion object {
        /** How big a card is with one month on it, on a glass 2000 wide. */
        const val WIDE = 300
        const val HIGH = 112
    }
}
