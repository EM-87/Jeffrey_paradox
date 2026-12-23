package com.em87.weirdclock

/**
 * The calendar written the way Rome wrote it.
 *
 * Asked for from a phone: the sundial's month, whose numerals were Roman,
 * named its months and its days in the phone's language — August,
 * Tuesday — where a Roman calendar says AVGVSTVS and dies Martis. So a
 * page in Roman numerals is in Latin throughout: the months as a mason
 * cuts them, in capitals with a V where we would write a U; the days of
 * the week by the planets that gave them their names, Sun, Moon, Mars,
 * Mercury, Jupiter, Venus and Saturn; the year in numerals; and the three
 * days every Roman month was counted from — the Kalends, the Nones and the
 * Ides — marked, because a Roman date was said as so many days before one
 * of them and never as a number from the first.
 */
object Latin {

    /** The months, from January. */
    val MONTHS = listOf(
        "IANVARIVS", "FEBRVARIVS", "MARTIVS", "APRILIS", "MAIVS", "IVNIVS",
        "IVLIVS", "AVGVSTVS", "SEPTEMBER", "OCTOBER", "NOVEMBER", "DECEMBER"
    )

    /** And cut short, as they are on an inscription. */
    val MONTHS_SHORT = listOf(
        "IAN", "FEB", "MAR", "APR", "MAI", "IVN", "IVL", "AVG", "SEP", "OCT", "NOV", "DEC"
    )

    /** The days of the week from Sunday, by their planets: dies Solis, Lunae, Martis, Mercurii, Iovis, Veneris, Saturni. */
    val DAYS_SHORT = listOf("SOL", "LVN", "MAR", "MER", "IOV", "VEN", "SAT")

    /** The day of the Nones in [month], counted from one: the seventh in March, May, July and October, the fifth in the rest. */
    fun nones(month: Int): Int = if (month == 3 || month == 5 || month == 7 || month == 10) 7 else 5

    /** And of the Ides, eight days after them. */
    fun ides(month: Int): Int = nones(month) + 8

    /** KAL, NON or ID on the day of [month] that is one of the three, and nothing on the others. */
    fun marker(month: Int, day: Int): String? = when (day) {
        1 -> "KAL"
        nones(month) -> "NON"
        ides(month) -> "ID"
        else -> null
    }

    /**
     * A day as Rome said it: by how long it was to the next of those three,
     * the day itself and the other both counted. So the 13th of March is
     * the third before the Ides, A D III ID MAR, and the 14th is not the
     * second but the eve, PRID ID MAR; and what is left of a month after
     * its Ides is before the Kalends of the next, so that Christmas was the
     * eighth before the Kalends of January.
     *
     * In a leap year the day more is not at the end of February but after
     * the 23rd: the sixth before the Kalends of March is said twice, the
     * 24th as BIS VI, and that is what "bissextile" means.
     *
     * Four by the numbers as the lists of the time have them, IIII and
     * VIIII. Once there are no more consuls — see [Consuls] — they are ours,
     * and without the A D, which is ante diem and would be read by then as
     * something else: "XII Kalendas Aprilis", says the bull that mended the
     * calendar in 1582, of the 21st of March.
     */
    fun day(year: Int, month: Int, day: Int): String {
        val ancient = year <= Consuls.LAST
        // In both calendars, as far as this goes, which is to 1599.
        val leap = month == 2 && year % 4 == 0
        val after = day > ides(month)
        val mark = if (day == 1 || after) "KAL" else if (day <= nones(month)) "NON" else "ID"
        val of = MONTHS_SHORT[if (after) month % 12 else month - 1]
        val left = when {
            day == 1 -> 1
            after -> AstroCalendar.epochDayOf(year + month / 12, month % 12 + 1, 1) -
                AstroCalendar.epochDayOf(year, month, day) + (if (leap && day <= 24) 0 else 1)
            day <= nones(month) -> nones(month) - day + 1
            else -> ides(month) - day + 1
        }
        return when (left) {
            1 -> "$mark $of"
            2 -> "PRID $mark $of"
            else -> (if (ancient) "A D " else "") + (if (leap && day == 24) "BIS " else "") +
                (if (ancient) Roman.added(left) else Roman.of(left)) + " $mark $of"
        }
    }

    /**
     * And the year: by its consuls while there were any — see [Consuls] —
     * and after them by the Lord's, as a monk called Dionysius had begun to
     * count it in 525. From the first of January, as the consuls' was, which
     * not everybody's of the Lord's was: that same bull, of a February, puts
     * itself in the year before.
     *
     * The day a year was a leap one is taken by the rule. The first after
     * Caesar's death were miscounted and then left out until it was right
     * again, some say by the year four and some by the year eight; which
     * day it was called in between is not known.
     */
    fun year(resources: android.content.res.Resources, year: Int): String =
        if (year <= Consuls.LAST) Consuls.of(resources, year) else "ANNO DOMINI ${Roman.of(year)}"
}
