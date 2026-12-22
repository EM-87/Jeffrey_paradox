package com.em87.weirdclock

import android.content.SharedPreferences

/**
 * What this phone remembers of the imagined future — see [Future]:
 * whether it is shown, and which of its works have been told of.
 */
object FutureLog {

    /** Whether the future is shown at all — see [Prefs.ORRERY_FUTURE]. */
    fun enabled(prefs: SharedPreferences): Boolean = prefs.getBoolean(Prefs.ORRERY_FUTURE, true)

    /** The works not yet told of, a bit each by [Future.Stage.ordinal]. */
    fun unseen(prefs: SharedPreferences): Int =
        ((1 shl Future.COUNT) - 1) and prefs.getInt(Prefs.FUTURE_SEEN, 0).inv()

    /** Marks [stages] as told of. */
    fun see(prefs: SharedPreferences, stages: Collection<Future.Stage>) {
        var bits = prefs.getInt(Prefs.FUTURE_SEEN, 0)
        for (stage in stages) bits = bits or (1 shl stage.ordinal)
        prefs.edit().putInt(Prefs.FUTURE_SEEN, bits).apply()
    }
}
