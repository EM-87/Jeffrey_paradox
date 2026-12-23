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
 * going back to the network.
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

    private val store = DailyImageStore(
        prefix = "clouds-",
        suffix = ".jpg",
        whenKey = "pref_clouds_at",
        sources = { day -> SatelliteClouds.urls(day) },
        dayOf = { atMs -> SatelliteClouds.dayFor(atMs) },
        yearDays = DailyImageStore.YEAR_DAYS
    )

    /**
     * And the cloud over either pole on the days the photograph stops short
     * of it — see [PolarNight] — kept the same way, sixty kilobytes a day of
     * each.
     */
    private val nights = PolarNight.Pole.entries.associateWith { pole ->
        DailyImageStore(
            prefix = "night-${pole.name.lowercase()}-",
            suffix = ".png",
            whenKey = "pref_night_${pole.name.lowercase()}_at",
            sources = { day -> listOf(PolarNight.url(day, pole)) },
            dayOf = { atMs -> SatelliteClouds.dayFor(atMs) },
            yearDays = DailyImageStore.YEAR_DAYS,
            wanted = { day -> PolarNight.dark(day, pole) }
        )
    }

    private val stores get() = nights.values + store

    /** The real one, replaced in tests. */
    var fetch: Fetch
        get() = Fetch { url -> store.fetch.get(url) }
        set(value) {
            for (each in stores) each.fetch = DailyImageStore.Fetch { url -> value.get(url) }
        }

    /** Whether the phone is on a wifi, where the year is filled in — see [DailyImageStore.unmetered]. */
    var unmetered: (Context) -> Boolean
        get() = store.unmetered
        set(value) {
            for (each in stores) each.unmetered = value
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

    /** Which day's photograph belongs on a globe wound to that instant. */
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
     * The clouds for a globe showing [atMs], which is not always now.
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
        for (day in days.take(DailyImageStore.KEEP_DAYS)) made(context, day)
    }

    // The field of [day], with the day before's filling its gaps and the
    // night's over the poles: off the shelf, or made and put there.
    private fun made(context: Context, day: String): SatelliteClouds.Field? {
        val before = DailyImageStore.before(day)
        // The night's of the day, or of the one before while it is not here.
        val over = nights.mapValues { (_, night) -> listOfNotNull(day, before).firstOrNull { night.stamp(context, it) != 0L } }
        // A file that is not there has no date on it, which is a date
        // like any other: the day it arrives, the key is another key.
        val key = day + "@" + store.stamp(context, day) + "+" + (before?.let { store.stamp(context, it) } ?: 0L) +
            over.entries.joinToString("") { (pole, of) -> "+" + (of?.let { nights.getValue(pole).stamp(context, it) } ?: 0L) }
        shelf[key]?.let { return it }
        val (w, h, pixels) = daily(context, day) ?: return null
        before?.let { daily(context, it) }?.let { SatelliteClouds.fill(pixels, it.third) }
        val kept = SatelliteClouds.rowsKept(pixels, w, h)
        val cover = SatelliteClouds.field(pixels, w, h, kept)
        for ((pole, of) in over) {
            val (nw, nh, night) = pixelsOf(of?.let { nights.getValue(pole).decode(context, it) }) ?: continue
            PolarNight.over(cover, kept, w, PolarNight.field(night, nw, nh, pole), pole)
        }
        return shelf.keep(key, SatelliteClouds.Field(w, h, cover))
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
        return stores.any { it.stale(context, nowMs) }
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
        var got = store.refresh(context, nowMs)
        for (night in nights.values) got = night.refresh(context, nowMs) || got
        return got
    }

    /**
     * And the same on a thread nothing is waiting for; [patient] for a
     * clock asking by itself — see [DailyImageStore.due].
     */
    fun refreshInBackground(context: Context, patient: Boolean = false) {
        if (!wanted(context)) return
        File(context.cacheDir, WAS).delete()
        val now = TimeKeeper.nowMs()
        for (each in stores) each.refreshInBackground(context, now, patient)
    }

    /** Throws the picture away, for the switch being turned off. */
    @Synchronized
    fun forget(context: Context) {
        File(context.cacheDir, WAS).delete()
        for (each in stores) each.forget(context)
        shelf.clear()
        CloudLayers.forget()
    }
}
