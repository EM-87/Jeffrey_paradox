package com.em87.weirdclock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.preference.PreferenceManager
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * A week of daily pictures of the whole earth, fetched one day at a time
 * and kept on disk by the day they are of.
 *
 * This is what [CloudStore] was, taken out of it so the night lights can
 * have the same thing without a second copy of it: one file per day, a
 * few fetched at a time, an atomic write, a decode before anything is
 * kept, one held decoded copy, and a prune of anything older than the
 * week. The two differ in what they ask for and where, which is the
 * [sources] handed in, and in one rule the lights have that the clouds do
 * not — a day that is still filling in and is worth asking for again.
 *
 * A day may have more than one place to ask, tried in order: the first
 * answer that is a picture and not a blank one is the day's picture. The
 * lights come from two satellites and the newer one is not always there,
 * and a blank answer from a service is not an error — it is a day the
 * service has nothing for, served as a transparent picture.
 */
class DailyImageStore(
    /** What the files are called, before the day. */
    private val prefix: String,
    /** And after it. */
    private val suffix: String,
    /** The preference that remembers when the last fetch ran. */
    private val whenKey: String,
    /** Where to ask for a day, in order of preference. */
    private val sources: (day: String) -> List<String>,
    /** Which day is the newest there is to be had at an instant. */
    private val dayOf: (atMs: Long) -> String,
    /**
     * Whether a day already on disk may still be filling in, and so is
     * worth fetching again once it is [everyMs] old. True of the day the
     * satellite is still flying over; never true of the clouds, which are
     * asked for a day late on purpose.
     */
    private val stillFilling: (day: String, nowMs: Long) -> Boolean = { _, _ -> false },
    /** How long one fetch is good for before the next is allowed. */
    val everyMs: Long = EVERY_MS,
    /** How many days are kept close: the week a globe is mostly wound through. */
    val keepDays: Int = KEEP_DAYS,
    /** And how many of them one fetch will go and get. */
    val atATime: Int = AT_A_TIME,
    /**
     * How many days are kept in all, which is how far back the globe goes:
     * the week, and behind it, filled in [BACKFILL] at a time and only on
     * a network that does not count what it carries, as far back as this.
     */
    val yearDays: Int = keepDays,
    /**
     * Whether what the pictures show stays where it is — cities, against
     * weather — so that an instant with no picture in the week before it
     * wears the nearest there is, however far off, rather than none.
     */
    private val stands: Boolean = false,
    /**
     * Whether there is a picture of a day to be wanted at all: one of the
     * polar night is not, in summer — see [PolarNight.dark]. A day that is
     * not is never asked for and never missed.
     */
    private val wanted: (day: String) -> Boolean = { true },
    /** And which a globe showing an instant is to wear, where that is not the same day. */
    private val wornAt: (atMs: Long) -> String = dayOf
) {

    /**
     * One fetch of bytes, so the tests can watch without a network.
     *
     * Bytes rather than text, unlike [WeatherStore.Fetch]: what comes back
     * is a photograph.
     */
    fun interface Fetch {
        fun get(url: String): ByteArray?
    }

    /** The real one, replaced in tests. */
    var fetch: Fetch = Fetch { url -> download(url) }

    /**
     * Whether the phone is on a network that does not count what it
     * carries — a wifi, not a data plan — which is the only kind the year
     * behind the week is fetched on. Replaced in tests.
     */
    var unmetered: (Context) -> Boolean = { onUnmeteredNetwork(it) }

    fun file(context: Context, day: String): File =
        File(context.cacheDir, "$prefix$day$suffix")

    /** The newest day's picture there is to be had at that instant. */
    fun dayOf(atMs: Long): String = dayOf.invoke(atMs)

    /** That day, and the six before it, freshest first. */
    fun daysBack(fromMs: Long): List<String> =
        (0 until keepDays).map { dayOf(fromMs - it * DAY_MS) }

    /** The days behind the week, back to the year, freshest first. */
    private fun yearBehind(fromMs: Long): List<String> =
        (keepDays until yearDays).map { dayOf(fromMs - it * DAY_MS) }

    /** Whether there is a year behind the week to fill, and a network it may be filled on. */
    private fun filling(context: Context): Boolean = yearDays > keepDays && unmetered(context)

    /**
     * The one decoded copy of the picture on disk, or nothing.
     *
     * Held rather than decoded each time, and that is not an optimisation
     * — it is the difference between the clouds working and not. The
     * globe keeps its projected disc against the *identity* of the
     * picture it was projected from, because projecting a quarter of a
     * million points is not something to do twice for the same photograph.
     * Handing back a brand-new bitmap on every call made the globe throw
     * away its discs every time anything reapplied the settings.
     *
     * One held copy and not a week of them: a day is megabytes decoded,
     * and winding the world back through a week would otherwise be seven
     * of them in memory for the sake of a gesture that is over in a
     * second.
     */
    private var held: Bitmap? = null
    private var heldDay: String? = null
    private var heldAt = 0L

    /**
     * Which day's picture a globe showing [atMs] would wear: the nearest
     * day at or before the one asked for, within the week, because that is
     * what the sky over a place actually was. And with none in that week,
     * none — or the nearest there is, for pictures of what [stands].
     *
     * It was the oldest on the disc, for a world wound back past the week
     * the phone kept. Then the phone kept a year, filled in backwards a
     * day a second, and the satellite the clouds came from fell silent for
     * three weeks: with nothing in the week, the oldest was the one that
     * had just arrived, and the clouds of December, November and October
     * went over the pole one after another, at the speed of the download —
     * "me ha dado la sensación de que estaba descargando historial de
     * nubes". A picture of another month is not this day's weather,
     * whichever end of the disc it comes from.
     */
    fun dayCached(context: Context, atMs: Long): String? = dayHere(context, wornAt(atMs))

    /** The day there is a picture of for [day]: itself, or the nearest before it within the week, or none — or the nearest there is, for what [stands]. */
    fun dayHere(context: Context, day: String): String? {
        val asked = msOf(day) ?: return null
        for (back in 0 until keepDays) {
            val name = CivilDays.nameOf(CivilDays.dayOf(asked - back * DAY_MS, 0))
            if (file(context, name).exists()) return name
        }
        return if (stands) onDisk(context).minByOrNull { on -> msOf(on)?.let { kotlin.math.abs(it - asked) } ?: Long.MAX_VALUE } else null
    }

    /** A day worn in place of the one asked for, and how far off it is. */
    class Worn(val day: String, val offDays: Int)

    /**
     * The day a globe showing [atMs] would wear and how many days off the
     * day asked for it is, either way — nought when it is the day itself,
     * more for a gap in the week. Null with nothing to wear — see
     * [dayCached].
     */
    fun worn(context: Context, atMs: Long): Worn? {
        val day = dayCached(context, atMs) ?: return null
        val asked = msOf(wornAt(atMs)) ?: return Worn(day, 0)
        val got = msOf(day) ?: return Worn(day, 0)
        return Worn(day, kotlin.math.abs((asked - got) / DAY_MS).toInt())
    }

    /** The picture for a globe showing [atMs], which is not always now. */
    fun cached(context: Context, atMs: Long): Bitmap? {
        val wanted = dayCached(context, atMs) ?: return null
        val stamp = stamp(context, wanted)
        held?.let { if (heldDay == wanted && heldAt == stamp && !it.isRecycled) return it }
        return decode(context, wanted)?.also {
            held = it
            heldDay = wanted
            heldAt = stamp
        }
    }

    /**
     * A day's picture by name, decoded and not held: for a caller that
     * keeps what it makes of the picture and not the picture — see
     * [CloudStore]. Null for a day that is not there or will not decode.
     */
    fun decode(context: Context, day: String): Bitmap? = try {
        BitmapFactory.decodeFile(file(context, day).path, BitmapFactory.Options().apply { inScaled = false })
    } catch (e: Exception) {
        // A half-written file from a fetch that was killed partway.
        null
    }

    /**
     * Lets go of the held decoded copy.
     *
     * For a caller that has copied what it needs out of the picture and
     * keeps that instead — the lights keep a byte of grey per pixel and
     * have no use for the four bytes of colour it came from. The next
     * [cached] decodes again, which is the caller's business to avoid by
     * asking [dayCached] and [stamp] first.
     */
    fun release() {
        held = null
        heldDay = null
        heldAt = 0L
    }

    /** When the file for [day] was last written, or 0 for none. */
    fun stamp(context: Context, day: String): Long = file(context, day).lastModified()

    /** Which days are on disk, oldest first. */
    fun onDisk(context: Context): List<String> =
        (context.cacheDir.listFiles() ?: emptyArray())
            .mapNotNull {
                val name = it.name
                if (name.startsWith(prefix) && name.endsWith(suffix)) {
                    name.removePrefix(prefix).removeSuffix(suffix)
                } else {
                    null
                }
            }
            .sorted()

    /** Whether a day there is a picture to be had of has none here. */
    private fun missing(context: Context, day: String): Boolean = wanted(day) && !file(context, day).exists()

    /** Whether a day on disk is old enough, and still filling, to ask for again. */
    private fun worthAskingAgain(context: Context, day: String, nowMs: Long): Boolean =
        stillFilling(day, nowMs) &&
            nowMs - file(context, day).lastModified() >= everyMs

    /** Whether what is on disk is old enough to be worth adding to. */
    fun stale(context: Context, nowMs: Long): Boolean {
        val today = dayOf(nowMs)
        // Today's is missing: go now, whatever the throttle says. This is
        // the first run and the morning after every night.
        if (missing(context, today)) return true
        if (worthAskingAgain(context, today, nowMs)) return true
        if (daysBack(nowMs).any { missing(context, it) } ||
            (filling(context) && yearBehind(nowMs).any { missing(context, it) })
        ) {
            val at = PreferenceManager.getDefaultSharedPreferences(context).getLong(whenKey, 0L)
            return at <= 0L || nowMs - at >= everyMs || nowMs < at
        }
        return false
    }

    /**
     * Whether a clock that has only been standing there should go back
     * for more: there is something to go for, and it is [PATIENCE_MS]
     * since anybody last went.
     *
     * [stale] says go at once when today's picture is missing, which is
     * right for somebody who has just picked the phone up and wrong for
     * a clock asking once a minute: the clean night's today is missing
     * on every day of the year, and a service that is down is missing
     * everything. An hour, so a day that turns is on the globe within
     * the hour and a service with nothing to give is asked two dozen
     * times a day and not fourteen hundred.
     */
    fun due(context: Context, nowMs: Long): Boolean {
        if (!stale(context, nowMs)) return false
        val at = PreferenceManager.getDefaultSharedPreferences(context).getLong(whenKey, 0L)
        return nowMs < at || nowMs - at >= PATIENCE_MS
    }

    /**
     * Fetch what is missing, newest first, and throw away what is too old.
     *
     * Blocking. Returns whether anything new was written. A day that no
     * source has a picture for is left missing and asked for again next
     * time, which is how the lights' two-day lag is lived with; it does
     * not use up one of the [atATime], or a service running behind would
     * keep the week from ever filling in behind it.
     */
    fun refresh(context: Context, nowMs: Long): Boolean {
        val mine = era
        var got = fill(context, daysBack(nowMs), atATime, keepDays, nowMs) { era == mine }
        // "Debería predescargar los mapas del año pasado": the year behind
        // the week, a few dozen days a run, and only on a wifi — a year is
        // tens of megabytes, and a data plan is somebody's money.
        // Asked again before each: a phone carried out of the house in the
        // middle of it is on that data plan from then on.
        if (filling(context)) {
            got += fill(context, yearBehind(nowMs), BACKFILL, 2 * BACKFILL, nowMs) { era == mine && unmetered(context) }
        }
        if (era != mine) return got > 0
        PreferenceManager.getDefaultSharedPreferences(context)
            .edit().putLong(whenKey, nowMs).apply()
        prune(context, nowMs)
        return got > 0
    }

    /** Whether the picture a globe standing at [nowMs] is to wear is one there is to be had and this phone has not got. */
    fun lacksToday(context: Context, nowMs: Long): Boolean = missing(context, dayOf(nowMs))

    /**
     * Fetches that one and no other, and throws away what is too old: for a
     * globe on a home screen, which is never wound back and has no use for
     * the week. Blocking; nothing while the week is being fetched already.
     * Returns whether it was got.
     */
    fun refreshToday(context: Context, nowMs: Long): Boolean {
        synchronized(this) {
            if (fetching) return false
            fetching = true
        }
        try {
            val mine = era
            val got = fill(context, listOf(dayOf(nowMs)), 1, 1, nowMs) { era == mine }
            if (era == mine) prune(context, nowMs)
            return got > 0
        } finally {
            fetching = false
        }
    }

    /**
     * How many times the pictures have been thrown away. A fetch that was
     * on its way when they were stops at the next day: it went on writing
     * them for a minute, for a store nobody would ask or tidy again.
     */
    @Volatile
    private var era = 0

    /**
     * Fetches the [days] that are missing, freshest first, until [most] are
     * got or [tries] asked for, or it is not to [goOn]; how many were got.
     */
    private fun fill(context: Context, days: List<String>, most: Int, tries: Int, nowMs: Long, goOn: () -> Boolean): Int {
        var got = 0
        var asked = 0
        var silent = 0
        for (day in days) {
            if (got >= most || asked >= tries || !goOn()) break
            if (!missing(context, day) && !worthAskingAgain(context, day, nowMs)) continue
            asked++
            for (url in sources(day)) {
                val bytes = fetch.get(url)
                if (bytes == null) {
                    // No answer at all, from a service with several
                    // satellites and a year of days to be asked for: it is
                    // not that day, it is the service, or the network.
                    if (++silent >= GIVE_UP) return got
                    continue
                }
                silent = 0
                // Decoded before it is kept. A file that turns out not to
                // be a picture is a globe that draws nothing every frame
                // for six hours, and finding that out now costs one
                // decode. And a picture of nothing is not kept either: a
                // service with no data for a day serves a transparent
                // one, and the day before it is the honest thing to show.
                if (blank(bytes)) continue
                if (write(context, day, bytes)) {
                    got++
                    break
                }
            }
        }
        return got
    }

    /**
     * Written beside itself and then moved into place.
     *
     * A rename is atomic and a write is not, and the difference is the
     * whole of one bug: two fetches overlapping wrote the same file at
     * once, and half a JPEG decodes to nothing at all.
     */
    private fun write(context: Context, day: String, bytes: ByteArray): Boolean = try {
        val part = File(context.cacheDir, "$prefix$day$suffix.part")
        part.writeBytes(bytes)
        part.renameTo(file(context, day)) || run { part.delete(); false }
    } catch (e: Exception) {
        false
    }

    /** Anything older than the week goes — or than the year, for a store that keeps one. */
    private fun prune(context: Context, nowMs: Long) {
        val keep = (daysBack(nowMs) + yearBehind(nowMs)).toSet()
        for (day in onDisk(context)) {
            if (day !in keep) file(context, day).delete()
        }
    }

    /** Whether a fetch is running, of which there is only ever one. */
    @Volatile
    private var fetching = false

    /**
     * And the same on a thread nothing is waiting for.
     *
     * One at a time. The clouds used to start a thread every time the
     * settings were applied — coming back to the app, swiping a card,
     * night falling — so three or four of them could be writing the same
     * file at once. The thread touches files and a preference and nothing
     * else: nothing it does reaches a view, so there is nothing for it to
     * reach after the view has gone.
     *
     * [patient] is for the clock that asks by itself, once a minute,
     * while it stands — see [due].
     */
    fun refreshInBackground(context: Context, nowMs: Long, patient: Boolean = false) {
        synchronized(this) {
            if (fetching) return
            fetching = true
        }
        val app = context.applicationContext
        Thread {
            try {
                // Behind everything else the phone has to do: a year of
                // pictures is a minute's work, and the clock is on the
                // screen meanwhile.
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                // Whether there is anything to go for is asked here too: it
                // is a look at the disc for every day of a year, and was
                // four of them on the thread that draws as the app opened.
                if (if (patient) due(app, nowMs) else stale(app, nowMs)) refresh(app, nowMs)
            } catch (e: Throwable) {
                // Whatever it is, memory too: a picture the globe goes
                // without, and never the clock.
                android.util.Log.w("DailyImageStore", "the pictures could not be fetched", e)
            } finally {
                fetching = false
            }
        }.apply {
            isDaemon = true
            start()
        }
    }

    /** Throws the pictures away, for the switch being turned off. */
    fun forget(context: Context) {
        era++
        held = null
        heldDay = null
        heldAt = 0L
        for (day in onDisk(context)) file(context, day).delete()
        PreferenceManager.getDefaultSharedPreferences(context).edit().remove(whenKey).apply()
    }

    companion object {

        /** How long one picture is worth keeping. */
        const val EVERY_MS = 6L * 60L * 60L * 1000L

        /** How long a standing clock waits before going back to a service that had nothing. */
        const val PATIENCE_MS = 60L * 60L * 1000L

        const val KEEP_DAYS = 7
        const val AT_A_TIME = 3

        /** A year and a day: the same date last year, and every day since. */
        const val YEAR_DAYS = 366

        /** How many days behind the week one run goes and gets, on a wifi. */
        const val BACKFILL = 60

        /** How many requests in a row may go unanswered before a run is given up. */
        const val GIVE_UP = 8

        /** Whether the network the phone is using now does not count what it carries. */
        fun onUnmeteredNetwork(context: Context): Boolean = try {
            val manager = context.getSystemService(android.net.ConnectivityManager::class.java)
            val can = manager?.activeNetwork?.let { manager.getNetworkCapabilities(it) }
            can?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
        } catch (e: SecurityException) {
            // Android 11 has thrown this at apps that are allowed to ask.
            false
        }

        const val DAY_MS = 24L * 60L * 60L * 1000L

        /** The day before one named the way the files are, or null for a name that is not one. */
        fun before(day: String): String? {
            val start = msOf(day) ?: return null
            return CivilDays.nameOf(CivilDays.dayOf(start - DAY_MS, 0))
        }

        /** Midnight UTC at the start of a day named the way the files are, or null for a name that is not one. */
        fun msOf(day: String): Long? {
            val parts = day.split("-")
            if (parts.size != 3) return null
            return CivilDays.epochDay(
                parts[0].toIntOrNull() ?: return null,
                parts[1].toIntOrNull() ?: return null,
                parts[2].toIntOrNull() ?: return null
            ) * DAY_MS
        }

        /** How long a fetch gets before it is abandoned. */
        const val TIMEOUT_MS = 20_000

        /**
         * The largest a picture of the earth may be before it is refused.
         *
         * A guard rather than a limit. These URLs are fixed and NASA's
         * answers are under a megabyte, so anything an order of magnitude
         * past that is a redirect to something else, an error page with a
         * picture on it, or a service having a bad day — and none of them
         * belong in a clock's cache.
         */
        const val TOO_BIG = 3 * 1024 * 1024

        /**
         * Whether these bytes are not a picture, or a picture of nothing.
         *
         * Looked at small: one pixel in eight each way is enough to tell a
         * transparent or black world from one with anything on it, and a
         * full decode of a megapixel for a yes-or-no is not worth the
         * memory on a thread that is holding the bytes already.
         */
        fun blank(bytes: ByteArray): Boolean {
            val small = try {
                BitmapFactory.decodeByteArray(
                    bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = 8 }
                )
            } catch (e: Exception) {
                null
            } ?: return true
            val w = small.width
            val h = small.height
            val pixels = IntArray(w * h)
            small.getPixels(pixels, 0, w, 0, 0, w, h)
            small.recycle()
            return pixels.none { it ushr 24 > 0 && (it and 0xFFFFFF) > 0x020202 }
        }

        private fun download(url: String): ByteArray? {
            var connection: HttpURLConnection? = null
            return try {
                connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    setRequestProperty("User-Agent", WeatherSources.AGENT)
                }
                if (connection.responseCode !in 200..299) return null
                val bytes = connection.inputStream.use { it.readBytes() }
                if (bytes.size > TOO_BIG) null else bytes
            } catch (e: Exception) {
                // A service that is down is one day with no picture on the
                // globe, which is exactly what the globe looked like before
                // this existed.
                null
            } finally {
                connection?.disconnect()
            }
        }
    }
}
