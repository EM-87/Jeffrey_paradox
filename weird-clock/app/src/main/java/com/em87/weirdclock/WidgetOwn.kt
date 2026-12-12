package com.em87.weirdclock

import android.appwidget.AppWidgetManager
import android.content.SharedPreferences

/**
 * What one widget on a home screen keeps to itself.
 *
 * Everything a widget could be told was told to its kind — every dial
 * on the home screen at once, every globe — and that was a line drawn
 * on purpose: two dials dropped side by side are one instrument at two
 * sizes. It stops being true of three things, and each was asked for
 * by name.
 *
 * Which way round the world is seen. A globe seen from over the north
 * pole, one from over the south and one from the side are three
 * pictures, and somebody wants all three on one screen, none of them
 * changing the clock inside the app.
 *
 * Day or night. A widget follows the phone into its dark mode and out
 * of it, with the clock in the app, and a home screen has a wallpaper
 * that does neither: so one can be held to its night colours or its day
 * ones whatever the phone and the app are doing.
 *
 * And whether the two dots between the digits move. The dial's widget
 * has a hand that sweeps for nothing; the digits' had nothing on it
 * that showed it was going.
 *
 * Kept under the number the launcher gives the widget, and thrown away
 * when the launcher says that widget has gone.
 */
object WidgetOwn {

    /** Day or night: as the phone has it, or one of them always. */
    const val LOOK = "look"
    const val LOOK_FOLLOW = "follow"
    const val LOOK_DAY = "day"
    const val LOOK_NIGHT = "night"

    /** Which way round a globe is seen: as in the app, or one of [Hemisphere.View]'s keys. */
    const val VIEW = "view"
    const val VIEW_FOLLOW = "follow"

    /**
     * How much of the sky the planets show: the whole solar system, or
     * only the year — pushed out until the Earth's orbit is on the rim and
     * the dial is the year's calendar, as the calendar's card comes in to.
     */
    const val SKY = "sky"
    const val SKY_WHOLE = "whole"
    const val SKY_YEAR = "year"

    /** The two dots between the digits: still, switched on and off, or swelling and fading. */
    const val COLON = "colon"
    const val COLON_STILL = "still"
    const val COLON_BLINK = "blink"
    const val COLON_BREATHE = "breathe"

    private const val PREFIX = "pref_widget_one_"

    /** The key one widget's answer to one question is stored under. */
    fun key(id: Int, name: String): String = "$PREFIX${id}_$name"

    /** Whether a stored key is one of these: something about one home screen, and not about the clock. */
    fun owns(key: String): Boolean = key.startsWith(PREFIX)

    /** What widget [id] has been told about [name], or null if nothing, or if it is no widget at all. */
    fun get(prefs: SharedPreferences, id: Int?, name: String): String? =
        if (id == null || id == AppWidgetManager.INVALID_APPWIDGET_ID) null
        else prefs.getString(key(id, name), null)

    fun set(prefs: SharedPreferences, id: Int, name: String, value: String) {
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        prefs.edit().putString(key(id, name), value).apply()
    }

    /** Everything kept for widgets that have been taken off the home screen, thrown away. */
    fun forget(prefs: SharedPreferences, ids: IntArray) {
        if (ids.isEmpty()) return
        val gone = prefs.all.keys.filter { key -> ids.any { key.startsWith("$PREFIX${it}_") } }
        if (gone.isEmpty()) return
        prefs.edit().apply { gone.forEach { remove(it) } }.apply()
    }
}
