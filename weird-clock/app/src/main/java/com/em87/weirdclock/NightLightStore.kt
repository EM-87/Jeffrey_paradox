package com.em87.weirdclock

import android.content.Context
import android.graphics.Bitmap
import androidx.preference.PreferenceManager

/**
 * Last night's lights, fetched once a day and kept on disk — two layers
 * of them, each its own [DailyImageStore].
 *
 * What the globe is handed is not the pictures but their brightness: one
 * byte a pixel, worked out once per day's picture and kept, because the
 * bake reads the lights a quarter of a million times a frame and a byte
 * read is the cheapest thing it can do. The decoded picture is let go of
 * as soon as its greys are copied out — at 1440 by 720 it is four
 * megabytes, and there are two of them.
 */
object NightLightStore {

    private val clean = DailyImageStore(
        prefix = "lights-clean-",
        suffix = ".png",
        whenKey = "pref_lights_clean_at",
        sources = { day -> NightLights.cleanUrls(day) },
        dayOf = { atMs -> NightLights.dayFor(atMs) },
        // Cities, which are where they were: a night the phone has no
        // picture of wears the nearest it has.
        stands = true
    )

    private val raw = DailyImageStore(
        prefix = "lights-raw-",
        suffix = ".png",
        whenKey = "pref_lights_raw_at",
        sources = { day -> NightLights.rawUrls(day) },
        dayOf = { atMs -> NightLights.dayFor(atMs) },
        stillFilling = { day, nowMs -> NightLights.stillFilling(day, nowMs) }
        // And does not stand: what is only in the raw night — the aurora,
        // the fires, the fleets — was there that night. It was worn on
        // every date there is, a year ago and a year from now.
    )

    /** The real one, replaced in tests, for both layers at once. */
    var fetch: DailyImageStore.Fetch
        get() = clean.fetch
        set(value) {
            clean.fetch = value
            raw.fetch = value
        }

    /** Which layers are on, which is nothing without the weather switch. */
    fun mode(context: Context): NightLights.Mode {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        if (!prefs.getBoolean(Prefs.WEATHER, false)) return NightLights.Mode.NONE
        return NightLights.Mode.of(prefs.getString(Prefs.HEMISPHERE_LIGHTS, null))
    }

    /** Whether anybody has asked for this at all. */
    fun wanted(context: Context): Boolean = mode(context) != NightLights.Mode.NONE

    /**
     * One layer's brightness, the day it is of, and how many days that
     * is behind the instant it is being shown at.
     *
     * [stamp] is when the file it was read from was written, so a day's
     * picture that has been fetched again — the raw night fills in
     * through the day — is read again, and one that has not is not.
     */
    class Layer(
        val width: Int,
        val height: Int,
        val lum: ByteArray,
        val day: String,
        val lagDays: Int,
        val stamp: Long = 0L,
        /**
         * The day whose picture filled in the places this day's had not
         * been flown over yet, if any — see [layerOf].
         */
        val filledFrom: String? = null,
        val filledStamp: Long = 0L
    ) {
        /** The brightness at a point of the map, out of 255. */
        fun at(u: Double, v: Double): Int {
            val x = (u * width).toInt().coerceIn(0, width - 1)
            val y = (v * height).toInt().coerceIn(0, height - 1)
            return lum[y * width + x].toInt() and 0xFF
        }

        /** The same greys, relabelled for another instant. */
        fun relabel(lag: Int): Layer =
            if (lag == lagDays) this
            else Layer(width, height, lum, day, lag, stamp, filledFrom, filledStamp)
    }

    /**
     * Both layers, or whichever of them is on and there, and where the
     * raw night's background ends on this night — see
     * [NightLights.residueFloor].
     */
    class Sky(
        val mode: NightLights.Mode,
        val clean: Layer?,
        val raw: Layer?,
        val residueFloor: Int,
        /** Where light begins in the raw night shown alone — see [NightLights.rawFloor]. */
        val rawFloor: Int = NightLights.RAW_FLOOR,
        /**
         * The glow of the sky itself, the shape of the raw picture, and
         * where its background ends — see [NightLights.haze]. Null with
         * only one layer, which has nothing to be the surplus of.
         */
        val haze: ByteArray? = null,
        val hazeFloor: Int = 255,
        /** How far the raw night is to be believed about that, row by row — see [NightLights.believed] — or null for all of it. */
        val believed: FloatArray? = null,
        /** How bright the aurora can have been that night, or null where nobody knows — see [NightLights.most]. */
        val oval: AuroraOval.Field? = null,
        /** The magnetic index, for the aurora of the nights that were not photographed — see [Aurora]. */
        val activity: KpSeries? = null
    ) {
        /** The haze at a point of the map, out of 255, and no more of it than there can have been. */
        fun hazeAt(u: Double, v: Double): Int {
            val field = haze ?: return 0
            val layer = raw ?: return 0
            val x = (u * layer.width).toInt().coerceIn(0, layer.width - 1)
            val y = (v * layer.height).toInt().coerceIn(0, layer.height - 1)
            return minOf(field[y * layer.width + x].toInt() and 0xFF, mostAt(u, v))
        }

        private fun mostAt(u: Double, v: Double): Int = oval?.let { NightLights.most(it.at(u, v)) } ?: 255

        /** The raw night at a point of the map: as it was read, and beyond where there is anybody no more over the clean one than there can have been. */
        fun rawAt(u: Double, v: Double, cleanLum: Int): Int {
            val read = raw?.at(u, v) ?: return 0
            if (v in (90.0 - NightLights.MOST_NORTH) / 180.0..(90.0 - NightLights.MOST_SOUTH) / 180.0) return read
            return minOf(read, cleanLum + mostAt(u, v))
        }

        /** How far the raw night is to be believed about the aurora [v] of the way down the map. */
        fun believedAt(v: Double): Float =
            believed?.let { it[(v * it.size).toInt().coerceIn(0, it.size - 1)] } ?: if (raw == null) 0f else 1f
    }

    private var heldClean: Layer? = null
    private var heldRaw: Layer? = null

    /** What was read off the last raw night, against which clean one, if any: the floors, the haze and which rows of it can be believed — see [read]. */
    private var readOff: ByteArray? = null
    private var readAgainst: ByteArray? = null
    private var floor = NightLights.RESIDUE_FLOOR_LEAST
    private var rawFloor = NightLights.RAW_FLOOR
    private var haze: ByteArray? = null
    private var hazeFloor = 255
    private var believed: FloatArray? = null

    /** How bright the aurora can have been on the night in the picture, and what that was worked out from. */
    private var oval: AuroraOval.Field? = null
    private var ovalOf: Pair<String, String?>? = null
    private var ovalBy: KpSeries? = null

    /** The greys of one picture on disk, the decoded picture let go of at once. */
    private fun greysOf(store: DailyImageStore, context: Context, atMs: Long): Triple<Int, Int, ByteArray>? {
        val picture: Bitmap = store.cached(context, atMs) ?: return null
        val w = picture.width
        val h = picture.height
        val pixels = IntArray(w * h)
        picture.getPixels(pixels, 0, w, 0, 0, w, h)
        store.release()
        val lum = ByteArray(w * h)
        for (i in pixels.indices) lum[i] = NightLights.luminance(pixels[i]).toByte()
        return Triple(w, h, lum)
    }

    /**
     * The greys of a picture, copied out once per picture.
     *
     * Once: the decoded picture is four megabytes and is let go of the
     * moment its greys are out, and the greys are kept against the day
     * and the file's own timestamp rather than against the picture, so
     * the question "is this still the same night" costs a stat and not a
     * decode.
     *
     * For the raw night ([rawNight]), the day before fills in what this
     * day has not got. The raw picture of the day in progress is
     * transparent wherever the satellite has not been yet — all of Asia
     * until the UTC afternoon — and transparent there is not "nothing to
     * see", it is "not yet", for which the honest answer is last
     * night's. Per pixel, so the places that have been flown over are
     * tonight's and the rest are last night's, and the day before is the
     * nearest earlier day on disk. The clean night is complete by
     * construction and is not composed.
     *
     * And the raw night loses its twilight first, each day by its own
     * sun — see [NightLights.withoutTwilight]. The clean one has none:
     * it is made of nights.
     */
    private fun layerOf(
        store: DailyImageStore,
        context: Context,
        atMs: Long,
        held: Layer?,
        rawNight: Boolean
    ): Layer? {
        val day = store.dayCached(context, atMs) ?: return null
        val lag = NightLights.lagDays(day, atMs) ?: 0
        val stamp = store.stamp(context, day)
        val before = if (rawNight) NightLights.dayMs(day)?.let { store.dayCached(context, it - 1) } else null
        val filledFrom = before?.takeIf { it < day }
        val filledStamp = filledFrom?.let { store.stamp(context, it) } ?: 0L
        if (held != null && held.day == day && held.stamp == stamp &&
            held.filledFrom == filledFrom && held.filledStamp == filledStamp
        ) {
            return held.relabel(lag)
        }
        val (w, h, lum) = greysOf(store, context, atMs) ?: return null
        if (rawNight) NightLights.withoutTwilight(lum, w, h, day)
        if (filledFrom != null) {
            val earlier = NightLights.dayMs(day)?.let { greysOf(store, context, it - 1) }
            if (earlier != null && earlier.first == w && earlier.second == h) {
                val under = earlier.third
                NightLights.withoutTwilight(under, w, h, filledFrom)
                for (i in lum.indices) if (lum[i].toInt() == 0) lum[i] = under[i]
            }
        }
        return Layer(w, h, lum, day, lag, stamp, filledFrom, filledStamp)
    }

    /**
     * The lights for a globe showing [atMs], which is not always now.
     *
     * Each layer is the nearest day at or before the one asked for — see
     * [DailyImageStore.dayCached] — and says how far behind that is, so
     * the globe can decide whether that is worth a word. Ahead of now the
     * raw night is the present's for as long as any of the present's
     * weather is left, and then there is none — see [WeatherAhead].
     */
    @Synchronized
    fun skyFor(context: Context, atMs: Long = TimeKeeper.nowMs(), nowMs: Long = TimeKeeper.nowMs()): Sky? {
        val mode = mode(context)
        if (mode == NightLights.Mode.NONE) return null
        var cleanLayer: Layer? = null
        var rawLayer: Layer? = null
        if (mode.clean) {
            cleanLayer = layerOf(clean, context, atMs, heldClean, rawNight = false)
            heldClean = cleanLayer
        }
        val whose = WeatherAhead.whose(atMs, nowMs)
        if (mode.raw && whose != null) {
            rawLayer = layerOf(raw, context, whose, heldRaw, rawNight = true)
            heldRaw = rawLayer
        }
        val activity = if (mode.raw) KpStore.series(context) else null
        if (cleanLayer == null && rawLayer == null && activity == null) return null
        if (rawLayer != null) read(rawLayer, cleanLayer, activity)
        val both = cleanLayer != null && rawLayer != null
        if (cleanLayer != null && rawLayer != null) measured = Measured(cleanLayer.day, rawLayer.day, floor)
        // An aurora is of its own night: a raw night further behind than
        // last night's says nothing about this one's.
        val tonights = rawLayer != null && rawLayer.lagDays <= NightLights.RAW_LAG_DAYS
        return Sky(
            mode, cleanLayer, rawLayer, floor,
            rawFloor = if (rawLayer != null) rawFloor else NightLights.RAW_FLOOR,
            haze = if (both && tonights) haze else null,
            hazeFloor = if (both && tonights) hazeFloor else 255,
            believed = if (tonights) believed else NOT_AT_ALL,
            oval = if (both) oval else null,
            activity = activity
        )
    }

    /** For a raw night that says nothing about the aurora of the night shown. */
    private val NOT_AT_ALL = FloatArray(1)

    /**
     * What is worked out from the pictures and not looked up in them: a
     * dozen passes over a megapixel, so once for each picture, or for each
     * two, and kept against them.
     */
    private fun read(rawLayer: Layer, cleanLayer: Layer?, activity: KpSeries?) {
        val rawLum = rawLayer.lum
        val cleanLum = cleanLayer?.lum
        val w = rawLayer.width
        val h = rawLayer.height
        if (readOff !== rawLum || readAgainst !== cleanLum) {
            rawFloor = NightLights.rawFloor(rawLum, w, h)
            // The sky's own glow is read only where the moon was down
            // for the night in the picture — both nights, if it is two.
            val moonless = NightLights.moonlessRows(h, rawLayer.day, rawLayer.filledFrom)
            val held = cleanLum?.takeIf { cleanLayer.width == w && cleanLayer.height == h }
            believed = NightLights.believed(rawLum, held, w, h, moonless)
            if (cleanLayer != null) {
                floor = NightLights.residueFloor(rawLum, w, h) { u, v -> cleanLayer.at(u, v) }
                haze = held?.let { NightLights.haze(rawLum, it, w, h, moonless) }
                hazeFloor = haze?.let { NightLights.hazeFloor(it, rawLum, held!!, w, h, moonless) } ?: 255
                // Too little of the dark to tell it by, and it says nothing.
                if (hazeFloor == 255) believed = NOT_AT_ALL
            }
            readOff = rawLum
            readAgainst = cleanLum
        }
        val nights = rawLayer.day to rawLayer.filledFrom
        if (ovalOf != nights || ovalBy !== activity) {
            oval = if (activity == null) null else {
                listOfNotNull(rawLayer.day, rawLayer.filledFrom).mapNotNull { NightLights.dayMs(it) }
                    .map { AuroraOval.flownOver(it, activity::at) }
                    .reduceOrNull(AuroraOval.Field::orMore)
            }
            ovalOf = nights
            ovalBy = activity
        }
    }

    /** Which day each layer on disk would show now, for the settings row. */
    fun daysNow(context: Context, nowMs: Long = TimeKeeper.nowMs()): Pair<String?, String?> =
        clean.dayCached(context, nowMs) to raw.dayCached(context, nowMs)

    /**
     * What the settings row says under its title: what the layers are,
     * and which night each one on the phone is of — always, whatever the
     * globe chooses to say.
     */
    fun describe(context: Context, nowMs: Long = TimeKeeper.nowMs()): String {
        val lines = ArrayList<String>(5)
        lines += context.getString(R.string.pref_hemisphere_lights_summary)
        val (cleanDay, rawDay) = daysNow(context, nowMs)
        fun line(name: Int, day: String?, filledFrom: String? = null): String {
            val label = context.getString(name)
            if (day == null) return context.getString(R.string.lights_layer_none, label)
            val lag = NightLights.lagDays(day, nowMs) ?: 0
            val said = context.getString(R.string.lights_layer_summary, label, day, lag)
            return if (filledFrom == null) said
            else context.getString(R.string.lights_layer_filled, said, filledFrom)
        }
        val mode = mode(context)
        if (mode.clean) lines += line(R.string.lights_clean_name, cleanDay)
        if (mode.raw) {
            // The day before fills in the raw night's gaps — see [layerOf].
            val before = rawDay?.let { NightLights.dayMs(it) }?.let { raw.dayCached(context, it - 1) }
            lines += line(R.string.lights_raw_name, rawDay, before?.takeIf { it < rawDay!! })
        }
        // The moon tonight, as the clock computes it, beside the moonlight
        // the satellite measured on the night it has — the two numbers
        // [Moonlight] is calibrated between. The floor only with both
        // layers on, because it is the difference of the two.
        val lit = Math.round(SolarTime.moonIllumination(nowMs) * 100).toInt()
        val floor = residueFloorNow(context, nowMs)
        lines += if (floor == null) context.getString(R.string.lights_moon_summary_unmeasured, lit)
        else context.getString(R.string.lights_moon_summary, lit, floor)
        // And what the aurora goes by, now and as far as it is forecast.
        val activity = if (mode.raw) KpStore.series(context) else null
        activity?.at(nowMs)?.let { now ->
            val most = maxOf(now, activity.most(nowMs, nowMs + 3 * DailyImageStore.DAY_MS) ?: now)
            fun said(kp: Double) = String.format(java.util.Locale.getDefault(), "%.1f", kp)
            lines += context.getString(R.string.lights_activity, said(now), said(most))
        }
        return lines.joinToString("\n")
    }

    /**
     * The residue floor of the night on the phone, if both layers are on
     * and there and it has been worked out: [skyFor] does, for the globe or
     * for the settings when they find it has not — see [measure]. Not here:
     * it is a dozen passes over a megapixel, and the settings open on the
     * thread that draws.
     */
    fun residueFloorNow(context: Context, nowMs: Long = TimeKeeper.nowMs()): Int? {
        val mode = mode(context)
        if (!mode.clean || !mode.raw) return null
        val (cleanDay, rawDay) = daysNow(context, nowMs)
        return measured?.takeIf { it.cleanDay == cleanDay && it.rawDay == rawDay }?.floor
    }

    /** The last floor worked out and the two nights it is of, to be read without waiting for one that is being. */
    private class Measured(val cleanDay: String, val rawDay: String, val floor: Int)

    @Volatile
    private var measured: Measured? = null

    /**
     * Has the floor worked out where nothing is waiting, if both layers are
     * on and there and it has not been, and then does [then] on the thread
     * that draws.
     */
    fun measure(context: Context, then: () -> Unit) {
        val now = TimeKeeper.nowMs()
        val mode = mode(context)
        if (!mode.clean || !mode.raw || residueFloorNow(context, now) != null) return
        val (cleanDay, rawDay) = daysNow(context, now)
        if (cleanDay == null || rawDay == null) return
        val app = context.applicationContext
        Thread {
            try {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                skyFor(app, now)
                android.os.Handler(android.os.Looper.getMainLooper()).post(then)
            } catch (e: Throwable) {
                android.util.Log.w("NightLightStore", "the night's floor could not be measured", e)
            }
        }.apply { isDaemon = true }.start()
    }

    /** Whether what is on disk is old enough to be worth adding to. */
    fun stale(context: Context, nowMs: Long = TimeKeeper.nowMs()): Boolean {
        val mode = mode(context)
        return (mode.clean && clean.stale(context, nowMs)) ||
            (mode.raw && raw.stale(context, nowMs))
    }

    /** Fetch what is missing for the layers that are on. Blocking. */
    fun refresh(context: Context, nowMs: Long = TimeKeeper.nowMs()): Boolean {
        val mode = mode(context)
        var got = false
        if (mode.clean) got = clean.refresh(context, nowMs) || got
        if (mode.raw) got = raw.refresh(context, nowMs) || got
        return got
    }

    /**
     * And the same on threads nothing is waiting for, one per layer;
     * [patient] for a clock asking by itself — see
     * [DailyImageStore.due].
     */
    fun refreshInBackground(context: Context, patient: Boolean = false) {
        val mode = mode(context)
        val now = TimeKeeper.nowMs()
        if (mode.clean) clean.refreshInBackground(context, now, patient)
        if (mode.raw) raw.refreshInBackground(context, now, patient)
        if (mode.raw) KpStore.refreshInBackground(context)
    }

    /** Throws the pictures away, for the switch being turned off, and what was worked out from them. */
    @Synchronized
    fun forget(context: Context) {
        clean.forget(context)
        raw.forget(context)
        KpStore.forget(context)
        heldClean = null
        heldRaw = null
        haze = null
        believed = null
        readOff = null
        readAgainst = null
        oval = null
        ovalOf = null
        measured = null
    }
}
