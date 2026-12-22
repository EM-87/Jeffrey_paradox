package com.em87.weirdclock

import android.content.Context
import java.text.Normalizer
import java.util.TimeZone

/**
 * Every city a world clock can have, by the name the phone's owner has
 * for it, and the ones a few letters are looking for.
 *
 * It was a line to type into that knew one spelling of each, the time
 * zone database's: Tokyo and not Tokio, Mexico City and not Ciudad de
 * México, and a word that there was no such city to anybody who wrote it
 * the other way. Both are looked in now, and neither accents nor capitals
 * are minded.
 */
class CityFinder(context: Context, ids: Collection<String> = offered(context)) {

    class Entry(val tzId: String, val name: String) {
        internal val said = plain(name)
        internal val spelled = plain(tzId.replace('_', ' '))
    }

    /** All of them, by name. */
    val all: List<Entry> = ids.map { Entry(it, WorldClocks.nameOf(it)) }
        .sortedWith(compareBy(java.text.Collator.getInstance()) { it.name })

    /** The ones [typed] is looking for: those whose name begins with it, then those with it anywhere, in their name or their zone's. */
    fun find(typed: String): List<Entry> {
        val wanted = plain(typed)
        if (wanted.isEmpty()) return all
        val (begin, rest) = all.partition { it.said.startsWith(wanted) }
        return begin + rest.filter { wanted in it.said || wanted in it.spelled }
    }

    companion object {
        /** The zones that are a city: each once, by the one name the CLDR keeps for it — London and not Belfast, which keeps its hour — under the areas the database has, and with a place on the globe. */
        private fun offered(context: Context): List<String> = TimeZone.getAvailableIDs()
            .mapNotNull { android.icu.util.TimeZone.getCanonicalID(it) }
            .distinct()
            .filter { it.substringBefore('/') in AREAS && ZonePlaces.of(context, it) != null }

        private val AREAS = setOf("Africa", "America", "Antarctica", "Arctic", "Asia", "Atlantic", "Australia", "Europe", "Indian", "Pacific")

        /** Without accents, capitals or the spaces round it. */
        fun plain(text: String): String =
            Normalizer.normalize(text.trim(), Normalizer.Form.NFD).replace(MARKS, "").lowercase()

        private val MARKS = Regex("\\p{Mn}+")
    }
}
