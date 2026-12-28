package com.em87.weirdclock

import android.content.Context

/**
 * A week of [SatellitePhoto]'s daily photographs, kept the way the
 * veil's are — see [DailyImageStore] and [CloudStore] — and handed to
 * the globe ready to be laid over its map: at an instant between two of
 * them the newer as far as its day has come, and the older on the rest —
 * see [PhotoDays].
 *
 * Only with the weather switch on, the clouds on, and this kind chosen:
 * it is a hundred and fifty kilobytes a day, twice the veil's, and the
 * veil's photograph is not fetched while this one is. The cloud over the
 * poles in their months of dark is, for the photograph to go on with — see
 * [PolarNightStore].
 */
object PhotoStore {

    private val store = DailyImageStore(
        prefix = "photo-",
        suffix = ".jpg",
        whenKey = "pref_photo_at",
        sources = { day -> SatellitePhoto.urls(day) },
        dayOf = { atMs -> SatelliteClouds.dayFor(atMs) },
        yearDays = DailyImageStore.YEAR_DAYS,
        wornAt = { atMs -> SatelliteClouds.dayAt(atMs, TimeKeeper.nowMs()) }
    )

    /** The real one, replaced in tests. */
    var fetch: DailyImageStore.Fetch
        get() = store.fetch
        set(value) {
            store.fetch = value
            PolarNightStore.fetchWith(value)
        }

    /** Whether the phone is on a wifi, where the year is filled in — see [DailyImageStore.unmetered]. */
    var unmetered: (Context) -> Boolean
        get() = store.unmetered
        set(value) {
            store.unmetered = value
            PolarNightStore.unmeteredBy(value)
        }

    /** Whether this kind of cloud is the one asked for. */
    fun wanted(context: Context): Boolean = CloudStore.kind(context) == SatelliteClouds.Kind.PHOTO

    /**
     * Which day's photograph a globe wound to [atMs] wears, and how many
     * days off the one it should that is — see [DailyImageStore.worn].
     */
    fun worn(context: Context, atMs: Long = TimeKeeper.nowMs()): DailyImageStore.Worn? {
        if (!wanted(context)) return null
        return store.worn(context, WeatherAhead.whose(atMs, TimeKeeper.nowMs()) ?: return null)
    }

    /** Which days the phone has, for the settings row. */
    fun describe(context: Context): String {
        val days = store.onDisk(context)
        if (days.isEmpty()) return context.getString(R.string.clouds_on_phone_none)
        return context.getString(R.string.clouds_on_phone, days.first(), days.last(), days.size)
    }

    /**
     * The photographs for a globe at [atMs] and about it: each place in the
     * one that was taken of it nearest to then — see [PhotoDays]. Where they
     * are all the one, as at now, that one. And the same for the same days,
     * for as long as any of these is kept.
     */
    fun at(context: Context, atMs: Long): SatellitePhoto.Ground? {
        if (!wanted(context)) return null
        val now = TimeKeeper.nowMs()
        val asked = SatelliteClouds.daysFor(WeatherAhead.whose(atMs, now) ?: return null, now)
        val days = asked.map { day -> store.dayHere(context, CivilDays.nameOf(day.toInt()))?.let { made(context, it) } }
        if (days.all { it === days[0] }) return days[0]
        return synchronized(together) {
            together.firstOrNull { it.first == asked.first && it.days.size == days.size && days.indices.all { n -> it.days[n] === days[n] } }
                ?: PhotoDays(asked.first, days).also {
                    together.add(0, it)
                    while (together.size > DailyImageStore.KEEP_DAYS) together.removeAt(together.size - 1)
                }
        }
    }

    private val together = ArrayList<PhotoDays>()

    /**
     * The photograph for a globe showing [atMs]: the nearest day at or
     * before the one asked for, as the veil's is. Every day kept made,
     * and the same one handed back for as long as it is the same day of
     * the same file — the globe keeps what it makes of a photograph
     * against which photograph it was: see [Shelf].
     */
    fun cached(context: Context, atMs: Long = TimeKeeper.nowMs()): SatellitePhoto.Picture? {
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

    private fun made(context: Context, day: String): SatellitePhoto.Picture? {
        val key = day + "@" + store.stamp(context, day) + PolarNightStore.stamp(context, day)
        shelf[key]?.let { return it }
        val sent = store.decode(context, day) ?: return null
        val w = sent.width
        val h = sent.height
        val pixels = IntArray(w * h)
        sent.getPixels(pixels, 0, w, 0, 0, w, h)
        sent.recycle()
        val nights = PolarNight.Pole.entries.mapNotNull { pole ->
            PolarNightStore.picture(context, day, pole)?.let { (nw, nh, night) -> pole to PolarNight.brightness(night, nw, nh, pole) }
        }
        return shelf.keep(key, SatellitePhoto.picture(pixels, w, h, nights.toMap()))
    }

    // The week, made: two megabytes a day. There was room for four days,
    // and the week is made nearest first — so what the last three pushed
    // off the shelf was today.
    private val shelf = Shelf<SatellitePhoto.Picture>(16L shl 20) { 4L * it.pixels.size }

    /** For the tests: how many days are kept made. */
    internal fun shelvedForTest(): Int = shelf.size

    /** Whether what is on disk is old enough to be worth adding to. */
    fun stale(context: Context, nowMs: Long = TimeKeeper.nowMs()): Boolean =
        wanted(context) && (store.stale(context, nowMs) || PolarNightStore.stale(context, nowMs))

    /** Fetch what is missing, newest first; blocking. Returns whether anything new was written. */
    fun refresh(context: Context, nowMs: Long = TimeKeeper.nowMs()): Boolean {
        if (!wanted(context)) return false
        val got = store.refresh(context, nowMs)
        return PolarNightStore.refresh(context, nowMs) || got
    }

    /** Whether the day's photograph is wanted and is not here, or the night's that goes with it — see [DailyImageStore.lacksToday]. */
    fun lacksToday(context: Context, nowMs: Long): Boolean =
        wanted(context) && (store.lacksToday(context, nowMs) || PolarNightStore.lacksToday(context, nowMs))

    /** Fetches those and no others; blocking. Returns whether anything new was written. */
    fun refreshToday(context: Context, nowMs: Long): Boolean {
        if (!wanted(context)) return false
        val got = store.refreshToday(context, nowMs)
        return PolarNightStore.refreshToday(context, nowMs) || got
    }

    /** The same on a thread nothing is waiting for; [patient] for a clock asking by itself. */
    fun refreshInBackground(context: Context, patient: Boolean = false) {
        if (!wanted(context)) return
        val now = TimeKeeper.nowMs()
        store.refreshInBackground(context, now, patient)
        PolarNightStore.refreshInBackground(context, now, patient)
    }

    /** Throws the photographs away, for another kind of cloud being chosen. */
    @Synchronized
    fun forget(context: Context) {
        store.forget(context)
        PolarNightStore.forget(context)
        shelf.clear()
        synchronized(together) { together.clear() }
    }
}
