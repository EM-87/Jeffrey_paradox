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
}
