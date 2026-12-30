package com.em87.weirdclock

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager

/**
 * What stays on this phone: one preferences file of its own, that nothing
 * ever copies.
 *
 * Everything else this app remembers is in the one shared preferences
 * file, and that gets about. Android's own backup takes it whole, to the
 * Google account and across to a new phone while it is being set up, and
 * the clock's own copy writes it out in plain figures into a folder
 * somebody chose. Android's rules can leave out a file but not one line of
 * one, so what is not to go has a file to itself, and both sets of rules
 * name it: `res/xml/backup_rules.xml` for Android 11 and earlier,
 * `res/xml/data_extraction_rules.xml` for 12 and later. Rename it and
 * those two have to follow, which BackupRulesTest checks.
 *
 * What is in it: the webhook key — see [IftttStore]; where the phone last
 * was, to a kilometre — see [Whereabouts]; the sky over it, which says as
 * much to anybody with the patience to look it up — see [WeatherStore];
 * and when the phone was started — see [ThirtyDays]. What is learnt of
 * where it lives is not here but in the [Castle].
 */
internal object PhoneOnly {

    const val FILE = "phone_only"

    fun prefs(context: Context): SharedPreferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /**
     * Whatever of [keys] is in the shared file, brought in here as [made]
     * makes it, and taken out of there.
     *
     * Every build from before they had a place of their own left them
     * there, and so does an Android backup taken then and put back onto a
     * new phone. So this is asked on every read, and by [tidy] as well,
     * because what the app never reads — a key whose switch is off, the
     * sky of a clock with the weather off — would otherwise sit in the
     * file that is copied for good.
     *
     * The copy is finished before the original goes, so a crash between
     * the two leaves it in both files and the next run moves it again,
     * rather than leaving it in neither. One found in the shared file
     * replaces one already here: it can only have got there afterwards.
     */
    fun bringIn(context: Context, keys: Collection<String>, made: (Any) -> Any = { it }) {
        val shared = PreferenceManager.getDefaultSharedPreferences(context)
        val there = keys.filter { shared.contains(it) }
        if (there.isEmpty()) return
        val all = shared.all
        val here = prefs(context).edit()
        for (key in there) when (val value = all[key]?.let(made)) {
            is String -> here.putString(key, value)
            is Float -> here.putFloat(key, value)
        }
        if (here.commit()) shared.edit().apply { for (key in there) remove(key) }.apply()
    }

    /**
     * Everything that belongs here brought in, and the note of a fall put
     * where no backup takes it — see [LastFall]: when a new build is put
     * on the phone, which is the first moment it runs at all, and when the
     * clock is opened. Nothing to do on every later call.
     */
    fun tidy(context: Context) {
        IftttStore.moveKeyOut(context)
        Whereabouts.moveOut(context)
        WeatherStore.moveOut(context)
        LastFall.moveOut(context)
    }
}
