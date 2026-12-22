package com.em87.weirdclock

import android.content.SharedPreferences

/**
 * How far the imagined future has been built on this phone — see
 * [Future]: how many stages, when the last one was, and which of them
 * have been asked about, kept in the preferences.
 */
object FutureLog {

    /** Whether the future is shown at all — see [Prefs.ORRERY_FUTURE]. */
    fun enabled(prefs: SharedPreferences): Boolean = prefs.getBoolean(Prefs.ORRERY_FUTURE, true)

    /** How many stages are built. */
    fun built(prefs: SharedPreferences): Int = prefs.getInt(Prefs.FUTURE_BUILT, 0).coerceIn(0, Future.COUNT)

    /** When the last one was, by the wall clock. */
    fun builtAt(prefs: SharedPreferences): Long = prefs.getLong(Prefs.FUTURE_BUILT_AT, 0L)

    /** Which have been asked about, a bit each by [Future.Stage.ordinal]. */
    fun seen(prefs: SharedPreferences): Int = prefs.getInt(Prefs.FUTURE_SEEN, 0)

    /** The ones built and not yet asked about, a bit each. */
    fun unseen(prefs: SharedPreferences): Int = ((1 shl built(prefs)) - 1) and seen(prefs).inv()

    /** Builds the next stage at [nowMs] and says how many are built now. */
    fun build(prefs: SharedPreferences, nowMs: Long): Int {
        val now = (built(prefs) + 1).coerceAtMost(Future.COUNT)
        prefs.edit().putInt(Prefs.FUTURE_BUILT, now).putLong(Prefs.FUTURE_BUILT_AT, nowMs).apply()
        return now
    }

    /** Marks [stages] as asked about. */
    fun see(prefs: SharedPreferences, stages: Collection<Future.Stage>) {
        var bits = seen(prefs)
        for (stage in stages) bits = bits or (1 shl stage.ordinal)
        prefs.edit().putInt(Prefs.FUTURE_SEEN, bits).apply()
    }

    /** Starts the future again: nothing built, nothing seen. */
    fun restart(prefs: SharedPreferences) {
        prefs.edit().remove(Prefs.FUTURE_BUILT).remove(Prefs.FUTURE_BUILT_AT).remove(Prefs.FUTURE_SEEN).apply()
    }
}
