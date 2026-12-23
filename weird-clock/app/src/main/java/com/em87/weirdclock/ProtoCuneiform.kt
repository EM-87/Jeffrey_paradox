package com.em87.weirdclock

/**
 * The writing there was before the wedges, for the years before Egypt's.
 *
 * Wound back far enough the hieroglyphs run out, and behind them is the
 * oldest writing anybody has: that of Uruk, on the Euphrates, in the last
 * five hundred years before 3000 BC. Those years were written here in
 * cuneiform, which is what became of it: numbers in nails and hooks, one
 * place after another, that are a thousand years younger than the dates
 * they were put under. "Los signos son más modernos que los años en los que
 * salen."
 *
 * What was pressed into clay then was the round end of a reed. Aslant it
 * leaves the print of a fingernail and upright it leaves a hole; there was a
 * thin reed and a thick one; and that is four marks, each worth ten or six
 * of the one before it. It is where sixty comes from, and sixty minutes.
 * There is no place in it and no nought: a number is as many of each as it
 * takes, side by side, from the most to the least.
 *
 * And for the first hundred and fifty years there is nothing on the tablets
 * but that. Then come the signs, and one of them is the sun between the
 * mountains, which is a day; with a number after it that many days, with a
 * number inside it that many months, and with a stroke before it a year — as
 * A. Vaiman and R. Englund read them.
 *
 * They say how long: so much barley for so many days, so many months, so
 * many years, which was enough for whoever was keeping the barley. So a
 * date here is what of that a day has: the month of the year it is in, and
 * the day of the month, by the Moon — see [UrukCalendar], and there which
 * of it is on the tablets and which is supposed. The most first, as they
 * always wrote it: ten before one, and on the one tablet that has a year
 * and a month in the same breath, the year before the month (R. Englund,
 * *Grain Accounting Practices in Archaic Mesopotamia*, 2001).
 *
 * And no year. It had ours in it, as long as it is to the year one, which is
 * more than anybody in Uruk could have told them; that one is in our own
 * figures under the row, where it can be read.
 */
object ProtoCuneiform {

    /**
     * What a reed leaves, and what it is worth where men, beasts and days
     * were counted: a thin one aslant and upright, a thick one aslant, and
     * that with the thin one upright in it. There is a fifth, of a thick one
     * upright, for 3600; nothing here goes back so far.
     */
    enum class Mark(val worth: Int) { SIX_HUNDRED(600), SIXTY(60), TEN(10), ONE(1) }

    /** How many of each there are in a number, from the most to the least: none for what there is none of. */
    fun tally(value: Int): List<Pair<Mark, Int>> {
        var left = value
        return Mark.entries.mapNotNull { mark ->
            val count = left / mark.worth
            left %= mark.worth
            if (count > 0) mark to count else null
        }
    }

    /** From when there are signs on the tablets, and not only numbers: about 3350 BC. */
    const val SIGNS_FROM = -3350
}
