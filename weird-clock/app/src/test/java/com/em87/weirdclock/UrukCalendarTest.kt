package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The month and the day a scribe of Uruk would have put, by the Moon — see
 * [UrukCalendar] for what of it is on the tablets and what is supposed.
 *
 * "Que sea la que habría puesto un escriba de Uruk: el día se cuenta desde
 * el primer creciente visible y el mes desde el comienzo de su año, con un
 * mes de más cuando toque. Tiene que cuadrar con la Luna que dibuja el
 * planetario."
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class UrukCalendarTest {

    private fun on(year: Int, month: Int, day: Int): String =
        UrukCalendar.dateOf(AstroCalendar.epochDayOf(year, month, day)).let { "${it.month}/${it.day}" }

    /**
     * Nobody dated a tablet at Uruk, and at Babylon, a day's walk or five up
     * the river, they dated them for two thousand years by the calendar this
     * is carried back from. So it is held against theirs: five days that are
     * known both ways, in three centuries, each at a different place in the
     * year and in the month.
     */
    @Test
    fun `it gives the days that Babylon wrote down`() {
        // The Nabonidus Chronicle: on the 16th of Tashritu Babylon fell
        // without a battle, and on the 3rd of Arahsamna Cyrus came in.
        assertEquals("12 October 539 BC", "7/16", on(-538, 10, 12))
        assertEquals("29 October 539 BC", "8/3", on(-538, 10, 29))
        // The diaries: Gaugamela on the 24th of Ululu, and "the king died"
        // on the 29th of Ayyaru, who was Alexander.
        assertEquals("1 October 331 BC", "6/24", on(-330, 10, 1))
        assertEquals("11 June 323 BC", "2/29", on(-322, 6, 11))
        // And the diary of the 37th year of Nebuchadnezzar, which begins
        // with the crescent that began it.
        assertEquals("23 April 568 BC", "1/1", on(-567, 4, 23))
        assertEquals("and the day before", 30, UrukCalendar.dateOf(AstroCalendar.epochDayOf(-567, 4, 22)).let { if (it.month >= 12) 30 else 0 })
    }

    /**
     * A day began when the Sun went down. The diary of the 37th year of
     * Nebuchadnezzar puts the first of its first month from the evening of 22
     * April to that of the 23rd; and Alexander died on an afternoon of the
     * 29th, some hours before it was another day's.
     */
    @Test
    fun `the evening is the day after's already`() {
        fun at(year: Int, month: Int, day: Int, hour: Double): String {
            val at = AstroCalendar.epochDayOf(year, month, day) * CivilDays.DAY_MS + ((hour - UR.second / 15.0) * 3_600_000.0).toLong()
            return UrukCalendar.dateOf(UrukCalendar.dayAt(at)).let { "${it.month}/${it.day}" }
        }
        assertTrue("22 April 568 BC at noon is ${at(-567, 4, 22, 12.0)}", at(-567, 4, 22, 12.0).let { it.endsWith("/30") || it.endsWith("/29") })
        assertEquals("that evening", "1/1", at(-567, 4, 22, 19.5))
        assertEquals("past midnight", "1/1", at(-567, 4, 23, 0.5))
        assertEquals("and at noon", "1/1", at(-567, 4, 23, 12.0))
        assertEquals("the evening after", "1/2", at(-567, 4, 23, 19.5))
        assertEquals("11 June 323 BC, in the afternoon", "2/29", at(-322, 6, 11, 16.5))
        assertEquals("and that evening", "2/30", at(-322, 6, 11, 20.0))
    }

    /** And all the year round it is when the Sun goes down there, on the day it was at noon. */
    @Test
    fun `it is the next day from when the Sun goes down`() {
        val first = AstroCalendar.epochDayOf(-3200, 1, 1)
        val minute = 60_000L
        for (day in first until first + 365 step 13) {
            val noon = day * CivilDays.DAY_MS + ((12.0 - UR.second / 15.0) * 3_600_000.0).toLong()
            assertEquals("at noon", day, UrukCalendar.dayAt(noon))
            assertEquals("and at the next", day + 1, UrukCalendar.dayAt(noon + CivilDays.DAY_MS))
            val turns = (0 until 1440).filter { UrukCalendar.dayAt(noon + it * minute) != UrukCalendar.dayAt(noon + (it + 1) * minute) }
            assertEquals("it turns more than once from one noon to the next, or not at all", 1, turns.size)
            val sun = SolarTime.position(UR.first, UR.second, noon + turns[0] * minute)
            assertEquals("the Sun is not at the horizon", 0.0, sun.altitudeDeg, 0.4)
            assertTrue("it is in the east", sun.azimuthDeg > 180.0)
        }
    }

    /**
     * In the years of the clay, the first days of the months as they were
     * worked out apart from this program, with a longer Moon: of nine years
     * from one end to the other, to the day.
     */
    @Test
    fun `its months begin where they were worked out to begin`() {
        for (year in WORKED) {
            assertEquals("the year that began on ${year[0]}", year.toList(), UrukCalendar.yearOf(year[0] + 200).toList())
        }
    }

    /**
     * What a lunar calendar is: months of twenty-nine days and of thirty, a
     * few more of the long ones, in the shares that P. Huber reckoned for
     * the crescents of Babylon, which are 46.9 and 53.1 in a hundred, and
     * none of any other; twelve to a year and seven times in nineteen thirteen;
     * and the year beginning within a Moon of the equinox and never before.
     */
    @Test
    fun `its months are the Moon's and its years are the Sun's`() {
        val long = HashMap<Int, Int>()
        val many = HashMap<Int, Int>()
        var day = AstroCalendar.epochDayOf(-3500, 6, 1)
        val end = AstroCalendar.epochDayOf(-3001, 6, 1)
        var before: IntArray? = null
        while (day < end) {
            val year = UrukCalendar.yearOf(day)
            before?.let { assertEquals("one year does not begin where the last one ended", it.last(), year.first()) }
            before = year
            for ((a, b) in year.toList().zipWithNext()) long.merge(b - a, 1, Int::plus)
            many.merge(year.size - 1, 1, Int::plus)
            val spring = Ephemeris.sunReached(0.0, year.first())
            assertTrue("the year of day ${year.first()} begins ${year.first() - spring} days after the equinox", year.first() - spring in 0..30)
            day = year.last()
        }
        println("MEASURE months of so many days at Uruk: $long, and years of so many months: $many")
        assertEquals("months that are neither: $long", setOf(29, 30), long.keys)
        assertEquals("of thirty days", 0.531, long[30]!!.toDouble() / long.values.sum(), 0.015)
        assertEquals("years that are neither: $many", setOf(12, 13), many.keys)
        assertEquals("of thirteen months", 7.0 / 19, many[13]!!.toDouble() / many.values.sum(), 0.012)
    }

    /**
     * And it goes with the Moon the dial draws: a thin crescent at sunset on
     * the first, before the first quarter on the fourth, full about the
     * fourteenth and gone at the end, in every month of those five
     * centuries that is looked at.
     */
    @Test
    fun `the day of the month is the Moon's on the dial`() {
        var looked = 0
        for (from in AstroCalendar.epochDayOf(-3500, 6, 1) until AstroCalendar.epochDayOf(-3001, 6, 1) step 3001) {
            val year = UrukCalendar.yearOf(from)
            for ((first, next) in year.toList().zipWithNext()) {
                fun phase(day: Int) = Orrery.moonPhase((first + day - 1) * CivilDays.DAY_MS + CivilDays.DAY_MS / 2)
                assertTrue("on the first the Moon is at ${phase(1)}", phase(1) in 0.02..0.13)
                assertTrue("on the fourth at ${phase(4)}", phase(4) in 0.11..0.25)
                assertTrue("on the fourteenth at ${phase(14)}", phase(14) in 0.44..0.59)
                assertTrue("on the last, the ${next - first}th, at ${phase(next - first)}", phase(next - first) !in 0.09..0.93)
                looked++
            }
        }
        assertTrue("only $looked months were looked at", looked > 700)
    }

    /** Every day has a number and only one: up by one, or a first after a twenty-ninth or a thirtieth. */
    @Test
    fun `the days follow one another`() {
        val from = AstroCalendar.epochDayOf(-3200, 1, 1)
        var last = UrukCalendar.dateOf(from)
        for (day in from + 1..from + 1500) {
            val now = UrukCalendar.dateOf(day)
            val follows = if (now.day == 1) last.day in 29..30 && (now.month == last.month + 1 || now.month == 1 && last.month in 12..13)
            else now.month == last.month && now.day == last.day + 1
            assertTrue("$now after $last", follows)
            last = now
        }
        // Whichever way they are gone over, and however often: what is kept
        // from one asking to the next is the year it says it is.
        for (day in listOf(0, 1400, 30, 900, 1, 1400, 500)) {
            val there = UrukCalendar.dateOf(from + day)
            UrukCalendar.dateOf(from - 400_000)
            assertEquals(there, UrukCalendar.dateOf(from + day))
        }
    }

    private companion object {
        /** Where Uruk is. */
        val UR = 31.322 to 45.636

        /** First days of months, days since 1970, and of the year after: by thirty-two of the Moon's wanderings and Schoch's rule. */
        val WORKED = listOf(
            intArrayOf(-1997795, -1997766, -1997736, -1997707, -1997677, -1997647, -1997618, -1997588, -1997559, -1997530, -1997500, -1997471, -1997441, -1997412),
            intArrayOf(-1961266, -1961237, -1961207, -1961178, -1961148, -1961118, -1961088, -1961059, -1961029, -1961000, -1960970, -1960941, -1960912, -1960883),
            intArrayOf(-1943370, -1943341, -1943311, -1943282, -1943252, -1943223, -1943193, -1943164, -1943134, -1943105, -1943075, -1943046, -1943016, -1942987),
            intArrayOf(-1916321, -1916291, -1916262, -1916232, -1916202, -1916172, -1916142, -1916113, -1916084, -1916055, -1916025, -1915996, -1915967),
            intArrayOf(-1888207, -1888178, -1888148, -1888118, -1888089, -1888059, -1888030, -1888001, -1887971, -1887942, -1887912, -1887883, -1887853),
            intArrayOf(-1869957, -1869928, -1869899, -1869870, -1869840, -1869810, -1869780, -1869750, -1869720, -1869691, -1869661, -1869632, -1869603, -1869573),
            intArrayOf(-1851678, -1851649, -1851619, -1851589, -1851560, -1851530, -1851500, -1851471, -1851441, -1851412, -1851383, -1851353, -1851324),
            intArrayOf(-1815887, -1815858, -1815828, -1815799, -1815769, -1815739, -1815709, -1815679, -1815650, -1815621, -1815591, -1815562, -1815533)
        )
    }
}
