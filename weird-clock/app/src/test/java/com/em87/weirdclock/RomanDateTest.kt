package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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

/**
 * A date as Rome wrote it, under the sky of its own years: the day by how
 * long it is to the Kalends, the Nones or the Ides, and the year by whose
 * it was — see [Latin.day], [Latin.year] and [Consuls].
 *
 * "Fecha romana de verdad: con cónsules, calendas, nonas e idus." It was
 * ours in its letters: XXIV·VIII·LXXIX for the day Vesuvius buried Pompeii,
 * which nobody there would have known for a date.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class RomanDateTest {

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

    // ------------------------------------------------------------- the day

    /**
     * What the day of a date was called, from the one document that says it
     * and is the rule: *Inter gravissimas*, of 1582. The equinox is kept on
     * "XII Kalendas Aprilis"; the day after Saint Francis's, which is "IV
     * Nonas", is called "Idus Octobris"; the one that comes next is
     * "septimodecimo Kalendas Novembris" and the Sunday after it "XVI";
     * and it is given at Frascati "sexto Kalendas Martii", which was the
     * 24th of February.
     */
    @Test
    fun `the days in the bull that mended the calendar are the ones it says`() {
        assertEquals("XII KAL APR", Latin.day(1582, 3, 21))
        assertEquals("IV NON OCT", Latin.day(1582, 10, 4))
        assertEquals("ID OCT", Latin.day(1582, 10, 15))
        assertEquals("XVII KAL NOV", Latin.day(1582, 10, 16))
        assertEquals("XVI KAL NOV", Latin.day(1582, 10, 17))
        assertEquals("VI KAL MAR", Latin.day(1582, 2, 24))
    }

    /** And from Rome itself, in the numbers it used. */
    @Test
    fun `the days Rome wrote of are the ones it wrote`() {
        // Augustus died "XIIII Kal. Septemb." (Suetonius); Vesuvius,
        // "nonum kal. Septembres" (Pliny); the bridge, by the calendar of
        // 354, "V kal. Nov."; and Christmas, by the same book, "VIII kal. Ian."
        assertEquals("A D XIIII KAL SEP", Latin.day(14, 8, 19))
        assertEquals("A D VIIII KAL SEP", Latin.day(79, 8, 24))
        assertEquals("A D V KAL NOV", Latin.day(312, 10, 28))
        assertEquals("A D VIII KAL IAN", Latin.day(354, 12, 25))
        assertEquals("KAL IAN", Latin.day(1, 1, 1))
        assertEquals("ID MAR", Latin.day(200, 3, 15))
        assertEquals("PRID ID MAR", Latin.day(200, 3, 14))
        assertEquals("PRID KAL IAN", Latin.day(541, 12, 31))
        // The next day there were no more consuls, nor A D to be told from the Lord's.
        assertEquals("KAL IAN", Latin.day(542, 1, 1))
        assertEquals("IV NON IAN", Latin.day(542, 1, 2))
        assertEquals("A D IIII NON IAN", Latin.day(541, 1, 2))
    }

    /**
     * Read back, every day of a year comes to the day it was: the next
     * Kalends, Nones or Ides of the month it names is as many days on as it
     * says less one, and in a leap February, whose 24th is said twice, one
     * more until it has been.
     */
    @Test
    fun `every day of a year counts down to the day it names`() {
        val numbers = (1..19).associateBy { Roman.added(it) } + (1..19).associateBy { Roman.of(it) }
        for (year in listOf(3, 4, 541, 1000, 1499, 1580)) {
            val said = HashSet<String>()
            for (at in AstroCalendar.epochDayOf(year, 1, 1) until AstroCalendar.epochDayOf(year + 1, 1, 1)) {
                val (y, month, day) = AstroCalendar.dateOfEpochDay(at)
                val text = Latin.day(y, month, day)
                assertTrue("$text is said of two days of $year", said.add(text))
                val words = text.removePrefix("A D ").removePrefix("BIS ").split(' ')
                val (mark, of) = words.takeLast(2)
                val counted = when {
                    words.size == 2 -> 1
                    words[0] == "PRID" -> 2
                    else -> numbers.getValue(words[0]).also { assertTrue("$text is the eve", it > 2) }
                }
                var on = at
                while (true) {
                    val (_, m, d) = AstroCalendar.dateOfEpochDay(on)
                    if (Latin.marker(m, d) == mark && Latin.MONTHS_SHORT[m - 1] == of) break
                    on++
                    assertTrue("$text of $day/$month/$year is before nothing", on < at + 40)
                }
                val twice = month == 2 && year % 4 == 0 && day in 14..24
                assertEquals("$text, of $day/$month/$year", counted - 1 + (if (twice) 1 else 0), on - at)
                assertEquals("$text of $year", year <= 541 && counted > 2, text.startsWith("A D "))
            }
        }
    }

    @Test
    fun `in a leap year the sixth before the Kalends of March is said twice`() {
        assertEquals("A D VII KAL MAR", Latin.day(8, 2, 23))
        assertEquals("A D BIS VI KAL MAR", Latin.day(8, 2, 24))
        assertEquals("A D VI KAL MAR", Latin.day(8, 2, 25))
        assertEquals("PRID KAL MAR", Latin.day(8, 2, 29))
        assertEquals("BIS VI KAL MAR", Latin.day(1584, 2, 24))
        assertEquals("A D VI KAL MAR", Latin.day(9, 2, 24))
        assertEquals("PRID KAL MAR", Latin.day(9, 2, 28))
    }

    // ------------------------------------------------------------ the year

    private fun year(of: Int) = Latin.year(context.resources, of)

    /** The years a great deal happened in, by who they were called after. */
    @Test
    fun `a year is called by its consuls`() {
        assertEquals("CAESARE ET PAVLLO COS", year(1))
        assertEquals("CAMERINO ET SABINO COS", year(9))
        assertEquals("DVOBVS SEXTIS COS", year(14))
        assertEquals("DVOBVS GEMINIS COS", year(29))
        assertEquals("TIBERIO CAES V ET SEIANO COS", year(31))
        assertEquals("GALBA II ET VINIO COS", year(69))
        assertEquals("VESPASIANO VIIII ET TITO VII COS", year(79))
        assertEquals("NIGRO ET APRONIANO COS", year(117))
        assertEquals("DVOBVS AVGVSTIS COS", year(161))
        assertEquals("ANTONINO IIII ET BALBINO II COS", year(213))
        assertEquals("CARO II ET CARINO COS", year(283))
        // Diocletian's time, and what it was cut as from then on.
        assertEquals("CARINO II ET NVMERIANO CONSS", year(284))
        assertEquals("CONSTANTINO II ET LICINIO II CONSS", year(312))
        assertEquals("CONSTANTIO VII ET CONSTANTIO CAES III CONSS", year(354))
        assertEquals("VALENTE VI ET VALENTINIANO II AVGG CONSS", year(378))
        assertEquals("VARANE CONS", year(410))
        assertEquals("BASILISCO II ET ARMATO CONSS", year(476))
        assertEquals("BASILIO CONS", year(541))
    }

    @Test
    fun `a year with nobody to be called after is the one after somebody's`() {
        assertEquals("POST CONS SERGII ET NIGRINIANI", year(351))
        assertEquals("ITERVM POST CONS BELISARII", year(537))
    }

    @Test
    fun `and when there were no more, the Lord's`() {
        assertEquals("ANNO DOMINI DXLII", year(542))
        assertEquals("ANNO DOMINI MLXVI", year(1066))
        assertEquals("ANNO DOMINI MDXCIX", year(1599))
    }

    /** Five hundred and forty-one of them, in letters Rome had, and none two spaces apart or blank. */
    @Test
    fun `every year has its own`() {
        val figures = Regex("[IVX]+")
        for (y in 1..Consuls.LAST) {
            val text = year(y)
            assertTrue("$y: '$text'", Regex("[ABCDEFGHILMNOPQRSTVXYZ]+( [ABCDEFGHILMNOPQRSTVXYZ]+)+").matches(text))
            for (word in text.split(' ')) if (figures.matches(word)) {
                assertTrue("$y counts $word in '$text'", (2..19).any { Roman.added(it) == word })
            }
            assertTrue("$y: '$text'", text.endsWith(" COS") || text.endsWith(" CONS") || text.endsWith(" CONSS") || "POST CONS " in text)
        }
        assertEquals("a line too many", Consuls.LAST, context.resources.openRawResource(R.raw.consuls).bufferedReader().readLines().size)
    }

    /**
     * An emperor's consulships, each in its year: what a slip in a list of a
     * thousand names would most easily put out, and what is best known.
     */
    @Test
    fun `the emperors are consuls as many times as they were`() {
        val known = mapOf(
            "VESPASIANO" to listOf(70 to 2, 71 to 3, 72 to 4, 74 to 5, 75 to 6, 76 to 7, 77 to 8, 79 to 9),
            "DOMITIANO" to listOf(73 to 2, 80 to 7, 82 to 8, 83 to 9, 84 to 10, 85 to 11, 86 to 12, 87 to 13, 88 to 14, 90 to 15, 92 to 16, 95 to 17),
            "TRAIANO" to listOf(91 to 1, 98 to 2, 100 to 3, 101 to 4, 103 to 5, 112 to 6),
            "HADRIANO" to listOf(118 to 2, 119 to 3),
            "GALLIENO" to listOf(254 to 1, 255 to 2, 257 to 3, 261 to 4, 262 to 5, 264 to 6, 266 to 7),
            "PROBO" to listOf(277 to 1, 278 to 2, 279 to 3, 281 to 4, 282 to 5),
            "DIOCLETIANO" to listOf(285 to 2, 287 to 3, 290 to 4, 293 to 5, 296 to 6, 299 to 7, 303 to 8, 304 to 9, 308 to 10),
            "GRATIANO" to listOf(366 to 1, 371 to 2, 374 to 3, 377 to 4, 380 to 5),
            "HONORIO" to listOf(386 to 1, 394 to 2, 396 to 3, 398 to 4, 402 to 5, 404 to 6, 407 to 7, 409 to 8, 412 to 9, 415 to 10, 417 to 11, 418 to 12, 422 to 13),
            "IVSTINIANO" to listOf(521 to 1, 528 to 2, 533 to 3, 534 to 4)
        )
        for ((name, times) in known) for (y in times.first().first..times.last().first) {
            val words = year(y).split(' ')
            val at = words.indexOf(name)
            // Two others of the name are nobody's emperor: the consuls of 310 and 228 are out of these years.
            val time = if (at < 0) null else words.drop(at + 1).firstOrNull { it != "AVG" }.let { next -> (2..19).firstOrNull { Roman.added(it) == next } ?: 1 }
            assertEquals("$name in $y: ${year(y)}", times.toMap()[y], time)
        }
    }

    // --------------------------------------------------------- on the glass

    /** A dial with its sky wound to noon of a day, laid out on a phone. */
    private fun skyOn(year: Int, month: Int, day: Int, width: Int = 1080, height: Int = 1700): ClockView {
        val clock = ClockView(context)
        clock.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        clock.layout(0, 0, width, height)
        clock.toggleOrrery()
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(1500))
        clock.nudgeOrreryForTest(AstroCalendar.msOf(year, month, day) + 12 * 3_600_000L - clock.orreryMsForTest())
        return clock
    }

    private fun ClockView.drawn(): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }

    @Test
    fun `the sky writes the day on one line and whose year it was on the next`() {
        val sky = skyOn(79, 8, 24)
        assertEquals("A D VIIII KAL SEP\nVESPASIANO VIIII ET TITO VII COS", sky.orreryDateDigits())
        val picture = sky.drawn()
        assertEquals("not all of it was set in type", sky.orreryDateDigits().length, sky.printedCharsForTest())
        val out = File("build/screenshots").apply { mkdirs() }
        File(out, "roman-79.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        for ((name, on) in listOf("roman-1590" to skyOn(1590, 2, 4), "roman-329" to skyOn(329, 12, 14), "roman-200" to skyOn(200, 3, 15))) {
            File(out, "$name.png").outputStream().use { on.drawn().compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT $name ${on.orreryDateDigits().replace('\n', '/')} ${on.captionsForTest()}")
        }
    }

    /** Whichever day, whichever year, a line is no wider than there is room for between the arrows, and the second is under the first. */
    @Test
    fun `however long a year's names are they are between the arrows`() {
        val white = Paint().apply { color = Color.WHITE }
        val w = 760
        val h = 200
        val digit = 65f
        val scripts = DateScripts()
        val picture = Bitmap.createBitmap(w + 200, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        val row = IntArray(w + 200)
        var widest = 0
        for (y in (1..541).toList() + listOf(542, 888, 1388, 1488, 1588)) {
            picture.eraseColor(Color.TRANSPARENT)
            // The longest day there is.
            scripts.drawPrintedDate(
                canvas, DateScripts.Frame(white, 0L, w), Latin.day(y, 12, 14) + "\n" + year(y), 100f + w / 2f, 40f, digit
            )
            val inked = (0 until h).filter { line ->
                picture.getPixels(row, 0, w + 200, 0, line, w + 200, 1)
                val from = row.indexOfFirst { Color.alpha(it) > 100 }
                if (from < 0) return@filter false
                val to = row.indexOfLast { Color.alpha(it) > 100 }
                assertTrue("$y runs from ${from - 100} to ${to - 100} of $w", from >= 100 && to < 100 + w)
                widest = maxOf(widest, to - from)
                true
            }
            // Two lines of it, with nothing between them.
            val gaps = inked.zipWithNext().count { (a, b) -> b > a + 1 }
            assertEquals("$y is not two lines", 1, gaps)
        }
        println("MEASURE the widest line of a Roman date: $widest of $w")
        assertTrue("nothing comes near filling the room there is", widest > w * 0.85)
    }

    /** Between one word and the next a dot half way up, which is what an inscription put there. */
    @Test
    fun `there is a dot between one word and the next`() {
        val picture = Bitmap.createBitmap(1600, 200, Bitmap.Config.ARGB_8888)
        val white = Paint().apply { color = Color.WHITE }
        DateScripts().drawPrintedDate(Canvas(picture), DateScripts.Frame(white, 0L, 1600), Latin.day(200, 3, 15) + "\n" + year(200), 800f, 40f, 65f)
        fun ink(x: Int, y: Int) = Color.alpha(picture.getPixel(x, y)) > 100
        /** From where to where, each time, there is some. */
        fun runs(all: IntRange, some: (Int) -> Boolean): List<IntRange> {
            val out = ArrayList<IntRange>()
            for (i in all) if (some(i)) out.lastOrNull()?.takeIf { it.last == i - 1 }?.let { out[out.lastIndex] = it.first..i } ?: out.add(i..i)
            return out
        }
        val lines = runs(0 until 200) { y -> (0 until 1600).any { x -> ink(x, y) } }
        assertEquals("ID MAR over SEVERO ET VICTORINO COS", 2, lines.size)
        for ((line, words) in lines.zip(listOf(2, 4))) {
            val tall = line.last - line.first + 1
            val dots = runs(0 until 1600) { x -> line.any { y -> ink(x, y) } }
                .map { across -> line.filter { y -> across.any { x -> ink(x, y) } } }
                .filter { it.size < tall * 0.35f }
            assertEquals("between $words words", words - 1, dots.size)
            for (dot in dots) assertEquals("half way up", 0.5f, (dot.average().toFloat() - line.first) / tall, 0.15f)
        }
    }

    /** Where in a picture of the sky the date is, and what is said under it: runs of rows with ink of each near the middle. */
    private fun underTheSky(sky: ClockView, picture: Bitmap): Pair<IntRange, List<IntRange>> {
        val r = sky.dialRadiusForTest()
        // The date is in the clock's own colour, and what is said in one that is hardly one.
        fun rows(ink: (Int) -> Boolean): List<IntRange> {
            val out = ArrayList<IntRange>()
            for (y in picture.height / 2 + (r * 0.7f).toInt() until picture.height) {
                if ((picture.width / 2 - (r * 0.3f).toInt()..picture.width / 2 + (r * 0.3f).toInt()).none { x -> ink(picture.getPixel(x, y)) }) continue
                if (out.lastOrNull()?.last == y - 1) out[out.lastIndex] = out.last().first..y else out.add(y..y)
            }
            return out
        }
        val date = rows { Color.alpha(it) > 150 && Color.blue(it) - Color.red(it) > 90 }
        return date.first().first..date.last().last to rows(::isSaid).filter { it.last - it.first > r * 0.03f }
    }

    private fun isSaid(colour: Int): Boolean =
        Color.red(colour) * Color.alpha(colour) / 255 > 90 && kotlin.math.abs(Color.blue(colour) - Color.red(colour)) < 25

    /**
     * What is said of the day goes under all of it, whatever it is written
     * in: signs stand taller than figures, and a Roman date has two lines.
     * On a tall screen, and on one lying on its side, where the row stands
     * on the foot of the screen and has to stand that much higher.
     */
    @Test
    fun `what is said under an old date is clear of it and on the glass`() {
        for ((name, day) in listOf("Vesuvius" to Triple(79, 8, 24), "Kadesh" to Triple(-1273, 5, 12), "clay" to Triple(-3100, 1, 1))) {
            for ((w, h) in listOf(1080 to 1700, 1900 to 1000)) {
                val sky = skyOn(day.first, day.second, day.third, w, h)
                val r = sky.dialRadiusForTest()
                val (date, said) = underTheSky(sky, sky.drawn())
                assertTrue("$name on $w by $h: nothing is said", said.isNotEmpty())
                assertTrue("$name on $w by $h is said at ${said.first().first}, and the date ends at ${date.last}", said.first().first - date.last > r * 0.015f)
                assertTrue("$name on $w by $h is said as far down as ${said.last().last} of $h", said.last().last < h - 1)
            }
        }
        assertEquals("a line of figures pushes it down", 0f, DateScripts.deeper(OrreryYear.Script.PRINTED, "15/6/1750"), 0f)
    }

    /**
     * And when there are two things to say, both can be read: one under
     * the other where there is room, and side by side where there is only
     * room for a line. The second was off the foot of a screen on its side
     * until 40.35, and it is the one that says what day it is.
     */
    @Test
    fun `two things to say are two lines on a tall screen and one on its side`() {
        for (day in listOf(Triple(200, 3, 15), Triple(-1273, 5, 12))) {
            val tall = skyOn(day.first, day.second, day.third)
            assertTrue("one thing to say", tall.captionsForTest().toList().all { it != null })
            assertEquals("lines on a tall screen", 2, underTheSky(tall, tall.drawn()).second.size)

            val wide = skyOn(day.first, day.second, day.third, 1900, 1000)
            val picture = wide.drawn()
            val line = underTheSky(wide, picture).second.single()
            val r = wide.dialRadiusForTest()
            val inked = (0 until 1900).filter { x -> line.any { y -> isSaid(picture.getPixel(x, y)) } }
            val (first, second) = wide.captionsForTest()
            // As wide as both with a space between, in the middle, and the space is where one ends.
            val letter = r * OrreryDial.CAPTION_SIZE
            // In the phone's own hand, the two of them: the only century with another says nothing.
            assertNull(wide.eraFaceForTest())
            fun width(said: String) = Paint().apply { textSize = letter }.measureText(said)
            val widths = width(first!!) to width(second!!)
            assertEquals("the width of the line", widths.first + widths.second + letter * 1.2f, (inked.last() - inked.first()).toFloat(), letter * 0.4f)
            assertEquals("the middle of it", 950f, (inked.first() + inked.last()) / 2f, letter * 0.3f)
            val (from, to) = inked.zipWithNext().maxByOrNull { (a, b) -> b - a }!!
            assertEquals("the space between the two", letter * 1.2f, (to - from).toFloat(), letter * 0.4f)
            assertEquals("where the first ends", inked.first() + widths.first, from.toFloat(), letter * 0.3f)
        }
    }

    /**
     * However long a name a king had, all of what is said is on the glass:
     * in one line on a square of it, no wider than the dial, and upright on
     * a phone on the morning Sirius is back, which is the longest there is.
     */
    @Test
    fun `the longest there is to say is on the glass`() {
        for ((w, h) in listOf(1000 to 1000, 1080 to 1700)) {
            val sky = skyOn(-341, 5, 20, w, h)
            if (h > w) {
                var days = 0
                while (!sky.captionsForTest().first!!.endsWith("back") && days++ < 366) sky.nudgeOrreryForTest(CivilDays.DAY_MS)
            }
            assertTrue("it says ${sky.captionsForTest()}", "Artaxerxes III" in sky.captionsForTest().first!!)
            val picture = sky.drawn()
            val said = underTheSky(sky, picture).second
            assertEquals("lines on $w by $h", if (h > w) 2 else 1, said.size)
            for (line in said) {
                val inked = (0 until w).filter { x -> line.any { y -> isSaid(picture.getPixel(x, y)) } }
                assertTrue("on $w by $h it runs from ${inked.first()} to ${inked.last()}", inked.first() >= w * 0.015f && inked.last() <= w * 0.985f)
                assertEquals("on $w by $h its middle", w / 2f, (inked.first() + inked.last()) / 2f, w * 0.01f)
            }
            if (h == w) {
                val long = (0 until w).filter { x -> said[0].any { y -> isSaid(picture.getPixel(x, y)) } }.let { it.last() - it.first() }
                assertTrue("it is smaller than it need be: $long of $w", long > w * 0.92f)
            }
        }
    }

    /** Before there was writing there is our own date alone, between the arrows, where theirs would be: upright and on its side. */
    @Test
    fun `before writing our own date is between the arrows`() {
        for ((w, h) in listOf(1080 to 1700, 1900 to 1000)) {
            val sky = skyOn(-3999, 6, 15, w, h)
            assertEquals(null to "15 Jun 4000 BC, Julian", sky.captionsForTest())
            val picture = sky.drawn()
            val r = sky.dialRadiusForTest()
            fun rows(across: IntRange, ink: (Int) -> Boolean) = (h / 2 + (r * 0.7f).toInt() until h).filter { y -> across.any { x -> ink(picture.getPixel(x, y)) } }
            val said = rows(w / 2 - (r * 0.3f).toInt()..w / 2 + (r * 0.3f).toInt(), ::isSaid)
            val arrow = rows(w / 2 - (r * 1.07f).toInt()..w / 2 - (r * 0.95f).toInt()) { Color.alpha(it) > 100 && Color.blue(it) - Color.red(it) > 60 }
            assertTrue("on $w by $h: nothing said, or no arrow", said.isNotEmpty() && arrow.isNotEmpty())
            assertEquals("on $w by $h it is not level with the arrows", arrow.average().toFloat(), said.average().toFloat(), r * 0.02f)
        }
    }

    /**
     * And in our own words what day that is, on a calendar anybody has: as
     * it was already said of every date before 1582, and for as long as
     * there is no number of ours in the date.
     */
    @Test
    fun `under a Roman date it says which day that is`() {
        assertEquals("24 Aug 79, Julian", skyOn(79, 8, 24).orreryCalendarNote())
        assertEquals("4 Oct 1582, Julian", skyOn(1582, 10, 4).orreryCalendarNote())
        assertEquals("15 Oct 1582, Gregorian", skyOn(1582, 10, 15).orreryCalendarNote())
        assertEquals("31 Dec 1599, Gregorian", skyOn(1599, 12, 31).orreryCalendarNote())
        assertNull(skyOn(1600, 1, 1).orreryCalendarNote())
    }
}
