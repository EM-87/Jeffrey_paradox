package com.em87.weirdclock

import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager

/**
 * Where the phone is, asked once and written down.
 *
 * The whole app runs on one coarse fix. The sunrise equation needs a
 * latitude and a longitude and nothing else; a fix a hundred kilometres
 * out moves sunset by a few minutes, and one measurement serves the year.
 * So this asks as little and as rarely as it can, and writes down less than
 * it gets: two numbers to a hundredth of a degree — see [remember] — in the
 * file that stays on the phone.
 *
 * Here rather than in the activity because two things need it now. The
 * app asks when it opens, and the weather widget has a button on it: a
 * home screen showing a temperature and no way to say "I have moved" is a
 * widget that is wrong in a new city until somebody thinks to open the
 * app, which is exactly the thing a widget exists to save you.
 */
object Whereabouts {

    /** Whether this phone has said we may ask at all. */
    fun allowed(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    /**
     * The best fix anything on the phone already has, written down.
     *
     * Free: every provider is asked for its last known position and the
     * newest one wins, which costs no radio and no battery because
     * somebody else's app has already paid for it. It is noted for
     * [Residence], and what is written down is where that says to work
     * from: the fix, or home. Returns whether anything was.
     */
    fun lastKnown(context: Context): Boolean {
        if (!allowed(context)) return false
        val lm = context.getSystemService(LocationManager::class.java) ?: return false
        var best: android.location.Location? = null
        for (provider in lm.allProviders) {
            try {
                val location = lm.getLastKnownLocation(provider) ?: continue
                if (best == null || location.time > best!!.time) best = location
            } catch (e: SecurityException) {
                // A provider that needs the finer permission; skip it.
            }
        }
        return take(context, best)
    }

    /**
     * A fix arrived, or none: noted, and the place to work from written
     * down — see [Residence.where]. Whether there was one.
     */
    private fun take(context: Context, fix: android.location.Location?): Boolean {
        if (fix != null) Residence.note(context, fix)
        val place = Residence.choose(context, fix) ?: return false
        remember(context, place.latitude, place.longitude)
        return true
    }

    /**
     * Every fix another app asks for while the clock is in front, for
     * nothing: the passive provider, which never turns a radio on for us.
     * On from [listen] to [stopListening]. A phone below Android 12 lets
     * only precise location have it, and says so by refusing; then there
     * is nothing to listen to.
     */
    private var passive: android.location.LocationListener? = null

    fun listen(context: Context, looper: android.os.Looper) {
        if (passive != null || !allowed(context) || !Residence.learning(context)) return
        val lm = context.getSystemService(LocationManager::class.java) ?: return
        val app = context.applicationContext
        val listener = object : android.location.LocationListener {
            override fun onLocationChanged(location: android.location.Location) {
                take(app, location)
            }

            override fun onStatusChanged(p: String?, s: Int, e: android.os.Bundle?) = Unit
            override fun onProviderEnabled(p: String) = Unit
            override fun onProviderDisabled(p: String) = Unit
        }
        try {
            lm.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER, PASSIVE_MS, 0f, listener, looper)
            passive = listener
        } catch (e: SecurityException) {
            // Below Android 12, the passive provider is precise location's.
        } catch (e: IllegalArgumentException) {
            // No passive provider on this phone.
        }
    }

    fun stopListening(context: Context) {
        val listener = passive ?: return
        passive = null
        context.getSystemService(LocationManager::class.java)?.let { stop(it, listener) }
    }

    /** For the tests: whether it is listening. */
    internal fun listeningForTest(): Boolean = passive != null

    /** How often at most the passive provider passes a fix on. */
    const val PASSIVE_MS = 5 * 60_000L

    /**
     * And one real measurement, for a phone nothing has asked before.
     *
     * A single update, taken and then unsubscribed from: a clock has no
     * business holding a location subscription open. [then] runs on
     * whichever looper is given, with whether anything arrived.
     */
    fun oneFix(
        context: Context,
        looper: android.os.Looper,
        waitMs: Long = WAIT_MS,
        then: (Boolean) -> Unit
    ) {
        if (!allowed(context)) {
            then(false)
            return
        }
        val lm = context.getSystemService(LocationManager::class.java)
        val provider = when {
            lm == null -> null
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ->
                LocationManager.NETWORK_PROVIDER
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ->
                LocationManager.GPS_PROVIDER
            else -> null
        }
        if (lm == null || provider == null) {
            then(false)
            return
        }
        val handler = android.os.Handler(looper)
        var answered = false
        val listener = object : android.location.LocationListener {
            override fun onLocationChanged(location: android.location.Location) {
                if (answered) return
                answered = true
                stop(lm, this)
                take(context, location)
                then(true)
            }

            // Required below API 30, where the default methods of
            // LocationListener do not exist yet.
            override fun onStatusChanged(p: String?, s: Int, e: android.os.Bundle?) = Unit
            override fun onProviderEnabled(p: String) = Unit
            override fun onProviderDisabled(p: String) = Unit
        }
        try {
            lm.requestLocationUpdates(provider, 0L, 0f, listener, looper)
        } catch (e: SecurityException) {
            then(false)
            return
        }
        // And a deadline, because a radio indoors can be asked politely
        // for ever. Whatever is written down already is the answer then,
        // which for this app is usually a perfectly good one.
        handler.postDelayed({
            if (answered) return@postDelayed
            answered = true
            stop(lm, listener)
            then(false)
        }, waitMs)
    }

    /**
     * How long one fix gets before we go with what we have.
     *
     * The widget's own button asks for less, because a broadcast receiver
     * is only allowed to keep the process alive for about ten seconds and
     * a button that gives up after the system has already stopped
     * listening is a button that does nothing.
     */
    const val WAIT_MS = 20_000L
    const val WAIT_FROM_A_WIDGET_MS = 7_000L

    private fun stop(lm: LocationManager, listener: android.location.LocationListener) {
        try {
            lm.removeUpdates(listener)
        } catch (e: SecurityException) {
            // Permission withdrawn mid-flight; nothing left to stop.
        }
    }

    /** Where the app works from, as it is written down — see [remember]. */
    class Here(val latitude: Double, val longitude: Double)

    /** Where the app was last told to work from, or null when it never has been. */
    fun written(context: Context): Here? {
        moveOut(context)
        val own = own(context)
        if (!own.contains(Prefs.LAST_LATITUDE) || !own.contains(Prefs.LAST_LONGITUDE)) return null
        return Here(coarse(own.getFloat(Prefs.LAST_LATITUDE, 0f).toDouble()), coarse(own.getFloat(Prefs.LAST_LONGITUDE, 0f).toDouble()))
    }

    /**
     * Both halves of a fix, written down and handed to everything that
     * reads them: to the nearest hundredth of a degree, a square a
     * kilometre wide, which moves a sunset by two or three seconds and is
     * all the weather is ever asked for; and in the file no backup takes,
     * beside the webhook key — see [IftttStore.FILE] — because the settings
     * go to the Google account and into the file the owner keeps, and what
     * is written here is, most days, home.
     */
    fun remember(context: Context, latitude: Double, longitude: Double) {
        own(context).edit()
            .putFloat(Prefs.LAST_LATITUDE, coarse(latitude).toFloat())
            .putFloat(Prefs.LAST_LONGITUDE, coarse(longitude).toFloat())
            .apply()
        DayNight.configure(context)
    }

    /** Nowhere, until there is another fix. */
    fun forget(context: Context) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .remove(Prefs.LAST_LATITUDE).remove(Prefs.LAST_LONGITUDE).apply()
        own(context).edit().remove(Prefs.LAST_LATITUDE).remove(Prefs.LAST_LONGITUDE).apply()
        DayNight.configure(context)
    }

    /**
     * Takes it out of the settings, if it is there, where every build
     * before this one wrote it, to the metre. Asked for on every read, when
     * a new build is put on the phone and when the app is opened — like the
     * key, and for its reasons: see [IftttStore.moveKeyOut].
     */
    fun moveOut(context: Context) {
        val shared = PreferenceManager.getDefaultSharedPreferences(context)
        if (!shared.contains(Prefs.LAST_LATITUDE) && !shared.contains(Prefs.LAST_LONGITUDE)) return
        val moved = if (shared.contains(Prefs.LAST_LATITUDE) && shared.contains(Prefs.LAST_LONGITUDE)) {
            own(context).edit()
                .putFloat(Prefs.LAST_LATITUDE, coarse(shared.getFloat(Prefs.LAST_LATITUDE, 0f).toDouble()).toFloat())
                .putFloat(Prefs.LAST_LONGITUDE, coarse(shared.getFloat(Prefs.LAST_LONGITUDE, 0f).toDouble()).toFloat())
                .commit()
        } else {
            true
        }
        if (moved) shared.edit().remove(Prefs.LAST_LATITUDE).remove(Prefs.LAST_LONGITUDE).apply()
    }

    private fun own(context: Context) = context.getSharedPreferences(IftttStore.FILE, Context.MODE_PRIVATE)

    /** [degrees], to a hundredth. */
    fun coarse(degrees: Double): Double = Math.round(degrees * 100.0) / 100.0
}
