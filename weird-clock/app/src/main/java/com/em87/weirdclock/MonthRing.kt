package com.em87.weirdclock

/**
 * The months that go round the planetarium's year: those of the calendar
 * there was in the century it is wound to, where they fell that year.
 *
 * "Mira qué escribe la corona de los meses del planetario en los años de la
 * arcilla y de Egipto." It wrote nothing, which was honest, and marked the
 * first of each of our own months with a longer line all the same, which
 * was not. Now it has theirs: Egypt's twelve of thirty days and the five
 * that are left over, a day earlier in the sky every four years; and those
 * of the Moon, for clay, which are where the Moon was.
 *
 * It is the same calendar as the date under the dial — [AstroCalendar],
 * [EgyptianCalendar], [UrukCalendar] — so the two of them cannot disagree
 * about what month a day is in. Where on the ring a day is, is where the
 * Earth is at its midnight, ours; theirs began at the dawn after it or at the
 * sunset before, which is a third of the way to the next mark.
 */
object MonthRing {

    /**
     * One of them: from its first day until the first of the next, and
     * which it is of its year, counted from one; nought for Egypt's five
     * days upon the year, which are in no month. Days since 1970.
     */
    class Month(val from: Int, val until: Int, val number: Int)

    /** The month a day is in, in the calendar of a century that wrote so, whole; or null for one with no writing, whose months nobody knows. */
    fun monthOf(script: OrreryYear.Script, day: Int): Month? = when (script) {
        OrreryYear.Script.NONE -> null
        OrreryYear.Script.PROTO_CUNEIFORM -> {
            val year = UrukCalendar.yearOf(day)
            val n = year.indexOfLast { it <= day }
            Month(year[n], year[n + 1], n + 1)
        }
        OrreryYear.Script.EGYPTIAN -> {
            val n = EgyptianCalendar.dayOfYearOn(day)
            val whole = EgyptianCalendar.MONTHS * EgyptianCalendar.MONTH_DAYS
            if (n >= whole) Month(day - (n - whole), day + EgyptianCalendar.YEAR_DAYS - n, 0)
            else {
                val from = day - n % EgyptianCalendar.MONTH_DAYS
                Month(from, from + EgyptianCalendar.MONTH_DAYS, n / EgyptianCalendar.MONTH_DAYS + 1)
            }
        }
        else -> {
            val (year, month, _) = AstroCalendar.dateOfEpochDay(day)
            Month(
                AstroCalendar.epochDayOf(year, month, 1),
                AstroCalendar.epochDayOf(if (month == 12) year + 1 else year, month % 12 + 1, 1),
                month
            )
        }
    }

    /** Those of a stretch of days, from [first] until [end]: the one at either end may begin before it or go on after. */
    fun months(script: OrreryYear.Script, first: Int, end: Int): List<Month> {
        val out = ArrayList<Month>(14)
        var day = first
        while (day < end) {
            val month = monthOf(script, day) ?: break
            out += month
            day = month.until
        }
        return out
    }
}
