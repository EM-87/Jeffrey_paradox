package com.em87.weirdclock

import android.content.Context
import android.os.SystemClock
import androidx.preference.PreferenceManager
import org.json.JSONArray
import org.json.JSONObject

/**
 * A stopwatch run, written down so it survives the app being closed.
 *
 * Nothing about the stopwatch was kept: not the laps, not the accumulated
 * time, not even the fact that it was running. Time something for an hour,
 * have Android reclaim the app while you are in another one, and the run is
 * simply gone — which is the one thing a stopwatch must never do.
 */
object StopwatchStore {

    private const val KEY_ACCUM = "stopwatch_accum_ms"
    private const val KEY_STARTED = "stopwatch_started_at"
    private const val KEY_RUNNING = "stopwatch_running"
    private const val KEY_BOOTS = "stopwatch_boots"
    private const val KEY_LAPS = "stopwatch_laps"

    /** About this phone on this afternoon, and not for a backup — see [Backup]. */
    internal val KEPT = setOf(KEY_ACCUM, KEY_STARTED, KEY_RUNNING, KEY_BOOTS, KEY_LAPS)

    class Run(
        val accumMs: Long,
        val startedAt: Long,
        val running: Boolean,
        val laps: List<ClockView.LapRecord>
    )

    fun save(
        context: Context,
        accumMs: Long,
        startedAt: Long,
        running: Boolean,
        laps: List<ClockView.LapRecord>
    ) {
        val array = JSONArray()
        for (lap in laps) {
            array.put(
                JSONObject()
                    .put("ms", lap.ms)
                    .put("fake", lap.fake)
                    .put("h", lap.hour.toDouble())
                    .put("m", lap.minute.toDouble())
                    .put("s", lap.second.toDouble())
            )
        }
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putLong(KEY_ACCUM, accumMs)
            .putLong(KEY_STARTED, startedAt)
            .putBoolean(KEY_RUNNING, running)
            .putInt(KEY_BOOTS, Boots.count(context))
            .putString(KEY_LAPS, array.toString())
            .apply()
    }

    /**
     * What was going on last time, or null if nothing was.
     *
     * Across a reboot the elapsed clock has restarted, so a run that was in
     * progress cannot be continued: what it had already banked is kept and
     * the watch comes back stopped. Guessing the missing stretch from the
     * wall clock would be worse than admitting to it — the wall clock is
     * the one thing on the device a user can change by hand.
     */
    fun load(context: Context): Run? {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        if (!prefs.contains(KEY_ACCUM)) return null
        val accum = prefs.getLong(KEY_ACCUM, 0L)
        val startedAt = prefs.getLong(KEY_STARTED, 0L)
        // By the phone's own count of its starts; and by the start of the
        // run being still to come, for one written down before they were
        // counted here.
        val boots = Boots.count(context)
        val rebooted = prefs.getInt(KEY_BOOTS, boots) != boots || startedAt > SystemClock.elapsedRealtime()
        val running = prefs.getBoolean(KEY_RUNNING, false) && !rebooted

        val laps = mutableListOf<ClockView.LapRecord>()
        val raw = prefs.getString(KEY_LAPS, null)
        if (!raw.isNullOrBlank()) {
            try {
                val array = JSONArray(raw)
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    laps.add(
                        ClockView.LapRecord(
                            o.optLong("ms"),
                            o.optBoolean("fake"),
                            o.optDouble("h").toFloat(),
                            o.optDouble("m").toFloat(),
                            o.optDouble("s").toFloat()
                        )
                    )
                }
            } catch (e: org.json.JSONException) {
                // A run that cannot be read is a run that is gone; it must
                // not also be an app that will not open.
            }
        }
        if (accum == 0L && !running && laps.isEmpty()) return null
        return Run(accum, startedAt, running, laps)
    }
}
