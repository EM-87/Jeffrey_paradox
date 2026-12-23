package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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

/**
 * The oldest writing there is, and where it stops — see [ProtoCuneiform].
 *
 * "Los signos son más modernos que los años en los que salen": they were
 * wedges, place by place in sixties, a thousand years too young. What is
 * checked here is what a reed's round end can say, that the signs are put
 * together as the tablets put them, and the years the writing changes on,
 * including the one where it stops existing.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class ProtoCuneiformTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun wipe() {
        PhoneZone.move("UTC")
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.MOON_PHASE, true)
            .putBoolean(Prefs.ORRERY, true)
            .commit()
    }

    // --------------------------------------------------------- the arithmetic

    /** What is pressed into the clay adds up to what was asked for, in as few marks as it can. */
    @Test
    fun `the marks add up to the number`() {
        for (value in 1..3599) {
            val tally = ProtoCuneiform.tally(value)
            assertEquals(value, tally.sumOf { (mark, count) -> mark.worth * count })
            assertEquals("$value is not from the most to the least", tally.sortedByDescending { it.first.worth }, tally)
            for ((mark, count) in tally) {
                // Ten of the thin ones are a hole, six holes are a thick one, ten of those one with a hole in it.
                val most = if (mark == ProtoCuneiform.Mark.ONE || mark == ProtoCuneiform.Mark.SIXTY) 9 else 5
                assertTrue("$value has $count of $mark", count in 1..most)
            }
        }
        assertEquals(listOf(600, 60, 10, 1), ProtoCuneiform.Mark.entries.map { it.worth })
        assertTrue("there is a mark for nought", ProtoCuneiform.tally(0).isEmpty())
    }

    // ----------------------------------------------------------- on the clay

    /** One mark or sign by itself: everything of it that touches. */
    private class Shape(val left: Int, val top: Int, val right: Int, val bottom: Int, val points: List<Int>, private val across: Int) {
        val wide get() = right - left + 1
        val tall get() = bottom - top + 1
        fun has(other: Shape) = left < other.left && top < other.top && right > other.right && bottom > other.bottom

        /**
         * How much further in from its left end than from its right its ink
         * is solid, half way up; and from its top than from its foot, half
         * way across. A mark of a reed is a line round it, as thick at one
         * end as at the other, and filled where the reed went in deepest.
         */
        val deepOnTheLeft get() = solid(half(top, bottom) * across + left, 1).toFloat() / solid(half(top, bottom) * across + right, -1)
        val deepAtTheTop get() = solid(top * across + half(left, right), across).toFloat() / solid(bottom * across + half(left, right), -across)

        /** Whether it goes all the way round what is in its middle: nothing poured in there comes out of it. */
        val shut: Boolean get() {
            val wet = HashSet<Int>()
            val stack = ArrayDeque(listOf(half(top, bottom) * across + half(left, right)))
            while (stack.isNotEmpty()) {
                val p = stack.removeLast()
                if (p in ink || !wet.add(p)) continue
                if (p % across <= left || p % across >= right || p / across <= top || p / across >= bottom) return false
                stack.addAll(listOf(p - 1, p + 1, p - across, p + across))
            }
            return wet.isNotEmpty()
        }

        /** How much ink there is from top to bottom so far across it. */
        fun thick(at: Float) = (left + (wide * at).toInt()).let { x -> points.count { it % across == x } }

        private val ink by lazy { points.toHashSet() }
        private fun half(from: Int, to: Int) = (from + to) / 2

        /** Which begins at the first of it: at its very edge a line may be fainter than ink is here. */
        private fun solid(from: Int, step: Int): Int {
            val first = generateSequence(from) { it + step }.take(4).firstOrNull { it in ink } ?: return 0
            return generateSequence(first) { it + step }.takeWhile { it in ink }.count()
        }
    }

    private fun on(year: Int, month: Int, day: Int): Int = AstroCalendar.epochDayOf(year, month, day)

    private fun marks(value: Int) = ProtoCuneiform.tally(value).sumOf { (_, count) -> count }

    /** The date of a day, since 1970, as it is pressed: and there is a mark for every one in its month and in its day, and nothing for the year. */
    private fun picture(day: Int, digit: Float = 260f, box: Int = 9000, scripts: DateScripts = DateScripts()): Bitmap {
        val bitmap = Bitmap.createBitmap(minOf(box, 4200), (digit * 1.6f).toInt(), Bitmap.Config.ARGB_8888)
        val at = day * CivilDays.DAY_MS + 12 * 3_600_000L
        scripts.drawProtoCuneiformDate(
            Canvas(bitmap), DateScripts.Frame(Paint().apply { color = Color.WHITE }, at, box), bitmap.width / 2f, digit * 0.3f, digit
        )
        val date = UrukCalendar.dateOf(day)
        val signs = AstroCalendar.dateOfEpochDay(day).first >= ProtoCuneiform.SIGNS_FROM
        assertEquals("counted", marks(date.month) + marks(date.day) to (if (signs) 2 else 0), scripts.pressedForTest())
        return bitmap
    }

    /** Everything on it that touches, from left to right; [least] of the ink there can be, so that the lines between the cases are in it or not. */
    private fun shapesOn(bitmap: Bitmap, least: Int = 170): List<Shape> {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
        val inked = BooleanArray(w * h) { Color.alpha(pixels[it]) > least }
        val out = ArrayList<Shape>()
        val stack = ArrayDeque<Int>()
        for (from in inked.indices) if (inked[from]) {
            val points = ArrayList<Int>()
            inked[from] = false
            stack.add(from)
            while (stack.isNotEmpty()) {
                val p = stack.removeLast()
                points += p
                val x = p % w
                for (dy in -1..1) for (dx in -1..1) {
                    val q = p + dy * w + dx
                    if (x + dx in 0 until w && q in inked.indices && inked[q]) {
                        inked[q] = false
                        stack.add(q)
                    }
                }
            }
            if (points.size > 12) out += Shape(points.minOf { it % w }, points.minOf { it / w }, points.maxOf { it % w }, points.maxOf { it / w }, points, w)
        }
        return out.sortedBy { it.left }
    }

    /**
     * Every mark by itself and every sign by itself, touching nothing: as
     * many shapes as there are marks and signs. First the month, its number
     * inside the sun and not on its edge; and then the day, its number
     * after another. The month before the day, whatever this phone puts
     * first, since a count on a tablet goes from the most to the least.
     */
    @Test
    fun `a month is inside a sun and a day after one`() {
        val hanging = ArrayList<Float>()
        val lying = ArrayList<Float>()
        // Thirty-six days a month and a bit apart, and one of a month put in.
        val put = UrukCalendar.yearOf(on(-3150, 7, 1))
        assertEquals("a year with no month put in", 14, put.size)
        for (day in (0 until 36).map { on(-3100, 1, 1) + it * 31 } + (put[12] + 18)) {
            val date = UrukCalendar.dateOf(day)
            val shapes = shapesOn(picture(day))
            val text = "day ${date.day} of month ${date.month}"
            assertEquals(text, 2 + marks(date.month) + marks(date.day), shapes.size)
            // The two signs are the two tallest things there are.
            val (sunOfMonth, sunOfDay) = shapes.sortedByDescending { it.tall }.take(2).sortedBy { it.left }
            assertEquals("$text: the first is not the month's", shapes.first(), sunOfMonth)
            assertTrue("$text: a sun that is not shut in", sunOfMonth.shut && sunOfDay.shut)
            assertEquals("$text: the months in the first", marks(date.month), shapes.count { sunOfMonth.has(it) })
            assertEquals("$text: between the two", 0, shapes.count { it != sunOfDay && it.right > sunOfMonth.right && it.left < sunOfDay.right })
            assertEquals("$text: the days after the second", marks(date.day), shapes.count { it.left > sunOfDay.right })
            for (one in shapes.filter { it.left > sunOfDay.right }.takeLast(date.day % 10)) hanging += one.deepAtTheTop
            for (one in shapes.filter { sunOfMonth.has(it) }.takeLast(date.month % 10)) lying += one.deepOnTheLeft
        }
        println("MEASURE solid at the deep end for one at the other: days ${hanging.minOrNull()} to ${hanging.maxOrNull()}, months ${lying.minOrNull()} to ${lying.maxOrNull()}")
        assertTrue("a day does not hang from its deep end: ${hanging.minOrNull()}", hanging.all { it > 1.6f })
        assertTrue("a month is not pressed from the left: ${lying.minOrNull()}", lying.all { it > 1.2f })
    }

    /** For the first century and a half there are numbers and no signs, and a line between the two of them, or they would be one; and none once each has a sun. */
    @Test
    fun `before there were signs there were numbers`() {
        for (day in listOf(on(-3400, 3, 12), on(-3351, 12, 31))) {
            val date = UrukCalendar.dateOf(day)
            val early = picture(day)
            assertEquals("numbers", marks(date.month) + marks(date.day), shapesOn(early).size)
            assertEquals("and the line between them", marks(date.month) + marks(date.day) + 1, shapesOn(early, least = 90).size)
            // Which is after the month and before the day.
            val line = shapesOn(early, least = 90).maxByOrNull { it.tall }!!
            assertEquals("the month before it", marks(date.month), shapesOn(early).count { it.right < line.left })
        }
        val late = picture(on(-3350, 1, 1))
        val date = UrukCalendar.dateOf(on(-3350, 1, 1))
        assertEquals("the signs", 2 + marks(date.month) + marks(date.day), shapesOn(late).size)
        assertEquals("and no line", shapesOn(late).size, shapesOn(late, least = 90).size)
    }

    /** Three by three: in fewer rows the sun they are in is as wide as two. */
    @Test
    fun `nine months are three by three in their sun`() {
        val day = on(-3100, 1, 1)
        assertEquals("the first of January of 3101 BC", UrukCalendar.Date(9, 22), UrukCalendar.dateOf(day))
        val shapes = shapesOn(picture(day))
        val nine = shapes.filter { shapes.first().has(it) }
        assertEquals("nine months are not in the first sign", 9, nine.size)
        assertEquals("nine months are not in three rows", 3, 1 + nine.map { it.top }.sorted().zipWithNext().count { (one, next) -> next - one > 12 })
    }

    /** One date after another by the same hand, as the sky is wound: each on clay of its own. */
    @Test
    fun `a date is not pressed over the one before`() {
        val hand = DateScripts()
        picture(on(-3200, 9, 29), scripts = hand)
        assertTrue(picture(on(-3100, 1, 1), scripts = hand).sameAs(picture(on(-3100, 1, 1))))
    }

    /** However many marks it takes, the row is between the arrows and on its line. */
    @Test
    fun `the longest date there is fits in the row`() {
        val box = 836
        val digit = 65f
        var widest = 0
        for (from in listOf(on(-3400, 5, 1), on(-3150, 5, 1))) for (day in from until from + 400 step 3) {
            val date = UrukCalendar.dateOf(day)
            val bitmap = picture(day, digit = digit, box = box)
            val row = IntArray(box)
            for (y in 0 until bitmap.height) {
                bitmap.getPixels(row, 0, box, 0, y, box, 1)
                val from = row.indexOfFirst { Color.alpha(it) > 60 }
                if (from < 0) continue
                val to = row.indexOfLast { Color.alpha(it) > 60 }
                assertTrue("$date runs from $from to $to of $box", from >= box * 0.02f && to < box * 0.98f)
                assertTrue("$date is written at $y", y > digit * 0.3f - digit * 0.12f && y < digit * 1.3f + digit * 0.12f)
                widest = maxOf(widest, to - from)
            }
        }
        println("MEASURE the widest date in clay: $widest of $box")
        assertTrue("there is next to nothing in the row", widest > box * 0.3f)
    }

    /** To be looked at. */
    @Test
    fun `dates in clay`() {
        val dates = listOf(Triple(-3000 - 1, 1, 1), Triple(-3099, 2, 14), Triple(-3199, 7, 29), Triple(-3349, 12, 31), Triple(-3400, 6, 24), Triple(-3500, 9, 9))
        val sheet = Bitmap.createBitmap(1000, 130 * dates.size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(ClockThemes.SKY.face)
        val ink = Paint().apply { color = ClockThemes.SKY.numeral }
        dates.forEachIndexed { i, (year, month, day) ->
            val at = AstroCalendar.msOf(year, month, day) + 12 * 3_600_000L
            DateScripts().drawProtoCuneiformDate(canvas, DateScripts.Frame(ink, at, 836), 500f, 130f * i + 30f, 65f)
        }
        val out = File("build/screenshots").apply { mkdirs() }
        File(out, "clay.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT clay")
    }

    // ------------------------------------------------------------- on the dial

    private fun sky(): ClockView {
        val controller = org.robolectric.Robolectric
            .buildActivity(MainActivity::class.java).setup()
        val clock = controller.get().clockForTest()
        clock.toggleOrrery()
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(900))
        clock.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(2000, android.view.View.MeasureSpec.EXACTLY)
        )
        clock.layout(0, 0, 1080, 2000)
        return clock
    }

    private fun canvas() = android.graphics.Canvas(
        android.graphics.Bitmap.createBitmap(
            1080, 2000, android.graphics.Bitmap.Config.ARGB_8888
        )
    )

    /** Three thousand years of hieroglyphs, and clay before them. */
    @Test
    fun `the scripts change where the writing did`() {
        // The named years are the first ones on the near side of each
        // handover: Egypt begins at -3000 and writing at -3500, so those
        // years themselves are written and the ones before them are not.
        assertEquals(OrreryYear.Script.EGYPTIAN, OrreryYear.scriptFor(-3000))
        assertEquals(OrreryYear.Script.PROTO_CUNEIFORM, OrreryYear.scriptFor(-3001))
        assertEquals(OrreryYear.Script.PROTO_CUNEIFORM, OrreryYear.scriptFor(-3500))
        assertEquals(OrreryYear.Script.NONE, OrreryYear.scriptFor(-3501))
        assertEquals(OrreryYear.Script.NONE, OrreryYear.scriptFor(-40_000))
    }

    /**
     * And the dial writes in clay when it is standing there.
     *
     * Counted rather than looked at, because the way this goes wrong is
     * silent: a date with no writing of its own falls through to the
     * seven-bar row and comes out as ordinary digits under a Bronze Age
     * sky, which looks finished.
     */
    @Test
    fun `a date before Egypt is pressed into clay`() {
        val clock = sky()
        clock.windOrreryToYearForTest(-3200)
        assertEquals(
            "a year before Egypt is not in clay",
            OrreryYear.Script.PROTO_CUNEIFORM, clock.orreryScript()
        )
        clock.draw(canvas())
        assertTrue(
            "nothing was pressed into the clay",
            clock.pressedForTest().first > 0
        )
        assertEquals("part of it went to the Roman row", 0, clock.barsPaintedForTest())
        assertEquals("part of it went to the far-future face", 0, clock.yautjaCharsForTest())
        assertEquals("part of it was carved", 0, clock.egyptiansPaintedForTest())
    }

    /**
     * The clay has the Moon's day, whatever calendar the phone keeps.
     *
     * The row read the day and the month off the phone's own calendar once,
     * and a phone on the Japanese imperial one has no Julian one behind it,
     * so that five thousand years back its day was weeks out.
     */
    @Test
    fun `the clay has the Moon's date whatever calendar the phone keeps`() {
        val clock = sky()
        clock.windOrreryToYearForTest(-3200)
        val at = clock.orreryMsForTest()
        val date = UrukCalendar.dateOf(CivilDays.dayOf(at, java.util.TimeZone.getDefault().getOffset(at)))
        val keep = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale("ja", "JP", "JP"))
            clock.draw(canvas())
            assertEquals("the marks are not day ${date.day} of month ${date.month}", marks(date.month) + marks(date.day) to 2, clock.pressedForTest())
        } finally {
            java.util.Locale.setDefault(keep)
        }
    }

    /** And it goes back to hieroglyphs on the other side of the handover. */
    @Test
    fun `a date after Egypt begins is carved and not pressed`() {
        val clock = sky()
        clock.windOrreryToYearForTest(-1250)
        clock.draw(canvas())
        assertTrue("nothing was carved", clock.egyptiansPaintedForTest() > 0)
        assertEquals(
            "a hieroglyphic date is being pressed into clay",
            0 to 0, clock.pressedForTest()
        )
    }

    /**
     * Before writing there is no date at all — not an empty one.
     *
     * This is the whole point of the [OrreryYear.Script.NONE] branch, and
     * it is the one thing here a blank string would fake: a row that is
     * drawn and happens to be empty still reserves its line and still
     * counts as a display, and the difference only shows in whether
     * anything was painted.
     */
    @Test
    fun `before writing there is no date`() {
        val clock = sky()
        clock.windOrreryToYearForTest(-9000)
        assertEquals(OrreryYear.Script.NONE, clock.orreryScript())
        assertEquals(
            "a date was written eleven thousand years before anybody wrote one",
            "", clock.orreryDateDigits()
        )
        clock.draw(canvas())
        assertEquals("clay", 0 to 0, clock.pressedForTest())
        assertEquals("hieroglyphs", 0, clock.egyptiansPaintedForTest())
        assertEquals("Roman bars", 0, clock.barsPaintedForTest())
        assertEquals("characters in the far-future face", 0, clock.yautjaCharsForTest())
        assertTrue("there is something to press where there is no date", clock.dateRowForTest().isEmpty)
        // But where in time it is can be read, in our own words, which are
        // not the sky's: "que entiendan la fecha".
        assertEquals(null to "15 Jun 9001 BC, Julian", clock.captionsForTest())
    }

    /**
     * Under the clay it says what the clay says, for whoever has been wound
     * back there, and never without our own date: "en principio esto debería
     * servir para viajar en el tiempo y que entiendan la fecha".
     *
     * There was nothing, by the rule the star follows, since nobody knows
     * what was spoken in Uruk. It is still not a caption in their language;
     * it is one in the reader's, like the note.
     */
    @Test
    fun `what a date in clay says is said under it`() {
        val clock = sky()
        clock.nudgeOrreryForTest(AstroCalendar.msOf(-3100, 1, 1) + 12 * 3_600_000L - clock.orreryMsForTest())
        assertEquals("Month 9, day 22 of the Moon" to "1 Jan 3101 BC, Julian", clock.captionsForTest())
        clock.nudgeOrreryForTest(9 * CivilDays.DAY_MS)
        assertEquals("Month 10, day 1 of the Moon" to "10 Jan 3101 BC, Julian", clock.captionsForTest())
        clock.nudgeOrreryForTest(-300 * 365 * CivilDays.DAY_MS)
        assertEquals("before there were signs", "Month 12, day 1 of the Moon" to "25 Mar 3401 BC, Julian", clock.captionsForTest())
    }
}
