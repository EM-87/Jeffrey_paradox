package com.em87.weirdclock

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sign

/**
 * Where in all of time the sky stands once it is past either end of its
 * calendar, and how it gets about there: to the next thing told of, on and
 * on under a finger held on an arrow, or after one that goes round the ring.
 *
 * What [SkyWinding] is to the centuries, this is to [DeepTime]. It is
 * another of them and not the same one because a sky is wound in
 * milliseconds, of which a long holds 292 million years: not halfway back to
 * the first animals. Here the measure is one of the things that happened to
 * the next, and nought is the calendar.
 *
 * Whatever sets it off, it goes from as fast as it was already going, so
 * that an arrow let go of or tapped twice is one movement and not two.
 *
 * Pure but for the [clock] it is told the time by.
 */
internal class DeepRoad(private val clock: () -> Long) {

    /** Not as the numbers go round while on its way, or going on from the last to the first would be going back through all of them. */
    private var place = 0.0

    /** How fast it goes, in places a second. */
    private var speed = 0.0

    private var from = 0.0
    private var to = 0.0
    private var setOffAt = NEVER
    private var setOffWith = 0.0
    private var lastsMs = 0.0

    /** Which way it runs, for as long as it does; and the place under a finger, for as long as there is one. */
    private var way = 0
    private var ranFrom = 0L
    private var finger: Double? = null
    private var lookedAt = 0L

    /**
     * Where it is now, from the beginning's −18 up to a step past the last.
     *
     * To ask it is what moves it, as with [SkyWinding.windBack]: the dial
     * asks at every frame, and whatever is asked after it should have
     * arrived has arrived.
     */
    fun at(): Double = DeepTime.wrapped(raw())

    private fun raw(): Double {
        val now = clock()
        val held = finger
        when {
            setOffAt != NEVER -> {
                val t = ((now - setOffAt) / lastsMs).coerceIn(0.0, 1.0)
                if (t >= 1.0) {
                    rest(to)
                } else {
                    // A cubic with the speed it had at one end and none at the other.
                    val push = setOffWith * lastsMs / 1000.0
                    val t2 = t * t
                    val t3 = t2 * t
                    place = from + (to - from) * (3 * t2 - 2 * t3) + push * (t3 - 2 * t2 + t)
                    speed = ((to - from) * (6 * t - 6 * t2) + push * (3 * t2 - 4 * t + 1)) * 1000.0 / lastsMs
                }
            }
            way != 0 -> {
                // A frame that comes late is a short step, not a thousand million years.
                val since = (now - lookedAt).coerceIn(0L, LATE_MS)
                speed = way * DeepTime.pace(place, (now - ranFrom).toDouble())
                val next = place + speed * since / 1000.0
                // At the calendar it is the calendar's again.
                if (place * next <= 0.0 && place != 0.0) rest(0.0) else place = DeepTime.wrapped(next)
            }
            held != null -> {
                val since = (now - lookedAt).coerceIn(0L, LATE_MS)
                val by = shortest(place, held) * (1.0 - exp(-since / FOLLOWS_MS))
                if (since > 0L) speed = by * 1000.0 / since
                place = DeepTime.wrapped(place + by)
            }
        }
        lookedAt = now
        return place
    }

    private fun rest(where: Double) {
        place = DeepTime.wrapped(where)
        speed = 0.0
        setOffAt = NEVER
        way = 0
        finger = null
    }

    /** Whether it is anywhere but at the calendar, or on its way from it. */
    fun away(): Boolean = at() != 0.0 || moving()

    /** Whether it is on its way. */
    fun moving(): Boolean = setOffAt != NEVER || way != 0 || finger != null

    /** Whether it is running, with nowhere to stop. */
    fun running(): Boolean = way != 0

    /** Whether it goes after a finger. */
    fun held(): Boolean = finger != null

    /** Where it is going, which is where it is if it is not going anywhere. */
    fun goesTo(): Double = if (setOffAt == NEVER) at() else DeepTime.wrapped(to)

    /**
     * To the next of them, [step] 1 on or −1 back, from where it is going:
     * so that taps add up, over the last and the first of them too.
     */
    fun goOn(step: Int) {
        val aim = if (setOffAt == NEVER) raw() else to
        setOff(if (step > 0) floor(aim + NEXT) + 1.0 else ceil(aim - NEXT) - 1.0)
    }

    /** To [target], by whichever way round is shorter; [through] the calendar's side of the ring, for whoever is going home. */
    fun goTo(target: Double, through: Boolean = false): Boolean {
        val here = raw()
        val by = if (through) target - DeepTime.wrapped(here) else shortest(here, target)
        if (by == 0.0 && !moving()) return false
        setOff(here + by)
        return true
    }

    private fun setOff(target: Double) {
        val here = raw()
        way = 0
        finger = null
        from = here
        to = target
        val by = to - from
        var lasts = DeepTime.journeyMs(abs(by))
        setOffWith = speed
        // The way it was already going, it is there before what is left of its push has taken it past.
        if (speed != 0.0 && sign(speed) == sign(by)) lasts = minOf(lasts, 3000.0 * abs(by / speed))
        lastsMs = maxOf(lasts, 1.0)
        setOffAt = clock()
    }

    /** On and on that [step], until it is let go of or comes to the calendar. */
    fun run(step: Int) {
        raw()
        setOffAt = NEVER
        finger = null
        way = step
        ranFrom = clock()
        lookedAt = ranFrom
    }

    /** After a finger, which is at [target]. */
    fun follow(target: Double) {
        raw()
        setOffAt = NEVER
        way = 0
        finger = DeepTime.wrapped(target)
    }

    /** Let go of: on to the next if it was running, to the nearest if it went after a finger. */
    fun letGo() {
        val here = raw()
        val ran = way
        if (ran != 0) setOff(DeepTime.stopAt(here, ran)) else if (finger != null) setOff(floor(here + 0.5))
    }

    /** At the calendar, at once. */
    fun reset() = rest(0.0)

    /** For the tests: wherever it was going, there. */
    internal fun settleForTest() {
        if (setOffAt != NEVER) rest(to)
    }

    /** From [a] to [b], round whichever side is shorter. */
    private fun shortest(a: Double, b: Double): Double {
        val by = DeepTime.wrapped(b - a)
        return if (by > DeepTime.ROUND / 2.0) by - DeepTime.ROUND else if (by < -DeepTime.ROUND / 2.0) by + DeepTime.ROUND else by
    }

    private companion object {
        const val NEVER = Long.MIN_VALUE

        /** The most of the wall's time one look at it is worth while it runs or follows. */
        const val LATE_MS = 120L

        /** In how long it has made up two thirds of what a finger is ahead of it. */
        const val FOLLOWS_MS = 70.0

        /** As near to one of them as to be at it. */
        const val NEXT = 1e-6
    }
}
