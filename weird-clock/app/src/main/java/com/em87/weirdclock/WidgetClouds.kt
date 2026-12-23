package com.em87.weirdclock

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import androidx.preference.PreferenceManager

/**
 * The clouds on a globe that is on a home screen.
 *
 * "Con la foto diaria de nubes si es posible, y dar opción a quitarlas o
 * ponerlas." The day's photograph, then, as the app's own globe wears it:
 * drawn as a veil, or for the ground itself, whichever kind has been chosen
 * there; and with the hourly kind chosen the day's veil, for an hour's
 * frame is a megabyte a day and a widget is on the screen all of it.
 *
 * The app goes for its pictures while it is open. A home screen is looked
 * at by somebody who has not opened the app for a week, and would be
 * looking at the clouds of a week ago: so a globe there that wears them has
 * the day's sent for, that one and no other, once, and only when the phone
 * has not got it already. On the terms the app does, which is with the
 * weather switched on.
 */
object WidgetClouds {

    /** Whether a globe on a home screen is to wear them: all of them at once, like its sun — see [WidgetKind]. */
    val KEY = WidgetKind.GLOBE.pref("clouds")

    /** When the day's picture was last gone for from here. */
    private const val WENT_AT = "pref_widget_clouds_at"

    private const val JOB = 0x33C10D

    /** Whether they are worn, if there are any: the stores hand over none with the weather or the app's own clouds off — see [CloudStore.kind]. */
    fun worn(context: Context): Boolean = PreferenceManager.getDefaultSharedPreferences(context).getBoolean(KEY, true)

    /**
     * Whether the day's picture is to be gone for: it is worn, it is not
     * here, and it is an hour since anybody went from here — a day turns at
     * six in the morning by UTC, and the picture of it may be late.
     */
    internal fun due(context: Context, nowMs: Long = TimeKeeper.nowMs()): Boolean {
        if (!worn(context) || !(CloudStore.lacksToday(context, nowMs) || PhotoStore.lacksToday(context, nowMs))) return false
        val at = PreferenceManager.getDefaultSharedPreferences(context).getLong(WENT_AT, 0L)
        return nowMs < at || nowMs - at >= DailyImageStore.PATIENCE_MS
    }

    /**
     * Has it gone for, when it is due: by the system, as soon as there is a
     * network, and not by the widget, which is given ten seconds to paint
     * itself and then stopped where it stands.
     */
    fun sendFor(context: Context) {
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
        if (scheduler.getPendingJob(JOB) != null || !due(context)) return
        scheduler.schedule(
            JobInfo.Builder(JOB, ComponentName(context, WidgetCloudsJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .build()
        )
    }

    /** Goes for it; blocking. Returns whether there is anything new to wear. Nothing if it has come meanwhile, as when the app has been opened. */
    internal fun fetch(context: Context): Boolean {
        val now = TimeKeeper.nowMs()
        if (!due(context, now)) return false
        PreferenceManager.getDefaultSharedPreferences(context).edit().putLong(WENT_AT, now).apply()
        val veil = CloudStore.refreshToday(context, now)
        return PhotoStore.refreshToday(context, now) || veil
    }
}

/** The errand itself — see [WidgetClouds.sendFor] — and the globes painted again when it comes back with something. */
class WidgetCloudsJob : JobService() {

    override fun onStartJob(params: JobParameters?): Boolean {
        val app = applicationContext
        Thread {
            try {
                if (WidgetClouds.fetch(app)) ClockWidgetProvider.refreshWorlds(app)
            } catch (e: Throwable) {
                // Whatever it is, memory too: the globe goes on wearing yesterday's.
                android.util.Log.w("WidgetCloudsJob", "the day's clouds could not be fetched", e)
            } finally {
                jobFinished(params, false)
            }
        }.apply {
            isDaemon = true
            start()
        }
        return true
    }

    /** Called off, the network gone: the next painting of the globe sends for it again. */
    override fun onStopJob(params: JobParameters?): Boolean = false
}
