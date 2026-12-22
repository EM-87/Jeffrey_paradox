package com.em87.weirdclock

import android.content.SharedPreferences
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * An hour written out in type, as the clock's own setting has it: out of
 * twenty-four, or of twelve and which half of the day — see
 * [Prefs.HOUR_24], and [WorldClocks.hours] for the cities' own.
 */
object HourText {

    fun of(prefs: SharedPreferences, hour: Int, minute: Int): String =
        if (prefs.getBoolean(Prefs.HOUR_24, true)) {
            String.format(Locale.US, "%02d:%02d", hour, minute)
        } else {
            // An hour of no day in particular, and so of no zone: on the
            // night the clocks go forward half past two is an hour there
            // is not, and an alarm set for it is set for it all the same.
            WorldClocks.hours(false).apply { timeZone = TimeZone.getTimeZone("UTC") }
                .format(Date((hour * 60L + minute) * 60_000L))
        }

    /** The same where the hour is written large: which half of the day it is in, no more than a word after it. */
    fun large(prefs: SharedPreferences, hour: Int, minute: Int): CharSequence {
        val whole = of(prefs, hour, minute)
        val digits = whole.indexOfLast { it.isDigit() } + 1
        if (digits == whole.length) return whole
        return SpannableString(whole).apply {
            setSpan(RelativeSizeSpan(0.45f), digits, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
}
