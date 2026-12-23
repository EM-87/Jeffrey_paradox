package com.em87.weirdclock

import android.content.res.Resources

/**
 * Whose year it was.
 *
 * Rome did not number its years, it named them. Each was the year of the
 * two men who had become consuls on its first of January — "Caesare et
 * Paullo consulibus" — and it went on being so for five hundred years after
 * the consuls had anything left to do but give it their names and the city
 * some games. The last of all to give it was Basilius, by himself, in 541.
 *
 * res/raw/consuls.txt is the list, a line to a year from the year one: who
 * they were, as it was said, by the one name of each that a list keeps and a
 * stone has room for, and which time it was of being consul, if not the
 * first. It comes out of two of them. One is the book that a calligrapher in
 * Rome made for the year 354, which has all of them down to its own year in
 * very nearly these words, and mistakes in it; the other is the modern one,
 * put right by what was cut in stone at the time. A year that the two halves
 * of the empire called by different names is here by the one that the lists
 * went on calling it by; and a year with nobody to name it was the one after
 * the last who had: POST CONS.
 */
object Consuls {

    /** The last year there is one for. */
    const val LAST = 541

    /**
     * From when two of them are CONSS and one by himself is CONS, for what
     * had been COS: "in or after Diocletian" (Sandys, *Latin Epigraphy*).
     */
    private const val DOUBLED_FROM = 284

    private var years: List<String>? = null

    /** A year by its consuls, as it was cut: "CAESARE ET PAVLLO COS". From the year one to [LAST]. */
    fun of(resources: Resources, year: Int): String {
        val all = years ?: resources.openRawResource(R.raw.consuls).bufferedReader().readLines().also { years = it }
        val names = all[year - 1]
        return when {
            "POST CONS" in names -> names
            year < DOUBLED_FROM -> "$names COS"
            " ET " in names -> "$names CONSS"
            else -> "$names CONS"
        }
    }
}
