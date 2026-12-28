package com.em87.weirdclock

import android.content.Context
import android.graphics.BitmapFactory
import androidx.preference.PreferenceManager
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * The hourly frames of [LiveClouds], fetched as the service publishes
 * them and kept on the phone by the hour each is of.
 *
 * Not a [DailyImageStore], though it is the same kind of thing, because
 * of the one way it differs: nobody can say from the clock which frame
 * is the newest. A day's photograph is asked for by its date, a day and
 * a half behind, and is there. An hour's frame is published when five
 * satellites' worth of it has been put together, and the only one who
 * knows which hour that has got to is the service. So this asks — see
 * [LiveClouds.ask] — and then fetches the hours it is told exist and
 * has not got.
 *
 * An hour is two pictures, the infrared and the visible — see
 * [LiveClouds] for why — and is on the phone when its infrared is. The
 * visible one is fetched with it and put down first, so that the globe
 * is not handed the hour by halves; if it cannot be had, the hour is
 * the infrared's alone.
 *
 * What the globe is given is neither hour but the minute it is showing:
 * the cloud of the one before carried on by the wind and of the one after
 * carried back, and past the last there is, on as it was going — see
 * [HourSky] and [CloudWind].
 *
 * Only with the weather switch on, the clouds on, and this kind of
 * cloud chosen: forty-five kilobytes an hour for as long as the globe
 * is on the screen is a thing to be asked for.
 */
object LiveCloudStore {

    /** What the service sent, and what it said about which hour it is of. */
    class Answer(val bytes: ByteArray, val warning: String?)

    /** One fetch, so the tests can watch without a network. */
    fun interface Fetch {
        fun get(url: String): Answer?
    }

    /** The real one, replaced in tests. */
    var fetch: Fetch = Fetch { url -> download(url) }

    /**
     * How long a frame is kept, which is how far back a globe turned by
     * hand finds the cloud turning with it. The service keeps eight
     * hours by its own account and had five on the day it was counted;
     * this keeps what it was given for half a day.
     */
    const val KEEP_MS = 12L * LiveClouds.HOUR_MS

    /**
     * How old the newest frame on the phone is before the next is asked
     * after: an hour and forty-two minutes.
     *
     * The frames are an hour apart, and each is published some forty
     * minutes after the hour it is of. Watched for two hours on 24
     * November 2026, asking every four minutes: six o'clock's frame was
     * first there between 06:38 and 06:42, seven's between 07:37 and
     * 07:41, and both pictures of each arrived together. So the next
     * frame is due an hour and forty minutes after the one before it,
     * and asking two minutes after that finds it the first time. When
     * it does not, the asking was three hundred bytes — see
     * [LiveClouds.ask] — and is done again.
     */
    const val NEXT_MS = 102L * 60_000L

    /**
     * The least time between one asking and the next, whoever is
     * asking: four minutes, which is how long the service says its own
     * answer is good for (`Cache-Control: max-age=240`).
     */
    const val AGAIN_MS = 4L * 60_000L

    /** And for a clock asking by itself, once a minute, while it stands. */
    const val PATIENCE_MS = 10L * 60_000L

    /**
     * How many hours one fetch will go and get: the newest, and two of the
     * hours before it. And on a wifi every one the service has, for a world
     * turned back to have as much of the day to go through as there is.
     */
    const val AT_A_TIME = 3

    /** Whether the phone is on a wifi — see [DailyImageStore.unmetered]. Replaced in tests. */
    var unmetered: (Context) -> Boolean = { DailyImageStore.onUnmeteredNetwork(it) }

    private const val PREFIX = "live-"
    private const val SUFFIX = ".jpg"

    /** What comes after the minute in the name of an hour's visible picture. */
    private const val SEEN = "-v"

    /** And in place of a picture's ending, for what the hour was made into, and for the wind from the hour before it. */
    private const val MADE = ".made"
    private const val WIND = ".wind"
    private const val WHEN_KEY = "pref_live_clouds_at"

    /**
     * The newest hour the service has been found not to have.
     *
     * Written down because the finding costs a picture: asked for an
     * hour it no longer keeps, the service sends the nearest it does
     * keep, all twenty-seven kilobytes of it, and says so beside it. An
     * hour it has let go of does not come back, so nothing at or before
     * this is asked for again.
     */
    private const val FLOOR_KEY = "pref_live_clouds_floor"

    /** Whether this kind of cloud is the one asked for. */
    fun wanted(context: Context): Boolean = CloudStore.kind(context) == SatelliteClouds.Kind.LIVE

    /** An hour's infrared picture: named by the minute it is of, counted from 1970. */
    private fun file(context: Context, atMs: Long): File =
        File(context.cacheDir, PREFIX + atMs / 60_000L + SUFFIX)

    /** And its visible one. */
    private fun seenFile(context: Context, atMs: Long): File =
        File(context.cacheDir, PREFIX + atMs / 60_000L + SEEN + SUFFIX)

    /** Every picture of this store's on the phone, of either kind, with the instant it is of. */
    private fun pictures(context: Context): List<Pair<File, Long>> =
        (context.cacheDir.listFiles() ?: emptyArray()).mapNotNull { on ->
            val name = on.name
            if (!name.startsWith(PREFIX) || !name.endsWith(SUFFIX)) return@mapNotNull null
            name.removePrefix(PREFIX).removeSuffix(SUFFIX).removeSuffix(SEEN).toLongOrNull()
                ?.let { on to it * 60_000L }
        }

    /** The instants the phone has frames of, oldest first. */
    fun onDisk(context: Context): List<Long> =
        pictures(context).filter { !it.first.name.endsWith(SEEN + SUFFIX) }.map { it.second }.sorted()

    /** Whether it is worth asking, with [gapMs] the least since anybody last did. */
    private fun worthAsking(context: Context, nowMs: Long, gapMs: Long): Boolean {
        if (!wanted(context)) return false
        val newest = onDisk(context).lastOrNull()
        if (newest != null && nowMs - newest in 0 until NEXT_MS) return false
        val at = PreferenceManager.getDefaultSharedPreferences(context).getLong(WHEN_KEY, 0L)
        return nowMs < at || nowMs - at >= gapMs
    }

    /** Whether the newest frame is old enough for the next to be asked after. */
    fun stale(context: Context, nowMs: Long = TimeKeeper.nowMs()): Boolean =
        worthAsking(context, nowMs, AGAIN_MS)

    /** The same for a clock that has only been standing there — see [PATIENCE_MS]. */
    fun due(context: Context, nowMs: Long = TimeKeeper.nowMs()): Boolean =
        worthAsking(context, nowMs, PATIENCE_MS)

    /**
     * Asks which hour is the newest, and fetches it and the hours before
     * it that the phone has not got, newest first.
     *
     * Blocking. Returns whether anything new was written. Each picture
     * is asked for by its hour and kept only if the service says that is
     * the hour it sent: the first hour it has not got ends the going
     * back, since it has nothing older either, and is remembered — see
     * [FLOOR_KEY].
     */
    fun refresh(context: Context, nowMs: Long = TimeKeeper.nowMs()): Boolean {
        if (!wanted(context)) return false
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit().putLong(WHEN_KEY, nowMs).apply()
        val newest = fetch.get(LiveClouds.ask())?.let { LiveClouds.frameTime(it.warning, null) }
            ?: return false
        val floor = prefs.getLong(FLOOR_KEY, Long.MIN_VALUE)
        val most = if (unmetered(context)) Int.MAX_VALUE else AT_A_TIME
        var got = 0
        var hour = newest
        while (got < most && newest - hour < KEEP_MS && hour > floor) {
            if (!file(context, hour).exists()) {
                val answer = fetch.get(LiveClouds.url(hour)) ?: break
                if (LiveClouds.frameTime(answer.warning, hour) != hour) {
                    prefs.edit().putLong(FLOOR_KEY, hour).apply()
                    break
                }
                // Decoded before it is kept, as the daily pictures are:
                // a file that is not a picture is a globe with no cloud
                // for as long as it is the newest.
                if (DailyImageStore.blank(answer.bytes)) break
                // The visible picture of the same hour, and first: the
                // hour is on the phone when its infrared is, and the
                // globe asks once a second.
                fetch.get(LiveClouds.visible(hour))?.let { seen ->
                    if (LiveClouds.frameTime(seen.warning, hour) == hour && !DailyImageStore.blank(seen.bytes)) {
                        MadeFile.whole(seenFile(context, hour), seen.bytes)
                    }
                }
                if (!MadeFile.whole(file(context, hour), answer.bytes)) break
                got++
            }
            hour -= LiveClouds.HOUR_MS
        }
        for ((on, at) in pictures(context)) {
            if (newest - at >= KEEP_MS) letGo(context, on, at)
        }
        return got > 0
    }

    /** One of the pictures of the hour of [of], and what was made of it. */
    private fun letGo(context: Context, picture: File, of: Long) {
        picture.delete()
        madeFile(context, of).delete()
        windFile(context, of).delete()
    }

    @Volatile
    private var fetching = false

    /**
     * The same on a thread nothing is waiting for, one at a time;
     * [patient] for a clock asking by itself.
     */
    fun refreshInBackground(context: Context, patient: Boolean = false) {
        val now = TimeKeeper.nowMs()
        synchronized(this) {
            if (fetching) return
            fetching = true
        }
        val app = context.applicationContext
        Thread {
            try {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                if (if (patient) due(app, now) else stale(app, now)) refresh(app, now)
            } catch (e: Throwable) {
                android.util.Log.w("LiveCloudStore", "the hour's clouds could not be fetched", e)
            } finally {
                fetching = false
            }
        }.apply {
            isDaemon = true
            start()
        }
    }

    /** The hours on the phone about an instant: the two of them it is between, and the first and the last there are. */
    class Around(val from: Long, val to: Long, val first: Long, val last: Long)

    /**
     * Those about [atMs]: past the last of them all it is between the last
     * two, and before the first between the first two, and where there is but
     * one it is that one twice. Or null, with none within [FarSky.GONE_MS] of
     * it.
     */
    fun around(context: Context, atMs: Long): Around? {
        if (!wanted(context)) return null
        val hours = onDisk(context)
        if (hours.isEmpty() || hours.first() - atMs >= FarSky.GONE_MS || atMs - hours.last() >= FarSky.GONE_MS) return null
        val next = hours.indexOfFirst { it > atMs }.let { if (it < 0) hours.size - 1 else it.coerceIn(minOf(1, hours.size - 1), hours.size - 1) }
        return Around(hours[(next - 1).coerceAtLeast(0)], hours[next], hours.first(), hours.last())
    }

    /** An hour as it was made: its cloud, and what the infrared alone makes of it, at half the size, for the wind to be looked for in. */
    private class Hour(val field: SatelliteClouds.Field, val cold: ByteArray)

    /** What tells one making of the hour of [of] from another: its pictures, by when they were written. */
    private fun keyOf(context: Context, of: Long): String =
        "$of@${file(context, of).lastModified()}+${seenFile(context, of).lastModified()}"

    /**
     * The cloud of the hour of [of], if the phone has it.
     *
     * Made of the hour's two pictures and of where the sun stood at
     * that hour — see [LiveClouds.field] — with how much of each place is
     * the satellites' to say, for the days' photographs to fill the rest:
     * see [SatelliteClouds.over]. Every hour the phone has is kept made,
     * and the same one handed back for as long as it is made of the same
     * files: see [Shelf], and [MadeFile] for how it is the next time the app
     * is opened.
     */
    fun hour(context: Context, of: Long): SatelliteClouds.Field? = made(context, of)?.field

    /** Whether that hour is ready to be handed over, and not still to be read or made. */
    fun shelved(context: Context, of: Long): Boolean = shelf[keyOf(context, of)] != null

    // The hour taken at [of], off the shelf or the disc, or made.
    private fun made(context: Context, of: Long): Hour? {
        val key = keyOf(context, of)
        shelf[key]?.let { return it }
        madeBefore(context, of, key)?.let { return shelf.keep(key, it) }
        val (w, h, infrared) = pixelsOf(file(context, of)) ?: return null
        val visible = pixelsOf(seenFile(context, of))?.third
        val sun = Hemisphere.subsolar(of)
        val kept = LiveClouds.kept(infrared, w, h)
        val ground = NormalGround.of(context)?.under(of, w, h)
        val (cover, cold) = LiveClouds.both(infrared, visible, w, h, sun[0], sun[1], kept, ground)
        val hour = Hour(SatelliteClouds.Field(w, h, cover, kept), CloudWind.smaller(cold, w, h))
        synchronized(this) { built++ }
        keepMade(context, of, key, hour)
        return shelf.keep(key, hour)
    }

    /** What an hour's pictures were made into, beside them on the disc. */
    private fun madeFile(context: Context, atMs: Long): File =
        File(context.cacheDir, PREFIX + atMs / 60_000L + MADE)

    /** And the wind that brought its cloud from the hour before it. */
    private fun windFile(context: Context, atMs: Long): File =
        File(context.cacheDir, PREFIX + atMs / 60_000L + WIND)

    /** An hour as it was made the last time the app was open, or null. */
    private fun madeBefore(context: Context, of: Long, key: String): Hour? = MadeFile.read(madeFile(context, of), key) { on ->
        val w = on.readInt()
        val h = on.readInt()
        fun bytes(n: Int) = ByteArray(n).also { on.readFully(it) }
        val cover = bytes(w * h)
        Hour(SatelliteClouds.Field(w, h, cover, bytes(w * h)), bytes((w / 2) * (h / 2)))
    }

    private fun keepMade(context: Context, of: Long, key: String, hour: Hour) {
        val kept = hour.field.kept ?: return
        MadeFile.write(madeFile(context, of), key) { on ->
            on.writeInt(hour.field.width)
            on.writeInt(hour.field.height)
            on.write(hour.field.cover)
            on.write(kept)
            on.write(hour.cold)
        }
    }

    /** What was found when the wind between two hours was looked for: there may be none to be known. */
    private class Found(val wind: CloudWind?)

    /**
     * The wind that took the cloud of the hour of [from] to where it is in
     * that of [to] — see [CloudWind] — kept on the shelf and on the disc as
     * the hours are; or null, with none to be known.
     */
    fun wind(context: Context, from: Long, to: Long): CloudWind? {
        val key = keyOf(context, from) + ">" + keyOf(context, to)
        winds[key]?.let { return it.wind }
        MadeFile.read(windFile(context, to), key) { on -> Found(if (on.readBoolean()) CloudWind.read(on) else null) }
            ?.let { return winds.keep(key, it).wind }
        val one = made(context, from) ?: return null
        val next = made(context, to) ?: return null
        val w = one.field.width
        val h = one.field.height
        val sure = one.field.kept?.let { CloudWind.smaller(it, w, h) }
        val found = Found(if (next.field.width == w && next.field.height == h) CloudWind.between(one.cold, next.cold, w / 2, h / 2, sure) else null)
        MadeFile.write(windFile(context, to), key) { on ->
            on.writeBoolean(found.wind != null)
            found.wind?.write(on)
        }
        return winds.keep(key, found).wind
    }

    /** For the tests: what is kept in memory let go of, as when the app is closed. */
    internal fun closeForTest() {
        shelf.clear()
        winds.clear()
    }

    // Every hour the phone keeps, made: over half a megabyte each — its
    // cloud, how much of each pixel is the hour's, and the infrared's by
    // itself — and twelve hours of them, with room to spare. And the winds
    // between them, which are nothing beside that.
    private val shelf = Shelf<Hour>(10L shl 20) { it.field.cover.size.toLong() + (it.field.kept?.size ?: 0) + it.cold.size }
    private val winds = Shelf<Found>(1L shl 20) { 4L * (it.wind?.goes?.size ?: 0) }

    private var built = 0

    /** For the tests: how many hours have been made from their pictures. */
    @Synchronized
    internal fun builtForTest(): Int = built

    /** For the tests: how many are kept made. */
    internal fun shelvedForTest(): Int = shelf.size

    /** A picture's size and pixels, or nothing for a file that is not there or is not one. */
    private fun pixelsOf(on: File): Triple<Int, Int, IntArray>? {
        val picture = BitmapFactory.decodeFile(on.path) ?: return null
        val w = picture.width
        val h = picture.height
        val pixels = IntArray(w * h)
        picture.getPixels(pixels, 0, w, 0, 0, w, h)
        picture.recycle()
        return Triple(w, h, pixels)
    }

    /**
     * Which frames the phone has, for the settings row: how many, and
     * the hours of the first and the last by the clock they are kept by.
     */
    fun describe(context: Context): String {
        val frames = onDisk(context)
        if (frames.isEmpty()) return context.getString(R.string.clouds_on_phone_none)
        return context.getString(R.string.live_on_phone, frames.size, hourText(frames.first()), hourText(frames.last()))
    }

    private fun hourText(atMs: Long): String = LiveClouds.stamp(atMs).substring(11, 16)

    /** Throws the frames away, for another kind of cloud being chosen. */
    @Synchronized
    fun forget(context: Context) {
        closeForTest()
        CloudLayers.forget()
        for ((on, at) in pictures(context)) letGo(context, on, at)
        PreferenceManager.getDefaultSharedPreferences(context).edit().remove(WHEN_KEY).remove(FLOOR_KEY).apply()
    }

    private fun download(url: String): Answer? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = DailyImageStore.TIMEOUT_MS
                readTimeout = DailyImageStore.TIMEOUT_MS
                setRequestProperty("User-Agent", WeatherSources.AGENT)
            }
            if (connection.responseCode !in 200..299) return null
            val bytes = connection.inputStream.use { it.readBytes() }
            if (bytes.size > DailyImageStore.TOO_BIG) null else Answer(bytes, connection.getHeaderField("Warning"))
        } catch (e: Exception) {
            // A service that is down is an hour with yesterday's cloud
            // on the globe, which is what the globe wore before this.
            null
        } finally {
            connection?.disconnect()
        }
    }
}
