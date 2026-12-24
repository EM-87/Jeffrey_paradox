package com.em87.weirdclock

import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A date written the way Egypt wrote them, and not ours in fancy dress.
 *
 * The old hieroglyph date was our own date carved: day, month, year, in the
 * Gregorian arrangement, with the year counted back from an epoch nobody in
 * Egypt had heard of. Every claim in this file is a way of asking whether
 * what replaced it is a different *calendar* rather than a different
 * typeface — a year of 365 days that never has a leap day, three seasons
 * named for the Nile, five days at the end that belong to no month, and a
 * year count that starts again with every king.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class EgyptianCalendarTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun wipe() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear()
            .putBoolean(Prefs.MOON_PHASE, true)
            .putBoolean(Prefs.ORRERY, true)
            .commit()
    }

    /** An instant, given in UTC so the test does not depend on a zone. */
    private fun at(year: Int, month: Int, day: Int): Long {
        val cal = java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("UTC"))
        cal.clear()
        if (year < 1) {
            cal.set(java.util.Calendar.ERA, java.util.GregorianCalendar.BC)
            cal.set(1 - year, month - 1, day, 12, 0)
        } else {
            cal.set(year, month - 1, day, 12, 0)
        }
        return cal.timeInMillis
    }

    private fun dateOf(year: Int, month: Int, day: Int): EgyptianCalendar.Date =
        EgyptianCalendar.dateOf(CivilDays.dayOf(at(year, month, day), 0))

    // ------------------------------------------------------------ the anchor

    /**
     * The peg the whole calendar hangs on: 1 Thoth of year 1 of
     * Nabonassar, 26 February 747 BC.
     *
     * Checked against the Julian Day Number rather than against the
     * arithmetic that uses it, because the arithmetic is one division and
     * the only thing that can be wrong with it is the number it divides
     * from. Every published table of Egyptian dates is hung on this peg,
     * which is why it is this one.
     */
    @Test
    fun `the era of nabonassar falls where the tables put it`() {
        // 26 February 747 BC, Julian — which is what a Calendar gives for a
        // date that far back, since it keeps the Julian reckoning before
        // 1582.
        val jdn = CivilDays.dayOf(at(-746, 2, 26), 0) + 2_440_588
        assertEquals(
            "the anchor is not 26 February 747 BC",
            EgyptianCalendar.NABONASSAR_JDN, jdn
        )
        val date = EgyptianCalendar.dateOf(CivilDays.dayOf(at(-746, 2, 26), 0))
        assertEquals("the anchor is not 1 Thoth", 1, date.day)
        assertEquals(EgyptianCalendar.Season.AKHET, date.season)
        assertEquals("nor month one of it", 1, date.monthOfSeason)
    }

    // -------------------------------------------------------- the year itself

    /**
     * Three hundred and sixty-five days, every year, with no exceptions.
     *
     * This is the whole of what makes it a different calendar and not a
     * relabelling of ours: walked a day at a time, the date comes round
     * after exactly 365 days whatever year it is in, including the ones
     * ours calls leap years.
     */
    @Test
    fun `the year is three hundred and sixty five days and never three hundred and sixty six`() {
        var seen = 0
        var day = at(-1250, 1, 1)
        val first = EgyptianCalendar.dateOf(CivilDays.dayOf(day, 0))
        for (step in 1..365) {
            day += CivilDays.DAY_MS
            seen++
            val d = EgyptianCalendar.dateOf(CivilDays.dayOf(day, 0))
            if (step < 365) {
                assertTrue(
                    "the date came round after only $step days",
                    d.day != first.day || d.season != first.season ||
                        d.monthOfSeason != first.monthOfSeason ||
                        d.epagomenal != first.epagomenal
                )
            }
        }
        val round = EgyptianCalendar.dateOf(CivilDays.dayOf(day, 0))
        assertEquals(365, seen)
        assertEquals("the year is not 365 days long", first.day, round.day)
        assertEquals(first.season, round.season)
        assertEquals(first.monthOfSeason, round.monthOfSeason)
        assertEquals(first.epagomenal, round.epagomenal)
    }

    /**
     * Twelve months of thirty and five days over, and every day of the year
     * is one or the other.
     */
    @Test
    fun `every day of the year is a month day or one of the five`() {
        var months = 0
        var over = 0
        var day = at(-1250, 1, 1)
        for (step in 0 until 365) {
            val d = EgyptianCalendar.dateOf(CivilDays.dayOf(day, 0))
            if (d.epagomenal) {
                over++
                assertNull("a day upon the year was given a season", d.season)
                assertEquals("and a month", 0, d.monthOfSeason)
                assertTrue("there are more than five of them", d.day in 1..5)
            } else {
                months++
                assertNotNull(d.season)
                assertTrue("month ${d.monthOfSeason} of a season", d.monthOfSeason in 1..4)
                assertTrue("day ${d.day} of a month", d.day in 1..30)
            }
            day += CivilDays.DAY_MS
        }
        assertEquals("the months do not add up to twelve thirties", 360, months)
        assertEquals("there are not five days upon the year", 5, over)
    }

    /**
     * The seasons come round in order, four months each.
     *
     * Named for the Nile and not for the sun: the flood, the land coming
     * out from under it, and the harvest.
     */
    @Test
    fun `the three seasons are four months each and come round in order`() {
        val seen = mutableListOf<Pair<EgyptianCalendar.Season, Int>>()
        var day = at(-746, 2, 26)
        for (step in 0 until 360) {
            val d = EgyptianCalendar.dateOf(CivilDays.dayOf(day, 0))
            val key = d.season!! to d.monthOfSeason
            if (seen.lastOrNull() != key) seen.add(key)
            day += CivilDays.DAY_MS
        }
        assertEquals(
            "the year is not three seasons of four months",
            listOf(
                EgyptianCalendar.Season.AKHET to 1, EgyptianCalendar.Season.AKHET to 2,
                EgyptianCalendar.Season.AKHET to 3, EgyptianCalendar.Season.AKHET to 4,
                EgyptianCalendar.Season.PERET to 1, EgyptianCalendar.Season.PERET to 2,
                EgyptianCalendar.Season.PERET to 3, EgyptianCalendar.Season.PERET to 4,
                EgyptianCalendar.Season.SHEMU to 1, EgyptianCalendar.Season.SHEMU to 2,
                EgyptianCalendar.Season.SHEMU to 3, EgyptianCalendar.Season.SHEMU to 4
            ),
            seen
        )
    }

    /**
     * And the year wanders: 1 Thoth walks all the way round the sun's year
     * and comes home after fourteen hundred and sixty of them.
     *
     * The famous consequence of having no leap day, and the reason the
     * seasons stopped matching their own names. Measured against our own
     * calendar, which does keep step with the sun: the day of *our* year
     * that 1 Thoth falls on slides forward by about a day every four
     * years.
     */
    @Test
    fun `the civil year wanders against the sun`() {
        fun thothIn(year: Int): Int {
            var day = at(year, 1, 1)
            for (step in 0 until 366) {
                val d = EgyptianCalendar.dateOf(CivilDays.dayOf(day, 0))
                if (!d.epagomenal && d.season == EgyptianCalendar.Season.AKHET &&
                    d.monthOfSeason == 1 && d.day == 1
                ) {
                    return CivilDays.dayOf(day, 0) - CivilDays.epochDay(year, 1, 1)
                }
                day += CivilDays.DAY_MS
            }
            return -1
        }
        val early = thothIn(-1250)
        val late = thothIn(-1210)
        assertTrue("1 Thoth was not found at all", early >= 0 && late >= 0)
        // *Backwards*, and that is the direction, not a sign slip: the
        // Egyptian year is 365 days and the Julian one 365¼, so after four
        // Egyptian years only 1,460 days have gone by against our 1,461
        // and New Year has arrived a day early. Forty years is ten days of
        // it. Said the other way round, which is how it is usually said:
        // the seasons walk *forwards* through the Egyptian year, and after
        // fourteen and a half centuries they have been all the way round.
        val moved = late - early
        assertTrue(
            "1 Thoth moved $moved days of our year in forty of them, and it " +
                "should have gone ten days backwards",
            moved in -11..-9
        )
    }

    // -------------------------------------------------------------- the kings

    /** The date on a day of ours, as a scribe had it: whose year, which one, and the day. */
    private fun carved(year: Int, month: Int, day: Int): String {
        val d = dateOf(year, month, day)
        val of = if (d.epagomenal) "day ${d.day} upon the year" else "${d.monthOfSeason} ${d.season} ${d.day}"
        return "${d.king?.name}, ${d.regnalYear}, $of"
    }

    /**
     * Five dates that are still there to be read, each on a day the books
     * agree on: whose year it is, which of his, and the day of it.
     *
     * The year of a battle under Ramesses turns on the day he took the
     * throne, and the year of a decree under a Ptolemy on New Year's day;
     * neither of them turns on the first of January, so a count that does
     * is a year out in one of these or in another.
     */
    @Test
    fun `the dates on the monuments come out as they were cut`() {
        // The Bulletin of the battle of Kadesh, in May of 1274 BC: "Year 5,
        // third month of the third season, day 9".
        assertEquals("Ramesses II, 5, 3 SHEMU 9", carved(-1273, 5, 12))
        // The annals at Karnak: "Year 23, first month of the third season,
        // on the fourth day, the day of the feast of the king's coronation",
        // at Gaza, and on the twenty-first, "the day of the feast of the
        // new moon", before Megiddo.
        assertEquals("Thutmose III, 23, 1 SHEMU 4", carved(-1456, 4, 22))
        assertEquals("Thutmose III, 23, 1 SHEMU 21", carved(-1456, 5, 9))
        // The decree of Canopus, the 7th of March of 238 BC: the ninth
        // year, the 17th of Tybi.
        assertEquals("Ptolemy III, 9, 1 PERET 17", carved(-237, 3, 7))
        // And the stone of Rosetta, the 27th of March of 196 BC: the ninth
        // year, the 18th of Mekhir.
        assertEquals("Ptolemy V, 9, 2 PERET 18", carved(-195, 3, 27))
    }

    /** One king's last day and the next one's first, where both were written down. */
    @Test
    fun `a reign ends on the day it ended`() {
        // Amenemheb's tomb: year 54, the last of the third month of Peret.
        // His son had been counting beside him for a year and four months.
        assertEquals("Thutmose III, 54, 3 PERET 30", carved(-1424, 3, 11))
        assertEquals("Amenhotep II, 2, 4 PERET 1", carved(-1424, 3, 12))
        // The workmen of Deir el-Medina had the day off: the second month
        // of the flood, the sixth, "the sailing of Usermaatre".
        assertEquals("Ramesses II, 67, 2 AKHET 6", carved(-1212, 7, 27))
        assertEquals("Merenptah, 1, 2 AKHET 7", carved(-1212, 7, 28))
        // Ramesses III was killed in his thirty-second year, and the fourth
        // of the name counted from that day.
        assertEquals("Ramesses III, 32, 3 SHEMU 14", carved(-1152, 4, 16))
        assertEquals("Ramesses IV, 1, 3 SHEMU 15", carved(-1152, 4, 17))
        // And Ptolemy's canon gives Rome the first new year after Cleopatra.
        assertEquals("Cleopatra VII, 22, day 5 upon the year", carved(-29, 8, 30))
        assertEquals("Augustus, 1, 1 AKHET 1", carved(-29, 8, 31))
    }

    /**
     * The number goes up on New Year's day, but under the kings of the New
     * Kingdom on the day of the year they had taken the throne.
     */
    @Test
    fun `the year goes up on its own day and not on ours`() {
        fun turns(year: Int): List<String> = (0 until 365).mapNotNull { n ->
            val day = at(year, 1, 1) + n * CivilDays.DAY_MS
            val before = EgyptianCalendar.dateOf(CivilDays.dayOf(day - CivilDays.DAY_MS, 0))
            val on = EgyptianCalendar.dateOf(CivilDays.dayOf(day, 0))
            if (before.regnalYear == on.regnalYear) null else "${on.regnalYear} on ${on.monthOfSeason} ${on.season} ${on.day}"
        }
        assertEquals("Ramesses II in 1250 BC", listOf("30 on 3 SHEMU 27"), turns(-1249))
        assertEquals("Ptolemy V in 196 BC", listOf("10 on 1 AKHET 1"), turns(-195))
        assertEquals("Senusret III in 1860 BC", listOf("12 on 1 AKHET 1"), turns(-1859))
    }

    /**
     * Nobody goes on counting after he is dead.
     *
     * The list had rungs missing, and whoever stood below the hole went on
     * through it: the eighty-third year of Sobekneferu, who had not five,
     * and the hundred and forty-second of Darius.
     */
    @Test
    fun `no king has more years than he had`() {
        val longest = HashMap<String, Int>()
        for (n in 0L until 3000L * 365 step 73) {
            val d = EgyptianCalendar.dateOf(CivilDays.dayOf(at(-2999, 1, 1) + n * CivilDays.DAY_MS, 0))
            val king = d.king?.name ?: continue
            longest[king] = maxOf(longest[king] ?: 0, d.regnalYear)
        }
        for ((king, years) in longest) {
            assertTrue("$king is given $years years", years <= if (king == "Pepi II") 95 else 67)
        }
        for ((king, years) in listOf(
            "Khufu" to 23, "Shepseskaf" to 5, "Nyuserre" to 24, "Sobekneferu" to 4, "Seti II" to 6, "Ramesses X" to 4, "Psusennes I" to 48,
            "Osorkon II" to 24, "Darius I" to 36, "Nectanebo II" to 17, "Ptolemy XII" to 29, "Cleopatra VII" to 22
        )) {
            assertEquals("the years of $king", years, longest[king])
        }
        // Twosret went on with the count of the boy she had ruled for.
        assertEquals(8, longest["Twosret"])
        // And a Ptolemy driven out in 163 did not start again when he was let back in.
        assertEquals(53, longest["Ptolemy VIII"])
        assertTrue("only ${longest.size} kings in three thousand years", longest.size > 100)
    }

    /** A king of whom only the year is known has for his first the Egyptian one that most of that year is in. */
    @Test
    fun `the first year of a king is most of the year he came`() {
        for ((king, year) in listOf("Djoser" to 2667, "Khufu" to 2589, "Senusret III" to 1870, "Ahmose I" to 1550, "Smendes" to 1069, "Psamtik I" to 664)) {
            for ((month, day) in listOf(6 to 30, 7 to 2, 7 to 4)) {
                val d = dateOf(1 - year, month, day)
                assertEquals("$king in $year BC", "$king 1", "${d.king?.name} ${d.regnalYear}")
            }
        }
        // But the Persians' was of their years in Persia: the stela of the
        // Apis buried in the autumn of 524 BC, the year after Cambyses
        // took Egypt, has it in his sixth, on the third month of the
        // harvest and, as far as it can be read, the tenth.
        assertEquals("Cambyses, 6, 3 SHEMU 10", carved(-523, 11, 6))
    }

    /** The list is in order, which is what makes the lookup mean anything. */
    @Test
    fun `the kings are in the order they reigned`() {
        val years = EgyptianCalendar.kings.map { it.from }
        assertEquals("the king list is not sorted", years.sorted(), years)
        assertEquals("two kings share an accession year", years.size, years.toSet().size)
        // The two that changed places in 2017, when somebody saw which of
        // two inscriptions at Karnak was cut over the other.
        val names = EgyptianCalendar.kings.map { it.name }
        assertTrue("Shabaka before Shebitku", names.indexOf("Shebitku") < names.indexOf("Shabaka"))
    }

    /**
     * Where the books cannot put the kings in one line, it does not either:
     * the day is still a day, and there is no year in front of it.
     */
    @Test
    fun `where nobody can say whose year it was there is no year`() {
        // The Second Dynasty, the two Intermediate Periods, and the years
        // Ramesses X turned out not to have had.
        for (year in listOf(-2749, -2149, -1699, -1599, -1101)) {
            val d = dateOf(year, 6, 15)
            assertNull("${1 - year} BC is said to be the year of ${d.king?.name}", d.king)
            assertEquals("${1 - year} BC has a number", 0, d.regnalYear)
            assertTrue("${1 - year} BC has no day either", d.day in 1..30)
        }
        // Nobody before the First Dynasty, and somebody most of the time since.
        assertNull(dateOf(-3199, 6, 15).king)
        val with = (OrreryYear.EGYPT_BEGINS..0).count { dateOf(it, 6, 15).king != null }
        assertTrue("a king in $with years of three thousand", with in 2400..2600)
    }

    /** The First Dynasty called its years by what had happened in them. */
    @Test
    fun `before years had numbers there is a king and no number`() {
        for ((year, king) in listOf(-2989 to "Djer", -2949 to "Djet", -2914 to "Den", -2879 to "Qa'a")) {
            assertEquals(king, dateOf(year, 6, 15).king?.name)
            assertEquals("a year of $king with a number", 0, dateOf(year, 6, 15).regnalYear)
        }
        assertTrue("and Djoser's have none", dateOf(-2659, 6, 15).regnalYear > 0)
    }

    // ------------------------------------------------------------ the star

    /**
     * Sothis comes back on the first day of the year in AD 139, says
     * Censorinus, and on the first of Payni in 238 BC, says the decree of
     * Canopus, which proposed a leap day to keep it there.
     *
     * The two of them say which way it walks: a year of 365 days is a
     * quarter of a day short, so the star is a day *later* in it every four
     * years. It went backwards here until 40.35, and was right in 139 and
     * in no other year.
     */
    @Test
    fun `sothis rises on the days that were written down`() {
        assertEquals("AD 139", 0, EgyptianCalendar.sothicDayOfYear(139))
        assertEquals("the first of Payni", 9 * 30, EgyptianCalendar.sothicDayOfYear(-237))
        assertEquals("a day later in the year four years on", 1, EgyptianCalendar.sothicDayOfYear(143))
        assertEquals("and a day sooner four years back", 364, EgyptianCalendar.sothicDayOfYear(135))
    }

    /**
     * All the way round, and home.
     *
     * The Sothic cycle, worth writing down because it is easy to get
     * backwards: 1,461 Egyptian years of 365 days are 1,460 Julian years
     * of 365¼, the shorter year needing one more to cover the same ground.
     * The star's own year is a hair longer than the Julian one, so it is
     * home three or four years sooner than that.
     */
    @Test
    fun `the star comes home to new year's day after a cycle`() {
        val home = (-2999..200).filter { EgyptianCalendar.sothicDayOfYear(it) == 0 }
        val first = home.filter { it - 1 !in home }
        assertEquals("times it is home from 3000 BC to AD 200: $first", 3, first.size)
        for ((a, b) in first.zipWithNext()) assertTrue("home again after ${b - a} years", b - a in 1455..1459)
    }

    /**
     * And in the years between and before, on the morning it can be seen
     * from Memphis again: with the sun ten degrees down as the star comes
     * up, and the star where precession and its own motion had it. Worked
     * out apart from this program; the rule is one line and is within a day
     * of it for three thousand years.
     */
    @Test
    fun `and on the morning the star can be seen again`() {
        for ((year, day) in listOf(-3000 to 308, -2772 to 0, -2300 to 118, -1865 to 227, -1516 to 315, -1320 to 364, -1249 to 17, -1000 to 79, -600 to 179)) {
            val off = Math.floorMod(EgyptianCalendar.sothicDayOfYear(year) - day + 182, 365) - 182
            assertTrue("${1 - year} BC: $off days out", off in -1..1)
        }
    }

    /** Once a year, on one day, and the dial says so. */
    @Test
    fun `the rising happens once a year and only on its own day`() {
        var risings = 0
        var day = at(-1250, 1, 1)
        for (step in 0 until 365) {
            val d = EgyptianCalendar.dateOf(CivilDays.dayOf(day, 0))
            if (EgyptianCalendar.isSothicRising(d, -1250)) risings++
            day += CivilDays.DAY_MS
        }
        assertEquals("the star rose $risings times in a year", 1, risings)
    }

    /** Every day of the year is somewhere in the year, and only once. */
    @Test
    fun `each day of the year has its own number`() {
        val seen = mutableSetOf<Int>()
        var day = at(-1250, 1, 1)
        for (step in 0 until 365) {
            val n = EgyptianCalendar.dayOfYear(EgyptianCalendar.dateOf(CivilDays.dayOf(day, 0)))
            assertTrue("day $n came round twice", seen.add(n))
            assertTrue("day $n is outside the year", n in 0..364)
            day += CivilDays.DAY_MS
        }
        assertEquals(365, seen.size)
    }

    // ------------------------------------------------------------ on the dial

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

    /**
     * The dial carves the Egyptian date and not ours.
     *
     * The way this goes wrong is silent and was the whole complaint: a row
     * of hieroglyphs that is beautiful, correct as numerals, and saying
     * the fifteenth of June.
     */
    @Test
    fun `the dial carves an egyptian date rather than ours`() {
        val clock = sky()
        clock.windOrreryToYearForTest(-1249)
        val date = clock.egyptianDate()
        assertEquals("the sky is not standing in Ramesses' reign", "Ramesses II", date.king?.name)
        assertEquals(30, date.regnalYear)
        // Our own date that day is the fifteenth of June. If the row were
        // still a transliteration, that is what would be in it.
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = clock.orreryMsForTest()
        val ourDay = cal.get(java.util.Calendar.DAY_OF_MONTH)
        val ourMonth = cal.get(java.util.Calendar.MONTH) + 1
        assertFalse(
            "the carved date is our own day and month with hieroglyphs on it",
            date.day == ourDay && !date.epagomenal &&
                (date.season!!.ordinal * 4 + date.monthOfSeason) == ourMonth
        )
    }

    /**
     * And under it is what it says, in the reader's words, and whose year it
     * is, because a regnal year needs a king.
     *
     * It was the king's name and nothing else, by the rule that a row in one
     * language is not explained in another. The rule is the row's. This is
     * for whoever has been wound back there: "que entiendan la fecha".
     */
    @Test
    fun `what a carved date says is said under it`() {
        val clock = sky()
        for ((year, said) in listOf(
            -1249 to "Year 30 of Ramesses II, month 4 of the harvest, day 19",
            -194 to "Year 10 of Ptolemy V, month 1 of the harvest, day 8",
            // One whose years had names and not numbers, and nobody at all.
            -2914 to "In the days of Den, month 2 of the harvest, day 28",
            -1699 to "Month 4 of the sowing, day 27",
            -2579 to "Year 10 of Khufu, month 1 of the flood, day 17"
        )) {
            clock.windOrreryToYearForTest(year)
            assertEquals(said, clock.orreryCaption())
        }
        // And one of the five days that are in no month: Cleopatra's last.
        clock.nudgeOrreryForTest(at(-29, 8, 30) - clock.orreryMsForTest())
        assertEquals("Year 22 of Cleopatra VII, day 5 of the five over the year", clock.orreryCaption())
    }

    /** By the name he has in the language of the phone, which for Khufu is another one altogether. */
    @Test
    @Config(sdk = [33], qualifiers = "es-w411dp-h891dp-xxhdpi")
    fun `the king has the name he has in Spanish`() {
        val clock = sky()
        for ((year, said) in listOf(
            -2579 to "Año 10 de Keops, mes 1 de la inundación, día 17", -1249 to "Año 30 de Ramsés II, mes 4 de la cosecha, día 19",
            -1334 to "Año 2 de Tutankamón, mes 3 de la cosecha, día 28", -2914 to "En tiempos de Den, mes 2 de la cosecha, día 28",
            -1699 to "Mes 4 de la siembra, día 27", -194 to "Año 10 de Ptolomeo V, mes 1 de la cosecha, día 8"
        )) {
            clock.windOrreryToYearForTest(year)
            assertEquals(said, clock.orreryCaption())
        }
        // And there is nothing in the list that is nobody's name, which
        // would be a king left with his English one.
        val known = EgyptianCalendar.kings.map { it.name.substringBefore(' ') }.toSet()
        val names = context.resources.getStringArray(R.array.egypt_names).map { it.split("=") }
        assertTrue("only ${names.size} names", names.size > 40)
        for (pair in names) {
            assertEquals(pair.toString(), 2, pair.size)
            assertTrue("${pair[0]} is no king", pair[0] in known)
            assertTrue("$pair says nothing", pair[0] != pair[1] && pair[1].isNotBlank())
        }
    }

    /** And where there is nobody, the day is carved all the same. */
    @Test
    fun `a day with no king is carved without a year`() {
        val clock = sky()
        fun signs(year: Int): Int {
            clock.windOrreryToYearForTest(year)
            val picture = android.graphics.Bitmap.createBitmap(1080, 2000, android.graphics.Bitmap.Config.ARGB_8888)
            clock.draw(android.graphics.Canvas(picture))
            return clock.egyptiansPaintedForTest()
        }
        // The month, the four of it, the season, the day and the two tens and seven of it.
        assertEquals("1700 BC", 1 + 4 + 1 + 1 + 9, signs(-1699))
        // And with one: the year, and the three tens of it, before the rest.
        assertEquals("1250 BC", 1 + 3 + 1 + 4 + 1 + 1 + 10, signs(-1249))
    }

    /**
     * A day began at dawn: of the first of all the days this is counted from,
     * 1 Thoth of the first year of Nabonassar, the small hours are the last of
     * the five upon the year before, and the evening is its own.
     */
    @Test
    fun `the small hours are the day before's yet`() {
        fun at(day: Int, hour: Double) =
            EgyptianCalendar.dateOf(EgyptianCalendar.dayAt(day * CivilDays.DAY_MS + ((hour - 31.25 / 15.0) * 3_600_000.0).toLong()))
        val thoth = AstroCalendar.epochDayOf(-746, 2, 26)
        val eve = at(thoth, 3.0)
        assertTrue("at three in the morning it is $eve", eve.epagomenal && eve.day == 5)
        for (hour in listOf(6.5, 12.0, 21.0, 27.0)) {
            val d = at(thoth, hour)
            assertTrue("at $hour it is $d", !d.epagomenal && d.season == EgyptianCalendar.Season.AKHET && d.monthOfSeason == 1 && d.day == 1)
        }
        assertEquals("and at the next dawn", 2, at(thoth, 30.5).day)
    }

    /** And all the year round it is when there is light in the east at Memphis and the Sun is not up. */
    @Test
    fun `it is the next day from the first light`() {
        val first = AstroCalendar.epochDayOf(-1249, 1, 1)
        val minute = 60_000L
        for (day in first until first + 365 step 13) {
            val noon = day * CivilDays.DAY_MS + ((12.0 - 31.25 / 15.0) * 3_600_000.0).toLong()
            assertEquals("at noon", day, EgyptianCalendar.dayAt(noon))
            assertEquals("and at the next", day + 1, EgyptianCalendar.dayAt(noon + CivilDays.DAY_MS))
            val turns = (0 until 1440).filter { EgyptianCalendar.dayAt(noon + it * minute) != EgyptianCalendar.dayAt(noon + (it + 1) * minute) }
            assertEquals("it turns more than once from one noon to the next, or not at all", 1, turns.size)
            val sun = SolarTime.position(29.85, 31.25, noon + turns[0] * minute)
            assertTrue("the Sun is at ${sun.altitudeDeg}", sun.altitudeDeg in -13.0..-11.0 && sun.azimuthDeg < 180.0)
        }
    }

    /** What the dial writes and what it says under it turn then, and not at the phone's midnight. */
    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `on the dial it is another day at dawn in Egypt and at sunset in Uruk`() {
        for ((year, dayAt) in listOf<Pair<Int, (Long) -> Int>>(-1249 to EgyptianCalendar::dayAt, -3200 to UrukCalendar::dayAt)) {
            val clock = sky()
            clock.windOrreryToYearForTest(year)
            val zone = java.util.TimeZone.getDefault()
            var ours = 0
            var said = clock.orreryCaption()
            var drawn = written(clock)
            for (hour in 1..48) {
                val before = clock.orreryMsForTest()
                clock.nudgeOrreryForTest(3_600_000L)
                val at = clock.orreryMsForTest()
                val turned = dayAt(at) != dayAt(before)
                if (CivilDays.dayOf(at, zone.getOffset(at)) != CivilDays.dayOf(before, zone.getOffset(before)) && !turned) ours++
                val now = clock.orreryCaption()
                val row = written(clock)
                assertEquals("$year, $hour hours on: $said and then $now", turned, now != said)
                assertEquals("$year, $hour hours on, the row", turned, !row.sameAs(drawn))
                said = now
                drawn = row
            }
            assertEquals("the phone's midnight is not another moment", 2, ours)
        }
    }

    /** The row of signs under the dial, and nothing else of it. */
    private fun written(clock: ClockView): android.graphics.Bitmap {
        val at = clock.orreryMsForTest()
        val row = android.graphics.Bitmap.createBitmap(1000, 120, android.graphics.Bitmap.Config.ARGB_8888)
        val frame = DateScripts.Frame(android.graphics.Paint().apply { color = android.graphics.Color.WHITE }, at, 1000)
        val canvas = android.graphics.Canvas(row)
        val scripts = DateScripts()
        if (SkyAge.yearOf(at) < -3000) scripts.drawProtoCuneiformDate(canvas, frame, 500f, 10f, 90f) else scripts.drawEgyptianDate(canvas, frame, 500f, 10f, 90f)
        return row
    }

    /** And on the one morning of the year Egypt actually wrote about, that. */
    @Test
    fun `on the morning sothis returns it says so`() {
        val clock = sky()
        clock.windOrreryToYearForTest(-1249)
        var mornings = 0
        for (day in 0 until 365) {
            val rising = EgyptianCalendar.isSothicRising(clock.egyptianDate(), -1249)
            val said = clock.orreryCaption()!!
            assertEquals("day $day says $said", rising, said.endsWith(": Sirius is back"))
            assertTrue("the date is not in it: $said", said.startsWith("Year 3") || said.startsWith("Year 2"))
            if (rising) mornings++
            clock.nudgeOrreryForTest(CivilDays.DAY_MS)
        }
        assertEquals("times it was back in a year", 1, mornings)
    }
}
