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
                canvas, DateScripts.Frame(white, 0L, true, w), Latin.day(y, 12, 14) + "\n" + year(y), 100f + w / 2f, 40f, digit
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
        DateScripts().drawPrintedDate(Canvas(picture), DateScripts.Frame(white, 0L, true, 1600), Latin.day(200, 3, 15) + "\n" + year(200), 800f, 40f, 65f)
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

    /**
     * What is said of the day goes under both lines of it: on a tall screen,
     * and on one lying on its side, where the row stands on the foot of the
     * screen and has to stand that much higher.
     */
    @Test
    fun `what is said under a Roman date is under all of it and on the glass`() {
        for ((w, h) in listOf(1080 to 1700, 1900 to 1000)) {
            val sky = skyOn(79, 8, 24, w, h)
            assertEquals(null to "24 Aug 79, Julian", sky.captionsForTest())
            val picture = sky.drawn()
            val r = sky.dialRadiusForTest()
            // The date is in the clock's own colour, and what is said in one that is hardly one.
            fun rows(ink: (Int) -> Boolean) = (h / 2 + (r * 0.7f).toInt() until h).filter { y ->
                (w / 2 - (r * 0.3f).toInt()..w / 2 + (r * 0.3f).toInt()).any { x -> ink(picture.getPixel(x, y)) }
            }
            val date = rows { Color.alpha(it) > 150 && Color.blue(it) - Color.red(it) > 90 }
            val said = rows { Color.red(it) * Color.alpha(it) / 255 > 110 && kotlin.math.abs(Color.blue(it) - Color.red(it)) < 25 }
            assertTrue("on $w by $h nothing is said: ${said.size} rows", said.size > r * 0.03f)
            assertTrue("on $w by $h said at ${said.first()}, and the year ends at ${date.last()}", said.first() > date.last() + r * 0.01f)
            assertTrue("on $w by $h said as far down as ${said.last()} of $h", said.last() < h - 1 && said.last() - said.first() < r * 0.09f)
        }
        assertEquals("a date of one line pushes it down", 0f, DateScripts.deeper("15/6/1750"), 0f)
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
