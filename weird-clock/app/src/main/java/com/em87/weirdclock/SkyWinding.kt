package com.em87.weirdclock

import android.os.SystemClock
import android.view.animation.Interpolator

/**
 * How far the sky has been wound from now, and how it travels there.
 *
 * A few numbers and one rule, which lived in [ClockView] among six thousand
 * lines about drawing a clock. They are not about drawing anything: they
 * are a position, a journey, and the easing between them, and the only
 * reason they were in the view is that the view is where the finger lands.
 *
 * Out here they can be asked questions directly. The interesting one is
 * the difference between where the sky *is* and where it is *going*, which
 * is the whole of why pressing the date quickly used to jam: every press
 * asked what came after the planets' current positions, found the event it
 * was already travelling to, and set off for it again. [targetOffsetMs] is
 * the answer to the other question, and everything that decides where to
 * go next asks that one.
 */
class SkyWinding(
    private val easing: Interpolator,
    private val travelMs: Float,
    /**
     * The time it goes by: the phone's, or a frame's. A sky crossing nine
     * hundred years in a second is a year further on by the time a frame
     * has asked it twice, and the Moon was drawn where it stood in another
     * season from the Earth it goes round.
     */
    private val clock: () -> Long = SystemClock::uptimeMillis
) {

    /** The sentinel for "not travelling", which is not zero — see [ClockView]. */
    private val never = Long.MIN_VALUE

    private var offsetMs = 0L
    private var fromMs = 0L
    private var toMs = 0L
    private var startedAt = never

    /** How long the journey under way is, and the road it goes by, if it is not the usual one — see [goBy]. */
    private var lastsMs = travelMs
    private var road: ((ranMs: Long) -> Double)? = null

    /** Whether it was pushed on its way and not sent anywhere — see [coast]. */
    private var pushed = false

    /** How fast it runs, while it runs — see [run] — how far at the most, and when that began and was last looked at. */
    private var pace: ((ranMs: Long, offsetMs: Long) -> Double)? = null
    private var ranTo = 0L
    private var ranFrom = 0L
    private var lookedAt = 0L

    /** Whether it has run as far as it was to, and is still being asked to go on. */
    private var ranOut = false

    /**
     * How far the sky is wound at this instant — the whole offset, or what
     * is left of it while it runs.
     *
     * Reading this is what retires a finished journey. That is deliberate
     * and it is the reason there is no separate "has it arrived" tick: the
     * dial asks where the sky is on every frame it draws, so the journey
     * ends the first time anybody looks after it should have.
     */
    fun windBack(): Long {
        pace?.let {
            val now = clock()
            // A frame that comes late is a short step and not a leap of
            // centuries: what the hand is on is what it sees go by.
            val since = (now - lookedAt).coerceAtMost(LATE_MS)
            val by = (it(now - ranFrom, offsetMs) * since).toLong()
            // Up to the end and no further; from past it, not at all.
            offsetMs = if (by >= 0) maxOf(offsetMs, minOf(offsetMs + by, ranTo)) else minOf(offsetMs, maxOf(offsetMs + by, ranTo))
            if (by != 0L) ranOut = if (by > 0) offsetMs >= ranTo else offsetMs <= ranTo
            lookedAt = now
            return offsetMs
        }
        if (startedAt == never) return offsetMs
        val ran = clock() - startedAt
        val t = (ran / lastsMs).coerceIn(0f, 1f)
        if (t >= 1f) {
            offsetMs = toMs
            startedAt = never
            return offsetMs
        }
        road?.let { return it(ran).toLong() }
        val eased = easing.getInterpolation(t)
        // In floating point: the two ends can be centuries apart in
        // milliseconds, and a long multiplied by an eased fraction the
        // integer way is a long that has already overflowed.
        return fromMs + ((toMs - fromMs).toDouble() * eased).toLong()
    }

    /**
     * Sets off for [offset], and says whether that was a journey at all.
     *
     * False when it is already there, so a caller can decline to make a
     * noise about going nowhere.
     */
    fun glideTo(offset: Long): Boolean {
        val from = windBack()
        pace = null
        if (from == offset) return false
        setOff(from, offset, travelMs, null)
        return true
    }

    /**
     * Sets off for [offset] by a road of its own: [road] says how far the sky
     * is wound so many milliseconds after leaving, and it is there in
     * [lastsMs]. Like the other journeys in everything else: whoever asks
     * where it is going is told where it ends, and a hand stops it.
     */
    fun goBy(offset: Long, lastsMs: Long, road: (ranMs: Long) -> Double) {
        val from = windBack()
        pace = null
        setOff(from, offset, lastsMs.toFloat(), road)
    }

    /**
     * Goes on by itself from the hand that let go of it, as far as [coast]
     * takes it and never past [ends], which is as far as there is a sky.
     */
    fun coast(coast: Coast, ends: LongRange) {
        val from = windBack()
        val first = minOf(ends.first, from).toDouble()
        val last = maxOf(ends.last, from).toDouble()
        fun on(ranMs: Long): Double = from + coast.at(ranMs)
        // Where there is no more sky it stands, at once: halved until it is known when.
        var lasts = coast.lastsMs
        if (on(lasts) < first || on(lasts) > last) {
            var short = 0L
            while (lasts - short > 1) ((short + lasts) / 2).let { if (on(it) in first..last) short = it else lasts = it }
        }
        goBy(on(lasts).coerceIn(first, last).toLong(), lasts) { on(it).coerceIn(first, last) }
        pushed = true
    }

    /** Whether what it goes by is that. */
    fun coasting(): Boolean = pushed && startedAt != never

    private fun setOff(from: Long, to: Long, lasts: Float, by: ((ranMs: Long) -> Double)?) {
        pushed = false
        fromMs = from
        toMs = to
        offsetMs = from
        lastsMs = lasts
        road = by
        startedAt = clock()
    }

    /**
     * Sets off with nowhere to be: on and on, as fast as [pace] says — in
     * milliseconds of sky to one of the wall's, told how long it has run
     * and how far the sky is wound — until it is stopped, or as far as
     * [end], where it stands.
     */
    fun run(end: Long, pace: (ranMs: Long, offsetMs: Long) -> Double) {
        offsetMs = windBack()
        startedAt = never
        this.pace = pace
        ranTo = end
        ranOut = false
        ranFrom = clock()
        lookedAt = ranFrom
    }

    /** Whether the sky is on its way: somewhere, or only on. */
    fun travelling(): Boolean = startedAt != never || pace != null

    /** Whether it is running, with nowhere to go. */
    fun running(): Boolean = pace != null

    /** Whether it is, and has come to where there is no more of it — see [DeepSky], where there is. */
    fun ranOut(): Boolean = pace != null && ranOut

    /**
     * Where the sky is heading, which is where it is when it is standing
     * still.
     *
     * Everything that decides *where to go next* asks this rather than
     * [windBack], so that a press landing part way through a journey adds
     * to it instead of arguing with it.
     */
    fun targetOffsetMs(): Long = if (startedAt == never) offsetMs else toMs

    /** Stops wherever it has got to, and stays there. */
    fun stopHere() {
        offsetMs = windBack()
        startedAt = never
        pace = null
    }

    /** Back to now, at once: closing the sky is not a journey. */
    fun reset() = standAt(0L)

    /** At [offset], at once: of a sky that nobody is looking at. */
    fun standAt(offset: Long) {
        offsetMs = offset
        startedAt = never
        pace = null
    }

    /** Winds by [ms] without travelling — a finger on a planet moves it directly. */
    fun nudge(ms: Long) {
        offsetMs += ms
    }

    /**
     * For the tests: finishes whatever journey is under way, at once.
     *
     * By winding the clock back rather than by setting the offset, so that
     * the arriving happens in [windBack] and nowhere else. It did have its
     * own copy of the arriving, and that copy hid a sabotage: a real
     * journey made to end at the wrong end changed nothing any test could
     * see, because every test that cared came through here.
     */
    fun settleForTest() {
        if (startedAt == never) return
        startedAt -= (lastsMs.toLong() + 1L)
        windBack()
    }

    private companion object {

        /** The most of the wall's time one look at a running sky is worth: a quarter of a second. */
        const val LATE_MS = 250L
    }
}
