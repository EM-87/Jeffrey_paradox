package com.em87.weirdclock

import android.content.Context
import android.provider.Settings

/**
 * How many times the phone has been started, by its own count.
 *
 * What is timed here is timed on [android.os.SystemClock.elapsedRealtime],
 * which nobody can set and which does not stop while the phone sleeps —
 * and which begins again at nought when the phone is started. An instant
 * on it that has been written down is only an instant for as long as this
 * is what it was then.
 *
 * The stopwatch asked instead when the phone had been started, which it
 * worked out from what the phone's clock said: moved by more than five
 * seconds, that was a phone started at another time, and a stopwatch that
 * was running came back stopped. The countdown did not ask at all.
 */
object Boots {
    fun count(context: Context): Int =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
}
