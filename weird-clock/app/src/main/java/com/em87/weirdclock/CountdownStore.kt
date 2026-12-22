package com.em87.weirdclock

import android.content.SharedPreferences

/**
 * What is on the countdown, written down so it survives the screen it is
 * on: stopped half way, or wound and not started yet.
 *
 * One that is running is written down where the shade and the widget can
 * read it too, and is taken up from there where it has got to — see
 * [CountdownService.endsAt]. This is the other half, and was not kept at
 * all: the dial came back from the settings with the five minutes a new
 * one starts with. It is written while one runs as well, as the length it
 * was started at; so one the phone is switched off in the middle of, of
 * which nobody knows what was left, comes back stopped with that on it.
 */
object CountdownStore {

    private const val LEFT = "countdown_left_ms"
    private const val TOTAL = "countdown_left_of_ms"
    private const val CHOSEN = "countdown_chosen_ms"

    /** About this phone on this afternoon, and not for a backup — see [Backup]. */
    internal val KEPT = setOf(LEFT, TOTAL, CHOSEN)

    /** What is left of it, what that is drawn against, and the length the crown gives back. */
    class Kept(val leftMs: Long, val totalMs: Long, val chosenMs: Long)

    fun save(prefs: SharedPreferences, countdown: Countdown, chosenMs: Long) {
        prefs.edit()
            .putLong(LEFT, countdown.remainingMs)
            .putLong(TOTAL, countdown.totalMs)
            .putLong(CHOSEN, chosenMs)
            .apply()
    }

    /** Or nothing, for one with nothing left on it: a new one starts with something. */
    fun load(prefs: SharedPreferences): Kept? {
        val left = prefs.getLong(LEFT, 0L)
        if (left <= 0L) return null
        return Kept(left, prefs.getLong(TOTAL, left), prefs.getLong(CHOSEN, 0L))
    }
}
