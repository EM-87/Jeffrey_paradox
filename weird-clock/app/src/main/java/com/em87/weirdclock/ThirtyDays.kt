package com.em87.weirdclock

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings

/**
 * Thirty days: how long the clock knows anything of where its owner has
 * been.
 *
 * A place the phone has slept at, from the last time it was there — see
 * [Places]; the sky over wherever it was, from when it was told — see
 * [WeatherStore]. Both ask before they read, so that nothing older is ever
 * acted on; and [look] strikes it out, and books the next look for the
 * first day anything else will be due. That is asked for when the phone
 * starts, when a new build is put on it, when its clock is set and on the
 * day itself — see [RearmReceiver] — so that it is done with the phone off
 * on the day, and whether or not the clock is ever opened again, and on
 * nobody's word but the phone's.
 */
internal object ThirtyDays {

    const val DAYS = 30L

    /** The look on the day something falls due: see [book]. */
    const val ACTION = "com.em87.weirdclock.action.THIRTY_DAYS"

    /** Strikes out what is over, and books the next look. */
    fun look(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val now = trueNow(context, nowMs)
        Residence.expire(context, now)
        WeatherStore.expire(context, now)
        book(context, nowMs)
    }

    /**
     * One look, when the first thing falls due, or none with nothing kept:
     * an alarm that does not wake the phone, but comes within an hour of
     * its being awake. Asked for with nothing said of that, Android gives
     * itself three quarters of the wait over again, and of thirty days
     * that is three weeks. And by the count from when the phone was
     * started rather than by its clock, so that putting that ahead does
     * not bring it on. Starting the phone again loses it, and books it
     * again.
     */
    fun book(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val look = PendingIntent.getBroadcast(
            context, 0, Intent(context, RearmReceiver::class.java).setAction(ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val due = listOfNotNull(Residence.due(context), WeatherStore.due(context)).minOrNull() ?: return manager.cancel(look)
        val wait = (due - trueNow(context, nowMs)).coerceAtLeast(HOUR_MS)
        manager.setWindow(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + wait, HOUR_MS, look)
    }

    /**
     * What time it is, for counting days: [nowMs], the phone's clock,
     * unless that has been put somewhere else by hand. People do, to see
     * what a clock does at Christmas, and to go a month ahead and back
     * would have cost them everything it had learnt. Then it is what the
     * clock would have said, by the count the phone keeps from when it was
     * started, which nobody can set — for a week, after which a clock
     * still where it was put is believed; and until the phone is started
     * again, when there is no telling.
     */
    fun trueNow(context: Context, nowMs: Long = System.currentTimeMillis()): Long {
        val own = PhoneOnly.prefs(context)
        val up = SystemClock.elapsedRealtime()
        val boots = global(context, Settings.Global.BOOT_COUNT, 0)
        // When the phone was started, by its clock as it is and as it was.
        val now = nowMs - up
        val was = own.getLong(STARTED, now)
        val moved = own.getInt(STARTS, boots) == boots && Math.abs(now - was) > DAY_MS
        if (moved && global(context, Settings.Global.AUTO_TIME, 1) == 0) {
            val since = own.getLong(MOVED, -1L)
            if (since < 0L) own.edit().putLong(MOVED, up).apply()
            if (since < 0L || up - since <= BELIEVED_MS) return was + up
        }
        if (Math.abs(now - was) > SET_MS || !own.contains(STARTED) || own.contains(MOVED) || own.getInt(STARTS, -1) != boots) {
            own.edit().putLong(STARTED, now).putInt(STARTS, boots).remove(MOVED).apply()
        }
        return nowMs
    }

    private fun global(context: Context, name: String, or: Int): Int = Settings.Global.getInt(context.contentResolver, name, or)

    /** When the phone was started, by its clock, the how manieth time that was, and when the clock was first seen to have been moved by hand. */
    private const val STARTED = "phone_started"
    private const val STARTS = "phone_starts"
    private const val MOVED = "phone_clock_moved"

    private const val HOUR_MS = 3_600_000L
    const val DAY_MS = 24 * HOUR_MS

    /** How far a clock is put right without anything being made of it, and how long one put somewhere by hand is not believed. */
    private const val SET_MS = 60_000L
    private const val BELIEVED_MS = 7 * DAY_MS
}
