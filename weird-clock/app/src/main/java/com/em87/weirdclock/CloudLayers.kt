package com.em87.weirdclock

import android.content.Context
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The clouds a globe showing an instant wears, out of the stores that keep
 * them, and the stores made ready before anybody turns the world.
 *
 * The hour's clouds where the phone has an hour near that instant, with
 * the day's photograph's beyond where the hour's satellites can see — see
 * [SatelliteClouds.over] — and the day's alone where it has no hour.
 */
object CloudLayers {

    /**
     * The cloud for a globe showing [atMs].
     *
     * The same field for the same two, as long as both are kept: the globe
     * projects a field once and keeps the projection against which field
     * it was. Ahead of now it is the present's: see [WeatherAhead].
     */
    fun at(context: Context, atMs: Long): SatelliteClouds.Field? {
        val of = WeatherAhead.whose(atMs, TimeKeeper.nowMs()) ?: return null
        val live = LiveCloudStore.cached(context, of)
        val daily = CloudStore.cached(context, of)
        if (live == null) return daily
        if (daily == null || live.kept == null) return live
        synchronized(this) {
            made.firstOrNull { it.live === live && it.daily === daily }?.let { return it.both }
        }
        val both = SatelliteClouds.over(live, daily)
        synchronized(this) {
            made.firstOrNull { it.live === live && it.daily === daily }?.let { return it.both }
            made.add(0, Made(live, daily, both))
            while (made.size > KEEP) made.removeAt(made.size - 1)
        }
        return both
    }

    /**
     * Which day's picture a globe showing [atMs] wears, for the word on its
     * face. Only when it is a day's photograph that is worn, as a veil or
     * as the ground: an hour's frame is within hours of the instant or it
     * is not worn at all.
     */
    fun dayWorn(context: Context, atMs: Long): DailyImageStore.Worn? {
        val of = WeatherAhead.whose(atMs, TimeKeeper.nowMs()) ?: return null
        if (LiveCloudStore.cached(context, of) != null) return null
        return CloudStore.worn(context, of) ?: PhotoStore.worn(context, of)
    }

    private class Made(val live: SatelliteClouds.Field, val daily: SatelliteClouds.Field, val both: SatelliteClouds.Field)

    // One for every hour the phone keeps, and a few over.
    private const val KEEP = 16

    private val made = ArrayList<Made>()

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
                // Every hour, with the day it goes on with past the
                // satellites' reach, and the two made into one; then
                // every day, for a world wound further back than the
                // hours go.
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
    }
}
