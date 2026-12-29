package com.em87.weirdclock

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * The first place in this app that talked to the internet, and still the
 * only one that says where the phone is.
 *
 * Not the only one that talks any more. The pictures of the whole earth
 * ([DailyImageStore], [LiveCloudStore]) come in behind this same switch,
 * and [IftttStore] has a switch of its own; with both off, nothing in the
 * app opens a socket. See [Prefs.WEATHER] and [Prefs.IFTTT].
 *
 * It did not talk to anything at all until the weather arrived, and that
 * is worth keeping true in the narrowest possible sense: nothing here runs
 * unless somebody has switched the weather on, and when it does run it
 * asks three public forecast services for the sky over one rounded
 * location and reads nothing back but numbers.
 *
 * **Off by default, and it stays off until asked.** The permission itself
 * cannot be a question — Android grants the internet at install without a
 * prompt — so the question has to be a switch, and the switch has to say
 * what it is going to do. See [Prefs.WEATHER].
 *
 * The place is rounded to two decimals before it leaves the phone, which
 * is about a kilometre. A forecast is the same across a kilometre and a
 * request that carries a doorstep is a request that says more than it
 * needs to. What comes back says nearly as much, to anybody with the
 * patience to look up where it was four degrees and raining at that hour,
 * so it is kept where no copy is taken — see [PhoneOnly] — for as long as
 * the switch is on, and never for more than [ThirtyDays].
 */
object WeatherStore {

    /** How often the sky is worth asking about again. */
    const val EVERY_MS = 30L * 60L * 1000L

    /** How long any one service gets before it is counted as down. */
    const val TIMEOUT_MS = 8000

    /** Where the last agreed reading is kept between runs. */
    private const val CACHE = "pref_weather_cache"

    /** And the hours to come, as they were agreed at the same moment. */
    private const val FORECAST = "pref_weather_forecast"

    /**
     * Both of them, for the backup to leave behind: what the sky was
     * doing on one phone on one afternoon is not a setting. They have not
     * been in the store it reads since [moveOut]: this is for a file
     * written before that.
     */
    internal val KEPT = setOf(CACHE, FORECAST)

    /** When either was last written, by [ThirtyDays.trueNow] rather than by a clock that may be going at twice the pace. */
    private const val KEPT_AT = "weather_kept_at"

    /** Where they are kept, with any still in the shared file moved in first. */
    private fun kept(context: Context): SharedPreferences {
        moveOut(context)
        return PhoneOnly.prefs(context)
    }

    /**
     * Takes them out of the shared file, where every build before this one
     * wrote them: see [PhoneOnly.bringIn]. Told of on no known day, they
     * are of today; and with the weather off they go, however they came to
     * be here.
     */
    fun moveOut(context: Context) {
        PhoneOnly.bringIn(context, KEPT)
        val own = PhoneOnly.prefs(context)
        if (KEPT.none { own.contains(it) }) return
        if (!wanted(context)) forget(context)
        else if (!own.contains(KEPT_AT)) own.edit().putLong(KEPT_AT, ThirtyDays.trueNow(context)).apply()
    }

    /** When what is kept falls due, or null with nothing kept. */
    fun due(context: Context): Long? =
        kept(context).getLong(KEPT_AT, -1L).takeIf { it >= 0L }?.let { it + ThirtyDays.DAYS * ThirtyDays.DAY_MS }

    /** Forgets it if it is over, it being [nowMs] by [ThirtyDays.trueNow]. */
    fun expire(context: Context, nowMs: Long) {
        if (nowMs > (due(context) ?: return)) forget(context)
    }

    /**
     * How far ahead is kept: five days of hours.
     *
     * Enough for the day that is left and the four whole ones after it,
     * wherever in today "now" happens to fall.
     */
    const val FORECAST_HOURS = 120

    /**
     * One request, so the tests can be given the answers.
     *
     * The seam. Everything above this is arithmetic and everything below
     * it is a socket, and a network feature with no seam is a network
     * feature nobody ever tests — which is how a parser ships broken and
     * looks exactly like a service being down.
     */
    fun interface Fetch {
        fun get(url: String): String?
    }

    /** The real one, replaced in tests. */
    var fetch: Fetch = Fetch { url -> download(url) }

    /** One answer as text, or null for none: for this and for [KpStore], which asks other services and has a seam of its own. */
    internal fun download(url: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                requestMethod = "GET"
                // One of the three asks for this in writing and blocks
                // callers that do not identify themselves.
                setRequestProperty("User-Agent", WeatherSources.AGENT)
            }
            if (connection.responseCode != 200) return null
            connection.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            // Every network failure there is, and they are all the same
            // failure here: one service did not answer. The whole design
            // is that this costs confidence rather than the reading.
            null
        } finally {
            connection?.disconnect()
        }
    }

    /** Whether the owner of this phone has asked for any of this. */
    fun wanted(context: Context): Boolean =
        PreferenceManager.getDefaultSharedPreferences(context)
            .getBoolean(Prefs.WEATHER, false)

    /**
     * The sky as far as anybody knows, without asking anybody.
     *
     * Read from what was written down last time. A clock that has to wait
     * for three servers before it can draw is a clock that is blank every
     * time it opens, so the cache is what the face uses and the fetching
     * only ever replaces it.
     */
    fun cached(context: Context): Weather.Sky {
        if (!wanted(context)) return Weather.Sky()
        val text = kept(context).getString(CACHE, null) ?: return Weather.Sky()
        return try {
            read(JSONObject(text))
        } catch (e: org.json.JSONException) {
            Weather.Sky()
        }
    }

    /**
     * Ask everybody, agree, and write it down. Blocking; call it off the
     * main thread.
     *
     * Every service is asked even when the first one answers. That is the
     * point: one answer is a lone reading and two are an agreement, and
     * the difference is drawn on the clock.
     */
    fun refresh(context: Context, latitude: Double, longitude: Double): Weather.Sky {
        if (!wanted(context)) return Weather.Sky()
        val at = TimeKeeper.nowMs()
        askedAt = at
        val lat = Math.round(latitude * 100.0) / 100.0
        val lon = Math.round(longitude * 100.0) / 100.0
        val readings = ArrayList<Weather.Reading>()
        val ahead = ArrayList<List<Weather.Hour>>()
        for (source in WeatherSources.all()) {
            // One request each, and both things read out of it: what the
            // sky is doing and what it is expected to do.
            val body = try {
                fetch.get(source.url(lat, lon))
            } catch (e: Exception) {
                null
            } ?: continue
            try {
                source.read(body, at)?.let { readings.add(it) }
            } catch (e: Exception) {
                // A service that changes the shape of its JSON overnight
                // is one missing service, not a crashed clock.
            }
            try {
                source.hours(body).takeIf { it.isNotEmpty() }?.let { ahead.add(it) }
            } catch (e: Exception) {
                // And the same for the half of its answer about tomorrow.
            }
        }
        val sky = Weather.agree(readings, at)
        val hours = Weather.forecast(ahead, at, FORECAST_HOURS)
        if (sky.known || hours.isNotEmpty()) {
            val edit = kept(context).edit().putLong(KEPT_AT, ThirtyDays.trueNow(context))
            if (sky.known) edit.putString(CACHE, write(sky).toString())
            // Kept only when there is one: a morning with every service
            // down leaves yesterday's forecast for today where it was,
            // which is still a forecast for today.
            if (hours.isNotEmpty()) edit.putString(FORECAST, write(hours, at).toString())
            edit.apply()
            // Asked for before it was switched off, and answered after.
            if (!wanted(context)) forget(context) else ThirtyDays.book(context)
        }
        return sky
    }

    /**
     * The hours to come as they were last agreed, without asking anybody.
     *
     * From the hour [nowMs] is in onwards: an hour that has gone is not
     * a forecast. Empty with the switch off, like everything else here.
     */
    fun forecast(context: Context, nowMs: Long = TimeKeeper.nowMs()): List<Weather.AgreedHour> {
        if (!wanted(context)) return emptyList()
        val text = kept(context).getString(FORECAST, null) ?: return emptyList()
        val from = Math.floorDiv(nowMs, Weather.HOUR_MS) * Weather.HOUR_MS
        return try {
            readHours(JSONObject(text)).filter { it.atMs >= from }
        } catch (e: org.json.JSONException) {
            emptyList()
        }
    }

    /** When those hours were agreed, or nought if they never were. */
    fun forecastAt(context: Context): Long {
        if (!wanted(context)) return 0L
        val text = kept(context).getString(FORECAST, null) ?: return 0L
        return try {
            JSONObject(text).optLong("at")
        } catch (e: org.json.JSONException) {
            0L
        }
    }

    /**
     * Whether what is written down is old enough to be worth replacing.
     *
     * Or half missing: a sky with no hours beside it is what a phone has
     * that had the weather on before there were hours to keep, and it
     * should not wait half an hour for them. That is asked about again
     * at most every [RETRY_MS], because the other way to have a sky and
     * no hours is for the two services that send them to be down — and
     * asking those again every time the clock is looked at is how a
     * clock gets itself blocked.
     */
    fun stale(context: Context, nowMs: Long = TimeKeeper.nowMs()): Boolean {
        if (!wanted(context)) return false
        val sky = cached(context)
        if (!sky.known || nowMs - sky.atMs >= EVERY_MS) return true
        return forecastAt(context) == 0L && kotlin.math.abs(nowMs - askedAt) >= RETRY_MS
    }

    /** How soon hours that did not come are asked for again. */
    const val RETRY_MS = 5L * 60L * 1000L

    /** When anybody was last asked anything, in this run of the app. */
    @Volatile
    private var askedAt = 0L

    /** Whether a round of asking is under way, and who is waiting to hear how it went. */
    private var asking = false
    private val waiting = ArrayList<() -> Unit>()

    /**
     * And a fetch on a thread of its own, for the places that only draw.
     *
     * [done] is told, on the main thread, when the answers are in —
     * which nothing used to be, so a reading that landed while the clock
     * was on screen was not drawn until the next time something else
     * redrew it. One round at a time: a second request while one is out
     * waits for that one and does not ask the three services twice.
     *
     * [patient] is for the clock that asks by itself, once a minute,
     * while it stands: services that did not answer are left alone for
     * [RETRY_MS] before they are asked again, which somebody opening
     * the weather's card does not have to wait for.
     */
    fun refreshInBackground(
        context: Context,
        latitude: Double,
        longitude: Double,
        patient: Boolean = false,
        done: (() -> Unit)? = null
    ) {
        if (!wanted(context) || !stale(context)) return
        if (patient && kotlin.math.abs(TimeKeeper.nowMs() - askedAt) < RETRY_MS) return
        synchronized(waiting) {
            done?.let { waiting.add(it) }
            if (asking) return
            asking = true
        }
        val app = context.applicationContext
        Thread {
            try {
                refresh(app, latitude, longitude)
            } finally {
                val told = synchronized(waiting) {
                    asking = false
                    ArrayList(waiting).also { waiting.clear() }
                }
                if (told.isNotEmpty()) {
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        for (each in told) each()
                    }
                }
            }
        }.apply {
            isDaemon = true
            start()
        }
    }

    /** Forgets everything, for the switch being turned off. */
    fun forget(context: Context) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .remove(CACHE).remove(FORECAST).apply()
        PhoneOnly.prefs(context).edit().remove(CACHE).remove(FORECAST).remove(KEPT_AT).apply()
        askedAt = 0L
    }

    // ------------------------------------------------------- writing down

    private fun write(sky: Weather.Sky): JSONObject = JSONObject().apply {
        put("at", sky.atMs)
        put("answered", sky.answered)
        agreed("t", sky.temperatureC)
        agreed("p", sky.pressureHpa)
        agreed("c", sky.cloudPercent)
        agreed("r", sky.rainMmPerHour)
        agreed("w", sky.windKph)
        sky.thunder?.let { put("k", it) }
    }

    private fun JSONObject.agreed(key: String, value: Weather.Agreed) {
        val number = value.value ?: return
        put(key, number)
        put("${key}n", value.trust.name)
    }

    private fun read(from: JSONObject): Weather.Sky = Weather.Sky(
        temperatureC = from.agreed("t"),
        pressureHpa = from.agreed("p"),
        cloudPercent = from.agreed("c"),
        rainMmPerHour = from.agreed("r"),
        windKph = from.agreed("w"),
        thunder = if (from.has("k")) from.optBoolean("k") else null,
        answered = from.optInt("answered"),
        atMs = from.optLong("at")
    )

    private fun JSONObject.agreed(key: String): Weather.Agreed {
        if (!has(key)) return Weather.Agreed.NOTHING
        val trust = runCatching {
            Weather.Trust.valueOf(optString("${key}n", Weather.Trust.LONE.name))
        }.getOrDefault(Weather.Trust.LONE)
        return Weather.Agreed(optDouble(key), trust)
    }

    /**
     * A hundred and twenty hours, each a short row of numbers.
     *
     * In the order: when, degrees, cloud, rain, lightning — and after
     * each of the three numbers whether a second service agreed with it.
     * Rows rather than objects because there are a hundred and twenty of
     * them and the names would be nine tenths of what is stored.
     */
    private fun write(hours: List<Weather.AgreedHour>, atMs: Long): JSONObject = JSONObject().apply {
        put("at", atMs)
        put(
            "h",
            org.json.JSONArray().also { rows ->
                for (hour in hours) {
                    rows.put(
                        org.json.JSONArray().apply {
                            put(hour.atMs)
                            agreed(hour.temperatureC)
                            agreed(hour.cloudPercent)
                            agreed(hour.rainMm)
                            put(hour.thunder ?: JSONObject.NULL)
                        }
                    )
                }
            }
        )
    }

    private fun org.json.JSONArray.agreed(value: Weather.Agreed) {
        put(value.value ?: JSONObject.NULL)
        put(value.trust == Weather.Trust.AGREED)
    }

    private fun readHours(from: JSONObject): List<Weather.AgreedHour> {
        val rows = from.optJSONArray("h") ?: return emptyList()
        return (0 until rows.length()).mapNotNull { i ->
            val row = rows.optJSONArray(i) ?: return@mapNotNull null
            if (row.length() < 8) return@mapNotNull null
            Weather.AgreedHour(
                atMs = row.optLong(0),
                temperatureC = row.agreedAt(1),
                cloudPercent = row.agreedAt(3),
                rainMm = row.agreedAt(5),
                thunder = if (row.isNull(7)) null else row.optBoolean(7)
            )
        }
    }

    private fun org.json.JSONArray.agreedAt(index: Int): Weather.Agreed {
        if (isNull(index)) return Weather.Agreed.NOTHING
        return Weather.Agreed(
            optDouble(index),
            if (optBoolean(index + 1)) Weather.Trust.AGREED else Weather.Trust.LONE
        )
    }
}
