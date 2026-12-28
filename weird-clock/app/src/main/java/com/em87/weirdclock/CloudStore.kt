package com.em87.weirdclock

import android.content.Context
import android.graphics.Bitmap
import androidx.preference.PreferenceManager
import java.io.File

/**
 * Yesterday's photograph of the world, fetched once and kept on disk.
 *
 * The third thing in this app that opens a socket and the largest by far:
 * eighty kilobytes against the weather's few hundred bytes. So it is
 * fetched at most once a day, only with the weather switch on, and only
 * when the globe is the face being looked at — there is no reason to
 * download a picture of the earth for a clock that is drawing a dial.
 *
 * Kept as the JPEG NASA sent rather than as anything derived from it. The
 * turning of a photograph into a veil is [SatelliteClouds.field], which
 * is done here once for a day's picture, with the day before's to fill
 * the places the satellite did not pass over, and can be changed without
 * going back to the network. And between one day's and the next the globe
 * wears what is between them, by the wind there was — see [DaySky].
 *
 * The keeping itself is [DailyImageStore] now, which the night lights
 * share; what is left here is which switch it hangs off, which picture it
 * asks for, and a file the first version left behind.
 */
object CloudStore {

    /** How long one picture is worth keeping. */
    const val EVERY_MS = DailyImageStore.EVERY_MS

    /** How long a fetch gets before it is abandoned. */
    const val TIMEOUT_MS = DailyImageStore.TIMEOUT_MS

    /** The largest a picture of the earth may be before it is refused. */
    const val TOO_BIG = DailyImageStore.TOO_BIG

    /** And the one file the single-file version used, for tidying away. */
    private const val WAS = "clouds.jpg"

    /** The week kept close, fetched on any network — see [DailyImageStore.keepDays]. */
    const val KEEP_DAYS = DailyImageStore.KEEP_DAYS

    /** And the year behind it, on a wifi, which is how far back the globe goes. */
    const val YEAR_DAYS = DailyImageStore.YEAR_DAYS

    /** And how many of them one fetch will go and get. */
    const val AT_A_TIME = DailyImageStore.AT_A_TIME

    /**
     * One fetch of bytes, so the tests can watch without a network.
     *
     * The same thing as [DailyImageStore.Fetch], kept under this name
     * because the tests hold the socket by it.
     */
    fun interface Fetch {
        fun get(url: String): ByteArray?
    }

    /** What the photographs are called, before the day; and after it, what was made of one. */
    private const val PREFIX = "clouds-"
    private const val MADE = ".made"

    private val store = DailyImageStore(
        prefix = PREFIX,
        suffix = ".jpg",
        whenKey = "pref_clouds_at",
        sources = { day -> SatelliteClouds.urls(day) },
        dayOf = { atMs -> SatelliteClouds.dayFor(atMs) },
        yearDays = DailyImageStore.YEAR_DAYS,
        wornAt = { atMs -> SatelliteClouds.dayAt(atMs, TimeKeeper.nowMs()) }
    )

    /** The real one, replaced in tests; and the night's over the poles comes the same way — see [PolarNightStore]. */
    var fetch: Fetch
        get() = Fetch { url -> store.fetch.get(url) }
        set(value) {
            store.fetch = DailyImageStore.Fetch { url -> value.get(url) }
            PolarNightStore.fetchWith(store.fetch)
        }

    /** Whether the phone is on a wifi, where the year is filled in — see [DailyImageStore.unmetered]. */
    var unmetered: (Context) -> Boolean
        get() = store.unmetered
        set(value) {
            store.unmetered = value
            PolarNightStore.unmeteredBy(value)
        }

    /**
     * Which clouds the globe is to wear, or null for none at all: the
     * weather switch off, which is the one that lets anything here open
     * a socket, or the clouds' own.
     */
    fun kind(context: Context): SatelliteClouds.Kind? {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        if (!prefs.getBoolean(Prefs.WEATHER, false) || !prefs.getBoolean(Prefs.HEMISPHERE_CLOUDS, true)) return null
        return SatelliteClouds.Kind.of(prefs.getString(Prefs.HEMISPHERE_CLOUDS_KIND, null))
    }

    /**
     * Whether the veil's daily photograph is wanted: with the veil, and
     * with the hourly kind too — it is what the globe wears wound to a
     * day the hours do not reach. Not with the photograph itself on the
     * globe, which has its cloud in it and wants no veil over that.
     */
    fun wanted(context: Context): Boolean =
        kind(context).let { it != null && it != SatelliteClouds.Kind.PHOTO }

    /** The newest day's photograph there is to be had at that instant. */
    fun dayOf(atMs: Long): String = store.dayOf(atMs)

    /**
     * Which day's photograph a globe wound to [atMs] actually wears, and
     * how many days before the one it should that is — see
     * [DailyImageStore.worn]. For the word on the globe's face.
     */
    fun worn(context: Context, atMs: Long = TimeKeeper.nowMs()): DailyImageStore.Worn? {
        if (!wanted(context)) return null
        return store.worn(context, WeatherAhead.whose(atMs, TimeKeeper.nowMs()) ?: return null)
    }

    /**
     * Which days the phone has, for the settings row: the week is the
     * promise and this is what has been kept of it, which is the first
     * thing to look at when the clouds are seen not to change.
     */
    fun describe(context: Context): String {
        val days = store.onDisk(context)
        if (days.isEmpty()) return context.getString(R.string.clouds_on_phone_none)
        return context.getString(R.string.clouds_on_phone, days.first(), days.last(), days.size)
    }

    /**
     * The clouds of the day of [atMs], which is not always now: one day's,
     * for a globe that stands at now, and see [sky] for one that is turned.
     *
     * The nearest day at or before the one asked for, within the week,
     * because that is what the sky over a place actually was — see
     * [DailyImageStore.dayCached] — with the gaps between the
     * satellite's passes filled from the day before it, when the phone
     * has that day too: see [SatelliteClouds.fill]; and over a pole the
     * sun does not reach, the night's: see [PolarNight.over]. And ahead of
     * now, the present's — see [WeatherAhead].
     *
     * Every day the phone has is kept made, and the same field handed
     * back for as long as it is made of the same files: the globe
     * keeps its projected disc against the *identity* of what it was
     * projected from — see [Shelf].
     */
    fun cached(context: Context, atMs: Long = TimeKeeper.nowMs()): SatelliteClouds.Field? {
        if (!wanted(context)) return null
        val day = store.dayCached(context, WeatherAhead.whose(atMs, TimeKeeper.nowMs()) ?: return null) ?: return null
        return made(context, day)
    }

    /**
     * The days' clouds over a globe at [atMs] and about it: from the one
     * photograph to the next, each place by when it was taken — see [DaySky]
     * — and none later than the last there is to be had. Where they are all
     * the one, as at now, that one.
     *
     * A day the phone has not got wears the nearest before it, as ever, and
     * with one of those there is no wind to be known.
     *
     * The same sky for the same days, as with [cached].
     */
    fun sky(context: Context, atMs: Long = TimeKeeper.nowMs()): Sky? {
        val (first, asked) = daysFor(context, atMs) ?: return null
        val worn = asked.map { store.dayHere(context, it) }
        val days = worn.map { day -> day?.let { made(context, it) } }
        if (days.all { it === days[0] }) return days[0]
        val winds = (1 until days.size).map { n ->
            if (worn[n - 1] == asked[n - 1] && worn[n] == asked[n]) wind(context, asked[n - 1], days[n - 1], asked[n], days[n]) else null
        }
        return synchronized(skies) {
            skies.firstOrNull { it.first == first && same(it.days, days) && same(it.winds, winds) }
                ?: DaySky(first, days, winds).also {
                    skies.add(0, it)
                    while (skies.size > KEEP_DAYS) skies.removeAt(skies.size - 1)
                }
        }
    }

    /** The days in the sky at [atMs], the first of them counted from 1970 and all of them by name; or null with no sky to be worn there. */
    private fun daysFor(context: Context, atMs: Long): Pair<Long, List<String>>? {
        if (!wanted(context)) return null
        val now = TimeKeeper.nowMs()
        val days = SatelliteClouds.daysFor(WeatherAhead.whose(atMs, now) ?: return null, now)
        return days.first to days.map { CivilDays.nameOf(it.toInt()) }
    }

    /** The days on the phone that go into the sky at [atMs] and are not ready to be handed over, but still to be read or made — by [make]. */
    fun unshelved(context: Context, atMs: Long): List<String> =
        daysFor(context, atMs)?.second.orEmpty().mapNotNull { store.dayHere(context, it) }.distinct()
            .filter { shelf[keyOf(context, it)] == null }

    fun make(context: Context, day: String) {
        made(context, day)
    }

    private fun same(some: List<Any?>, others: List<Any?>): Boolean =
        some.size == others.size && some.indices.all { some[it] === others[it] }

    private val skies = ArrayList<DaySky>()

    /** The wind from [one] day to the [next], found on them a quarter of the size: it is as good as on half, and four times as soon. */
    private fun wind(context: Context, was: String, one: SatelliteClouds.Field?, day: String, next: SatelliteClouds.Field?): CloudWind? {
        if (one == null || next == null || one.width != next.width || one.height != next.height) return null
        val key = keyOf(context, was) + ">" + keyOf(context, day)
        winds[key]?.let { return it }
        fun small(of: SatelliteClouds.Field) = CloudWind.smaller(CloudWind.smaller(of.cover, of.width, of.height), of.width / 2, of.height / 2)
        return CloudWind.between(small(one), small(next), one.width / 4, one.height / 4)?.let { winds.keep(key, it) }
    }

    private val winds = Shelf<CloudWind>(1L shl 20) { 4L * it.goes.size }

    /**
     * Makes the week nearest [nowMs] — see [CloudLayers.preload]. Not every
     * day the phone has: a year of them is more than the shelf keeps, and
     * made in order of nearness the last made would be the year-old ones,
     * pushing the week off it. A day further off is made when the globe is
     * wound to it, on the thread that looks it up.
     */
    fun preload(context: Context, nowMs: Long = TimeKeeper.nowMs()) {
        if (!wanted(context)) return
        val days = store.onDisk(context)
            .sortedBy { day -> DailyImageStore.msOf(day)?.let { Math.abs(it - nowMs) } ?: Long.MAX_VALUE }
            .take(DailyImageStore.KEEP_DAYS)
        for (day in days) made(context, day)
        // And the wind from each to the next: noon at Greenwich is of its own
        // day and of the ones on either side, and there is none before the last.
        for (day in days.dropLast(1)) DailyImageStore.msOf(day)?.let { sky(context, it + DailyImageStore.DAY_MS / 2) }
    }

    /** What the cloud of [day] is made of: a file that is not there has no date on it, which is a date like any other, and the day it arrives the key is another. */
    private fun keyOf(context: Context, day: String): String =
        day + "@" + store.stamp(context, day) + "+" + (DailyImageStore.before(day)?.let { store.stamp(context, it) } ?: 0L) +
            PolarNightStore.stamp(context, day)

    // The field of [day], with the day before's filling its gaps and the
    // night's over the poles: off the shelf, or made and put there.
    private fun made(context: Context, day: String): SatelliteClouds.Field? {
        val before = DailyImageStore.before(day)
        val key = keyOf(context, day)
        shelf[key]?.let { return it }
        MadeFile.read(madeFile(context, day), key) { on ->
            val w = on.readInt()
            val h = on.readInt()
            SatelliteClouds.Field(w, h, ByteArray(w * h).also { on.readFully(it) })
        }?.let { return shelf.keep(key, it) }
        val (w, h, pixels) = daily(context, day) ?: return null
        before?.let { daily(context, it) }?.let { SatelliteClouds.fill(pixels, it.third) }
        val kept = SatelliteClouds.rowsKept(pixels, w, h)
        val cover = SatelliteClouds.field(pixels, w, h, kept)
        for (pole in PolarNight.Pole.entries) {
            val (nw, nh, night) = PolarNightStore.picture(context, day, pole) ?: continue
            PolarNight.over(cover, kept, w, PolarNight.field(night, nw, nh, pole), pole)
        }
        synchronized(this) { built++ }
        // The week's are worth the room, and a year's are not.
        if (day in week(TimeKeeper.nowMs())) MadeFile.write(madeFile(context, day), key) { on ->
            on.writeInt(w)
            on.writeInt(h)
            on.write(cover)
        }
        return shelf.keep(key, SatelliteClouds.Field(w, h, cover))
    }

    /** What the photograph of [day] was made into, beside it on the disc. */
    private fun madeFile(context: Context, day: String): File = File(context.cacheDir, "$PREFIX$day$MADE")

    private fun week(nowMs: Long): List<String> = store.daysBack(nowMs)

    /** Throws away what was made of the days that are none of [these]. */
    private fun letGo(context: Context, these: List<String>) {
        for (on in context.cacheDir.listFiles() ?: return) {
            val day = on.name.takeIf { it.startsWith(PREFIX) && it.endsWith(MADE) }?.removePrefix(PREFIX)?.removeSuffix(MADE) ?: continue
            if (day !in these) on.delete()
        }
    }

    private var built = 0

    /** For the tests: how many days have been made from their photographs. */
    @Synchronized
    internal fun builtForTest(): Int = built

    /** For the tests: what is kept in memory let go of, as when the app is closed. */
    internal fun closeForTest() {
        shelf.clear()
        winds.clear()
        synchronized(skies) { skies.clear() }
    }

    /** The photograph of [day], as bright as any other day's whichever satellite took it — see [SatelliteClouds.even]. */
    private fun daily(context: Context, day: String): Triple<Int, Int, IntArray>? =
        pixelsOf(store.decode(context, day))?.also { (w, h, pixels) -> SatelliteClouds.even(pixels, w, h) }

    // The week the phone keeps, made: a quarter of a megabyte a day.
    private val shelf = Shelf<SatelliteClouds.Field>(4L shl 20) { it.cover.size.toLong() }

    /** For the tests: how many days are kept made. */
    internal fun shelvedForTest(): Int = shelf.size

    /** A picture's pixels and its size, the picture itself let go of. */
    private fun pixelsOf(picture: Bitmap?): Triple<Int, Int, IntArray>? {
        picture ?: return null
        val w = picture.width
        val h = picture.height
        val pixels = IntArray(w * h)
        picture.getPixels(pixels, 0, w, 0, 0, w, h)
        picture.recycle()
        return Triple(w, h, pixels)
    }

    /** Whether what is on disk is old enough to be worth adding to. */
    fun stale(context: Context, nowMs: Long = TimeKeeper.nowMs()): Boolean {
        if (!wanted(context)) return false
        return store.stale(context, nowMs) || PolarNightStore.stale(context, nowMs)
    }

    /**
     * Fetch what is missing, newest first, and throw away what is too old.
     *
     * Blocking. Returns whether anything new was written.
     */
    fun refresh(context: Context, nowMs: Long = TimeKeeper.nowMs()): Boolean {
        if (!wanted(context)) return false
        // The single file the first version kept, which is now nobody's
        // day and would sit in the cache for ever.
        File(context.cacheDir, WAS).delete()
        // The photograph first: the poles are only filled in under one.
        val got = store.refresh(context, nowMs)
        letGo(context, week(nowMs))
        return PolarNightStore.refresh(context, nowMs) || got
    }

    /** Whether the day's picture is wanted and is not here, or the night's that goes with it — see [DailyImageStore.lacksToday]. */
    fun lacksToday(context: Context, nowMs: Long): Boolean =
        wanted(context) && (store.lacksToday(context, nowMs) || PolarNightStore.lacksToday(context, nowMs))

    /** Fetches those and no others; blocking. Returns whether anything new was written. */
    fun refreshToday(context: Context, nowMs: Long): Boolean {
        if (!wanted(context)) return false
        val got = store.refreshToday(context, nowMs)
        return PolarNightStore.refreshToday(context, nowMs) || got
    }

    /**
     * And the same on a thread nothing is waiting for; [patient] for a
     * clock asking by itself — see [DailyImageStore.due].
     */
    fun refreshInBackground(context: Context, patient: Boolean = false) {
        if (!wanted(context)) return
        File(context.cacheDir, WAS).delete()
        val now = TimeKeeper.nowMs()
        store.refreshInBackground(context, now, patient)
        PolarNightStore.refreshInBackground(context, now, patient)
    }

    /** Throws the picture away, for the switch being turned off. */
    @Synchronized
    fun forget(context: Context) {
        File(context.cacheDir, WAS).delete()
        store.forget(context)
        PolarNightStore.forget(context)
        letGo(context, emptyList())
        closeForTest()
        CloudLayers.forget()
    }
}
