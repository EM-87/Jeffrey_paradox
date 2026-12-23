package com.em87.weirdclock

import android.content.Context
import androidx.preference.PreferenceManager
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File

/**
 * The magnetic index of the last year and of the next three days, fetched
 * and kept on the phone — see [KpSeries] for what it is and [Aurora] for
 * what it is wanted for.
 *
 * From the two who publish it, free and without a key:
 *
 *  - **NOAA's Space Weather Prediction Center**, in one answer of seven
 *    kilobytes: the last seven days as they were measured, the three hours
 *    that are going on as they are estimated, and the next three days as
 *    they are forecast. Once an hour.
 *  - **The GFZ in Potsdam**, which is who works the index out — the other
 *    is an estimate of it — for what is further back: a year in a hundred
 *    kilobytes, once, and after that only what a phone that has been put
 *    away for more than a week has missed. Its numbers are published under
 *    CC BY 4.0, and the settings say whose they are.
 *
 * The two were held against each other for the week to 23 December 2026,
 * fifty-six three hours of it: they stamp the same three hours the same
 * way, by when they begin, and differ by a fifth of a unit.
 *
 * Only for the night lights that show the aurora, and so behind the weather
 * switch like everything else that is fetched — see [NightLightStore].
 */
object KpStore {

    const val NOAA = "https://services.swpc.noaa.gov/products/noaa-planetary-k-index-forecast.json"

    /** Where to ask Potsdam for the index between two instants. */
    fun potsdam(fromMs: Long, untilMs: Long): String =
        "https://kp.gfz.de/app/json/?start=${stamp(fromMs)}&end=${stamp(untilMs)}&index=Kp"

    private fun stamp(ms: Long): String {
        val hour = Math.floorMod(ms, CivilDays.DAY_MS) / HOUR_MS
        return CivilDays.nameOf(CivilDays.dayOf(ms, 0)) + "T" + (if (hour < 10) "0" else "") + hour + ":00:00Z"
    }

    /** The real one, replaced in tests. */
    var fetch: WeatherStore.Fetch = WeatherStore.Fetch { url -> WeatherStore.download(url) }

    private const val HOUR_MS = 60L * 60L * 1000L

    /** How long an answer is good for, and how long after no answer to ask again. */
    const val EVERY_MS = HOUR_MS
    const val AGAIN_MS = 10L * 60L * 1000L

    /** How often Potsdam is asked for what is still missing of the year. */
    const val YEAR_EVERY_MS = 24L * HOUR_MS

    private const val WHEN_KEY = "pref_kp_at"
    private const val YEAR_KEY = "pref_kp_year_at"

    /** Whether the lights that are on have an aurora in them. */
    fun wanted(context: Context): Boolean = NightLightStore.mode(context).raw

    private fun file(context: Context): File = File(context.cacheDir, "kp.txt")

    private var held: KpSeries? = null
    private var heldAt = 0L

    /** What the phone knows, or null for nothing; the same one for as long as nothing new has come. */
    @Synchronized
    fun series(context: Context): KpSeries? {
        val on = file(context)
        val at = on.lastModified()
        if (at != heldAt) {
            held = try {
                KpSeries.of(on.readText())
            } catch (e: java.io.IOException) {
                null
            }
            heldAt = at
        }
        return held
    }

    /** Whether it is time to ask again. */
    fun stale(context: Context, nowMs: Long = TimeKeeper.nowMs()): Boolean {
        if (!wanted(context)) return false
        val at = PreferenceManager.getDefaultSharedPreferences(context).getLong(WHEN_KEY, 0L)
        return nowMs < at - EVERY_MS || nowMs - at >= 0
    }

    /** Asks NOAA, and Potsdam for what is missing of the year behind. Blocking; whether there is anything new. */
    fun refresh(context: Context, nowMs: Long = TimeKeeper.nowMs()): Boolean {
        if (!wanted(context)) return false
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val said = fetch.get(NOAA)?.let { forecast(it) }.orEmpty()
        prefs.edit().putLong(WHEN_KEY, nowMs + if (said.isEmpty()) AGAIN_MS else EVERY_MS).apply()
        if (said.isEmpty()) return false
        val before = series(context) ?: KpSeries.EMPTY
        var all = before.with(said, nowMs)
        val gap = all.missing(nowMs - KpSeries.KEEP_MS, nowMs)
        val asked = prefs.getLong(YEAR_KEY, 0L)
        if (gap != null && nowMs - asked !in 0 until YEAR_EVERY_MS) {
            prefs.edit().putLong(YEAR_KEY, nowMs).apply()
            all = before.with(said + fetch.get(potsdam(gap, nowMs))?.let { measured(it) }.orEmpty(), nowMs)
        }
        return write(context, all)
    }

    /** Written beside itself and moved into place — see [DailyImageStore]. */
    private fun write(context: Context, all: KpSeries): Boolean = try {
        val part = File(file(context).path + ".part")
        part.writeText(all.text())
        part.renameTo(file(context))
    } catch (e: java.io.IOException) {
        false
    }

    @Volatile
    private var fetching = false

    /** The same on a thread nothing is waiting for, if it is time to, one at a time. */
    fun refreshInBackground(context: Context) {
        val now = TimeKeeper.nowMs()
        if (!stale(context, now)) return
        synchronized(this) {
            if (fetching) return
            fetching = true
        }
        val app = context.applicationContext
        Thread {
            try {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                refresh(app, now)
            } catch (e: Throwable) {
                android.util.Log.w("KpStore", "the magnetic index could not be fetched", e)
            } finally {
                fetching = false
            }
        }.apply { isDaemon = true }.start()
    }

    /** Throws it away, with the lights it was fetched for. */
    fun forget(context: Context) {
        file(context).delete()
        PreferenceManager.getDefaultSharedPreferences(context).edit().remove(WHEN_KEY).remove(YEAR_KEY).apply()
    }

    /** NOAA's answer: a list of three hours, each with when it begins and its index. Nothing for one that is not that. */
    internal fun forecast(body: String): Map<Int, Int> = try {
        val list = JSONArray(body)
        read((0 until list.length()).mapNotNull { list.optJSONObject(it) }.map { it.optString("time_tag") to it.optDouble("kp") })
    } catch (e: JSONException) {
        emptyMap()
    }

    /** Potsdam's: two lists side by side, when each begins and its index. */
    internal fun measured(body: String): Map<Int, Int> = try {
        val answer = JSONObject(body)
        val times = answer.getJSONArray("datetime")
        val values = answer.getJSONArray("Kp")
        read((0 until times.length()).map { times.optString(it) to values.optDouble(it) })
    } catch (e: JSONException) {
        emptyMap()
    }

    /** Thirds by the three hours they are of, from times as both write them, 2026-12-22T21:00:00, and the index beside each. */
    private fun read(said: List<Pair<String, Double>>): Map<Int, Int> {
        val out = HashMap<Int, Int>()
        for ((tag, kp) in said) {
            val day = DailyImageStore.msOf(tag.take(10)) ?: continue
            val hour = tag.drop(11).take(2).toIntOrNull() ?: continue
            if (kp.isNaN() || kp < 0.0) continue
            out[KpSeries.blockOf(day + hour * HOUR_MS)] = Math.round(kp * 3.0).toInt()
        }
        return out
    }
}
