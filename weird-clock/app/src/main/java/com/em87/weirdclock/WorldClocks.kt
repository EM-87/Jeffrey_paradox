package com.em87.weirdclock

import android.content.SharedPreferences
import java.util.TimeZone

/**
 * Which other cities this clock is also showing.
 *
 * One reading of the settings for both faces, because there are two very
 * different things drawn from it and they must not disagree about which
 * cities were asked for. The dial floats them as little clocks you can
 * throw about; the face with no hands stacks them under the time as a
 * ladder of readouts, which is the same information without the toy.
 */
object WorldClocks {

    /** One city: what it is called, and what time it is there. */
    class City(val tzId: String) {

        /** What it is called in the phone's own language — see [nameOf]. */
        val name: String by lazy { nameOf(tzId) }

        val zone: TimeZone by lazy { TimeZone.getTimeZone(tzId) }
    }

    /**
     * What a zone's city is called where the phone is from: Tokio, Londres
     * and Nueva York to somebody who reads Spanish.
     *
     * The zone's own name has the city in it, in English, and that is what
     * was shown and what had to be typed: a Spaniard looking for Tokio was
     * told there was no such city. The phone has the names in every
     * language it speaks — the CLDR's exemplar cities, which Android has
     * handed out since the oldest one this runs on.
     */
    fun nameOf(tzId: String, locale: java.util.Locale = java.util.Locale.getDefault()): String =
        named.getOrPut(locale.toLanguageTag() + " " + tzId) {
            try {
                // By the one name the CLDR keeps for the zone, which for
                // some is not this one: Calcutta's is Calcuta, and
                // Kolkata's nothing at all.
                android.icu.text.TimeZoneNames.getInstance(android.icu.util.ULocale.forLocale(locale))
                    .getExemplarLocationName(android.icu.util.TimeZone.getCanonicalID(tzId) ?: tzId)
            } catch (e: RuntimeException) {
                null
            }?.takeIf { it.isNotBlank() } ?: tzId.substringAfterLast('/').replace('_', ' ')
        }

    /** The names already looked up. */
    private val named = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * What a world clock is of until somebody says: these, less any that
     * keeps the phone's own hour, and no more than three.
     *
     * It was UTC, which is not a place. On the dial that was a little clock
     * called UTC; on the globe it was nothing at all — the switch went on,
     * and there was no dot anywhere, and no way to tell that from a world
     * clock that does not work.
     */
    private val STARTERS = listOf("America/New_York", "Asia/Tokyo", "Europe/London", "Australia/Sydney")

    private const val STARTING = 3

    /** The zones chosen, in order; the ones it starts with if none ever have been. */
    fun ids(prefs: SharedPreferences, nowMs: Long = TimeKeeper.nowMs()): List<String> {
        prefs.getStringSet(Prefs.WORLD_TZS, null)?.let { return it.sorted() }
        // From before there could be more than one.
        prefs.getString(Prefs.WORLD_TZ, null)?.let { return listOf(it) }
        val here = TimeZone.getDefault().getOffset(nowMs)
        return STARTERS.filter { TimeZone.getTimeZone(it).getOffset(nowMs) != here }.take(STARTING).sorted()
    }

    /**
     * How many are shown.
     *
     * Six is what fits on the dial at full zoom, and the picker enforces
     * it. The ladder could hold more and does not, because the number of
     * cities a clock shows should not depend on which clock it is.
     */
    const val MOST = 6

    /**
     * What writes an hour somewhere else, on the globe and in the list to
     * choose from: out of twenty-four or of twelve as the clock's own
     * setting has it, and not the phone's.
     */
    fun hours(hour24: Boolean): java.text.SimpleDateFormat =
        java.text.SimpleDateFormat(if (hour24) "HH:mm" else "h:mm a", java.util.Locale.getDefault())

    /** The cities chosen, or nothing if the world clock is switched off. */
    fun chosen(prefs: SharedPreferences): List<City> {
        if (!prefs.getBoolean(Prefs.WORLD_CLOCK, false)) return emptyList()
        return ids(prefs).take(MOST).map { City(it) }
    }
}
