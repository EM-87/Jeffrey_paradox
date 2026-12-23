package com.em87.weirdclock

import android.content.Context
import android.graphics.Bitmap

/**
 * The pictures of [PolarNight], kept: the cloud over either pole on the
 * days the daily photograph stops short of it, sixty kilobytes a day of
 * each.
 *
 * Both kinds of daily cloud go on with them where the photograph ends —
 * the veil, see [CloudStore], and the photograph itself laid over the map,
 * see [PhotoStore] — and each of those asks for them when it is the one
 * worn. Kept as the photographs are, see [DailyImageStore].
 */
object PolarNightStore {

    private val stores = PolarNight.Pole.entries.associateWith { pole ->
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

    /** Where they come from, and whether the phone is on a wifi, for the store that asks to say. */
    fun fetchWith(fetch: DailyImageStore.Fetch) {
        for (store in stores.values) store.fetch = fetch
    }

    fun unmeteredBy(unmetered: (Context) -> Boolean) {
        for (store in stores.values) store.unmetered = unmetered
    }

    /** Which files the cloud of [day] is made of, for what is kept made of them to be known by. */
    fun stamp(context: Context, day: String): String {
        val before = DailyImageStore.before(day)
        return stores.values.joinToString("") { "+" + it.stamp(context, day) + "," + (before?.let { b -> it.stamp(context, b) } ?: 0L) }
    }

    /**
     * The night's picture of [day] over [pole], with its size: with what a
     * pass of the satellite that was lost has left empty filled from the
     * night before's — see [PolarNight.fill] — or the night before's while
     * the day's is not here; or null, with neither.
     */
    fun picture(context: Context, day: String, pole: PolarNight.Pole): Triple<Int, Int, IntArray>? {
        val store = stores.getValue(pole)
        val before = DailyImageStore.before(day)?.let { pixelsOf(store.decode(context, it)) }
        val sent = pixelsOf(store.decode(context, day)) ?: return before
        if (before != null) PolarNight.fill(sent.third, before.third, sent.first, sent.second, pole)
        return sent
    }

    private fun pixelsOf(picture: Bitmap?): Triple<Int, Int, IntArray>? {
        picture ?: return null
        val w = picture.width
        val h = picture.height
        val pixels = IntArray(w * h)
        picture.getPixels(pixels, 0, w, 0, 0, w, h)
        picture.recycle()
        return Triple(w, h, pixels)
    }

    fun stale(context: Context, nowMs: Long): Boolean = stores.values.any { it.stale(context, nowMs) }

    /** Fetch what is missing; blocking. Returns whether anything new was written. */
    fun refresh(context: Context, nowMs: Long): Boolean {
        var got = false
        for (store in stores.values) got = store.refresh(context, nowMs) || got
        return got
    }

    /** Whether the day's is not here, of a pole that is in the dark. */
    fun lacksToday(context: Context, nowMs: Long): Boolean = stores.values.any { it.lacksToday(context, nowMs) }

    /** Fetches the day's and no others; blocking. */
    fun refreshToday(context: Context, nowMs: Long): Boolean {
        var got = false
        for (store in stores.values) got = store.refreshToday(context, nowMs) || got
        return got
    }

    fun refreshInBackground(context: Context, nowMs: Long, patient: Boolean) {
        for (store in stores.values) store.refreshInBackground(context, nowMs, patient)
    }

    fun forget(context: Context) {
        for (store in stores.values) store.forget(context)
    }
}
