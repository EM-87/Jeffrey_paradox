package com.em87.weirdclock

import android.content.Context
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The clouds a globe showing an instant wears, out of the stores that keep
 * them, and the stores made ready before anybody turns the world.
 *
 * The hours' where the phone has any near that instant, between the one
 * before it and the one after — see [HourSky] — each of them with the days'
 * photographs beyond where the hour's satellites can see, see
 * [SatelliteClouds.over]; and the days' where it has none, between one
 * photograph and the next — see [DaySky]; and from the ones to the others a
 * little of each — see [FarSky].
 */
object CloudLayers {

    /**
     * The cloud for a globe showing [atMs], and for some way either side of
     * it: it goes on being true until the hour has changed.
     *
     * The same sky for the same pictures, as long as they are kept: the globe
     * keeps what it has painted against which sky it was. Ahead of now it is
     * the present's, going on: see [WeatherAhead].
     *
     * What it takes of all that is made of pictures and has not been yet is
     * made here, two hours and a day or two: most of a second's work each on
     * a phone, the first time, and so all of it at once.
     */
    fun at(context: Context, atMs: Long): Sky? {
        val of = WeatherAhead.whose(atMs, TimeKeeper.nowMs()) ?: return null
        val around = LiveCloudStore.around(context, of)
        val hours = listOfNotNull(around?.from, around?.to).distinct()
        val unmade = hours.filter { !LiveCloudStore.shelved(context, it) }.map { { LiveCloudStore.hour(context, it); Unit } } +
            (hours + of).flatMap { CloudStore.unshelved(context, it) }.distinct().map { { CloudStore.make(context, it) } }
        if (unmade.size > 1) unmade.chunked(AT_ONCE).forEach(::together)
        val days = CloudStore.sky(context, of)
        around ?: return days
        val one = completed(context, around.from)
        val next = if (around.to == around.from) one else completed(context, around.to)
        val near: Sky = when {
            one == null || next == null -> one ?: next ?: return days
            one === next -> one
            else -> between(one, next, LiveCloudStore.wind(context, around.from, around.to), around.from, around.to)
        }
        return kept(skies, { it.hours === near && it.days === days && it.fromMs == around.first && it.toMs == around.last }) {
            FarSky(near, around.first, around.last, days)
        }
    }

    /**
     * Does all of [these], each on a thread of its own but the last of them,
     * as much in a hurry as this one is; and is done when they all are. What
     * does not come of one is found out by whoever asks for it after.
     */
    private fun together(these: List<() -> Unit>) {
        val hurry = android.os.Process.getThreadPriority(android.os.Process.myTid())
        val others = these.dropLast(1).map { one ->
            Thread({
                try {
                    android.os.Process.setThreadPriority(hurry)
                    one()
                } catch (e: Throwable) {
                    android.util.Log.w("CloudLayers", "one of the pictures could not be made ready", e)
                }
            }, "pictures").apply { start() }
        }
        these.last()()
        for (other in others) other.join()
    }

    /** How many at once: each takes ten megabytes while it is being made. */
    private const val AT_ONCE = 3

    /** The hour of [of], with the days' photographs of that very instant where its satellites do not see. */
    private fun completed(context: Context, of: Long): SatelliteClouds.Field? {
        val live = LiveCloudStore.hour(context, of) ?: return null
        val days = CloudStore.sky(context, of)
        if (days == null || live.kept == null) return live
        return kept(made, { it.live === live && it.days === days }) { Made(live, days, SatelliteClouds.over(live, days.at(of))) }.both
    }

    private fun between(one: SatelliteClouds.Field, next: SatelliteClouds.Field, wind: CloudWind?, from: Long, to: Long): Sky =
        kept(pairs, { it.from === one && it.to === next && it.wind === wind }) { HourSky(one, next, wind, from, to) }

    /** The one of [these] that is [so], or a new one put with them, the last [KEEP] asked for being kept: made without holding anybody else up, and the first there is the one that everybody gets. */
    private fun <T> kept(these: ArrayList<T>, so: (T) -> Boolean, new: () -> T): T {
        synchronized(this) { these.firstOrNull(so)?.let { return it } }
        val made = new()
        return synchronized(this) {
            these.firstOrNull(so) ?: made.also {
                these.add(0, it)
                while (these.size > KEEP) these.removeAt(these.size - 1)
            }
        }
    }

    /**
     * Which day's picture a globe showing [atMs] wears, for the word on its
     * face. Only when it is a day's photograph that is worn, as a veil or
     * as the ground: where there is more of the hours' cloud than of the
     * days', it is of the instant itself.
     */
    fun dayWorn(context: Context, atMs: Long): DailyImageStore.Worn? {
        val of = WeatherAhead.whose(atMs, TimeKeeper.nowMs()) ?: return null
        LiveCloudStore.around(context, of)?.let { if (FarSky.share(maxOf(it.first - of, of - it.last)) >= 0.5) return null }
        return CloudStore.worn(context, of) ?: PhotoStore.worn(context, of)
    }

    private class Made(val live: SatelliteClouds.Field, val days: Sky, val both: SatelliteClouds.Field)

    // One for every hour the phone keeps, and a few over.
    private const val KEEP = 16

    private val made = ArrayList<Made>()
    private val pairs = ArrayList<HourSky>()
    private val skies = ArrayList<FarSky>()

    /**
     * Every hour and every day the phone has, made now, nearest to now
     * first, so that a world turned through them finds each one ready
     * rather than reading it off the disc and making it while the finger
     * waits — see [Shelf]. On a thread of its own at a low priority, not
     * the one that answers the world being turned: that one has to be
     * free for the day the finger is on.
     */
    fun preload(context: Context, nowMs: Long = TimeKeeper.nowMs()) {
        val app = context.applicationContext ?: context
        if (!loading.compareAndSet(false, true)) return
        LOADER.execute {
            try {
                // Every hour, with the days it goes on with past the
                // satellites' reach, and the wind to it from the hour
                // before; then every day, for a world wound further back
                // than the hours go.
                for (of in LiveCloudStore.onDisk(app).sortedBy { Math.abs(it - nowMs) }) at(app, of)
                CloudStore.preload(app, nowMs)
                PhotoStore.preload(app, nowMs)
            } catch (e: Throwable) {
                android.util.Log.w("CloudLayers", "the pictures could not all be made ready", e)
            } finally {
                loading.set(false)
            }
        }
    }

    private val loading = AtomicBoolean(false)

    /** Whether the stores are being made ready. */
    internal fun loadingForTest(): Boolean = loading.get()

    private val LOADER: Executor by lazy {
        Executors.newSingleThreadExecutor { work ->
            Thread({
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                work.run()
            }, "pictures").apply { isDaemon = true }
        }
    }

    /** Lets go of what was made, for the stores being emptied. */
    @Synchronized
    fun forget() {
        made.clear()
        pairs.clear()
        skies.clear()
    }
}
